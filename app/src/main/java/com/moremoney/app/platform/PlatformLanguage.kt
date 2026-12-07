package com.moremoney.app.platform

import android.content.Context
import android.content.res.Configuration
import com.moremoney.app.AppLanguage
import com.moremoney.app.AppPreferences
import com.moremoney.app.data.LedgerRepository
import com.moremoney.app.translation.OfflineTranslationManager
import com.moremoney.app.ui.resolveLanguage
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.flow.first

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PlatformLanguageDependencies {
    fun preferences(): AppPreferences
    fun repository(): LedgerRepository
    fun translations(): OfflineTranslationManager
}

internal fun Context.platformLanguageDependencies(): PlatformLanguageDependencies =
    EntryPointAccessors.fromApplication(this, PlatformLanguageDependencies::class.java)

internal suspend fun readPlatformLanguage(context: Context): AppLanguage = try {
    context.platformLanguageDependencies().preferences().settings.first().language
} catch (_: IOException) {
    AppLanguage.SYSTEM
}

internal fun Context.localizedPlatformContext(language: AppLanguage): Context {
    val configuration = resources.configuration
    val locales = configuration.locales
    val systemLocale = locales[0] ?: Locale.getDefault()
    val effective = resolveLanguage(language, systemLocale)
    if (language == AppLanguage.SYSTEM && locales.size() == 1 && systemLocale.language == effective.locale.language) {
        return this
    }
    return createConfigurationContext(Configuration(configuration).apply { setLocale(effective.locale) })
}
