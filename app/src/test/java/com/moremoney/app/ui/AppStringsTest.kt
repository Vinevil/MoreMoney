package com.moremoney.app.ui

import com.moremoney.app.AppLanguage
import com.moremoney.app.AppSettings
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Category
import com.moremoney.app.data.EntryType
import com.moremoney.app.data.Ledger
import com.moremoney.app.data.LedgerRepository
import com.moremoney.app.data.presetsByType
import com.moremoney.app.translation.TranslationKey
import com.moremoney.app.translation.TranslationSnapshot
import com.moremoney.app.translation.TranslationText
import com.moremoney.app.ui.theme.AppThemeStyle
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStringsTest {
    private val chinese = AppStrings(EffectiveLanguage.ZH)
    private val english = AppStrings(EffectiveLanguage.EN)

    @Test fun followsSystemLocaleByDefaultWithEnglishFallback() {
        assertEquals(AppLanguage.SYSTEM, AppSettings().language)
        assertTrue(AppSettings().showIconLabels)
        assertEquals(EffectiveLanguage.ZH, resolveLanguage(AppLanguage.SYSTEM, Locale.forLanguageTag("zh-CN")))
        assertEquals(EffectiveLanguage.ZH, resolveLanguage(AppLanguage.SYSTEM, Locale.forLanguageTag("zh-Hant-TW")))
        assertEquals(EffectiveLanguage.EN, resolveLanguage(AppLanguage.SYSTEM, Locale.forLanguageTag("en-US")))
        assertEquals(EffectiveLanguage.EN, resolveLanguage(AppLanguage.SYSTEM, Locale.JAPAN))
    }

    @Test fun manuallySelectedLanguageTakesPrecedenceOverSystemLocale() {
        assertEquals(EffectiveLanguage.ZH, resolveLanguage(AppLanguage.ZH, Locale.US))
        assertEquals(EffectiveLanguage.EN, resolveLanguage(AppLanguage.EN, Locale.SIMPLIFIED_CHINESE))
    }

    @Test fun datesAndThemeSelectorHaveChineseAndEnglishDisplayText() {
        val date = LocalDate.of(2026, 12, 6)
        assertEquals("Dec 6, Sun", english.day(date))
        assertTrue(chinese.day(date).startsWith("12月6日 "))
        assertEquals("Dec 2026", english.month(YearMonth.from(date)))
        assertEquals("2026 年 12 月", chinese.month(YearMonth.from(date)))
        for (theme in AppThemeStyle.entries) {
            for (label in listOf(theme.displayName, theme.subtitle)) {
                assertEquals(label, chinese.text(label))
                assertNotEquals(label, english.text(label))
                assertFalse(english.text(label).matches(Regex(".*\\p{IsHan}.*")))
            }
        }
    }

    @Test fun localizesBuiltInLedgersAndCustomNamesWithoutChangingStoredNames() {
        val daily = Ledger(LedgerRepository.DEFAULT_LEDGER_ID, "日常账本")
        val demo = Ledger(LedgerRepository.DEMO_LEDGER_ID, "演示沙盒", isDemo = true)
        assertEquals("Daily Ledger", english.ledgerName(daily))
        assertEquals("Demo Sandbox", english.ledgerName(demo))
        assertEquals("Travel", english.ledgerName(daily.copy(name = "旅行")))
        assertEquals("Daily Ledger", english.ledgerName(daily.copy(id = 8)))
        assertEquals("日常账本", chinese.ledgerName(daily))
        assertEquals("演示沙盒", chinese.ledgerName(demo))
        assertEquals("日常账本", daily.name)
        assertEquals("演示沙盒", demo.name)
    }

    @Test fun legacyAndTranslatedSameNamesKeepDistinctLedgerIdsInTheSwitcher() {
        val books = listOf(
            BookData(Ledger(1, "日常账本")),
            BookData(Ledger(2, "日常账本")),
            BookData(Ledger(3, "Daily Ledger"))
        )
        assertEquals(
            mapOf(1L to "日常账本（#1）", 2L to "日常账本（#2）", 3L to "日常账本（#3）"),
            ledgerDisplayNames(books, chinese::ledgerName)
        )
        assertEquals(
            mapOf(1L to "Daily Ledger（#1）", 2L to "Daily Ledger（#2）", 3L to "Daily Ledger（#3）"),
            ledgerDisplayNames(books, english::ledgerName)
        )
    }

    @Test fun allBuiltInRootAndChildCategoriesHaveEnglishText() {
        for ((type, presets) in presetsByType) for (preset in presets) {
            val root = Category(id = 11, ledgerId = 1, name = preset.name, type = type,
                icon = "preset/${preset.key}/${preset.icon}")
            val categories = listOf(root) + preset.children.mapIndexed { index, name ->
                root.copy(id = 12L + index, name = name, parentId = root.id)
            }
            for ((index, category) in categories.withIndex()) {
                val storedName = (listOf(preset.name) + preset.children)[index]
                assertNotEquals(storedName, english.categoryName(category))
                assertEquals(storedName, chinese.categoryName(category))
                assertEquals(storedName, category.name)
            }
        }
    }

    @Test fun customAndRenamedPresetsUseDictionaryAndCacheOnlyForDisplay() {
        val category = Category(id = 7, ledgerId = 1, name = "餐饮美食",
            type = EntryType.EXPENSE, icon = "custom/material:dining")
        val renamed = category.copy(name = "聚餐", icon = "preset/dining/material:dining")
        val renamedChild = renamed.copy(id = 8, name = "公司午饭", parentId = renamed.id)
        val translations = TranslationSnapshot(mapOf(
            TranslationKey(EffectiveLanguage.EN, renamed.name) to "group dinner",
            TranslationKey(EffectiveLanguage.EN, renamedChild.name) to "office lunch",
        ))
        val translated = AppStrings(EffectiveLanguage.EN, translations)
        assertEquals("Food & Drink", translated.categoryName(category))
        assertEquals("Group Dinner", translated.categoryName(renamed))
        assertEquals("Office Lunch", translated.categoryName(renamedChild))
        assertEquals("餐饮美食", chinese.categoryName(category))
        assertEquals("聚餐", chinese.categoryName(renamed))
        assertEquals("公司午饭", chinese.categoryName(renamedChild))
    }

    @Test fun englishNamesCapitalizeWordsAndKeepTheCachedTextForNotesAndSearch() {
        val source = "给孩子买书和外带咖啡"
        val cached = "  children's books & take-away café with iPhone and ICBC  "
        val snapshot = TranslationSnapshot(mapOf(TranslationKey(EffectiveLanguage.EN, source) to cached))
        val strings = AppStrings(EffectiveLanguage.EN, snapshot)

        assertEquals("  Children's Books & Take-Away Café With iPhone And ICBC  ", strings.userName(source))
        assertEquals(cached, strings.userText(source))
        assertTrue(strings.matchesUserText(source, "BOOKS & TAKEAWAY"))
        assertEquals(source, AppStrings(EffectiveLanguage.ZH, snapshot).userName(source))
    }

    @Test fun dictionaryBrandNamesAndAlreadyEnglishOriginalsKeepTheirCasing() {
        assertEquals("BoCom", english.userName("交通银行"))
        assertEquals("Yu'e Bao", english.userName("余额宝"))
        assertEquals("my iCloud account", english.userName("my iCloud account"))
        assertEquals("未命中缓存的分类", english.userName("未命中缓存的分类"))
    }

    @Test fun uiLabelsRemainLocalizedAndUserNotesGoToTheModel() {
        for ((ui, source) in listOf(
            "浅色" to "Light", "深色" to "Dark", "跟随系统" to "System", "今天" to "Today",
            "昨天" to "Yesterday", "前天" to "Two Days Ago", "选日期" to "Choose Date", "纯净单色" to "Monochrome"
        )) {
            assertEquals(source, english.text(ui))
            assertEquals(source, chinese.userText(source))
            assertEquals(TranslationKey(EffectiveLanguage.ZH, source), TranslationText.key(source, EffectiveLanguage.ZH))
        }
        assertEquals("日常账本", chinese.userText("Daily Ledger"))
        assertEquals("演示沙盒", chinese.userText("Demo Sandbox"))
        assertEquals("现金", chinese.userText("Cash"))
        assertEquals("餐饮美食", chinese.userText("Food & Drink"))
    }
}
