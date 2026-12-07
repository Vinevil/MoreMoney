package com.moremoney.app.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.moremoney.app.ui.theme.AppThemeStyle
import com.moremoney.app.ui.theme.HyperGlassLight
import com.moremoney.app.ui.theme.budgetCapsuleColors
import com.moremoney.app.ui.theme.fabCrownSway
import com.moremoney.app.ui.theme.fabPlusOffsetDp
import com.moremoney.app.ui.theme.hasCardArtwork
import com.moremoney.app.ui.theme.heroColors
import com.moremoney.app.ui.theme.motionAllowed
import com.moremoney.app.ui.theme.particleSeeds
import com.moremoney.app.ui.theme.particleX
import com.moremoney.app.ui.theme.rippleExpansion
import com.moremoney.app.ui.theme.rippleSecondaryProgress
import com.moremoney.app.ui.theme.roofSnowContactShadow
import com.moremoney.app.ui.theme.themeCategoryPalette
import com.moremoney.app.ui.theme.waterDropJump
import org.junit.Assert.*
import org.junit.Test

class ThemeArtworkTest {
    @Test fun plusOffsetOnlyBalancesTheThreeBotanicalCrowns() {
        val centered = setOf(AppThemeStyle.HYPER_GLASS, AppThemeStyle.RU_CELADON,
            AppThemeStyle.OBSIDIAN_GOLD, AppThemeStyle.DYNAMIC_WALLPAPER)
        val lowered = setOf(AppThemeStyle.TURBO_CORAL, AppThemeStyle.MONET_LAVENDER, AppThemeStyle.EINK_MONO)
        assertEquals(AppThemeStyle.entries.toSet(), centered + lowered)
        centered.forEach { assertEquals(it.name, 0f, fabPlusOffsetDp(it), 0f) }
        lowered.forEach { assertEquals(it.name, .6f, fabPlusOffsetDp(it), 0f) }
    }

    @Test fun crownSwayHasAThreePointEightSecondCycleAndOnlyRisesAboveRest() {
        assertEquals(0f to 0f, fabCrownSway(0f))
        assertEquals(-.8f to .8f, fabCrownSway(1.9f))
        assertEquals(0f to 0f, fabCrownSway(3.8f))
        for (i in 0..380) {
            val seconds = i / 100f
            val (dy, degrees) = fabCrownSway(seconds)
            assertTrue(dy in -.8f..0f && degrees in 0f..0.8f)
            assertEquals(-dy, degrees, .00001f)
            assertEquals(dy, fabCrownSway(3.8f - seconds).first, .00001f)
        }
    }

    @Test fun snowPorcelainAndWinterSkyHaveDistinctLuminance() {
        val scheme = HyperGlassLight
        assertEquals(Color(0xFFD6E3F3), scheme.background)
        assertEquals(Color(0xFFF5F8FD), scheme.surface)
        assertEquals(Color(0xFFE3ECF7), scheme.surfaceVariant)

        val snow = Color.White.luminance()
        val card = scheme.surface.luminance()
        val sky = scheme.background.luminance()
        assertTrue(snow > card && card > sky)
        assertTrue((snow + .05f) / (sky + .05f) >= 1.28f)
        assertTrue((card + .05f) / (scheme.onSurface.luminance() + .05f) >= 16f)
    }

    @Test fun seasonalCardsHaveArtworkAndWallpaperRemainsPlain() {
        assertEquals(
            setOf(
                AppThemeStyle.HYPER_GLASS, AppThemeStyle.TURBO_CORAL, AppThemeStyle.MONET_LAVENDER,
                AppThemeStyle.RU_CELADON, AppThemeStyle.OBSIDIAN_GOLD, AppThemeStyle.EINK_MONO
            ),
            AppThemeStyle.entries.filter(::hasCardArtwork).toSet()
        )
    }

    @Test fun snowShadowsHaveLowChroma() {
        val daytime = roofSnowContactShadow(dark = false)
        val nighttime = roofSnowContactShadow(dark = true)
        assertEquals(Color(0xFF0F172A).copy(alpha = .055f), daytime)
        assertEquals(Color(0xFF0F172A).copy(alpha = .26f), nighttime)
        assertTrue(channelSpan(daytime.compositeOver(Color.White)) <= 2f / 255f)
        assertTrue(channelSpan(nighttime.compositeOver(Color.White)) <= 8f / 255f)
    }

    private fun channelSpan(color: Color): Float =
        maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)

    @Test fun actualForegroundSeedsSpanTheScreenAndTravelThroughTheCenter() {
        val width = 360f
        for (theme in AppThemeStyle.entries) {
            val seeds = particleSeeds(theme)
            val count = when (theme) {
                AppThemeStyle.DYNAMIC_WALLPAPER -> 0
                AppThemeStyle.RU_CELADON -> 16
                AppThemeStyle.EINK_MONO -> 12
                else -> 18
            }
            assertEquals(theme.name, count, seeds.size)
            seeds.forEachIndexed { index, seed -> assertEquals(index % 3 == 0, seed.front) }
            if (seeds.isEmpty()) continue
            val foregroundX = seeds.filter { it.front }.map { particleX(it.u, 0f, width) }
            val band = width / foregroundX.size
            foregroundX.forEachIndexed { index, x ->
                assertTrue(theme.name, x >= index * band && x < (index + 1) * band)
            }
            assertTrue(theme.name, foregroundX.any { it >= .25f * width && it <= .75f * width })
        }
        assertEquals(180f, particleX(.5f, 0f, width), .01f)
        assertEquals(359f, particleX(0f, -1f, width), .01f)
        assertEquals(1f, particleX(0f, width + 1f, width), .01f)
        assertEquals(0f, particleX(.5f, 0f, 0f), .01f)
    }

    @Test fun rippleSpreadsQuicklyThenSlowsAndTheSecondaryWaveStartsLater() {
        assertEquals(0f, rippleExpansion(-.1f), 0f)
        assertEquals(1f, rippleExpansion(1.1f), 0f)
        val earlySpread = rippleExpansion(.25f) - rippleExpansion(0f)
        val lateSpread = rippleExpansion(.75f) - rippleExpansion(.5f)
        assertTrue(earlySpread > lateSpread)
        assertEquals(0f, rippleSecondaryProgress(.18f), 0f)
        val secondaryProgress = rippleSecondaryProgress(.30f)
        assertTrue(secondaryProgress > 0f && secondaryProgress < .30f)
        assertEquals(1f, rippleSecondaryProgress(1f), .00001f)
        assertEquals(0f, waterDropJump(0f), 0f)
        assertEquals(6.5f, waterDropJump(.18f), .00001f)
        assertEquals(0f, waterDropJump(.36f), 0f)
    }

    @Test fun staticModeDisablesMotionAndSystemRestrictionsTakePrecedence() {
        assertTrue(motionAllowed(true, 1f, false))
        assertTrue(motionAllowed(true, .5f, false))
        assertFalse(motionAllowed(true, 0f, false))
        assertFalse(motionAllowed(true, 1f, true))
        assertFalse(motionAllowed(false, 1f, false))
    }

    @Test fun historicalStoredThemeNamesResolveToTheNewDesignsAndDistinctPalettes() {
        val expected = mapOf("HYPER_GLASS" to "冬日初雪", "TURBO_CORAL" to "秋日银杏",
            "MONET_LAVENDER" to "春日落樱", "RU_CELADON" to "宋韵听雨",
            "OBSIDIAN_GOLD" to "暗夜流金", "EINK_MONO" to "极客松墨", "DYNAMIC_WALLPAPER" to "壁纸取色")
        expected.forEach { (key, name) ->
            val theme = AppThemeStyle.valueOf(key)
            assertEquals(name, theme.displayName)
            assertEquals(7, themeCategoryPalette(theme).distinct().size)
        }
        assertEquals(7, AppThemeStyle.entries.map { themeCategoryPalette(it) }.distinct().size)
        val theme = AppThemeStyle.DYNAMIC_WALLPAPER
        assertNotEquals(themeCategoryPalette(theme, lightColorScheme(primary = Color.Magenta)),
            themeCategoryPalette(theme, lightColorScheme(primary = Color.Blue)))
    }

    @Test fun darkAutomaticPalettesKeepAllChartSwatchesVisibleAndPreserveLightArtDirection() {
        val surface = Color(0xFF18181B)
        val dark = darkColorScheme(surface = surface)
        val light = lightColorScheme(surface = Color.White)
        for (theme in AppThemeStyle.entries) {
            if (theme != AppThemeStyle.DYNAMIC_WALLPAPER) {
                assertEquals(themeCategoryPalette(theme), themeCategoryPalette(theme, light))
            }
            val darkPalette = themeCategoryPalette(theme, dark)
            assertEquals(7, darkPalette.distinct().size)
            darkPalette.forEach { color ->
                assertTrue(theme.displayName, (color.luminance() + .05f) / (surface.luminance() + .05f) >= 3f)
            }
        }
        assertNotEquals(Color(0xFF18181B), themeCategoryPalette(AppThemeStyle.EINK_MONO, dark).first())
    }

    @Test fun smallTextOnTranslucentHeroPanelsRetainsContrastAcrossGradientStops() {
        val scheme = lightColorScheme()
        AppThemeStyle.entries.forEach { theme ->
            val h = heroColors(theme, scheme)
            listOf(h.start, h.middle, h.end).forEach { base ->
                val panel = h.heroSoft.compositeOver(base)
                assertTrue(theme.displayName, (h.heroText.luminance() + .05f) / (panel.luminance() + .05f) >= 4.5f)
            }
        }
    }

    @Test fun budgetCapsuleMaintainsTextAndProgressContrastAcrossThemeGradientStops() {
        val schemes = listOf(lightColorScheme(), darkColorScheme(), lightColorScheme(primary = Color.Yellow),
            darkColorScheme(primary = Color.Black), lightColorScheme(primary = Color.White))
        for (theme in AppThemeStyle.entries) for (scheme in schemes) {
            val hero = heroColors(theme, scheme)
            val tones = listOf(
                "normal" to budgetCapsuleColors(theme, hero, scheme.primary, overMonth = false, warning = false),
                "warning" to budgetCapsuleColors(theme, hero, scheme.primary, overMonth = false, warning = true),
                "over budget" to budgetCapsuleColors(theme, hero, scheme.primary, overMonth = true, warning = false),
            )
            for ((tone, colors) in tones) {
                assertTrue("${theme.displayName} $tone glass", colors.container.alpha < 1f)
                val minimumFillContrast = if (theme == AppThemeStyle.DYNAMIC_WALLPAPER && tone == "warning") 3.6f else 3f
                for (backdrop in listOf(hero.start, hero.middle, hero.end)) {
                    val panel = colors.container.compositeOver(backdrop)
                    val rail = colors.rail.compositeOver(panel)
                    val actualFill = colors.fill.compositeOver(rail)
                    val textContrast = contrast(colors.text, panel)
                    val fillContrast = contrast(actualFill, panel)
                    assertTrue("${theme.displayName} $tone text contrast $textContrast", textContrast >= 4.5f)
                    assertTrue("${theme.displayName} $tone progress contrast $fillContrast", fillContrast >= minimumFillContrast)
                }
            }
        }
    }

    @Test fun seasonalBudgetWarningsKeepTheirExactThemeTints() {
        val expected = mapOf(
            AppThemeStyle.HYPER_GLASS to Color(0xFF7DD3FC),
            AppThemeStyle.TURBO_CORAL to Color(0xFFFCD34D),
            AppThemeStyle.MONET_LAVENDER to Color(0xFFF9A8D4),
            AppThemeStyle.RU_CELADON to Color(0xFF5EEAD4),
            AppThemeStyle.OBSIDIAN_GOLD to Color(0xFFF59E0B),
            AppThemeStyle.EINK_MONO to Color(0xFFCBD5E1),
        )
        val scheme = lightColorScheme()
        for ((theme, tint) in expected) {
            val colors = budgetCapsuleColors(theme, heroColors(theme, scheme), scheme.primary, overMonth = false, warning = true)
            assertEquals(theme.displayName, tint, colors.fill)
        }
    }

    @Test fun budgetCapsuleOnlyGivesPositiveProgressARoundedMinimumWidth() {
        assertEquals(0f, budgetFillWidth(240f, -.2f, 4f), 0f)
        assertEquals(0f, budgetFillWidth(240f, Float.NaN, 4f), 0f)
        assertEquals(4f, budgetFillWidth(240f, .001f, 4f), 0f)
        assertEquals(60f, budgetFillWidth(240f, .25f, 4f), 0f)
        assertEquals(240f, budgetFillWidth(240f, 1.3f, 4f), 0f)
        assertEquals(3f, budgetFillWidth(3f, .5f, 4f), 0f)
    }

    private fun contrast(first: Color, second: Color): Float {
        val firstLuminance = first.luminance() + .05f
        val secondLuminance = second.luminance() + .05f
        return maxOf(firstLuminance, secondLuminance) / minOf(firstLuminance, secondLuminance)
    }
}

