package com.moremoney.app.offline

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.Reader
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

internal data class Workbook(val sheets: List<List<List<String>>>, val date1904: Boolean)

internal fun readWorkbook(input: InputStream): Workbook {
    val parts = linkedMapOf<String, ByteArray>()
    var expanded = 0
    var entries = 0
    ZipInputStream(input).use { zip ->
        val buffer = ByteArray(8192)
        while (true) {
            val entry = zip.nextEntry ?: break
            require(++entries <= 256) { "XLSX 的文件项超过限制" }
            val knownPart = entry.name in listOf("xl/sharedStrings.xml", "xl/workbook.xml") ||
                Regex("xl/worksheets/sheet[0-9]+\\.xml").matches(entry.name)
            val output = if (knownPart) ByteArrayOutputStream() else null
            while (true) {
                val count = zip.read(buffer)
                if (count < 0) break
                expanded += count
                require(expanded <= 32 * 1024 * 1024) { "XLSX 解压后超过 32 MB" }
                output?.write(buffer, 0, count)
            }
            if (output != null) {
                require(entry.name !in parts) { "XLSX 含有重复的文件项" }
                parts[entry.name] = output.toByteArray()
            }
            zip.closeEntry()
        }
    }
    val sharedStrings = SharedStrings()
    parts.remove("xl/sharedStrings.xml")?.let { parseXml(it, sharedStrings) }
    var date1904 = false
    parts.remove("xl/workbook.xml")?.let { metadata ->
        parseXml(metadata, object : DefaultHandler() {
            override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
                if (localName == "workbookPr") date1904 = attributes.getValue("date1904") in listOf("1", "true")
            }
        })
    }
    require(parts.isNotEmpty()) { "未找到 XLSX 工作表" }
    val sheet = Worksheet(sharedStrings.values)
    parts.keys.sortedBy { it.substringAfter("/sheet").substringBefore('.').toIntOrNull() ?: 0 }
        .forEach { name -> parseXml(checkNotNull(parts.remove(name)), sheet) }
    return Workbook(sheet.sheets, date1904)
}

private fun parseXml(bytes: ByteArray, handler: DefaultHandler) {
    val (charset, bomLength) = when {
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE to 2
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE to 2
        bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte() -> Charsets.UTF_8 to 3
        else -> Charsets.UTF_8 to 0
    }
    val factory = SAXParserFactory.newInstance().apply {
        isNamespaceAware = true
        isValidating = false
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/validation", false) }
    }
    val parser = factory.newSAXParser().xmlReader.apply {
        entityResolver = org.xml.sax.EntityResolver { _, _ -> throw SAXException("XLSX 不支持外部 XML 内容") }
        contentHandler = handler
        errorHandler = handler
    }
    val input = ByteArrayInputStream(bytes, bomLength, bytes.size - bomLength)
    XmlDeclarationGuard(InputStreamReader(input, charset)).use { guarded ->
        try {
            parser.parse(InputSource(guarded))
        } catch (_: SAXException) {
            throw IllegalArgumentException("XLSX 包含无效的 XML 内容")
        }
    }
}

// Android SAX implementations differ in the features they accept. Check the
// character stream too, without holding a second decoded copy of the XML.
private class XmlDeclarationGuard(private val input: Reader) : Reader() {
    private val disallowed = listOf("<!DOCTYPE", "<!ENTITY")
    private val matched = IntArray(disallowed.size)

    override fun read(buffer: CharArray, offset: Int, length: Int): Int {
        val count = input.read(buffer, offset, length)
        if (count <= 0) return count
        for (index in offset until offset + count) {
            val letter = buffer[index].uppercaseChar()
            for (patternIndex in disallowed.indices) {
                val pattern = disallowed[patternIndex]
                val next = when {
                    letter == pattern[matched[patternIndex]] -> matched[patternIndex] + 1
                    letter == '<' -> 1
                    else -> 0
                }
                require(next < pattern.length) { "XLSX 包含不支持的 XML 声明" }
                matched[patternIndex] = next
            }
        }
        return count
    }

    override fun close() = input.close()
}

private class SharedStrings : DefaultHandler() {
    val values = mutableListOf<String>()
    private var text = StringBuilder()
    private var capture = false
    private var phonetic = false

    override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
        when (localName) {
            "si" -> text = StringBuilder()
            "rPh" -> phonetic = true
            "t" -> capture = !phonetic
        }
    }

    override fun characters(chars: CharArray, start: Int, length: Int) {
        if (capture) {
            require(text.length + length <= 32_768) { "XLSX 包含过长的单元格" }
            text.append(chars, start, length)
        }
    }

    override fun endElement(uri: String, localName: String, qName: String) {
        when (localName) {
            "t" -> capture = false
            "rPh" -> phonetic = false
            "si" -> {
                require(values.size < 500_000) { "XLSX 中的文字过多" }
                values += text.toString()
            }
        }
    }
}

private class Worksheet(private val sharedStrings: List<String>) : DefaultHandler() {
    val sheets = mutableListOf<List<List<String>>>()
    private var rows = mutableListOf<List<String>>()
    private var row = mutableListOf<String>()
    private var inCell = false
    private var capture = false
    private var text = StringBuilder()
    private var column = 0
    private var type = ""
    private var populated = 0
    private var totalRows = 0

    override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
        when (localName) {
            "row" -> row = mutableListOf()
            "c" -> {
                inCell = true
                column = attributes.getValue("r")?.let(::columnIndex) ?: row.size
                type = attributes.getValue("t").orEmpty()
                text = StringBuilder()
            }
            "t", "v" -> capture = inCell
        }
    }

    override fun characters(chars: CharArray, start: Int, length: Int) {
        if (capture) {
            require(text.length + length <= 32_768) { "XLSX 包含过长的单元格" }
            text.append(chars, start, length)
        }
    }

    override fun endElement(uri: String, localName: String, qName: String) {
        when (localName) {
            "t", "v" -> capture = false
            "c" -> {
                if (text.isNotEmpty()) {
                    require(column in 0..127) { "XLSX 的有效数据超过 128 列" }
                    require(++populated <= 500_000) { "XLSX 中的有效单元格过多" }
                    while (row.size <= column) row.add("")
                    val value = text.toString()
                    row[column] = if (type == "s") {
                        value.toIntOrNull()?.let(sharedStrings::getOrNull)
                            ?: throw IllegalArgumentException("XLSX 的共享文本索引损坏")
                    } else value
                }
                inCell = false
            }
            "row" -> if (row.isNotEmpty()) {
                require(++totalRows <= STATEMENT_MAX_ROWS) { "单次最多导入 30,000 行" }
                rows += row
            }
            "worksheet" -> {
                sheets += rows
                rows = mutableListOf()
            }
        }
    }

    private fun columnIndex(reference: String): Int {
        val letters = reference.takeWhile { it in 'A'..'Z' }
        require(letters.length in 1..3) { "XLSX 单元格地址无效" }
        return letters.fold(0) { result, letter -> result * 26 + (letter - 'A') + 1 } - 1
    }
}
