package com.moremoney.app.offline

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

internal const val STATEMENT_MAX_BYTES = 16 * 1024 * 1024
internal const val STATEMENT_MAX_ROWS = 30_000

internal enum class StatementDirection { EXPENSE, INCOME, REFUND }

internal data class StatementRow(
    val date: LocalDateTime,
    val amountCents: Long,
    val direction: StatementDirection,
    val note: String,
    val categoryHint: String,
    val key: String,
    val originalKey: String?,
)

internal data class Statement(val rows: List<StatementRow>, val skipped: Int)

internal object StatementParser {
    private enum class Source(val key: String) { WECHAT("wechat"), ALIPAY("alipay"), OTHER("csv") }

    private val dateColumns = listOf("交易时间", "交易创建时间", "交易发生时间", "日期", "发生时间")
    private val amountColumns = listOf("金额元", "交易金额元", "金额", "交易金额")
    private val directionColumns = listOf("收支", "收入支出", "方向", "收支类型")
    private val typeColumns = listOf("交易分类", "交易类型", "类型", "分类")
    private val merchantColumns = listOf("交易对方", "对方", "商户名称")
    private val productColumns = listOf("商品说明", "商品名称", "商品")
    private val statusColumns = listOf("当前状态", "交易状态", "状态")
    private val orderColumns = listOf("交易单号", "交易订单号", "交易号", "订单号")
    private val originalColumns = listOf("原交易单号", "原交易订单号", "原交易号", "原订单号")
    private val ignoredStatuses = listOf("关闭", "取消", "失败", "待付款", "待支付", "等待付款", "未支付", "处理中", "已过期")
    private val walletMovement = Regex("^(?:零钱通|余额宝|余利宝)(?:(?:资金)?(?:转入|转出|赎回)|充值|提现)")
    private val ownAccountMovement = setOf("卡间互转", "卡间转账", "本人银行卡互转", "本人账户互转", "账户间划转", "零钱提现", "微信零钱提现")
    private val scientificOrder = Regex("[+-]?[0-9]+(?:\\.[0-9]+)?[eE][+-]?[0-9]+")

    fun parse(input: InputStream): Statement {
        val bytes = input.readBounded(STATEMENT_MAX_BYTES, "账单文件超过 16 MB")
        val isZip = bytes.size > 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        if (isZip) {
            val workbook = readWorkbook(ByteArrayInputStream(bytes))
            val sheets = workbook.sheets.mapNotNull { rows ->
                headerIndex(rows).takeIf { it >= 0 }?.let { parseRows(rows, it, workbook.date1904) }
            }
            require(sheets.isNotEmpty()) { "未找到交易时间、收支方向和金额列，请选择原始账单文件" }
            return Statement(sheets.flatMap(Statement::rows), sheets.sumOf(Statement::skipped))
        }
        val text = decodeCsv(bytes)
        val rows = csvRows(text).toList()
        return parseRows(rows, headerIndex(rows))
    }

    private fun headerIndex(rows: List<List<String>>) = rows.indexOfFirst { cells ->
        val names = cells.map(::normalizeHeader)
        dateColumns.any(names::contains) && amountColumns.any(names::contains) && directionColumns.any(names::contains)
    }

    private fun parseRows(rows: List<List<String>>, headerRow: Int, date1904: Boolean = false): Statement {
        require(headerRow >= 0) { "未找到交易时间、收支方向和金额列，请选择原始账单文件" }
        val header = rows[headerRow].map(::normalizeHeader)
        val preamble = rows.take(minOf(headerRow, 48)).flatten().joinToString(" ")
        val source = when {
            "微信支付" in preamble || "支付方式" in header && "当前状态" in header -> Source.WECHAT
            "支付宝" in preamble || header.any { it in listOf("交易订单号", "交易创建时间", "收付款方式") } -> Source.ALIPAY
            else -> Source.OTHER
        }
        fun column(candidates: List<String>) = candidates.firstNotNullOfOrNull { name ->
            header.indexOf(name).takeIf { it >= 0 }
        } ?: -1

        val dateIndex = column(dateColumns)
        val amountIndex = column(amountColumns)
        val directionIndex = column(directionColumns)
        val typeIndex = column(typeColumns)
        val merchantIndex = column(merchantColumns)
        val productIndex = column(productColumns)
        val noteIndex = column(listOf("备注", "备注说明"))
        val statusIndex = column(statusColumns)
        val orderIndex = column(orderColumns)
        val originalIndex = column(originalColumns)
        val occurrence = mutableMapOf<String, Int>()
        var skipped = 0
        val accepted = buildList {
            for (row in rows.drop(headerRow + 1)) {
                if (row.all(String::isBlank) || row.size <= 1 || row.map(::normalizeHeader) == header) continue
                fun value(index: Int) = row.getOrNull(index).orEmpty().trim().removePrefix("\uFEFF").trim()
                val status = value(statusIndex)
                if (ignoredStatuses.any { it in status }) {
                    skipped++
                    continue
                }
                val directionText = value(directionIndex)
                val type = value(typeIndex)
                val rawProduct = value(productIndex)
                if ("退款" !in type && directionText != "退款" &&
                    (isInternalMovement(type) || isInternalMovement(rawProduct))
                ) {
                    skipped++
                    continue
                }
                val direction = when {
                    directionText in listOf("收入", "收", "", "/", "不计收支") && "退款" in type -> StatementDirection.REFUND
                    directionText == "退款" -> StatementDirection.REFUND
                    directionText in listOf("支出", "支", "EXPENSE") -> StatementDirection.EXPENSE
                    directionText in listOf("收入", "收", "INCOME") -> StatementDirection.INCOME
                    else -> null
                }
                val date = parseDate(value(dateIndex), date1904)?.takeIf { it.year in 1900..9999 }
                val amount = parseCents(value(amountIndex))
                if (direction == null || date == null || amount == null) {
                    skipped++
                    continue
                }
                val merchant = cleanDescription(value(merchantIndex))
                val product = cleanDescription(rawProduct)
                val description = cleanDescription(value(noteIndex))
                val note = listOf(merchant, product, description).filter(String::isNotBlank).distinct()
                    .joinToString(" · ").take(500)
                val order = orderNumber(value(orderIndex))
                val original = orderNumber(value(originalIndex))
                val key = if (order.isNotEmpty()) {
                    nativeKey(source, direction, order)
                } else {
                    val fingerprint = digest(listOf(date, amount, direction, merchant, product, description).joinToString("\u001F"))
                    val ordinal = (occurrence[fingerprint] ?: 0) + 1
                    occurrence[fingerprint] = ordinal
                    "${source.key}:row:$fingerprint:$ordinal"
                }
                add(StatementRow(
                    date, amount, direction, note, listOf(type, product, merchant).joinToString(" "), key,
                    original.takeIf(String::isNotEmpty)?.let { nativeKey(source, StatementDirection.EXPENSE, it) },
                ))
            }
        }
        return Statement(accepted, skipped)
    }

    private fun nativeKey(source: Source, direction: StatementDirection, number: String) =
        "${source.key}:${direction.name}:${digest(number)}"

    private fun orderNumber(text: String) = text.trim().removePrefix("'").trim()
        .takeUnless { it.isEmpty() || it == "/" || it == "-" || it == "无" || scientificOrder.matches(it) }.orEmpty()

    private fun cleanDescription(text: String) = text.takeUnless { it in listOf("/", "-", "无") }.orEmpty()

    private fun normalizeHeader(text: String) = text.trim().lowercase(Locale.ROOT)
        .filter { it.isLetterOrDigit() }

    private fun isInternalMovement(text: String): Boolean {
        val normalized = normalizeHeader(text)
        return normalized in ownAccountMovement || walletMovement.containsMatchIn(normalized)
    }

    private fun digest(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        val hex = "0123456789abcdef"
        return buildString(bytes.size * 2) {
            for (byte in bytes) {
                val value = byte.toInt() and 0xFF
                append(hex[value ushr 4])
                append(hex[value and 0xF])
            }
        }
    }

    private fun parseCents(raw: String): Long? = try {
        raw.replace("¥", "").replace("￥", "").replace(",", "").replace("元", "")
            .trim().takeIf { it.length in 1..25 }?.toBigDecimalOrNull()
            ?.takeIf { it.scale() in -16..16 && it.precision() <= 23 }
            ?.setScale(2, RoundingMode.UNNECESSARY)?.movePointRight(2)?.longValueExact()?.takeIf { it > 0 }
    } catch (_: ArithmeticException) {
        null
    }

    private val dateTimes = listOf("uuuu-M-d H:m:s", "uuuu-M-d H:m", "uuuu/M/d H:m:s", "uuuu/M/d H:m")
        .map { DateTimeFormatter.ofPattern(it, Locale.ROOT).withResolverStyle(ResolverStyle.STRICT) }
    private val dates = listOf("uuuu-M-d", "uuuu/M/d")
        .map { DateTimeFormatter.ofPattern(it, Locale.ROOT).withResolverStyle(ResolverStyle.STRICT) }

    private fun parseDate(raw: String, date1904: Boolean): LocalDateTime? {
        try { return LocalDateTime.parse(raw) } catch (_: DateTimeParseException) { }
        for (format in dateTimes) try { return LocalDateTime.parse(raw, format) } catch (_: DateTimeParseException) { }
        for (format in dates) try { return LocalDate.parse(raw, format).atStartOfDay() } catch (_: DateTimeParseException) { }
        val serial = raw.takeIf { it.length in 1..24 }?.toBigDecimalOrNull() ?: return null
        val minimum = if (date1904) BigDecimal.ZERO else BigDecimal.ONE
        if (serial.scale() !in -6..16 || serial < minimum || serial > MAX_DATE_SERIAL) return null
        val day = serial.toLong()
        val start = when {
            date1904 -> LocalDate.of(1904, 1, 1)
            day < 60 -> LocalDate.of(1899, 12, 31)
            day == 60L -> return null
            else -> LocalDate.of(1899, 12, 30)
        }
        val seconds = serial.remainder(BigDecimal.ONE).multiply(BigDecimal.valueOf(86_400))
            .setScale(0, RoundingMode.HALF_UP).toLong()
        return start.plusDays(day).atStartOfDay().plusSeconds(seconds)
    }

    private val MAX_DATE_SERIAL = BigDecimal.valueOf(2_958_465)
}

private fun decodeCsv(bytes: ByteArray): String {
    val charset = when {
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE
        else -> Charsets.UTF_8
    }
    return try {
        charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
    } catch (_: java.nio.charset.CharacterCodingException) {
        Charset.forName("GB18030").decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
    }
}

private fun csvRows(text: String): Sequence<List<String>> = sequence {
    val field = StringBuilder()
    val row = mutableListOf<String>()
    var quoted = false
    var closedQuote = false
    var rowCount = 0
    var index = 0
    fun endField() {
        require(row.size < 128) { "账单的列数超过限制" }
        row += field.toString()
        field.setLength(0)
        closedQuote = false
    }
    while (index < text.length) {
        val char = text[index++]
        when {
            quoted && char == '"' && text.getOrNull(index) == '"' -> {
                field.append('"')
                index++
            }
            quoted && char == '"' -> {
                quoted = false
                closedQuote = true
            }
            quoted -> field.append(char)
            char == '"' && field.isBlank() && !closedQuote -> {
                field.setLength(0)
                quoted = true
            }
            char == ',' -> endField()
            char == '\r' || char == '\n' -> {
                if (char == '\r' && text.getOrNull(index) == '\n') index++
                endField()
                require(++rowCount <= STATEMENT_MAX_ROWS) { "单次最多导入 30,000 行" }
                yield(row.toList())
                row.clear()
            }
            closedQuote && char.isWhitespace() -> Unit
            closedQuote -> throw IllegalArgumentException("账单中有损坏的引号或分隔符")
            else -> field.append(char)
        }
        require(field.length <= 32_768) { "账单中有过长的单元格" }
    }
    require(!quoted) { "账单中有未结束的引号" }
    if (field.isNotEmpty() || row.isNotEmpty() || closedQuote) {
        endField()
        require(++rowCount <= STATEMENT_MAX_ROWS) { "单次最多导入 30,000 行" }
        yield(row.toList())
    }
}

internal fun InputStream.readBounded(limit: Int, error: String): ByteArray =
    java.io.ByteArrayOutputStream().use { output ->
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = read(buffer)
            if (count == -1) break
            total += count
            require(total <= limit) { error }
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }
