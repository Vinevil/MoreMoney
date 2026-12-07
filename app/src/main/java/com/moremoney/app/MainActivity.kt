package com.moremoney.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.viewModels
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moremoney.app.data.LedgerRepository
import com.moremoney.app.offline.OfflineData
import com.moremoney.app.platform.LocalReminders
import com.moremoney.app.platform.PlatformPrivacy
import com.moremoney.app.platform.QuickAddTileService
import com.moremoney.app.translation.LocalTranslations
import com.moremoney.app.translation.OfflineTranslationManager
import com.moremoney.app.ui.SubtleButton
import com.moremoney.app.ui.theme.AppThemeStyle
import com.moremoney.app.ui.theme.MoreMoneyTheme
import com.moremoney.app.ui.theme.SeasonalTapBurstHost
import com.moremoney.app.ui.AppStrings
import com.moremoney.app.ui.LocalAppStrings
import com.moremoney.app.ui.resolveLanguage
import com.moremoney.app.ui.tr
import dagger.hilt.android.AndroidEntryPoint
import java.time.YearMonth
import java.time.format.DateTimeParseException
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var repository: LedgerRepository
    @Inject lateinit var preferences: AppPreferences
    @Inject lateinit var offline: OfflineData
    @Inject lateinit var translations: OfflineTranslationManager

    private val editSession: LedgerEditSession by viewModels()
    private lateinit var ledgerContent: ComposeView
    private lateinit var navigation: LedgerNavigationState
    private var lockEnabled = true
    private var appLanguage = AppLanguage.SYSTEM
    private var authorized by mutableStateOf(false)
    private var foreground by mutableStateOf(false)
    private var quickAddRequest by mutableIntStateOf(0)
    private var foregroundVersion by mutableIntStateOf(0)
    private var authenticationEpoch = 0
    private var authenticating by mutableStateOf(false)
    private var authenticationError by mutableStateOf("")
    private var prompt: BiometricPrompt? = null
    private var interruptedAuthentication = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val resetInterruptedAuthentication = Runnable {
        if (interruptedAuthentication) cancelAuthentication()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        navigation = LedgerNavigationState(savedInstanceState)
        val pickers = LedgerSystemPickers(this, editSession.selections)
        enableEdgeToEdge()
        PlatformPrivacy.setScreenProtection(this, true)
        PlatformPrivacy.applyHighRefreshPreference(this)
        receiveShortcut(intent)
        ledgerContent = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        ledgerContent.setContent {
            val settings by remember(preferences) { preferences.settings }.collectAsStateWithLifecycle(null)
            val selected = settings ?: AppSettings()
            val language = resolveLanguage(selected.language, LocalConfiguration.current.locales[0])
            val snapshot by translations.snapshots.collectAsStateWithLifecycle()
            val strings = remember(language, snapshot) { AppStrings(language, snapshot) }
            val systemDark = isSystemInDarkTheme()
            val dark = selected.theme == AppThemeStyle.OBSIDIAN_GOLD || when (selected.appearance) {
                Appearance.SYSTEM -> systemDark
                Appearance.DARK -> true
                Appearance.LIGHT -> false
            }
            SideEffect {
                lockEnabled = settings == null || selected.locked
                appLanguage = selected.language
                PlatformPrivacy.setScreenProtection(this, lockEnabled || selected.protectedScreen)
            }
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            LaunchedEffect(settings != null, selected.language, language) {
                if (settings != null) LocalReminders.refreshChannelLanguage(this@MainActivity, selected.language)
            }
            CompositionLocalProvider(LocalTranslations provides snapshot, LocalAppStrings provides strings) {
                MoreMoneyTheme(selected.theme, dark, selected.redAsIncome, themeMotion = selected.themeMotion) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        when {
                            settings == null ->
                                Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            selected.locked && (!authorized || !foreground) ->
                                LedgerLockScreen(authenticating, authenticationError, ::beginAuthentication)
                            else -> CompositionLocalProvider(LocalLedgerPickers provides pickers) {
                                SeasonalTapBurstHost {
                                    MoreMoneyApp(
                                        repository, preferences, offline, selected,
                                        quickAddRequest, foregroundVersion, unlocked = true,
                                        consumeQuickRequest = { quickAddRequest = 0 },
                                        enableLock = { authorized = true },
                                        editSession = editSession, navigation = navigation, translations = translations
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        setContentView(ledgerContent)
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        foregroundVersion++
        if (lockEnabled) ledgerContent.requestLayout()
    }

    override fun onPostResume() {
        super.onPostResume()
        if (interruptedAuthentication) {
            // Legacy credential Activities may deliver their result just after this Activity resumes.
            mainHandler.postDelayed(resetInterruptedAuthentication, 750L)
        }
    }

    override fun onPause() {
        mainHandler.removeCallbacks(resetInterruptedAuthentication)
        interruptedAuthentication = authenticating
        concealAuthenticatedLedger()
        super.onPause()
    }

    override fun onUserLeaveHint() {
        concealAuthenticatedLedger()
        super.onUserLeaveHint()
    }

    override fun onStop() {
        foreground = false
        authorized = false
        // Close every Compose dialog and remove its accessibility nodes before this window can return.
        if (lockEnabled) {
            ledgerContent.disposeComposition()
            ledgerContent.requestLayout()
        }
        // A separate device credential Activity can stop a legacy host while it is verifying.
        if (Build.VERSION.SDK_INT >= 30 || !authenticating) cancelAuthentication()
        super.onStop()
    }

    private fun concealAuthenticatedLedger() {
        if (!lockEnabled || !authorized) return
        // A quick task switch can resume this Activity without calling onStop.
        authorized = false
        ledgerContent.disposeComposition()
        ledgerContent.requestLayout()
    }

    override fun onDestroy() {
        cancelAuthentication()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        navigation.saveTo(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveShortcut(intent)
    }

    private fun receiveShortcut(intent: Intent?) {
        if (intent?.action == QuickAddTileService.ACTION_QUICK_ADD) {
            quickAddRequest++
            intent.action = null
        }
    }

    private fun beginAuthentication() {
        if (!foreground || authenticating) return
        authenticationError = ""
        val epoch = ++authenticationEpoch
        authenticating = true
        try {
            val launched = PlatformPrivacy.authenticate(
                this,
                onUnlocked = {
                    if (finishAuthentication(epoch)) authorized = true
                },
                onError = { code ->
                    if (finishAuthentication(epoch)) {
                        authenticationError = when (code) {
                            BiometricPrompt.ERROR_CANCELED,
                            BiometricPrompt.ERROR_USER_CANCELED,
                            BiometricPrompt.ERROR_NEGATIVE_BUTTON -> ""
                            BiometricPrompt.ERROR_LOCKOUT,
                            BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "验证暂不可用，请稍后重试或使用锁屏凭据"
                            BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                            BiometricPrompt.ERROR_NO_BIOMETRICS -> "请在系统设置中配置生物识别或锁屏凭据"
                            else -> "验证未完成，请重试"
                        }
                    }
                },
                language = appLanguage
            )
            if (authenticating && authenticationEpoch == epoch) prompt = launched
        } catch (_: IllegalStateException) {
            if (finishAuthentication(epoch)) authenticationError = "暂时无法打开验证，请重试"
        } catch (_: IllegalArgumentException) {
            if (finishAuthentication(epoch)) authenticationError = "此设备的验证方式不可用，请检查系统锁屏设置"
        }
    }

    private fun finishAuthentication(epoch: Int): Boolean {
        if (!authenticating || authenticationEpoch != epoch) return false
        mainHandler.removeCallbacks(resetInterruptedAuthentication)
        authenticating = false
        interruptedAuthentication = false
        prompt = null
        return true
    }

    private fun cancelAuthentication() {
        val running = prompt
        ++authenticationEpoch
        mainHandler.removeCallbacks(resetInterruptedAuthentication)
        authenticating = false
        interruptedAuthentication = false
        prompt = null
        running?.cancelAuthentication()
    }
}

internal class LedgerNavigationState(saved: Bundle?) {
    val selectedId = mutableLongStateOf(saved?.getLong(SELECTED_LEDGER, LedgerRepository.DEFAULT_LEDGER_ID)
        ?: LedgerRepository.DEFAULT_LEDGER_ID)
    val lastPersonalId = mutableLongStateOf(saved?.getLong(PERSONAL_LEDGER, LedgerRepository.DEFAULT_LEDGER_ID)
        ?: LedgerRepository.DEFAULT_LEDGER_ID)
    val tab = mutableStateOf(Tab.entries.firstOrNull { it.name == saved?.getString(SELECTED_TAB) } ?: Tab.LEDGER)
    private val budgetMonths = mutableStateMapOf<Long, YearMonth>().apply {
        saved?.getBundle(BUDGET_MONTHS)?.let { months ->
            for (key in months.keySet()) {
                val ledgerId = key.toLongOrNull() ?: continue
                val month = months.getString(key).toYearMonthOrNull() ?: continue
                put(ledgerId, month)
            }
        }
    }
    private var budgetTarget by mutableStateOf(saved?.getBundle(BUDGET_TARGET)?.let { target ->
        target.getString(BUDGET_TARGET_MONTH).toYearMonthOrNull()?.let { month ->
            if (target.containsKey(BUDGET_TARGET_LEDGER)) {
                BudgetTarget(target.getLong(BUDGET_TARGET_LEDGER), month)
            } else null
        }
    })

    fun openBudget(ledgerId: Long, month: YearMonth) {
        budgetTarget = BudgetTarget(ledgerId, month)
        tab.value = Tab.ASSETS
    }

    fun budgetMonthFor(ledgerId: Long): YearMonth? = budgetMonths[ledgerId]

    fun budgetTargetFor(ledgerId: Long): YearMonth? =
        budgetTarget?.takeIf { it.ledgerId == ledgerId }?.month

    fun selectBudgetMonth(ledgerId: Long, month: YearMonth) {
        budgetMonths[ledgerId] = month
        if (budgetTarget?.ledgerId == ledgerId) budgetTarget = null
    }

    fun retainBudgetLedgers(ledgerIds: Set<Long>) {
        (budgetMonths.keys - ledgerIds).forEach { budgetMonths.remove(it) }
        if (budgetTarget?.let { it.ledgerId !in ledgerIds } == true) budgetTarget = null
    }

    fun saveTo(out: Bundle) {
        out.putLong(SELECTED_LEDGER, selectedId.longValue)
        out.putLong(PERSONAL_LEDGER, lastPersonalId.longValue)
        out.putString(SELECTED_TAB, tab.value.name)
        out.putBundle(BUDGET_MONTHS, Bundle().apply {
            budgetMonths.forEach { (ledgerId, month) -> putString(ledgerId.toString(), month.toString()) }
        })
        out.putBundle(BUDGET_TARGET, budgetTarget?.let { target ->
            Bundle().apply {
                putLong(BUDGET_TARGET_LEDGER, target.ledgerId)
                putString(BUDGET_TARGET_MONTH, target.month.toString())
            }
        })
    }

    private data class BudgetTarget(val ledgerId: Long, val month: YearMonth)

    private companion object {
        const val SELECTED_LEDGER = "navigation.selected_ledger"
        const val PERSONAL_LEDGER = "navigation.personal_ledger"
        const val SELECTED_TAB = "navigation.selected_tab"
        const val BUDGET_MONTHS = "navigation.budget_months"
        const val BUDGET_TARGET = "navigation.budget_target"
        const val BUDGET_TARGET_LEDGER = "ledger"
        const val BUDGET_TARGET_MONTH = "month"

        fun String?.toYearMonthOrNull(): YearMonth? = try {
            this?.let(YearMonth::parse)
        } catch (_: DateTimeParseException) {
            null
        }
    }
}

@Composable
private fun LedgerLockScreen(authenticating: Boolean, error: String, onAuthenticate: () -> Unit) {
    val strings = LocalAppStrings.current
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
    ) {
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(18.dp)) {
            Box(Modifier.size(72.dp)) {
                Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.matchParentSize())
                Image(painterResource(R.drawable.ic_launcher_foreground), tr("有余记账", "MoreMoney"), Modifier.matchParentSize())
            }
        }
        Text(tr("有余记账已锁定", "MoreMoney Is Locked"), style = MaterialTheme.typography.headlineSmall)
        SubtleButton(onClick = onAuthenticate, enabled = !authenticating, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(if (authenticating) tr("正在验证", "Verifying") else tr("解锁账本", "Unlock Ledger"))
        }
        if (error.isNotBlank()) Text(strings.text(error), color = MaterialTheme.colorScheme.error)
    }
}
