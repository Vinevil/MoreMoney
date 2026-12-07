package com.moremoney.app

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moremoney.app.data.*
import com.moremoney.app.domain.DEFAULT_CURRENCY_SYMBOL
import com.moremoney.app.domain.normalizeCurrencySymbol
import com.moremoney.app.offline.OfflineData
import com.moremoney.app.platform.*
import com.moremoney.app.translation.OfflineTranslationManager
import com.moremoney.app.ui.*
import com.moremoney.app.ui.theme.FabSeasonalCrown
import com.moremoney.app.ui.theme.LocalDarkAppearance
import com.moremoney.app.ui.theme.LocalThemeStyle
import com.moremoney.app.ui.theme.ThemeAtmosphere
import com.moremoney.app.ui.theme.fabPlusOffsetDp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime

internal enum class Tab(val icon: ImageVector) {
    LEDGER(Icons.AutoMirrored.Outlined.ReceiptLong), STATS(Icons.Outlined.BarChart),
    ASSETS(Icons.Outlined.AccountBalanceWallet), SETTINGS(Icons.Outlined.Settings)
}

internal val LocalShowIconLabels = staticCompositionLocalOf { true }
private data class LedgerPage(val ledgerId: Long, val tab: Tab)
private val NavigationVerticalPadding = 6.dp
private val NavigationFabDiameter = 51.dp
private val NavigationFabRim = 4.dp
private val NavigationFabOuterDiameter = NavigationFabDiameter + NavigationFabRim * 2
private val NavigationContentClearance = NavigationFabOuterDiameter + NavigationVerticalPadding * 2 + 19.dp
private val NavigationSnackbarClearance = NavigationFabOuterDiameter + NavigationVerticalPadding + 14.dp

@Composable
internal fun MoreMoneyApp(
    repository: LedgerRepository,
    preferences: AppPreferences,
    offline: OfflineData,
    settings: AppSettings,
    quickRequest: Int,
    foregroundVersion: Int,
    unlocked: Boolean,
    navigation: LedgerNavigationState,
    editSession: LedgerEditSession,
    translations: OfflineTranslationManager,
    consumeQuickRequest: () -> Unit,
    enableLock: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val pickers = LocalLedgerPickers.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val snackbarQueue = remember { Mutex() }
    val books by repository.books.collectAsStateWithLifecycle(emptyList())
    var selectedId by navigation.selectedId
    var lastPersonalId by navigation.lastPersonalId
    var tab by navigation.tab
    var initializingError by remember { mutableStateOf("") }
    var onboardingStep by rememberSaveable { mutableIntStateOf(1) }
    var replay by rememberSaveable { mutableStateOf(false) }
    var stagedAccountTracking by rememberSaveable { mutableStateOf(false) }
    var spotlight by rememberSaveable { mutableStateOf(false) }
    var chooseAfterPractice by rememberSaveable { mutableStateOf(false) }
    val editor = editSession.editor
    var selectedEntry by remember { mutableStateOf<Entry?>(null) }
    var receiptPreview by remember { mutableStateOf<String?>(null) }
    var help by rememberSaveable { mutableStateOf(false) }
    var switchBooks by rememberSaveable { mutableStateOf(false) }
    var manageBooks by remember { mutableStateOf(false) }
    var addBook by rememberSaveable { mutableStateOf(false) }
    var currencyLedgerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var manageCategories by rememberSaveable { mutableStateOf(false) }
    var manageTags by remember { mutableStateOf(false) }
    var manageRules by rememberSaveable { mutableStateOf(false) }
    var success by remember { mutableStateOf("") }
    var messageSequence by remember { mutableIntStateOf(0) }
    var fabBounds by remember { mutableStateOf<Rect?>(null) }

    fun message(value: String) {
        scope.launch { snackbarQueue.withLock { snackbar.showSnackbar(value, duration = SnackbarDuration.Short) } }
    }
    fun flash(value: String) { success = value; messageSequence++ }
    fun work(action: suspend () -> Unit) {
        scope.launch {
            try { action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { message(strings.text(friendlyError(failure))) }
        }
    }

    LaunchedEffect(messageSequence) {
        if (success.isNotBlank()) { delay(1750); success = "" }
    }
    LaunchedEffect(foregroundVersion) {
        try { repository.initialize(); repository.processRecurring() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { initializingError = friendlyError(failure) }
    }
    LaunchedEffect(Unit) {
        try { offline.pruneOrphanReceipts() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { /* Private-file maintenance can retry on the next launch. */ }
    }

    val book = books.firstOrNull { it.ledger.id == selectedId }
        ?: books.firstOrNull { it.ledger.id == LedgerRepository.DEFAULT_LEDGER_ID }
    val currentCurrencySymbol = normalizeCurrencySymbol(book?.ledger?.currencySymbol ?: DEFAULT_CURRENCY_SYMBOL)
    val trackAccounts = if (settings.onboarded) settings.trackAccounts else stagedAccountTracking
    val demo = book?.ledger?.isDemo == true
    val tutorial = !settings.onboarded || replay
    val demoBook = books.firstOrNull { it.ledger.isDemo }
    LaunchedEffect(books, book?.ledger?.id, strings.language, trackAccounts) {
        translations.updateBooks(books, book?.ledger?.id ?: LedgerRepository.DEFAULT_LEDGER_ID, strings.language, trackAccounts)
    }
    LaunchedEffect(book?.ledger?.id) {
        if (book != null && !demo) lastPersonalId = book.ledger.id
    }
    // A completed deletion can outlive the screen when the privacy lock closes it.
    // Reconcile restored navigation with the first available list of ledger IDs.
    LaunchedEffect(books.map { it.ledger.id }) {
        val ledgerIds = books.map { it.ledger.id }.toSet()
        if (LedgerRepository.DEFAULT_LEDGER_ID !in ledgerIds) return@LaunchedEffect
        navigation.retainBudgetLedgers(ledgerIds)
        if (selectedId !in ledgerIds) selectedId = LedgerRepository.DEFAULT_LEDGER_ID
        currencyLedgerId = currencyLedgerId?.takeIf { it in ledgerIds }
        if (books.none { it.ledger.id == lastPersonalId && !it.ledger.isDemo }) {
            lastPersonalId = LedgerRepository.DEFAULT_LEDGER_ID
        }
    }
    LaunchedEffect(trackAccounts, book?.ledger?.id, book?.accounts?.isEmpty()) {
        if (!trackAccounts && book != null && book.accounts.isEmpty()) {
            work { repository.ensureBookAccount(book.ledger.id) }
        }
    }
    LaunchedEffect(tutorial, onboardingStep, editor, chooseAfterPractice) {
        if (tutorial && onboardingStep == 3 && editor == null && !chooseAfterPractice) spotlight = true
    }
    val pickerResult = pickers.result
    LaunchedEffect(pickerResult, books, selectedId, editor) {
        val request = pickerResult?.request ?: return@LaunchedEffect
        if (books.isEmpty()) return@LaunchedEffect
        val target = books.firstOrNull { it.ledger.id == request.ledgerId }
        if (target == null) {
            pickers.consume(pickerResult)
            message(strings.choose("所选账本不存在", "The selected ledger no longer exists"))
        } else if (request.purpose == PickerPurpose.RECEIPT) {
            if (editSession.ledgerId != target.ledger.id || editor == null ||
                editor.original?.id != request.entryId || editor.copy != request.copyEntry || editor.refund != request.refundEntry) {
                pickers.consume(pickerResult)
                message(strings.choose("这笔草稿已关闭，请重新选择小票", "The draft was closed. Select the receipt again."))
            }
        } else {
            selectedId = target.ledger.id
            tab = Tab.SETTINGS
        }
    }

    val openAdd: () -> Unit = {
        if (unlocked) {
            if (spotlight && demoBook != null) {
                spotlight = false
                editSession.open(demoBook.ledger.id, EntryEditor(practice = true))
            } else if (!tutorial && book != null) editSession.open(book.ledger.id, EntryEditor())
        }
    }
    LaunchedEffect(book?.ledger?.id, quickRequest, tutorial, unlocked, pickerResult) {
        if (quickRequest > 0 && !tutorial && book != null && unlocked) {
            consumeQuickRequest()
            if (pickerResult != null) return@LaunchedEffect
            tab = Tab.LEDGER
            if (demo) selectedId = lastPersonalId
            selectedEntry = null
            if (editor == null) editSession.open(selectedId, EntryEditor())
        }
    }

    val creditDays = remember(books) {
        books.filterNot { it.ledger.isDemo }.flatMap { snapshot ->
            snapshot.accounts.filter { it.type == AccountType.CREDIT }
                .flatMap { listOfNotNull(it.billingDay, it.repaymentDay) }
        }.toSet()
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        LocalReminders.configure(context, LocalTime.of(21, 0).takeIf { settings.remindDaily }, creditDays.takeIf { settings.remindCredit && trackAccounts }.orEmpty())
    }
    LaunchedEffect(foregroundVersion, settings.remindDaily, settings.remindCredit, trackAccounts, creditDays) {
        LocalReminders.configure(context, LocalTime.of(21, 0).takeIf { settings.remindDaily }, creditDays.takeIf { settings.remindCredit && trackAccounts }.orEmpty())
    }

    LaunchedEffect(books, settings, foregroundVersion, strings.language) {
        try {
            PlatformWidgets.refreshFrom(context, repository, preferences)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { /* Launcher availability must not prevent recording. */ }
    }

    val setTheme: (com.moremoney.app.ui.theme.AppThemeStyle) -> Unit = { choice ->
        work { preferences.update { this[AppPreferences.THEME] = choice.name } }
    }
    val setColors: (Boolean) -> Unit = { selected ->
        work { preferences.update { this[AppPreferences.RED] = selected } }
    }

    val assetLabel = if (trackAccounts) tr("资产", "Assets") else tr("预算", "Budget")
    val setHidden: (Boolean) -> Unit = { hidden -> work { preferences.update { this[AppPreferences.HIDDEN] = hidden } } }
    CompositionLocalProvider(
        LocalCategoryColorMode provides settings.categoryColorMode,
        LocalHideMoney provides settings.hidden,
        LocalCurrencySymbol provides currentCurrencySymbol,
        LocalTrackAccounts provides trackAccounts,
        LocalHaptics provides settings.haptics,
        LocalShowIconLabels provides settings.showIconLabels
    ) {
        if (tutorial && onboardingStep < 3) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                Welcome(
                    onboardingStep, settings, replay, stagedAccountTracking, setTheme, setColors,
                    onBack = { if (onboardingStep == 2) onboardingStep = 1 else replay = false }
                ) { track, selected ->
                    if (onboardingStep == 1) onboardingStep = 2
                    else work {
                        if (!settings.onboarded && track) repository.configureInitialAccounts(selected)
                        repository.seedDemo()
                        stagedAccountTracking = track
                        selectedId = LedgerRepository.DEMO_LEDGER_ID
                        tab = Tab.LEDGER
                        onboardingStep = 3
                        spotlight = true
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }
        } else {
            val colors = MaterialTheme.colorScheme
            val dark = LocalDarkAppearance.current
            val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val horizontalInsets = WindowInsets.displayCutout.union(WindowInsets.navigationBars)
                .only(WindowInsetsSides.Horizontal)
            Box(Modifier.fillMaxSize()) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    topBar = {
                        Column(Modifier.windowInsetsPadding(horizontalInsets).statusBarsPadding()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    val ledgerPress = remember { MutableInteractionSource() }
                                    Surface(
                                        onClick = { switchBooks = true }, shape = CircleShape,
                                        modifier = Modifier.pressScale(ledgerPress, .96f), interactionSource = ledgerPress,
                                        color = colors.surfaceVariant, border = cardBorder()
                                    ) {
                                        Row(Modifier.heightIn(min = 48.dp).padding(start = 13.dp, end = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Text(book?.ledger?.let(strings::ledgerName) ?: tr("有余记账", "MoreMoney"), Modifier.weight(1f, fill = false),
                                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Icon(Icons.Rounded.ExpandMore, tr("切换账本", "Switch Ledger"), Modifier.size(19.dp))
                                        }
                                    }
                                }
                                if (LocalShowIconLabels.current) {
                                    SubtleTonalButton(onClick = { help = true }, modifier = Modifier.heightIn(min = 48.dp),
                                        contentPadding = PaddingValues(horizontal = 11.dp)) {
                                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, tr("帮助中心", "Help Center"), Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(tr("教程", "Tutorial"))
                                    }
                                } else {
                                    SubtleTonalIconButton(onClick = { help = true }, modifier = Modifier.size(48.dp), shape = CircleShape) {
                                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, tr("教程与帮助", "Tutorial & Help"))
                                    }
                                }
                            }
                            if (settings.hidden && (tab == Tab.STATS || tab == Tab.ASSETS)) {
                                val revealPress = remember { MutableInteractionSource() }
                                Surface(onClick = { setHidden(false) }, interactionSource = revealPress,
                                    modifier = Modifier.align(Alignment.CenterHorizontally).pressScale(revealPress, .96f),
                                    shape = CircleShape, color = colors.secondaryContainer) {
                                    Text(tr("点此显示金额", "Show Amounts"), Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        color = colors.onSecondaryContainer, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            if (demo && !tutorial) {
                                Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), color = colors.primaryContainer, shape = RoundedCornerShape(14.dp)) {
                                    Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(tr("正在使用演示沙盒", "You're in the demo sandbox"), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                        SubtleOutlinedButton(onClick = { selectedId = lastPersonalId }) { Text(tr("退出", "Exit")) }
                                    }
                                }
                            }
                        }
                    }
                ) { padding ->
                    Box(Modifier.fillMaxSize()) {
                    ProgressiveBottomBlur(
                        modifier = Modifier.fillMaxSize(),
                        navigationBottom = navigationBottom,
                        mistColor = colors.surface
                    ) {
                        Box(Modifier.matchParentSize().background(colors.background))
                        ThemeAtmosphere(Modifier.matchParentSize(), foreground = false)
                        CompositionLocalProvider(LocalBottomBarScrollPadding provides (NavigationContentClearance + navigationBottom)) {
                            Box(
                                Modifier.fillMaxSize().windowInsetsPadding(horizontalInsets)
                                    .padding(top = padding.calculateTopPadding())
                            ) {
                                if (book == null) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        if (initializingError.isBlank()) CircularProgressIndicator()
                                        else Text(strings.text(initializingError), color = colors.error)
                                    }
                                } else LedgerPageTransition(LedgerPage(book.ledger.id, tab)) { page, active ->
                                    val pageBook = books.firstOrNull { it.ledger.id == page.ledgerId } ?: return@LedgerPageTransition
                                    CompositionLocalProvider(LocalCurrencySymbol provides normalizeCurrencySymbol(pageBook.ledger.currencySymbol)) {
                                        when (page.tab) {
                                            Tab.LEDGER -> LedgerScreen(
                                                pageBook, openAdd, { selectedEntry = it },
                                                onBudget = { month -> navigation.openBudget(page.ledgerId, month) },
                                                toggleHidden = { setHidden(!settings.hidden) }
                                            )
                                            Tab.STATS -> StatsScreen(pageBook) { selectedEntry = it }
                                            Tab.ASSETS -> AssetScreen(
                                                pageBook, repository, ::message,
                                                selectedMonth = navigation.budgetMonthFor(page.ledgerId),
                                                targetMonth = if (active) navigation.budgetTargetFor(page.ledgerId) else null,
                                                onMonthSelected = { month -> navigation.selectBudgetMonth(page.ledgerId, month) },
                                                onOpenModeSettings = { tab = Tab.SETTINGS }
                                            )
                                            Tab.SETTINGS -> SettingsScreen(
                                                settings, pageBook, offline, setTheme,
                                                translations,
                                                onAppearance = { work { preferences.update { this[AppPreferences.APPEARANCE] = it.name } } },
                                                onLanguage = { language -> work { preferences.update { this[AppPreferences.LANGUAGE] = language.name } } },
                                                onShowIconLabels = { visible -> work { preferences.update { this[AppPreferences.SHOW_ICON_LABELS] = visible } } },
                                                onColor = setColors,
                                                onMotion = { active -> work { preferences.update { this[AppPreferences.THEME_MOTION] = active } } },
                                                onFabSeasonalCrown = { enabled -> work { preferences.update { this[AppPreferences.FAB_SEASONAL_CROWN] = enabled } } },
                                                onCategoryColors = { mode -> work { preferences.update { this[AppPreferences.CATEGORY_COLOR_MODE] = mode.name } } },
                                                onHidden = setHidden,
                                                onTags = { manageTags = true },
                                                onHaptics = { work { preferences.update { this[AppPreferences.HAPTICS] = it } } },
                                                onLock = {
                                                    if (it && !PlatformPrivacy.canUnlock(context)) {
                                                        message(strings.choose("请先在系统设置中录入指纹或设定锁屏凭据", "Set up a fingerprint or screen lock in system settings first"))
                                                    }
                                                    else {
                                                        if (it) enableLock()
                                                        work { preferences.update { this[AppPreferences.LOCKED] = it } }
                                                    }
                                                },
                                                onProtection = { work { preferences.update { this[AppPreferences.PROTECTED_SCREEN] = it } } },
                                                onWidget = { work { preferences.update { this[AppPreferences.WIDGET_FIGURES] = it } } },
                                                onTrackAccounts = { active -> work { preferences.update { this[AppPreferences.TRACK_ACCOUNTS] = active } } },
                                                onDaily = { enabled ->
                                                    work {
                                                        preferences.update { this[AppPreferences.DAILY] = enabled }
                                                        if (enabled && Build.VERSION.SDK_INT >= 33 && !LocalReminders.canNotify(context)) {
                                                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                        }
                                                    }
                                                },
                                                onCredit = { enabled ->
                                                    work {
                                                        preferences.update { this[AppPreferences.CREDIT] = enabled }
                                                        if (enabled && Build.VERSION.SDK_INT >= 33 && !LocalReminders.canNotify(context)) {
                                                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                        }
                                                    }
                                                },
                                                reminderHelp = {
                                                    Muted(tr("允许通知后，可在红米系统设置中授予精确闹钟权限。普通提醒可能受系统省电影响。",
                                                        "After allowing notifications, you can allow exact alarms in Redmi system settings. Battery saver can delay other reminders."))
                                                    SubtleOutlinedButton(onClick = { LocalReminders.requestExactAlarmSettings(context) }) { Text(tr("打开精确闹钟设置", "Open Exact Alarm Settings")) }
                                                },
                                                onHelp = { help = true },
                                                onCurrency = { currencyLedgerId = pageBook.ledger.id },
                                                onCategories = { manageCategories = true },
                                                onRules = { manageRules = true },
                                                onChanged = {}
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        ThemeAtmosphere(Modifier.matchParentSize(), foreground = true)
                    }
                    SaveFeedback(success, Modifier.align(Alignment.TopCenter)
                        .windowInsetsPadding(horizontalInsets).padding(top = padding.calculateTopPadding() + 4.dp))
                    }
                }
                FloatingNavigation(
                    Modifier.align(Alignment.BottomCenter).windowInsetsPadding(horizontalInsets),
                    tab, { tab = it }, assetLabel, dark, settings.fabSeasonalCrown, openAdd, { fabBounds = it }
                )
                SnackbarHost(
                    snackbar,
                    Modifier.align(Alignment.BottomCenter).windowInsetsPadding(horizontalInsets)
                        .navigationBarsPadding().padding(bottom = NavigationSnackbarClearance)
                )
                if (spotlight) {
                    Spotlight(fabBounds, openAdd, onSkip = { spotlight = false; chooseAfterPractice = true })
                }
            }
        }

        if (help) HelpDrawer(
            onClose = { help = false },
            onReplay = { help = false; replay = true; onboardingStep = 1; tab = Tab.LEDGER },
            sandbox = demo,
            onSwitch = {
                help = false
                work {
                    selectedId = if (demo) lastPersonalId else repository.seedDemo()
                    tab = Tab.LEDGER
                }
            },
            clearDemo = { help = false; work { repository.clearDemo(); selectedId = lastPersonalId } }
        )
        if (chooseAfterPractice) {
            var finishing by remember { mutableStateOf(false) }
            fun finish(keep: Boolean) {
                if (finishing) return
                finishing = true
                scope.launch {
                    try {
                        if (!keep && !replay) repository.clearDemo()
                        if (!settings.onboarded) preferences.update {
                            this[AppPreferences.TRACK_ACCOUNTS] = stagedAccountTracking
                            this[AppPreferences.ONBOARDED] = true
                        }
                        selectedId = if (keep) LedgerRepository.DEMO_LEDGER_ID else lastPersonalId
                        replay = false
                        chooseAfterPractice = false
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (failure: Exception) { message(strings.text(friendlyError(failure))) }
                    finally { finishing = false }
                }
            }
            Sheet(tr("开始使用有余记账", "Get Started with MoreMoney"), onDismiss = {}) {
                Text(tr("示例和试记记录保存在演示沙盒。可以体验预算和图表，也可以从空账本开始。",
                    "Your practice entry and examples are in the demo sandbox. Explore budgets and charts, or start with an empty ledger."))
                SubtleButton(onClick = { finish(true) }, enabled = !finishing, modifier = Modifier.fillMaxWidth()) { Text(tr("保留示例数据并浏览沙盒", "Keep Examples and Explore")) }
                SubtleOutlinedButton(onClick = { finish(false) }, enabled = !finishing, modifier = Modifier.fillMaxWidth()) {
                    Text(if (replay) tr("返回日常账本", "Return to Daily Ledger") else tr("开启空账本", "Start an Empty Ledger"))
                }
            }
        }
        if (switchBooks && book != null) Sheet(tr("切换账本", "Switch Ledger"), onDismiss = { switchBooks = false }) {
            val displayNames = remember(books, strings) { ledgerDisplayNames(books, strings::ledgerName) }
            books.forEachIndexed { index, snapshot ->
                if (index > 0) ActionDivider()
                ActionRow(
                    Icons.AutoMirrored.Outlined.ReceiptLong, displayNames.getValue(snapshot.ledger.id),
                    subtitle = ledgerSubtitle(snapshot),
                    trailingText = if (snapshot.ledger.id == book.ledger.id) "✓" else null
                ) { selectedId = snapshot.ledger.id; switchBooks = false }
            }
            SubtleTonalButton(onClick = { switchBooks = false; addBook = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("+ 新建个人账本", "+ New Personal Ledger"))
            }
            ActionRow(Icons.Outlined.Settings, tr("管理账本", "Manage Ledgers")) { switchBooks = false; manageBooks = true }
        }
        if (manageBooks) LedgerManager(
            books, selectedId, onClose = { manageBooks = false },
            onCurrency = { currencyLedgerId = it.id },
            onRename = { ledger, name ->
                repository.renamePersonalLedger(ledger.id, name)
                flash(strings.choose("账本已重命名", "Ledger renamed"))
            }
        ) { ledger ->
            offline.deletePersonalLedger(ledger.id)
            if (selectedId == ledger.id) selectedId = LedgerRepository.DEFAULT_LEDGER_ID
            if (lastPersonalId == ledger.id) lastPersonalId = LedgerRepository.DEFAULT_LEDGER_ID
            if (editSession.ledgerId == ledger.id) editSession.close()
            if (selectedEntry?.ledgerId == ledger.id) selectedEntry = null
            manageBooks = false
            val displayName = strings.ledgerName(ledger)
            flash(strings.choose("已删除「$displayName」", "Deleted “$displayName”"))
        }
        books.firstOrNull { it.ledger.id == currencyLedgerId }?.ledger?.let { ledger ->
            LedgerCurrencyDialog(ledger.currencySymbol, onClose = { currencyLedgerId = null }) { symbol ->
                repository.updateLedgerCurrency(ledger.id, symbol)
                flash(strings.choose("账本货币已更新", "Ledger currency updated"))
            }
        }
        if (addBook) {
            var name by remember { mutableStateOf("") }
            var currencySymbol by rememberSaveable { mutableStateOf(currentCurrencySymbol) }
            var chooseCurrency by rememberSaveable { mutableStateOf(false) }
            val nameError = ledgerNameError(name, books)
            FormDialog(
                title = tr("新建账本", "New Ledger"),
                onClose = { addBook = false },
                onSubmit = { selectedId = repository.createLedger(name, trackAccounts, currencySymbol = currencySymbol) },
                submitEnabled = nameError == null
            ) {
                OutlinedTextField(
                    name, { name = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("名称，例如旅行", "Name, e.g. Travel")) }, singleLine = true,
                    isError = name.isNotEmpty() && nameError != null,
                    supportingText = { Text(nameError ?: "${name.trim().length} / $MAX_LEDGER_NAME_LENGTH") }
                )
                SubtleOutlinedButton(onClick = { chooseCurrency = true }) {
                    Text(ledgerCurrencyLabel(currencySymbol))
                }
                listOf(tr("旅行账本", "Travel Ledger"), tr("装修账本", "Renovation Ledger"), tr("人情账本", "Gifts Ledger")).forEach { suggestion ->
                    if (books.none { it.ledger.name.trim() == suggestion }) SubtleOutlinedButton(onClick = { name = suggestion }) { Text(suggestion) }
                }
            }
            if (chooseCurrency) LedgerCurrencyDialog(currencySymbol, onClose = { chooseCurrency = false }) {
                currencySymbol = it
            }
        }
        if (manageCategories && book != null) CategoryManager(book, repository, { manageCategories = false }, ::message)
        if (manageTags && book != null) TagManager(book, repository) { manageTags = false }
        if (manageRules && book != null) RulesManager(book, repository, { manageRules = false }, ::message)
        selectedEntry?.let { entry ->
            val owner = books.firstOrNull { it.ledger.id == entry.ledgerId }
            Sheet(tr("账单详情", "Entry Details"), onDismiss = { selectedEntry = null }) {
                if (owner != null) CompositionLocalProvider(LocalCurrencySymbol provides normalizeCurrencySymbol(owner.ledger.currencySymbol)) {
                    EntrySummary(owner, entry)
                }
                if (entry.receiptFile != null && !settings.hidden) {
                    ActionRow(Icons.Rounded.Image, tr("查看小票", "View Receipt")) { receiptPreview = entry.receiptFile }
                    ActionDivider()
                }
                if (entry.type != EntryType.ADJUSTMENT) {
                    ActionRow(Icons.Rounded.Edit, tr("编辑账单", "Edit Entry")) { selectedEntry = null; editSession.open(entry.ledgerId, EntryEditor(entry)) }
                    ActionDivider()
                    ActionRow(Icons.Rounded.ContentCopy, tr("复制一笔", "Duplicate Entry")) { selectedEntry = null; editSession.open(entry.ledgerId, EntryEditor(entry, copy = true)) }
                    ActionDivider()
                }
                if (entry.type == EntryType.EXPENSE) {
                    ActionRow(Icons.Rounded.Replay, tr("关联退款 / 报销", "Link Refund / Reimbursement")) { selectedEntry = null; editSession.open(entry.ledgerId, EntryEditor(entry, refund = true)) }
                    ActionDivider()
                }
                ActionRow(Icons.Rounded.DeleteOutline, tr("删除账单", "Delete Entry"), tint = MaterialTheme.colorScheme.error) {
                    selectedEntry = null
                    work {
                        offline.withRetainedReceipt(entry.receiptFile) {
                            val deleted = repository.deleteEntry(entry.ledgerId, entry.id)
                            snackbarQueue.withLock {
                                val response = withTimeoutOrNull(5_000) {
                                    snackbar.showSnackbar(
                                        strings.choose("已删除账单", "Entry deleted"), strings.choose("撤销", "Undo"),
                                        withDismissAction = true, duration = SnackbarDuration.Indefinite
                                    )
                                }
                                if (response == SnackbarResult.ActionPerformed) repository.undoDelete(deleted)
                            }
                        }
                    }
                }
            }
        }
        receiptPreview?.let { name -> ReceiptPreview(offline, name) { receiptPreview = null } }
        val request = editor
        val editBook = books.firstOrNull { it.ledger.id == editSession.ledgerId }
        if (request != null && editBook != null) key(editBook.ledger.id, request) {
            CompositionLocalProvider(LocalCurrencySymbol provides normalizeCurrencySymbol(editBook.ledger.currencySymbol)) {
                QuickEntry(
                    editBook, request, editSession.draftFor(editBook, settings.lastAccount, offline::abandonReceipt), settings.haptics, offline,
                    createCategory = repository::saveCategory,
                    onDismiss = {
                        editSession.close()
                        if (request.practice) spotlight = true
                    },
                    save = { entry, entryTags ->
                        offline.withRetainedReceipt(entry.receiptFile) {
                            repository.saveEntry(entry, entryTags)
                            offline.commitReceipt(entry.receiptFile)
                        }
                        if (!editBook.ledger.isDemo && trackAccounts) work { preferences.update { this[AppPreferences.LAST_ACCOUNT] = entry.accountId } }
                    },
                    saveRule = { rule -> repository.saveRecurringRule(rule); work { repository.processRecurring() } },
                    onSaved = { again, rule ->
                        if (!again) editSession.close()
                        if (request.practice) chooseAfterPractice = true
                        flash(if (rule) strings.choose("已保存周期规则", "Recurring rule saved") else strings.choose("已入账", "Entry saved"))
                    }
                )
            }
        }
    }
}

@Composable
private fun LedgerPageTransition(target: LedgerPage, page: @Composable (LedgerPage, Boolean) -> Unit) {
    val motion = LocalUiMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slide = with(LocalDensity.current) { 36.dp.roundToPx() }
    val pageSpring = spring<IntOffset>(dampingRatio = .84f, stiffness = 380f)
    AnimatedContent(target, Modifier.fillMaxSize(), transitionSpec = {
        if (!motion) ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)
        else if (initialState.ledgerId != targetState.ledgerId) {
            ContentTransform(fadeIn(uiTween(true)) + scaleIn(uiTween(true), initialScale = .98f),
                fadeOut(uiTween(true)), sizeTransform = null)
        } else {
            val offset = motionDirection(targetState.tab.ordinal.compareTo(initialState.tab.ordinal), rtl) * slide
            ContentTransform(fadeIn(uiTween(true)) + slideInHorizontally(pageSpring) { offset },
                fadeOut(uiTween(true)) + slideOutHorizontally(pageSpring) { -offset }, sizeTransform = null)
        }
    }, label = "ledger page") { state ->
        val active = state == target
        val outgoing = if (active) Modifier else Modifier.semantics { hideFromAccessibility() }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        Box(Modifier.fillMaxSize().then(outgoing)) { page(state, active) }
    }
}

@Composable
private fun SaveFeedback(text: String, modifier: Modifier = Modifier) {
    val motion = LocalUiMotion.current
    var lastMessage by remember { mutableStateOf("") }
    SideEffect { if (text.isNotBlank()) lastMessage = text }
    val shift = with(LocalDensity.current) { 8.dp.roundToPx() }
    AnimatedVisibility(
        text.isNotBlank(), modifier.semantics { liveRegion = LiveRegionMode.Polite },
        enter = if (motion) slideInVertically(uiTween(true)) { -shift } + fadeIn(uiTween(true)) +
            scaleIn(uiTween(true), initialScale = .92f) else EnterTransition.None,
        exit = if (motion) fadeOut(uiTween(true, 150)) + slideOutVertically(uiTween(true, 150)) { -shift }
            else ExitTransition.None
    ) {
        val colors = MaterialTheme.colorScheme
        Box(Modifier.shadow(2.dp, CircleShape).background(colors.primaryContainer, CircleShape)) {
            Text("✓ ${text.ifBlank { lastMessage }}", Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun FloatingNavigation(
    modifier: Modifier, tab: Tab, onSelect: (Tab) -> Unit, assetLabel: String, dark: Boolean,
    showSeasonalCrown: Boolean, onAdd: () -> Unit, onFabPositioned: (Rect) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val plusOffset = if (showSeasonalCrown) fabPlusOffsetDp(LocalThemeStyle.current).dp else 0.dp
    val tick = rememberTick()
    val fabPress = remember { MutableInteractionSource() }
    val tabPositions = remember { mutableStateMapOf<Tab, CapsuleSlot>() }
    val slots = Tab.entries.map { tabPositions[it] }
    val gesture = remember { LiquidCapsuleGesture() }
    val indicator = rememberLiquidCapsule(slots, tab.ordinal, gesture)
    val railInset = 4.dp
    val railInsetPx = with(LocalDensity.current) { railInset.roundToPx().toFloat() }
    // The drag handler and protruding FAB share a parent, while the measured slots belong to the inset rail.
    val gestureSlots = slots.map { it?.let { slot -> CapsuleSlot(slot.left + railInsetPx, slot.right + railInsetPx) } }
    Box(
        modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = NavigationVerticalPadding)
            .liquidCapsuleDrag(gestureSlots, gesture, onTick = tick, onSelect = { index ->
                Tab.entries.getOrNull(index)?.takeIf { it != tab }?.let(onSelect)
            }),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            Modifier.fillMaxWidth(),
            shape = CircleShape,
            color = colors.surface.copy(alpha = if (dark) .86f else .88f),
            border = BorderStroke(.8.dp, if (dark) colors.outline.copy(alpha = .42f) else Color.White.copy(alpha = .85f)),
            shadowElevation = 6.dp,
        ) {
            Box(Modifier.padding(horizontal = railInset, vertical = 3.5.dp)) {
                Box(Modifier.matchParentSize().drawLiquidCapsule(indicator, colors.primaryContainer,
                    colors.primary.copy(alpha = .40f), lightShadow = !dark))
                Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                    Tab.entries.forEach { target ->
                        if (target == Tab.ASSETS) Spacer(Modifier.width(56.dp))
                        NavButton(
                            target, tab, onSelect, indicator, slots[target.ordinal],
                            Modifier.weight(1f).onPlaced { coordinates ->
                                val left = coordinates.positionInParent().x
                                tabPositions[target] = CapsuleSlot(left, left + coordinates.size.width)
                            },
                            label = assetLabel.takeIf { target == Tab.ASSETS },
                        )
                    }
                }
            }
        }
        Box(Modifier.size(NavigationFabOuterDiameter), contentAlignment = Alignment.Center) {
            Box(
                Modifier.matchParentSize()
                    .shadow(2.dp, CircleShape, clip = false)
                    .background(colors.surface, CircleShape)
                    .border(1.dp, colors.primary.copy(alpha = if (dark) .42f else .23f), CircleShape),
            )
            FloatingActionButton(
                onClick = {
                    tick()
                    onAdd()
                },
                modifier = Modifier.size(NavigationFabDiameter).onGloballyPositioned { onFabPositioned(it.boundsInRoot()) }
                    .pressScale(fabPress, .91f),
                interactionSource = fabPress,
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp, pressedElevation = 0.dp,
                    focusedElevation = 0.dp, hoveredElevation = 0.dp),
            ) { Icon(Icons.Outlined.Add, tr("记一笔", "Add Entry"), Modifier.size(27.dp).offset(y = plusOffset)) }
            if (showSeasonalCrown) FabSeasonalCrown(Modifier.matchParentSize())
        }
    }
}

@Composable
private fun NavButton(
    target: Tab, selected: Tab, onSelect: (Tab) -> Unit, indicator: LiquidCapsuleState,
    slot: CapsuleSlot?, modifier: Modifier, label: String? = null,
) {
    val title = label ?: when (target) {
        Tab.LEDGER -> tr("账本", "Ledger")
        Tab.STATS -> tr("图表", "Charts")
        Tab.ASSETS -> tr("资产", "Assets")
        Tab.SETTINGS -> tr("我的", "Settings")
    }
    val showLabels = LocalShowIconLabels.current
    val active = target == selected
    val palette = MaterialTheme.colorScheme
    val tick = rememberTick()
    val press = remember { MutableInteractionSource() }
    val coverage = if (slot?.isUsable == true) indicator.coverage(slot) else if (active) 1f else 0f
    val tint = lerp(palette.onSurfaceVariant, palette.onPrimaryContainer, coverage)
    Box(
        modifier.heightIn(min = if (showLabels) 44.dp else 39.dp).semantics { this.selected = active }
            .clickable(interactionSource = press, indication = null, role = Role.Tab) {
                if (!active) tick()
                onSelect(target)
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.5.dp),
        ) {
            Icon(
                target.icon, contentDescription = if (showLabels) null else title,
                modifier = Modifier.size(if (showLabels) 19.dp else 21.dp)
                    .pressScale(press, .96f).selectionPop(active),
                tint = tint
            )
            if (showLabels) Text(title, color = tint,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 13.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Spotlight(bounds: Rect?, onActivate: () -> Unit, onSkip: () -> Unit) {
    val ring = MaterialTheme.colorScheme.primaryContainer
    val opacity = if (LocalUiMotion.current) {
        val pulse = rememberInfiniteTransition(label = "spotlight")
        pulse.animateFloat(initialValue = .5f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "ring").value
    } else .85f
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.matchParentSize().pointerInput(bounds) {
            detectTapGestures { touch ->
                if (bounds != null && (touch - bounds.center).getDistance() <= 38.dp.toPx()) onActivate()
            }
        }) {
            drawPath(Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                if (bounds != null) addOval(Rect(center = bounds.center, radius = 37.dp.toPx()))
            }, Color.Black.copy(alpha = .64f))
            if (bounds != null) drawCircle(ring.copy(alpha = opacity), 37.dp.toPx(), bounds.center, style = Stroke(3.dp.toPx()))
        }
        InfoCard(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 100.dp),
            highlighted = true
        ) {
            SectionTitle(tr("点亮底部 ＋，试记一笔", "Tap + to Try an Entry"))
            Text(tr("用算式键盘输入 16.5 ＋ 8，体验把两笔消费记在同一条账单里。",
                "Enter 16.5 + 8 on the keypad to record two purchases as one entry."))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubtleOutlinedButton(onClick = onSkip) { Text(tr("跳过练习", "Skip Practice")) }
                SubtleTonalButton(onClick = onActivate) { Text(tr("试记一笔", "Try an Entry")) }
            }
        }
    }
}

@Composable
private fun ReceiptPreview(offline: OfflineData, name: String, onClose: () -> Unit) {
    val image by produceState<android.graphics.Bitmap?>(null, name) {
        value = offline.loadReceipt(name)
    }
    AlertDialog(onDismissRequest = onClose, title = { Text(tr("小票", "Receipt")) }, text = {
        image?.let { Image(it.asImageBitmap(), tr("所选小票", "Selected receipt"), Modifier.fillMaxWidth().heightIn(max = 460.dp), contentScale = ContentScale.Fit) }
            ?: Muted(tr("正在读取小票，或文件已不可用。", "Loading receipt… The file may be unavailable."))
    }, confirmButton = { SubtleButton(onClick = onClose) { Text(tr("关闭", "Close")) } })
}
