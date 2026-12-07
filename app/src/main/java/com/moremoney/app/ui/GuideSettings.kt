package com.moremoney.app.ui

import androidx.compose.animation.animateColorAsState
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moremoney.app.AppSettings
import com.moremoney.app.Appearance
import com.moremoney.app.AppLanguage
import com.moremoney.app.data.*
import com.moremoney.app.domain.Money
import com.moremoney.app.offline.OfflineData
import com.moremoney.app.offline.OfflineSettings
import com.moremoney.app.translation.OfflineTranslationManager
import com.moremoney.app.ui.theme.AppThemeStyle
import com.moremoney.app.ui.theme.ThemeBadge
import com.moremoney.app.ui.theme.themePreview
import kotlinx.coroutines.launch

@Composable
fun Welcome(
    step: Int,
    settings: AppSettings,
    replay: Boolean,
    stagedAccountTracking: Boolean,
    onTheme: (AppThemeStyle) -> Unit,
    onColor: (Boolean) -> Unit,
    onBack: () -> Unit,
    onNext: (Boolean, List<InitialAccount>) -> Unit
) {
    val strings = LocalAppStrings.current
    val starterAccounts = LedgerRepository.standardAccounts
    var tracking by rememberSaveable { mutableStateOf(if (replay) settings.trackAccounts else stagedAccountTracking) }
    var checked by rememberSaveable { mutableStateOf(arrayListOf(true, true, true, true)) }
    var balances by remember { mutableStateOf(arrayListOf("", "", "", "")) }
    val error = balances.indices.any { checked[it] && balances[it].isNotBlank() && Money.parse(balances[it]) == null }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(strings.choose("欢迎使用有余记账", "Welcome to MoreMoney"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        if (step == 1) {
            InfoCard(highlighted = true) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
                    border = cardBorder()) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, Modifier.padding(12.dp).size(25.dp),
                        tint = MaterialTheme.colorScheme.primary)
                }
                SectionTitle(strings.choose("账单只留在本机", "Your Ledger Stays on This Phone"))
                Text(strings.choose("0 网络权限 · 0 账号注册 · 本机私有存储", "Offline · No Account · Private Storage"))
                Text(strings.choose("导入、统计和备份在手机上完成。添加小票时，由你通过系统选择器指定一张图片。", "Imports, charts, and backups run on this phone. To attach a receipt, choose an image in the system picker."))
            }
            InfoCard {
                SectionTitle(strings.choose("从一笔账开始", "Start with One Entry"))
                Text(strings.choose("先选外观和记账方式，再用算式键盘练习记一笔。", "Choose a theme and bookkeeping mode, then try the calculator keypad."))
            }
        } else {
            SectionTitle(strings.choose("外观与记账方式", "Appearance and Bookkeeping"))
            ThemeOptions(settings, onTheme)
            SettingSwitch(strings.choose("红收绿支", "Red Income, Green Expenses"), strings.choose("关闭时使用红支绿收", "When off, use red for expenses and green for income."), settings.redAsIncome, onColor)
            if (!replay) {
                SectionTitle(strings.choose("选择记账方式", "Choose Bookkeeping Mode"))
                ModeChoice(
                    title = strings.choose("极简纯收支模式", "Cash Flow Mode"),
                    summary = strings.choose("只记花了多少、赚了多少。卡间互转、银行卡转零钱通不用记，也不用填写余额。", "Track what you spend and earn. Transfers between your accounts and opening balances are optional."),
                    selected = !tracking,
                    onClick = { tracking = false }
                )
                ModeChoice(
                    title = strings.choose("资产与余额模式", "Assets and Balances Mode"),
                    summary = strings.choose("追踪微信、支付宝、银行卡余额和信用卡负债。卡间转账可记在账本里，余额对不上时可平账。", "Track wallet balances, bank accounts and credit card debt. Record transfers and reconcile balances as needed."),
                    selected = tracking,
                    onClick = { tracking = true }
                )
            }
            if (!replay && tracking) InfoCard {
                SectionTitle(strings.choose("初始账户", "Starting Accounts"))
                Muted(strings.choose("初始余额可以留空，默认为 0。之后可在资产页修改或平账。", "Leave the opening balance blank to start at zero. Edit or reconcile it later under Assets."))
                starterAccounts.forEachIndexed { index, preset ->
                    val interaction = remember { MutableInteractionSource() }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked[index], { checked = ArrayList(checked).apply { set(index, it) } },
                            modifier = Modifier.pressScale(interaction), interactionSource = interaction
                        )
                        Text(strings.text(preset.name), modifier = Modifier.weight(1f))
                        if (checked[index]) OutlinedTextField(
                            balances[index], { balances = ArrayList(balances).apply { set(index, it.take(16)) } },
                            modifier = Modifier.weight(1.25f),
                            label = { Text(strings.choose("初始余额（元）", "Opening Balance (¥)")) },
                            singleLine = true,
                            isError = balances[index].isNotBlank() && Money.parse(balances[index]) == null
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step == 2 || replay) SubtleOutlinedButton(onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (step == 1) strings.choose("返回账本", "Back to Ledger") else strings.choose("返回", "Back"))
            }
            SubtleButton(
                onClick = {
                    val setup = if (step == 2 && tracking && !replay) starterAccounts.mapIndexedNotNull { index, account ->
                        account.copy(initialBalanceCents = Money.parse(balances[index]) ?: 0L).takeIf { checked[index] }
                    } else emptyList()
                    onNext(tracking, setup)
                },
                enabled = step == 1 || replay || !tracking || (!error && checked.any { it }),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text(if (step == 1) strings.choose("下一步 · 选择外观", "Next: Choose Appearance") else strings.choose("下一步 · 互动试记", "Next: Try an Entry")) }
        }
    }
}

@Composable
private fun ModeChoice(title: String, summary: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier.fillMaxWidth().pressScale(interaction, .96f),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else cardBorder(),
        shadowElevation = if (selected) 0.dp else 1.5.dp
    ) {
        Row(Modifier.selectable(
            selected, interactionSource = interaction, indication = null, role = Role.RadioButton, onClick = onClick
        ).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected, onClick = null)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle(title)
                Text(summary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun HelpDrawer(onClose: () -> Unit, onReplay: () -> Unit, sandbox: Boolean, onSwitch: () -> Unit, clearDemo: () -> Unit) {
    val strings = LocalAppStrings.current
    var topic by remember { mutableStateOf<String?>(null) }
    var clear by remember { mutableStateOf(false) }
    Sheet(strings.choose("帮助中心", "Help Center"), onClose) {
        val articles = linkedMapOf(
            strings.choose("如何给账本改名？", "How do I rename a ledger?") to strings.choose("点首页左上角的账本名称，进入「管理账本」。在自己新建的个人账本旁点「重命名」，输入新名称后点「保存」。原来的流水和预算都会保留。默认「日常账本」和演示沙盒的名称固定。", "Tap the ledger name at the top left, then Manage Ledgers. Tap Rename next to a personal ledger, enter the new name, then tap Save. Entries and budgets stay with the ledger. Daily Ledger and Demo Sandbox have fixed names."),
            strings.choose("如何删除自己新建的账本？", "How do I delete a personal ledger?") to strings.choose("点首页左上角的账本名称，进入「管理账本」。找到要删除的个人账本，点「删除」，核对账本名称和流水笔数，确认后该账本和其中全部流水会一起删除。默认日常账本和其他账本会保留。", "Tap the ledger name at the top left, then Manage Ledgers. Tap Delete next to the personal ledger and verify the name and entry count before confirming. This deletes the ledger and its entries. Daily Ledger and your other ledgers remain available."),
            strings.choose("为什么默认不用填银行卡余额？钱在卡和零钱通之间互转要记吗？", "Do I need opening balances or transfers?") to strings.choose("极简纯收支只看真正花掉和赚到的钱。把 100 元从自己的银行卡转到零钱通，钱还在自己手里，可以跳过。如果还想知道各个账户各剩多少钱，可以在「我的」开启「追踪账户与余额」，再用转账、平账维护余额。切换模式会保留原有流水。", "Cash Flow tracks actual spending and income. Moving ¥100 between your own accounts is optional. To track individual balances, enable Track Accounts & Balances in Settings and record transfers or adjustments. Switching modes keeps existing entries."),
            strings.choose("算式记账与手势", "Calculator and Gestures") to strings.choose("点击底部 ＋，选分类，用键盘输入 16.5＋8，实时显示 ¥24.50。点完成即可保存。左滑账单可复制、退款或删除，删除后 5 秒内可撤销。", "Tap + at the bottom, pick a category and enter 16.5 + 8 to see ¥24.50. Tap Done to save. Swipe left on an entry to copy, refund, or delete it. You can undo a deletion for five seconds."),
            strings.choose("微信 / 支付宝账单导入", "Import WeChat Pay or Alipay") to strings.choose("先在微信钱包或支付宝账单页申请账单文件，下载并解压到手机。进入「我的 → 离线数据」，用系统文件选择器打开 CSV 或 XLSX。极简模式自动入账，资产模式可以选择账户。重复记录会过滤。", "Request a statement in WeChat Pay or Alipay, download and extract it on your phone. Open Settings → Offline Data and select a CSV or XLSX with the file picker. Cash Flow imports automatically. In Assets mode, you can choose an account. Duplicates are skipped."),
            strings.choose("红米小组件与快捷磁贴", "Redmi Widgets and Quick Settings Tile") to strings.choose("桌面双指捏合，打开「小部件 → 安卓小组件」，找到有余记账。2×2「今日速记」显示笔数，4×2「预算流水」可显示日常账本的额度和最近三笔。在「我的 → 生物识别与防窥」开启桌面小部件金额；开启本地隐私锁或隐藏金额时，桌面继续遮住金额。打开控制中心编辑磁贴，把「有余速记」移到常用区。点击任一入口可以打开记账面板。", "Pinch the Redmi home screen and find MoreMoney under Widgets → Android Widgets. The 2×2 Quick Entry widget shows today's count. The 4×2 Budget and Entries widget shows the Daily Ledger budget and last three entries. Enable amounts in Settings → Biometrics & Privacy. The privacy lock or Hide Amounts keeps them concealed. In Control Center, edit tiles to add MoreMoney Quick Entry. Tap either shortcut to add an entry."),
            strings.choose("金额、主题与自定义分类", "Amounts, Themes, and Custom Categories") to strings.choose("在首页「本月结余」旁轻点「••• 隐藏」。在图表或预算页轻点「点此显示金额」即可恢复。到「我的 → 外观与触感」选择静态或动态和分类配色。记账时轻点「+ 自定义」或「+ 子分类」，可选图标和颜色；点「# 标签」可以添加标签。", "Tap ••• Hide next to Monthly Balance. Tap Show Amounts in Charts or Budget to reveal them. In Settings → Appearance & Haptics, choose static or animated artwork and category colors. While adding an entry, tap + Custom or + Subcategory to choose an icon and color. Tap # Tags to add tags."),
            strings.choose("平账与退款冲抵", "Adjustments and Refunds") to strings.choose("微信零钱账面 ¥112，实际 ¥100，平账会生成 −¥12 的调整。网购 ¥100 后退回 ¥60，关联原单后该类净支出为 ¥40。", "If WeChat Pay shows ¥112 in your ledger and the actual balance is ¥100, reconciliation creates a −¥12 adjustment. Linking a ¥60 refund to a ¥100 purchase leaves ¥40 of net spending."),
            strings.choose("加密备份与恢复", "Encrypted Backup and Restore") to strings.choose("到「我的 → 离线数据」生成 .mmbak，记住你输入的口令。恢复会用备份数据替换对应范围的账本。请通过系统文件选择器选取本地文件。", "Create an .mmbak file under Settings → Offline Data and keep the password. Restoring replaces the corresponding ledgers. Choose the local file with the system picker.")
        )
        articles.forEach { (title, body) ->
            val expanded = topic == title
            val interaction = remember { MutableInteractionSource() }
            Surface(
                onClick = { topic = if (expanded) null else title }, modifier = Modifier.fillMaxWidth().pressScale(interaction, .96f),
                interactionSource = interaction,
                shape = RoundedCornerShape(14.dp), border = cardBorder(),
                color = if (expanded) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .48f)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            if (expanded) strings.choose("收起说明", "Collapse Article") else strings.choose("展开说明", "Expand Article"))
                    }
                    if (expanded) {
                        val steps = when (title) {
                            strings.choose("算式记账与手势", "Calculator and Gestures") -> listOf("＋", "16.5 ＋ 8", "¥24.50")
                            strings.choose("微信 / 支付宝账单导入", "Import WeChat Pay or Alipay") -> listOf(strings.choose("下载账单", "Download Statement"), strings.choose("选择文件", "Choose File"), strings.choose("确认入账", "Confirm Import"))
                            strings.choose("红米小组件与快捷磁贴", "Redmi Widgets and Quick Settings Tile") -> listOf(strings.choose("桌面小部件", "Home Widgets"), strings.choose("有余记账", "MoreMoney"), strings.choose("记一笔", "Add Entry"))
                            else -> emptyList()
                        }
                        if (steps.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            steps.forEach { label ->
                                Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface) {
                                    Text(label, Modifier.padding(7.dp), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"))
                                }
                            }
                        }
                        Text(body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        SubtleButton(onReplay, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(strings.choose("重新播放新手引导", "Replay Tutorial")) }
        SubtleOutlinedButton(onSwitch, Modifier.fillMaxWidth()) { Text(if (sandbox) strings.choose("退出演示沙盒", "Leave Demo Sandbox") else strings.choose("进入演示沙盒", "Open Demo Sandbox")) }
        if (sandbox) SubtleOutlinedButton(onClick = { clear = true }) { Text(strings.choose("清除示例账本", "Clear Demo Ledger"), color = MaterialTheme.colorScheme.error) }
    }
    if (clear) AlertDialog(
        onDismissRequest = { clear = false },
        title = { Text(strings.choose("清除示例账本？", "Clear Demo Ledger?")) },
        text = { Text(strings.choose("将删除演示沙盒内的练习记录和设置。", "This removes practice entries and settings from Demo Sandbox.")) },
        confirmButton = { SubtleButton(onClick = { clear = false; clearDemo() }) { Text(strings.choose("清除", "Clear")) } },
        dismissButton = { SubtleOutlinedButton(onClick = { clear = false }) { Text(strings.choose("取消", "Cancel")) } }
    )
}

@Composable
fun ThemeOptions(settings: AppSettings, onTheme: (AppThemeStyle) -> Unit) {
    val strings = LocalAppStrings.current
    val motion = LocalUiMotion.current
    val tick = rememberTick()
    val dark = when (settings.appearance) {
        Appearance.SYSTEM -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
    val colors = MaterialTheme.colorScheme
    AppThemeStyle.entries.chunked(2).forEach { options ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { theme ->
                val selected = settings.theme == theme
                val preview = themePreview(theme, dark)
                val interaction = remember { MutableInteractionSource() }
                val color by animateColorAsState(
                    if (selected) colors.primaryContainer.copy(alpha = .46f) else colors.surfaceVariant.copy(alpha = .60f),
                    uiTween(motion, 150), label = "theme card fill"
                )
                val borderColor by animateColorAsState(
                    if (selected) colors.primary else colors.outline.copy(alpha = .6f),
                    uiTween(motion, 150), label = "theme card border"
                )
                Surface(
                    Modifier.weight(1f).pressScale(interaction, .96f), shape = RoundedCornerShape(16.dp), color = color,
                    border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor)
                ) {
                    Box(Modifier.selectable(selected, interactionSource = interaction, indication = null, role = Role.RadioButton) {
                        if (!selected) tick()
                        onTheme(theme)
                    }) {
                        Row(Modifier.heightIn(min = 66.dp).padding(start = 9.dp, top = 9.dp, bottom = 9.dp, end = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(Modifier.size(31.dp).selectionPop(selected), color = preview.background, shape = CircleShape,
                                border = BorderStroke(1.dp, colors.outline.copy(alpha = .65f))) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (theme == AppThemeStyle.DYNAMIC_WALLPAPER)
                                        Surface(Modifier.size(15.dp), color = preview.primary, shape = CircleShape) {}
                                    else ThemeBadge(Modifier.size(20.dp), tint = preview.primary, style = theme)
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(strings.text(theme.displayName), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(strings.text(theme.subtitle), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            if (options.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun SettingsScreen(
    settings: AppSettings,
    book: BookData,
    offline: OfflineData,
    onTheme: (AppThemeStyle) -> Unit,
    translations: OfflineTranslationManager,
    onAppearance: (Appearance) -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onShowIconLabels: (Boolean) -> Unit,
    onMotion: (Boolean) -> Unit,
    onFabSeasonalCrown: (Boolean) -> Unit,
    onCategoryColors: (CategoryColorMode) -> Unit,
    onHidden: (Boolean) -> Unit,
    onColor: (Boolean) -> Unit,
    onHaptics: (Boolean) -> Unit,
    onLock: (Boolean) -> Unit,
    onProtection: (Boolean) -> Unit,
    onWidget: (Boolean) -> Unit,
    onTrackAccounts: (Boolean) -> Unit,
    onDaily: (Boolean) -> Unit,
    onCredit: (Boolean) -> Unit,
    reminderHelp: @Composable () -> Unit,
    onHelp: () -> Unit,
    onCurrency: () -> Unit,
    onCategories: () -> Unit,
    onTags: () -> Unit,
    onRules: () -> Unit,
    onChanged: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = LocalBottomBarScrollPadding.current),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InfoCard(highlighted = true) {
            SectionTitle(tr("本机隐私", "On-Device Privacy"))
            Text(tr("零网络权限 · 免登录 · 私有存储", "Offline · No account · Private storage"))
            Muted(tr("加密备份由你选择保存位置。", "You choose where to save encrypted backups."))
        }
        InfoCard {
            SectionTitle(tr("记账模式", "Tracking Mode"))
            SettingSwitch(
                tr("追踪账户与余额", "Track Accounts and Balances"),
                tr("开启后可查看各账户余额和净资产，并使用转账与平账。关闭后专注纯收支，历史账单会保留。",
                    "Turn on to view account balances and net assets, record transfers, and reconcile accounts. Income, expenses, and existing entries remain available in either mode."),
                settings.trackAccounts, onTrackAccounts
            )
        }
        InfoCard {
            SectionTitle(tr("外观与触感", "Appearance and Haptics"))
            ThemeOptions(settings, onTheme)
            SectionTitle(tr("氛围效果", "Theme Effects"))
            SegmentedChoices(settings.themeMotion, listOf(true, false), { if (it) strings.choose("动态", "Animated") else strings.choose("静态", "Still") }, onMotion)
            if (settings.theme == AppThemeStyle.DYNAMIC_WALLPAPER) {
                Muted(tr("壁纸取色为纯净无装饰主题。", "Wallpaper Colors uses a plain theme."))
            } else {
                Muted(tr("静态保留卡片装饰和徽标。开启省电模式或关闭系统动画后，也会自动静止。",
                    "Still mode keeps card decorations and badges. Battery saver and disabled system animations also pause effects."))
            }
            SettingSwitch(
                tr("「＋」按钮季节顶饰", "Add Button Seasonal Crown"),
                tr("让底栏「＋」显示当前季节主题的装饰。", "Decorate the bottom + button with the current seasonal theme."),
                settings.fabSeasonalCrown, onFabSeasonalCrown,
            )
            SectionTitle(tr("分类配色", "Category Colors"))
            SegmentedChoices(settings.categoryColorMode, CategoryColorMode.entries, {
                strings.choose(it.label, when (it) {
                    CategoryColorMode.HARMONIZED -> "Theme"
                    CategoryColorMode.MONOCHROME -> "Monochrome"
                    CategoryColorMode.CUSTOM_MULTI -> "Multicolor"
                })
            }, onCategoryColors)
            SectionTitle(tr("界面语言", "Language"))
            SegmentedChoices(settings.language, AppLanguage.entries, {
                when (it) {
                    AppLanguage.SYSTEM -> strings.choose("跟随系统", "System")
                    AppLanguage.ZH -> "中文"
                    AppLanguage.EN -> "English"
                }
            }, onLanguage)
            TranslationStorageSettings(translations)
            SectionTitle(tr("明暗外观", "Light or Dark"))
            SegmentedChoices(settings.appearance, Appearance.entries, {
                strings.choose(it.label, when (it) {
                    Appearance.SYSTEM -> "System"
                    Appearance.LIGHT -> "Light"
                    Appearance.DARK -> "Dark"
                })
            }, onAppearance)
            if (settings.theme == AppThemeStyle.OBSIDIAN_GOLD) {
                Muted(tr("暗夜流金固定使用 OLED 纯黑深色外观。", "Midnight Gold always uses the OLED black appearance."))
            }
            SettingSwitch(
                tr("显示图标文字注释", "Show Icon Labels"),
                tr("显示底部导航和顶栏「教程」的文字标签。", "Show labels on the bottom navigation and the Tutorial button."),
                settings.showIconLabels, onShowIconLabels
            )
            SettingSwitch(tr("红收绿支", "Red Income, Green Expenses"), tr("关闭时使用红支绿收", "Turn off for green income and red expenses"), settings.redAsIncome, onColor)
            SettingSwitch(tr("按键触感", "Key Haptics"), tr("使用系统触觉反馈", "Use system haptic feedback"), settings.haptics, onHaptics,
                tickOnChange = false)
        }
        InfoCard {
            SectionTitle(tr("生物识别与防窥", "Biometrics and Privacy"))
            SettingSwitch(tr("本地隐私锁", "Privacy Lock"), tr("使用系统指纹、生物识别或设备凭据", "Use biometrics or your device screen lock"), settings.locked, onLock)
            SettingSwitch(tr("多任务防窥", "Screen Protection"), tr("保护最近任务卡片和截屏", "Protect the app in Recents and screenshots"), settings.protectedScreen, onProtection)
            SettingSwitch(tr("隐藏金额显示", "Hide Amounts"), tr("在账本、图表、预算和桌面小部件中遮住金额", "Hide amounts in ledgers, charts, budgets, and widgets"), settings.hidden, onHidden)
            SettingSwitch(tr("在桌面小部件显示金额", "Show Amounts in Widgets"), when {
                settings.locked -> tr("本地隐私锁已开启，桌面小部件始终隐藏金额。", "Privacy Lock keeps amounts hidden in widgets.")
                settings.hidden -> tr("当前金额已隐藏，关闭上方「隐藏金额显示」后才能在桌面查看。", "Turn off Hide Amounts to show amounts in widgets.")
                else -> tr("在红米桌面添加 4×2「预算流水」后可见金额。2×2「今日速记」只显示笔数。",
                    "Add the 4×2 Budget & Entries widget to see amounts. The 2×2 Quick Entry widget shows the entry count.")
            }, settings.widgetFigures, onWidget)
        }
        InfoCard {
            SectionTitle(tr("本地提醒", "Reminders"))
            SettingSwitch(tr("每日记账提醒", "Daily Entry Reminder"), tr("每天 21:00", "Every day at 9 PM"), settings.remindDaily, onDaily)
            if (settings.trackAccounts) SettingSwitch(tr("信用卡账单与还款提醒", "Credit Card Reminders"), tr("按账户设定的账单日和还款日", "Use each account's statement and due dates"), settings.remindCredit, onCredit)
            if (settings.remindDaily || settings.trackAccounts && settings.remindCredit) reminderHelp()
        }
        OfflineSettings(
            offline, book.ledger.id, book.ledger.isDemo, book.accounts, settings.trackAccounts,
            book.defaultAccountId(), onChanged = onChanged
        )
        InfoCard {
            SectionTitle(tr("账本与帮助", "Ledger and Help"))
            ActionRow(
                Icons.Outlined.AccountBalanceWallet, tr("当前账本货币", "Ledger Currency"),
                subtitle = ledgerCurrencyLabel(book.ledger.currencySymbol), onClick = onCurrency
            )
            ActionDivider()
            ActionRow(Icons.Rounded.Tune, tr("分类管理", "Manage Categories"), onClick = onCategories)
            ActionDivider()
            ActionRow(Icons.AutoMirrored.Rounded.Label, tr("标签管理", "Manage Tags"), onClick = onTags)
            ActionDivider()
            ActionRow(Icons.Rounded.Replay, tr("管理周期 / 分期规则", "Manage Recurring Entries"), onClick = onRules)
            ActionDivider()
            ActionRow(Icons.AutoMirrored.Outlined.HelpOutline, tr("教程与演示沙盒", "Tutorial and Demo Sandbox"), onClick = onHelp)
        }
    }
}

@Composable
private fun TranslationStorageSettings(translations: OfflineTranslationManager) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val usage by translations.storage.collectAsStateWithLifecycle()
    val progress by translations.progress.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirm by rememberSaveable { mutableStateOf(false) }
    var clearTranslations by rememberSaveable { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var clearFailed by remember { mutableStateOf(false) }
    val models = Formatter.formatShortFileSize(context, usage.modelBytes)
    val cache = Formatter.formatShortFileSize(context, usage.cacheBytes)
    val total = Formatter.formatShortFileSize(context, usage.modelBytes + usage.cacheBytes)
    val clearLabel = strings.choose("清理离线翻译缓存／模型", "Clear Offline Translation Data")

    Muted(strings.choose("离线翻译占用 $total · 模型 $models · 译文缓存 $cache",
        "Offline storage $total · Models $models · Cached translations $cache"))
    if (!clearing) progress?.let {
        Muted(strings.choose("正在本机离线翻译 ${it.completed}/${it.total}…", "Translating locally ${it.completed}/${it.total}…"))
    }
    SubtleOutlinedButton(
        onClick = {
            clearTranslations = false
            confirm = true
        },
        enabled = !clearing && (usage.modelBytes > 0L || usage.cacheBytes > 0L || progress != null)
    ) {
        Text(if (clearing) strings.choose("正在清理…", "Clearing…") else clearLabel)
    }
    if (clearFailed) Text(
        strings.choose("清理未完成，请重试。", "Cleanup couldn't finish. Try again."),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall
    )
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(clearLabel) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(strings.choose(
                    "将删除已解压的模型，账本原文和记账数据会保留。下次切换语言需要翻译时，模型会从安装包自动重建。",
                    "This removes the extracted models and keeps your original ledger data. The app rebuilds the models from bundled files when you switch languages and need a translation."
                ))
                val interaction = remember { MutableInteractionSource() }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(
                            clearTranslations, interactionSource = interaction, indication = null,
                            role = Role.Checkbox, onValueChange = { clearTranslations = it }
                        )
                        .pressScale(interaction, .96f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(clearTranslations, onCheckedChange = null)
                    Text(strings.choose("同时清除已缓存的译文", "Also clear cached translations"))
                }
            }
        },
        confirmButton = {
            SubtleButton(onClick = {
                val includeCache = clearTranslations
                confirm = false
                clearFailed = false
                clearing = true
                scope.launch {
                    try {
                        clearFailed = !translations.clearStorage(includeCache)
                    } finally {
                        clearing = false
                    }
                }
            }) { Text(strings.choose("清理", "Clear")) }
        },
        dismissButton = { SubtleOutlinedButton(onClick = { confirm = false }) { Text(strings.choose("取消", "Cancel")) } }
    )
}

@Composable
private fun SettingSwitch(
    title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, tickOnChange: Boolean = true
) {
    val tick = rememberTick()
    val interaction = remember { MutableInteractionSource() }
    Surface(
        Modifier.fillMaxWidth().pressScale(interaction, .96f), shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .58f), border = cardBorder()
    ) {
        Row(Modifier.toggleable(checked, interactionSource = interaction, indication = null, role = Role.Switch) { value ->
            if (tickOnChange) tick()
            onChange(value)
        }.padding(horizontal = 11.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Muted(subtitle)
            }
            Switch(checked, onCheckedChange = null)
        }
    }
}
