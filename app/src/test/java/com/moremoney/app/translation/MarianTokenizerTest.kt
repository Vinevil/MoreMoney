package com.moremoney.app.translation

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class MarianTokenizerTest {
    @Test fun chineseToEnglishMatchesOfficialTokenizer() = verifyReference("zh_en")

    @Test fun englishToChineseMatchesOfficialTokenizer() = verifyReference("en_zh")

    private fun verifyReference(direction: String) {
        val assetRoot = listOf(File("src/main/assets/nmt"), File("app/src/main/assets/nmt"))
            .first { it.isDirectory }
        val directory = assetRoot.resolve(direction)
        val config = JSONObject(directory.resolve("config.json").readText())
        val tokenizer = MarianTokenizer.open(directory, config.getLong("eos_token_id"), config.getLong("pad_token_id"))
        val reference = checkNotNull(javaClass.getResourceAsStream("/marian_tokenizer_reference.json"))
            .bufferedReader().use { JSONObject(it.readText()).getJSONArray(direction) }
        for (index in 0 until reference.length()) {
            val example = reference.getJSONObject(index)
            val source = example.getString("text")
            assertArrayEquals(source, example.getJSONArray("inputIds").ids(), tokenizer.encode(source))
            assertEquals(source, example.getString("decoded"), tokenizer.decode(example.getJSONArray("outputIds").ids()))
        }
    }

    private fun JSONArray.ids() = LongArray(length()) { getLong(it) }
}
