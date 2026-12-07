package com.moremoney.app.translation

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

class MarianModelFilesTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun countsAndClearsExtractedModelsAndStagingWithoutTouchingSiblingData() {
        val root = files.newFolder("no-backup")
        val models = root.resolve("nmt")
        listOf("zh_en" to 5, "en_zh" to 8, ".en_zh.staging" to 3).forEach { (directory, bytes) ->
            val model = models.resolve(directory).resolve("weights.bin")
            requireNotNull(model.parentFile).mkdirs()
            model.writeBytes(ByteArray(bytes))
        }
        val source = root.resolve("ledger.db").apply { writeText("local ledger") }
        val translations = root.resolve("translation_cache.db").apply { writeText("derived text") }

        assertEquals(16L, MarianModelFiles.sizeBytes(models))
        assertTrue(MarianModelFiles.clear(models))
        assertEquals(0L, MarianModelFiles.sizeBytes(models))
        assertTrue(MarianModelFiles.clear(models))
        assertEquals("local ledger", source.readText())
        assertEquals("derived text", translations.readText())
    }

    @Test fun reextractsFromBundledAssetsAndChecksTheDigestAfterClearing() {
        val models = files.newFolder("nmt")
        val direction = models.resolve("zh_en")
        val payloads = listOf(
            "encoder.onnx", "decoder.onnx", "source.spm", "target.spm", "vocab.json",
            "config.json", "generation_config.json", "weights.bin"
        ).associateWith { it.toByteArray() }
        val manifest = buildString {
            for ((name, bytes) in payloads) {
                val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                appendLine("$name.size=${bytes.size}")
                appendLine("$name.sha256=$digest")
            }
        }.toByteArray()
        val weights = payloads.getValue("weights.bin")
        val assets = payloads + mapOf("model.properties" to manifest, "weights.nmt" to zip(weights))
        val openAsset = { name: String -> assets.getValue(name).inputStream() }

        MarianModelFiles.materialize(openAsset, direction)
        assertArrayEquals(weights, direction.resolve("weights.bin").readBytes())
        assertTrue(MarianModelFiles.clear(models))

        val corruptedWeights = weights.copyOf().apply { this[0] = 0 }
        assertThrows(IOException::class.java) {
            MarianModelFiles.materialize({ name ->
                if (name == "weights.nmt") zip(corruptedWeights).inputStream() else openAsset(name)
            }, direction)
        }
        assertFalse(direction.exists())
        assertEquals(0L, MarianModelFiles.sizeBytes(models))

        MarianModelFiles.materialize(openAsset, direction)
        assertArrayEquals(weights, direction.resolve("weights.bin").readBytes())
        assertEquals((manifest.size + payloads.values.sumOf { it.size }).toLong(), MarianModelFiles.sizeBytes(models))
    }

    private fun zip(bytes: ByteArray): ByteArray = ByteArrayOutputStream().let { output ->
        GZIPOutputStream(output).use { it.write(bytes) }
        output.toByteArray()
    }
}
