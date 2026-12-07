package com.moremoney.app

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moremoney.app.data.*
import com.moremoney.app.offline.OfflineData
import com.moremoney.app.platform.*
import com.moremoney.app.translation.OfflineTranslationManager
import com.moremoney.app.ui.*
import com.moremoney.app.ui.theme.LocalDarkAppearance
import com.moremoney.app.ui.theme.ThemeAtmosphere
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

    fun openAdd() {
        if (!unlocked) return
        if (spotlight && demoBook != null) {
            spotlight = false
            editSession.open(demoBook.ledger.id, EntryEditor(practice = true))
        } else if (!tutorial && book != null) editSession.open(book.ledger.id, EntryEditor())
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
        LocalTrackAccounts provides trackAccounts,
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
                                    Surface(
                                        onClick = { switchBooks = true }, shape = CircleShape,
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
                                    FilledTonalButton(onClick = { help = true }, modifier = Modifier.heightIn(min = 48.dp),
                                        contentPadding = PaddingValues(horizontal = 11.dp)) {
                                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, tr("帮助中心", "Help Center"), Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(tr("教程", "Tutorial"))
                                    }
                                } else {
                                    FilledTonalIconButton(onClick = { help = true }, modifier = Modifier.size(48.dp), shape = CircleShape) {
                                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, tr("教程与帮助", "Tutorial & Help"))
                                    }
                                }
                            }
                            if (settings.hidden && (tab == Tab.STATS || tab == Tab.ASSETS)) {
                                Surface(onClick = { setHidden(false) }, modifier = Modifier.align(Alignment.CenterHorizontally),
                                    shape = CircleShape, color = colors.secondaryContainer) {
                                    Text(tr("点此显示金额", "Show Amounts"), Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        color = colors.onSecondaryContainer, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            if (demo && !tutorial) {
                                Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), color = colors.primaryContainer, shape = RoundedCornerShape(14.dp)) {
                                    Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(tr("正在使用演示沙盒", "You're in the demo sandbox"), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                        OutlinedButton(onClick = { selectedId = lastPersonalId }) { Text(tr("退出", "Exit")) }
                                    }
                                }
                            }
                            if (success.isNotBlank()) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Surface(color = colors.primaryContainer, shape = CircleShape) {
                                    Text("✓ $success", Modifier.padding(horizontal = 14.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                ) { padding ->
                    ProgressiveBottomBlur(
                        modifier = Modifier.fillMaxSize(),
                        navigationBottom = navigationBottom,
                        mistColor = colors.surface
                    ) {
                        Box(Modifier.matchParentSize().background(colors.background))
                        ThemeAtmosphere(Modifier.matchParentSize(), foreground = false)
                        CompositionLocalProvider(LocalBottomBarScrollPadding provides (104.dp + navigationBottom)) {
                            Box(
                                Modifier.fillMaxSize().windowInsetsPadding(horizontalInsets)
                                    .padding(top = padding.calculateTopPadding())
                            ) {
                                if (book == null) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        if (initializingError.isBlank()) CircularProgressIndicator()
                                        else Text(strings.text(initializingError), color = colors.error)
                                    }
                                } else key(book.ledger.id, tab) {
                                    when (tab) {
                                        Tab.LEDGER -> LedgerScreen(
                                            book, ::openAdd, { selectedEntry = it },
                                            onBudget = { month -> navigation.openBudget(book.ledger.id, month) },
                                            toggleHidden = { setHidden(!settings.hidden) }
                                        )
                                        Tab.STATS -> StatsScreen(book) { selectedEntry = it }
                                        Tab.ASSETS -> AssetScreen(
                                            book, repository, ::message,
                                            selectedMonth = navigation.budgetMonthFor(book.ledger.id),
                                            targetMonth = navigation.budgetTargetFor(book.ledger.id),
                                            onMonthSelected = { month -> navigation.selectBudgetMonth(book.ledger.id, month) },
                                            onOpenModeSettings = { tab = Tab.SETTINGS }
                                        )
                                        Tab.SETTINGS -> SettingsScreen(
                                            settings, book, offline, setTheme,
                                            translations.progress,
                                            onAppearance = { work { preferences.update { this[AppPreferences.APPEARANCE] = it.name } } },
                                            onLanguage = { language -> work { preferences.update { this[AppPreferences.LANGUAGE] = language.name } } },
                                            onShowIconLabels = { visible -> work { preferences.update { this[AppPreferences.SHOW_ICON_LABELS] = visible } } },
                                            onColor = setColors,
                                            onMotion = { active -> work { preferences.update { this[AppPreferences.THEME_MOTION] = active } } },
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
                                                OutlinedButton(onClick = { LocalReminders.requestExactAlarmSettings(context) }) { Text(tr("打开精确闹钟设置", "Open Exact Alarm Settings")) }
                                            },
                                            onHelp = { help = true },
                                            onCategories = { manageCategories = true },
                                            onRules = { manageRules = true },
                                            onChanged = {}
                                        )
                                    }
                                }
                            }
                        }
                        ThemeAtmosphere(Modifier.matchParentSize(), foreground = true)
                    }
                }
                FloatingNavigation(
                    Modifier.align(Alignment.BottomCenter).windowInsetsPadding(horizontalInsets),
                    tab, { tab = it }, assetLabel, dark, ::openAdd, { fabBounds = it }
                )
                SnackbarHost(
                    snackbar,
                    Modifier.align(Alignment.BottomCenter).windowInsetsPadding(horizontalInsets)
                        .navigationBarsPadding().padding(bottom = 80.dp)
                )
                if (spotlight) {
                    Spotlight(fabBounds, ::openAdd, onSkip = { spotlight = false; chooseAfterPractice = true })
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
                Button(onClick = { finish(true) }, enabled = !finishing, modifier = Modifier.fillMaxWidth()) { Text(tr("保留示例数据并浏览沙盒", "Keep Examples and Explore")) }
                OutlinedButton(onClick = { finish(false) }, enabled = !finishing, modifier = Modifier.fillMaxWidth()) {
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
            FilledTonalButton(onClick = { switchBooks = false; addBook = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("+ 新建个人账本", "+ New Personal Ledger"))
            }
            ActionRow(Icons.Outlined.Settings, tr("管理账本", "Manage Ledgers")) { switchBooks = false; manageBooks = true }
        }
        if (manageBooks) LedgerManager(
            books, selectedId, onClose = { manageBooks = false },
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
        if (addBook) {
            var name by remember { mutableStateOf("") }
            val nameError = ledgerNameError(name, books)
            FormDialog(
                title = tr("新建账本", "New Ledger"),
                onClose = { addBook = false },
                onSubmit = { selectedId = repository.createLedger(name, trackAccounts) },
                submitEnabled = nameError == null
            ) {
                OutlinedTextField(
                    name, { name = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("名称，例如旅行", "Name, e.g. Travel")) }, singleLine = true,
                    isError = name.isNotEmpty() && nameError != null,
                    supportingText = { Text(nameError ?: "${name.trim().length} / $MAX_LEDGER_NAME_LENGTH") }
                )
                listOf(tr("旅行账本", "Travel Ledger"), tr("装修账本", "Renovation Ledger"), tr("人情账本", "Gifts Ledger")).forEach { suggestion ->
                    if (books.none { it.ledger.name.trim() == suggestion }) OutlinedButton(onClick = { name = suggestion }) { Text(suggestion) }
                }
            }
        }
        if (manageCategories && book != null) CategoryManager(book, repository, { manageCategories = false }, ::message)
        if (manageTags && book != null) TagManager(book, repository) { manageTags = false }
        if (manageRules && book != null) RulesManager(book, repository, { manageRules = false }, ::message)
        selectedEntry?.let { entry ->
            val owner = books.firstOrNull { it.ledger.id == entry.ledgerId }
            Sheet(tr("账单详情", "Entry Details"), onDismiss = { selectedEntry = null }) {
                if (owner != null) EntrySummary(owner, entry)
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

@Composable
private fun FloatingNavigation(
    modifier: Modifier, tab: Tab, onSelect: (Tab) -> Unit, assetLabel: String, dark: Boolean,
    onAdd: () -> Unit, onFabPositioned: (Rect) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
        shape = CircleShape,
        color = colors.surface.copy(alpha = if (dark) .86f else .88f),
        border = BorderStroke(.8.dp, if (dark) colors.outline.copy(alpha = .42f) else Color.White.copy(alpha = .85f)),
        shadowElevation = 6.dp
    ) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            NavButton(Tab.LEDGER, tab, onSelect, Modifier.weight(1f))
            NavButton(Tab.STATS, tab, onSelect, Modifier.weight(1f))
            Surface(
                shape = CircleShape, color = colors.primaryContainer,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = .45f))
            ) {
                FloatingActionButton(
                    onClick = onAdd,
                    modifier = Modifier.padding(4.dp).size(51.dp)
                        .onGloballyPositioned { onFabPositioned(it.boundsInRoot()) },
                    containerColor = colors.primary, contentColor = colors.onPrimary, shape = CircleShape
                ) { Icon(Icons.Outlined.Add, tr("记一笔", "Add Entry"), Modifier.size(29.dp)) }
            }
            NavButton(Tab.ASSETS, tab, onSelect, Modifier.weight(1f), label = assetLabel)
            NavButton(Tab.SETTINGS, tab, onSelect, Modifier.weight(1f))
        }
    }
}

@Composable
private fun NavButton(target: Tab, selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier, label: String? = null) {
    val title = label ?: when (target) {
        Tab.LEDGER -> tr("账本", "Ledger")
        Tab.STATS -> tr("图表", "Charts")
        Tab.ASSETS -> tr("资产", "Assets")
        Tab.SETTINGS -> tr("我的", "Settings")
    }
    val showLabels = LocalShowIconLabels.current
    Surface(onClick = { onSelect(target) }, modifier = modifier, color = Color.Transparent, shape = CircleShape) {
        val active = target == selected
        val palette = MaterialTheme.colorScheme
        Column(
            Modifier.heightIn(min = if (showLabels) 52.dp else 48.dp).padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (showLabels) Arrangement.spacedBy(2.dp) else Arrangement.Center
        ) {
            Surface(color = if (active) palette.primaryContainer else Color.Transparent, shape = CircleShape) {
                Icon(
                    target.icon, contentDescription = if (showLabels) null else title,
                    modifier = if (showLabels) Modifier.padding(horizontal = 9.dp, vertical = 3.dp).size(20.dp)
                        else Modifier.padding(horizontal = 14.dp, vertical = 7.dp).size(22.dp),
                    tint = if (active) palette.primary else palette.onSurfaceVariant
                )
            }
            if (showLabels) Text(title, color = if (active) palette.primary else palette.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Spotlight(bounds: Rect?, onActivate: () -> Unit, onSkip: () -> Unit) {
    val ring = MaterialTheme.colorScheme.primaryContainer
    val pulse = rememberInfiniteTransition(label = "spotlight")
    val opacity by pulse.animateFloat(
        initialValue = .5f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "ring"
    )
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
                OutlinedButton(onClick = onSkip) { Text(tr("跳过练习", "Skip Practice")) }
                FilledTonalButton(onClick = onActivate) { Text(tr("试记一笔", "Try an Entry")) }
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
    }, confirmButton = { Button(onClick = onClose) { Text(tr("关闭", "Close")) } })
}
