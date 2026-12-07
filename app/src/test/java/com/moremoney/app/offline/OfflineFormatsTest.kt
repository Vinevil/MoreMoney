package com.moremoney.app.offline

import com.moremoney.app.data.Account
import com.moremoney.app.data.AccountType
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Budget
import com.moremoney.app.data.Category
import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryTag
import com.moremoney.app.data.EntryType
import com.moremoney.app.data.Goal
import com.moremoney.app.data.Ledger
import com.moremoney.app.data.RecurringRule
import com.moremoney.app.data.Tag
import com.moremoney.app.domain.LedgerCurrency
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OfflineFormatsTest {
    @get:Rule val files = TemporaryFolder()

    @Test
    fun importsQuotedWechatCsvAndSkipsCancelledRows() {
        val header = "交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注,原交易单号"
        val csv = "微信支付账单明细\r\n$header\r\n" +
            "2026-12-05 08:01:02,商户消费,早餐店,\"豆浆,油条\",支出,¥23.50,零钱,支付成功,0000001000,,\"早点\r\n两份\",\r\n" +
            "2026-12-05 08:02:02,商户退款,早餐店,油条,收入,¥0.50,零钱,退款成功,0000002000,,,0000001000\r\n" +
            "2026-12-05 10:01:02,商户消费,食堂,午饭,支出,¥18.80,零钱,已取消,0000003000,,,\r\n"
        val statement = parseCsv(csv)
        assertEquals(1, statement.skipped)
        assertEquals(listOf(2350L, 50L), statement.rows.map { it.amountCents })
        assertEquals("早餐店 · 豆浆,油条 · 早点\r\n两份", statement.rows.first().note)
        assertEquals(StatementDirection.REFUND, statement.rows.last().direction)
        assertEquals(statement.rows.first().key, statement.rows.last().originalKey)
        assertEquals(statement.rows.map { it.key }, parseCsv(csv).rows.map { it.key })
    }

    @Test
    fun importsGbkAlipayWithExactCentsAndDistinctIdenticalUnnumberedRows() {
        val header = "交易创建时间,商品名称,收入/支出,金额（元）,交易状态,交易号"
        val csv = "支付宝交易账单\n$header\n" +
            "2026/12/05 08:30,菜市场,支出,23.07,交易成功,\n".repeat(2) +
            "2026/12/05 08:30,精度有误,支出,3.001,交易成功,\n"
        val statement = StatementParser.parse(ByteArrayInputStream(csv.toByteArray(Charset.forName("GB18030"))))
        assertEquals(listOf(2307L, 2307L), statement.rows.map { it.amountCents })
        assertEquals(1, statement.skipped)
        assertNotEquals(statement.rows[0].key, statement.rows[1].key)
    }

    @Test
    fun importsExcelSharedStringsInlineCellsAndDates() {
        val xlsx = workbook(
            "xl/sharedStrings.xml" to """<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><si><t>交易时间</t></si><si><t>收支</t></si><si><t>金额（元）</t></si></sst>""",
            "xl/worksheets/sheet1.xml" to """
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>
                  <row><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1" t="s"><v>2</v></c></row>
                  <row><c r="A2"><v>45292.5</v></c><c r="B2" t="inlineStr"><is><t>支出</t></is></c><c r="C2"><v>12.60</v></c></row>
                </sheetData></worksheet>
            """.trimIndent(),
        )
        val row = StatementParser.parse(ByteArrayInputStream(xlsx)).rows.single()
        assertEquals(1260L, row.amountCents)
        assertEquals(LocalDateTime.of(2024, 1, 1, 12, 0), row.date)
    }

    @Test
    fun refusesWorkbookEntityDeclarations() {
        val xlsx = workbook("xl/worksheets/sheet1.xml" to """<!DOCTYPE worksheet [<!ENTITY item "unexpected">]><worksheet>&item;</worksheet>""")
        assertThrows(IllegalArgumentException::class.java) { StatementParser.parse(ByteArrayInputStream(xlsx)) }
    }

    @Test
    fun backupAuthenticatesPasswordAndAllCiphertext() {
        val bytes = "账本小票备份".repeat(8192).toByteArray()
        val secret = "测试备份-独立口令".toCharArray()
        val encrypted = ByteArrayOutputStream().also { output -> BackupCrypto.encrypt(output, secret) { it.write(bytes) } }
            .toByteArray()
        val archive = files.newFile("verified.zip")
        val chunks = object : ByteArrayInputStream(encrypted) {
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int = super.read(buffer, offset, minOf(113, length))
        }
        BackupCrypto.decrypt(chunks, secret, archive)
        assertArrayEquals(bytes, archive.readBytes())
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.decrypt(ByteArrayInputStream(encrypted), "invalid-passphrase".toCharArray(), archive)
        }
        assertFalse(archive.exists())
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.decrypt(ByteArrayInputStream(encrypted, 0, encrypted.size - 5), secret, archive)
        }
        assertFalse(archive.exists())
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 1).toByte()
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.decrypt(ByteArrayInputStream(encrypted), secret, archive)
        }
        assertFalse(archive.exists())
    }

    @Test
    fun snapshotRoundTripsAllLedgerRecords() {
        val expected = BookData(
            ledger = Ledger(id = 52, name = "春节旅行", currencySymbol = "€"),
            accounts = listOf(Account(id = 10, ledgerId = 52, name = "微信", type = AccountType.WECHAT,
                initialBalanceCents = -1234, billingDay = 10, repaymentDay = 20)),
            categories = listOf(Category(id = 30, ledgerId = 52, name = "餐饮", type = EntryType.EXPENSE, defaultAccountId = 10)),
            entries = listOf(Entry(id = 1, ledgerId = 52, type = EntryType.EXPENSE, accountId = 10, amountCents = 1530,
                categoryId = 30, note = "除夕晚餐", receiptFile = "aabb1122-09ab-09ab-09ab-aabb11223344", importKey = "test")),
            budgets = listOf(Budget(id = 77, ledgerId = 52, yearMonth = "2026-12", categoryId = 30, limitCents = 2000)),
            recurringRules = listOf(RecurringRule(id = 100, ledgerId = 52, accountId = 10, amountCents = 1245,
                nextDate = "2027-02-01", dayOfMonth = 1, remainingOccurrences = 3)),
            goals = listOf(Goal(id = 101, ledgerId = 52, name = "房租", targetCents = 50000, savedCents = 40000)),
            tags = listOf(Tag(id = 4, ledgerId = 52, name = "除夕")),
            tagRefs = listOf(EntryTag(entryId = 1, tagId = 4, ledgerId = 52)),
        )
        val output = ByteArrayOutputStream()
        SnapshotCodec.write(output, listOf(expected))
        assertEquals(listOf(expected), SnapshotCodec.read(ByteArrayInputStream(output.toByteArray())))
    }

    @Test fun v1SnapshotsRestoreDefaultPersonalAndDemoCurrencySymbolsExactly() {
        val default = Ledger(1, "日常账本", currencySymbol = "$")
        val personal = Ledger(52, "旅行", currencySymbol = "旧$ 符号")
        val demo = Ledger(-1, "演示沙盒", isDemo = true, currencySymbol = "£")
        for (ledgers in listOf(listOf(default, personal), listOf(demo))) {
            val books = ledgers.map { BookData(ledger = it) }
            val output = ByteArrayOutputStream()
            SnapshotCodec.write(output, books)
            assertEquals(books, SnapshotCodec.read(ByteArrayInputStream(output.toByteArray())))
        }
    }

    @Test fun csvAmountHeaderUsesLedgerCurrencyAndEscapesLegacySymbols() {
        for (symbol in LedgerCurrency.entries.map { it.symbol } + "CHF") {
            assertEquals("\uFEFF日期,类型,金额($symbol),分类,账户,转入账户,备注,标签\r\n", ledgerCsvHeader(symbol))
        }
        assertEquals(ledgerCsvHeader("¥"), ledgerCsvHeader("  "))
        assertEquals("\uFEFF日期,类型,\"金额(旧,\"\"币)\",分类,账户,转入账户,备注,标签\r\n", ledgerCsvHeader("旧,\"币"))
    }

    private fun parseCsv(contents: String) = StatementParser.parse(ByteArrayInputStream(contents.toByteArray()))

    private fun workbook(vararg parts: Pair<String, String>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            for ((name, data) in parts) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data.toByteArray())
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
