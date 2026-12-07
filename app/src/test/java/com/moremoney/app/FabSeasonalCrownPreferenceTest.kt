package com.moremoney.app

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.moremoney.app.ui.theme.AppThemeStyle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FabSeasonalCrownPreferenceTest {
    @Test fun newAndExistingPreferencesDefaultToShowingSeasonalCrown() {
        assertTrue(AppSettings().fabSeasonalCrown)
        assertTrue(emptyPreferences().readFabSeasonalCrown())
        assertTrue(mutablePreferencesOf(AppPreferences.THEME to AppThemeStyle.TURBO_CORAL.name).readFabSeasonalCrown())
    }

    @Test fun storedOptOutSurvivesThemeChangesAndCanBeReenabled() {
        val stored = mutablePreferencesOf(AppPreferences.FAB_SEASONAL_CROWN to false)
        AppThemeStyle.entries.forEach { style ->
            stored[AppPreferences.THEME] = style.name
            assertFalse(stored.readFabSeasonalCrown())
        }
        stored[AppPreferences.FAB_SEASONAL_CROWN] = true
        assertTrue(stored.readFabSeasonalCrown())
    }
}
