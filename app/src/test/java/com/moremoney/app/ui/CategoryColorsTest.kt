package com.moremoney.app.ui

import androidx.compose.ui.graphics.Color
import com.moremoney.app.data.*
import com.moremoney.app.ui.theme.AppThemeStyle
import com.moremoney.app.ui.theme.themeCategoryPalette
import org.junit.Assert.*
import org.junit.Test

class CategoryColorsTest {
    private val meal = Category(id = 42, ledgerId = 1, name = "餐饮美食", type = EntryType.EXPENSE,
        icon = "material:dining", colorHex = "#966047")
    private val primary = Color(0xff036789)

    @Test fun seededV02ColorIsAutomaticAcrossAllSevenPalettes() {
        val accents = AppThemeStyle.entries.map { style ->
            val palette = themeCategoryPalette(style)
            assertEquals(7, palette.size)
            assertEquals(palette.first(), resolveCategoryColor(meal, CategoryColorMode.HARMONIZED, palette, primary))
            assertEquals(palette.first(), resolveCategoryColor(meal.copy(name = "早餐", parentId = 42, id = 43,
                icon = "🍜"), CategoryColorMode.HARMONIZED, palette, primary))
            palette.first()
        }
        assertTrue(accents.distinct().size >= 6)
    }

    @Test fun handChosenHexSurvivesThemeSwitchAndRenameEvenWhenItEqualsTheOldPreset() {
        val palette = listOf(Color.Red, Color.Blue)
        val changed = meal.copy(name = "午餐", colorHex = "#0b7654")
        val sameAsOld = meal.copy(icon = meal.withGlyph("material:tea"))
        assertEquals("material:tea", sameAsOld.glyph())
        assertEquals("dining", sameAsOld.presetAppearance()?.key)
        for (mode in CategoryColorMode.entries) {
            assertEquals(Color(0xff0b7654), resolveCategoryColor(changed, mode, palette, primary))
            assertEquals(Color(0xff966047), resolveCategoryColor(sameAsOld, mode, palette.reversed(), primary))
        }
        val oldUserEmoji = meal.copy(icon = "☕")
        assertEquals("☕", oldUserEmoji.glyph())
        assertNull(oldUserEmoji.explicitColorHex())
    }

    @Test fun allThreeColorPoliciesRespectCustomAndPresetCategories() {
        val palette = listOf(Color.Cyan, Color.Green, Color.Yellow)
        assertEquals(primary, resolveCategoryColor(meal, CategoryColorMode.MONOCHROME, palette, primary))
        assertEquals(Color(0xff966047), resolveCategoryColor(meal, CategoryColorMode.CUSTOM_MULTI, palette, primary))
        val custom = Category(ledgerId = 2, name = "宠物用品", type = EntryType.EXPENSE, icon = "custom/material:shopping")
        assertNull(custom.presetAppearance())
        assertEquals("material:shopping", custom.glyph())
        val themed = resolveCategoryColor(custom, CategoryColorMode.HARMONIZED, palette, primary)
        assertTrue(themed in palette)
        assertEquals(themed, resolveCategoryColor(custom.copy(id = 999, sortOrder = 14), CategoryColorMode.HARMONIZED, palette, primary))
        val fixed = resolveCategoryColor(custom, CategoryColorMode.CUSTOM_MULTI, palette, primary)
        assertEquals(fixed, resolveCategoryColor(custom, CategoryColorMode.CUSTOM_MULTI, palette.reversed(), Color.Magenta))
    }

    @Test fun tagInputKeepsMultiwordNamesIntactAsSingleChips() {
        assertEquals("猫粮", validTagName(" #猫粮 "))
        assertEquals("家庭 旅行", validTagName("家庭 旅行"))
        assertEquals("差旅，上海", validTagName("差旅，上海"))
        for (input in listOf("", "#", "a\nb", "x".repeat(49))) {
            assertThrows(IllegalArgumentException::class.java) { validTagName(input) }
        }
    }

    @Test fun oldCustomEmojiCollidingWithBuiltinStaysCustomInOriginalAndRestoredLedgers() {
        val old = mutableListOf<Category>()
        fun next() = old.size.toLong() + 1L
        for ((type, presets) in presetsByType) for (preset in presets) {
            val root = next()
            old += Category(id = root, ledgerId = 52, name = preset.name, type = type,
                icon = preset.legacyIcon, colorHex = preset.colorHex)
            for (child in preset.children) old += Category(id = next(), ledgerId = 52, name = child, type = type,
                parentId = root, icon = preset.legacyIcon, colorHex = preset.colorHex)
        }
        val clone = old.first().copy(id = next())
        old += clone
        old[0] = old.first().copy(name = "新名称", icon = "🥣", colorHex = "#336655")
        fun check(rows: List<Category>) {
            val changed = withCategoryOrigins(rows)
            val preset = changed.single { it.name == "新名称" }
            assertEquals("dining", preset.presetAppearance()?.key)
            assertEquals("#336655", preset.explicitColorHex())
            assertEquals("🥣", preset.glyph())
            val custom = changed.single { it.name == clone.name }
            assertNull(custom.presetAppearance())
            assertEquals("🍜", custom.glyph())
            assertEquals("#966047", custom.explicitColorHex())
            assertEquals(changed, withCategoryOrigins(changed))
        }
        check(old)
        val restoreOrder = old.sortedBy { it.parentId != null }
        val ids = restoreOrder.mapIndexed { i, c -> c.id to 200L + i }.toMap()
        check(restoreOrder.map { it.copy(id = ids.getValue(it.id), parentId = it.parentId?.let(ids::getValue)) })
    }

    @Test fun savedPresetKeyCannotBeShadowedByAnotherPresetsNameAndColor() {
        val shopping = meal.copy(icon = "preset/shopping/material:tea")
        assertEquals("shopping", shopping.presetAppearance()?.key)
        assertEquals("material:tea", shopping.glyph())
        assertEquals("#966047", shopping.explicitColorHex())
    }

    @Test fun historicalRefundsDisplayTheirOriginalCategoryWithoutRewritingAmounts() {
        val charge = Entry(id = 7, ledgerId = 1, accountId = 1, amountCents = 1300, categoryId = 77, type = EntryType.EXPENSE)
        val oldRefund = charge.copy(id = 8, relatedTxId = 7, amountCents = 300, categoryId = null, type = EntryType.REFUND)
        val missingOriginal = oldRefund.copy(id = 9, relatedTxId = 99, categoryId = 63)
        val original = BookData(Ledger(1, "日常"), entries = listOf(oldRefund, missingOriginal, charge))
        val shown = original.forDisplay()
        assertEquals(77L, shown.entries.first().categoryId)
        assertEquals(63L, shown.entries[1].categoryId)
        assertEquals(-300L, shown.entries.first().netExpenseCents)
        assertNull(original.entries.first().categoryId)
    }
}
