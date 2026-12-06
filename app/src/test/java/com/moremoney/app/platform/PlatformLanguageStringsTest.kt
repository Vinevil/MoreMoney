package com.moremoney.app.platform

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformLanguageStringsTest {
    @Test
    fun platformResourcesHaveMatchingChineseAndEnglishStringKeys() {
        val han = Regex("\\p{IsHan}")
        for (file in listOf("strings.xml", "platform.xml")) {
            val chinese = resourceStrings("values", file)
            val english = resourceStrings("values-en", file)
            assertTrue(chinese.isNotEmpty())
            assertEquals(chinese.keys, english.keys)
            for ((key, translated) in english) {
                assertTrue(key, translated.isNotBlank() && !han.containsMatchIn(translated))
                val source = chinese.getValue(key)
                assertEquals(key, placeholders(source), placeholders(translated))
            }
        }
    }

    private fun resourceStrings(directory: String, name: String): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$directory/$name"))
        val strings = document.getElementsByTagName("string")
        return (0 until strings.length).associate { index ->
            val node = strings.item(index)
            node.attributes.getNamedItem("name").nodeValue to node.textContent
        }
    }

    private fun placeholders(text: String) = Regex("%\\d+\\$[dfs]").findAll(text).map { it.value }.toList()
}
