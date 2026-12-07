package com.moremoney.app

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.moremoney.app.ui.CategoryColorMode
import com.moremoney.app.ui.theme.AppThemeStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.preferences by preferencesDataStore("moremoney")

enum class AppLanguage { SYSTEM, ZH, EN }

enum class Appearance(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色")
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val theme: AppThemeStyle = AppThemeStyle.HYPER_GLASS,
    val appearance: Appearance = Appearance.SYSTEM,
    val redAsIncome: Boolean = false,
    val onboarded: Boolean = false,
    val hidden: Boolean = false,
    val protectedScreen: Boolean = true,
    val locked: Boolean = false,
    val haptics: Boolean = true,
    val widgetFigures: Boolean = false,
    val remindDaily: Boolean = false,
    val remindCredit: Boolean = false,
    val trackAccounts: Boolean = false,
    val themeMotion: Boolean = true,
    val categoryColorMode: CategoryColorMode = CategoryColorMode.HARMONIZED,
    val lastAccount: Long? = null,
    val showIconLabels: Boolean = true,
    val fabSeasonalCrown: Boolean = true,
)

@Singleton
class AppPreferences @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.preferences
    val settings = store.data.map { values ->
        AppSettings(
            language = AppLanguage.entries.firstOrNull { it.name == values[LANGUAGE] } ?: AppLanguage.SYSTEM,
            theme = AppThemeStyle.entries.firstOrNull { it.name == values[THEME] } ?: AppThemeStyle.HYPER_GLASS,
            themeMotion = values[THEME_MOTION] ?: true,
            categoryColorMode = CategoryColorMode.entries.firstOrNull { it.name == values[CATEGORY_COLOR_MODE] } ?: CategoryColorMode.HARMONIZED,
            appearance = Appearance.entries.firstOrNull { it.name == values[APPEARANCE] } ?: Appearance.SYSTEM,
            redAsIncome = values[RED] ?: false,
            onboarded = values[ONBOARDED] ?: false,
            hidden = values[HIDDEN] ?: false,
            protectedScreen = values[PROTECTED_SCREEN] ?: true,
            locked = values[LOCKED] ?: false,
            haptics = values[HAPTICS] ?: true,
            widgetFigures = values[WIDGET_FIGURES] ?: false,
            remindDaily = values[DAILY] ?: false,
            remindCredit = values[CREDIT] ?: false,
            trackAccounts = values.readAccountTracking(),
            lastAccount = values[LAST_ACCOUNT],
            showIconLabels = values[SHOW_ICON_LABELS] ?: true,
            fabSeasonalCrown = values.readFabSeasonalCrown(),
        )
    }

    suspend fun update(change: MutablePreferences.() -> Unit) {
        store.edit { it.change() }
    }

    companion object {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val THEME_MOTION = booleanPreferencesKey("theme_motion")
        val CATEGORY_COLOR_MODE = stringPreferencesKey("category_color_mode")
        val APPEARANCE = stringPreferencesKey("appearance")
        val RED = booleanPreferencesKey("red_income")
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val HIDDEN = booleanPreferencesKey("money_hidden")
        val PROTECTED_SCREEN = booleanPreferencesKey("protected_screen")
        val LOCKED = booleanPreferencesKey("locked")
        val HAPTICS = booleanPreferencesKey("haptics")
        val WIDGET_FIGURES = booleanPreferencesKey("widget_figures")
        val DAILY = booleanPreferencesKey("remind_daily")
        val CREDIT = booleanPreferencesKey("remind_credit")
        val TRACK_ACCOUNTS = booleanPreferencesKey("track_accounts")
        val LAST_ACCOUNT = longPreferencesKey("last_account")
        val SHOW_ICON_LABELS = booleanPreferencesKey("show_icon_labels")
        val FAB_SEASONAL_CROWN = booleanPreferencesKey("fab_seasonal_crown")
    }
}

internal fun Preferences.readAccountTracking(): Boolean = this[AppPreferences.TRACK_ACCOUNTS] ?: false

internal fun Preferences.readFabSeasonalCrown(): Boolean = this[AppPreferences.FAB_SEASONAL_CROWN] ?: true
