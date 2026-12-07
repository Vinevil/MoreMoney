package com.moremoney.app.translation

import com.moremoney.app.data.Ledger
import com.moremoney.app.ui.AppStrings
import com.moremoney.app.ui.EffectiveLanguage.EN
import com.moremoney.app.ui.EffectiveLanguage.ZH
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.ClassRule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.sql.DriverManager
import java.util.Locale

class OfflineTranslatorTest {
    @Test fun bundledChineseModelTranslatesCustomNamesAndFullNotes() {
        openModel("zh_en").use { model ->
            assertEnglish(model, "日本旅行账本", "japan", "travel")
            assertEnglish(model, "宠物猫粮", "cat", "food")
            assertEnglish(model, "招商银行储蓄卡", "bank", "savings", "card")
            assertEnglish(model, "周末和朋友一起去吃火锅买奶茶", "weekend", "friend", "hotpot", "tea")
            assertEnglish(model, "我打车去了火车站，这笔出差费用可以报销。", "taxi", "station", "expense", "reimburse")
        }
    }

    @Test fun bundledEnglishModelTranslatesCustomNamesAndFullNotes() = openModel("en_zh").use { model ->
        assertChinese(model, "Pet Hospital", "宠物", "医院")
        assertChinese(model, "Bought coffee and breakfast before work", "工作前", "咖啡", "早餐")
        assertChinese(model, "I bought noodles after work", "下班后", "面条")
    }

    @Test fun switchingBackUsesPreciselyTheSameStoredValueAndSearchesBothLanguages() {
        val original = "  和朋友吃火锅　"
        val translated = openModel("zh_en").use { model -> assertEnglish(model, original, "friend", "hotpot") }
        val snapshot = TranslationSnapshot(mapOf(TranslationKey(EN, original) to translated))
        val languageEn = AppStrings(EN, snapshot)
        val languageZh = AppStrings(ZH, snapshot)
        val ledgers = JSONObject(File("schemas/com.moremoney.app.data.LedgerDatabase/1.json").readText())
            .getJSONObject("database").getJSONArray("entities").let { entities ->
                (0 until entities.length()).map(entities::getJSONObject).first { it.getString("tableName") == "ledgers" }
            }
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite::memory:").use { database ->
            database.createStatement().use { statement ->
                statement.executeUpdate(ledgers.getString("createSql").replace("${'$'}{TABLE_NAME}", "ledgers"))
            }
            database.prepareStatement("INSERT INTO ledgers VALUES (2, ?, 0, '', '', '¥', 0)").use {
                it.setString(1, original)
                it.executeUpdate()
            }
            fun readOriginal() = database.createStatement().use { statement ->
                statement.executeQuery("SELECT name FROM ledgers WHERE id = 2").use { rows ->
                    check(rows.next())
                    rows.getString(1)
                }
            }
            val ledger = Ledger(2L, readOriginal())
            assertEquals(translated, languageEn.userText(ledger.name))
            val displayName = languageEn.ledgerName(ledger)
            assertTrue(displayName.equals(translated, ignoreCase = true))
            assertTrue(displayName.contains("Hotpot"))
            assertEquals(original, languageZh.ledgerName(ledger))
            assertEquals(original, readOriginal())
        }
        for (strings in listOf(languageEn, languageZh)) {
            assertTrue(strings.matchesUserText(original, "hotpot"))
            assertTrue(strings.matchesUserText(original, "火锅"))
            assertFalse(strings.matchesUserText(original, "mortgage"))
        }
    }

    @Test fun localFinanceTermsAndLanguageDetectionTakePrecedence() {
        val english = AppStrings(EN, TranslationSnapshot(mapOf(TranslationKey(EN, "花呗") to "incorrect")))
        val chinese = AppStrings(ZH)
        assertEquals("Huabei", english.userText("花呗"))
        assertEquals("WeChat Mini Fund", english.userText("零钱通"))
        assertEquals("花呗", chinese.userText("Huabei"))
        assertEquals("零钱通", chinese.userText("WeChat Mini Fund"))
        assertNull(TranslationText.key("Steam 2026", EN))
        assertNull(TranslationText.key("¥26.50", ZH))
        assertEquals(TranslationKey(ZH, "Pet Hospital"), TranslationText.key("Pet Hospital", ZH))
    }

    @Test fun mixedChineseNotesProtectBrandNamesAndAbbreviations() {
        for (source in listOf("咖啡 iCloud", "Shake Shack 汉堡", "备份 PDF VIP ATM POS ICBC", "编号 AB42 / A B")) {
            assertNull(TranslationText.key(source, ZH))
            assertEquals(TranslationKey(EN, source), TranslationText.key(source, EN))
        }
        assertTrue(TranslationText.keys("iCloud").isEmpty())
        assertTrue(TranslationText.keys("PDF").isEmpty())
        val oldCache = TranslationSnapshot(mapOf(TranslationKey(ZH, "iCloud") to "旧缓存音译"))
        assertEquals("iCloud", AppStrings(ZH, oldCache).userText("iCloud"))
        val latte = TranslationKey(ZH, "星巴克 Latte")
        assertEquals(latte, TranslationText.key(latte.source, ZH))
        assertEquals("星巴克 拿铁", TranslationText.translate(latte) { error("The finance glossary should translate Latte") })
    }

    @Test fun mixedChineseNotesTranslateOnlyEligibleLatinSpansWithTheOnnxModel() = openModel("en_zh").use { model ->
        val source = "  报销：Pet Hospital，存到 iCloud（PDF）。\r\nShake Shack 汉堡  "
        val key = checkNotNull(TranslationText.key(source, ZH))
        assertEquals(setOf(ZH, EN), TranslationText.keys(source).map { it.target }.toSet())
        val translated = TranslationText.translate(key, model::translate)
        assertTrue(translated.startsWith("  报销："))
        assertTrue(translated.contains("宠物"))
        assertTrue(translated.contains("医院"))
        assertTrue(translated.endsWith("，存到 iCloud（PDF）。\r\nShake Shack 汉堡  "))
        val snapshot = TranslationSnapshot(mapOf(key to translated, TranslationKey(EN, source) to "A reimbursable bill"))
        for (language in listOf(ZH, EN)) {
            val strings = AppStrings(language, snapshot)
            assertTrue(strings.matchesUserText(source, "宠物"))
            assertTrue(strings.matchesUserText(source, "reimbursable"))
            assertTrue(strings.matchesUserText(source, "Pet Hospital"))
        }
        assertEquals(source, AppStrings(ZH).userText(source))
    }

    @Test fun longMultilineNotesKeepLineSeparatorsAndTranslateTheFinalSentence() = openModel("zh_en").use { model ->
        val separator = "\r\n"
        val contents = "今天早餐买了咖啡和面包。".repeat(24) + separator + "和朋友吃火锅"
        val translated = model.translate(contents)
        val lines = translated.split(separator)
        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("coffee", ignoreCase = true))
        assertTrue(lines[1].contains("hotpot", ignoreCase = true))
    }

    private fun assertEnglish(model: MarianEngine, source: String, vararg meanings: String): String {
        val output = model.translate(source)
        println("zh → en | $source | $output")
        assertFalse("Han characters remain: $output", han.containsMatchIn(output))
        assertTrue("Missing English words: $output", output.any { it in 'A'..'Z' || it in 'a'..'z' })
        for (meaning in meanings) assertTrue("Missing '$meaning': $output", meaning in output.lowercase(Locale.ROOT))
        return output
    }

    private fun assertChinese(model: MarianEngine, source: String, vararg meanings: String) {
        val output = model.translate(source)
        println("en → zh | $source | $output")
        assertTrue("No Han characters: $output", han.containsMatchIn(output))
        for (meaning in meanings) assertTrue("Missing '$meaning': $output", meaning in output)
    }

    companion object {
        @ClassRule @JvmField val modelDirectory = TemporaryFolder()
        private val han = Regex("\\p{IsHan}")

        private fun openModel(direction: String): MarianEngine {
            val assets = File("src/main/assets/nmt", direction)
            val files = MarianModelFiles.materialize({ name -> File(assets, name).inputStream() }, File(modelDirectory.root, direction))
            return MarianEngine.open(files)
        }
    }
}
