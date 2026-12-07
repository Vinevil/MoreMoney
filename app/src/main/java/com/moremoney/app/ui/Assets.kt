@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.moremoney.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moremoney.app.data.*
import com.moremoney.app.domain.Money
import com.moremoney.app.domain.progressPercent
import com.moremoney.app.ui.theme.LocalFinanceColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun AssetScreen(
    book: BookData,
    repository: LedgerRepository,
    onMessage: (String) -> Unit,
    selectedMonth: YearMonth?,
    targetMonth: YearMonth?,
    onMonthSelected: (YearMonth) -> Unit,
    onOpenModeSettings: () -> Unit
) {
    val tracking = LocalTrackAccounts.current
    val strings = LocalAppStrings.current
    val symbol = LocalCurrencySymbol.current
    val motion = LocalUiMotion.current
    val focusColor = MaterialTheme.colorScheme.primary
    val listState = rememberLazyListState()
    val focusStrength = remember(book.ledger.id) { Animatable(0f) }
    var focusRequest by remember(book.ledger.id) { mutableStateOf<BudgetFocusRequest?>(null) }
    var accountForm by remember { mutableStateOf<Account?>(null) }
    var reconcile by remember { mutableStateOf<Account?>(null) }
    var budgetForm by remember { mutableStateOf<Budget?>(null) }
    var goalForm by remember { mutableStateOf<Goal?>(null) }
    var pickingMonth by rememberSaveable(book.ledger.id) { mutableStateOf(false) }
    val month = targetMonth ?: selectedMonth ?: currentMonthSelection()
    val accountGroups = remember(book.accounts) { book.accounts.groupBy { it.type }.toSortedMap() }
    val budgetSectionIndex = if (tracking) 2 + accountGroups.size + book.accounts.size else 0
    val budgets = remember(book.budgets, month) {
        book.budgets.filter { it.yearMonth == month.toString() }.sortedBy { it.categoryId }
    }
    val monthlyEntries = remember(book.entries, month) { book.entries.filter { YearMonth.from(it.date()) == month } }
    val focus = focusRequest
    val monthIsFocused = focus?.month == month
    LaunchedEffect(book.ledger.id, targetMonth) {
        if (targetMonth != null) {
            focusRequest = BudgetFocusRequest(targetMonth)
            onMonthSelected(targetMonth)
        }
    }
    LaunchedEffect(focus) {
        if (focus != null) listState.requestScrollToItem(budgetSectionIndex)
    }
    LaunchedEffect(focus, motion) {
        if (focus == null) return@LaunchedEffect
        focusStrength.snapTo(if (motion) 0f else 1f)
        if (motion) focusStrength.animateTo(1f, uiTween(true, 180))
        delay(if (motion) 500L else 900L)
        if (motion) focusStrength.animateTo(0f, uiTween(true, 220)) else focusStrength.snapTo(0f)
        focusRequest = null
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = LocalBottomBarScrollPadding.current),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (tracking) item {
            val balances = book.accounts.filter { it.includeInNetWorth }.map { book.balance(it.id) }
            val assets = balances.filter { it > 0 }.sum()
            val liabilities = balances.filter { it < 0 }.sum()
            InfoCard(highlighted = true) {
                Muted(tr("净资产", "Net Worth"))
                MoneyText(assets + liabilities, style = MaterialTheme.typography.displaySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) { Muted(tr("总资产", "Total Assets")); MoneyText(assets) }
                    Column(Modifier.weight(1f)) {
                        Muted(tr("总负债 · 待还", "Total Debt · Due"))
                        MoneyText(-liabilities, color = LocalFinanceColors.current.expense)
                    }
                }
            }
        }
        if (tracking) item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(tr("资金账户", "Accounts"))
                SubtleTonalButton(onClick = { accountForm = Account(ledgerId = book.ledger.id, name = "", type = AccountType.CASH) }) { Text(tr("+ 添加账户", "+ Add Account")) }
            }
        }
        if (tracking) accountGroups.forEach { (type, accounts) ->
            item { Muted(strings.text(type.label)) }
            items(accounts, key = { it.id }) { account ->
                InfoCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.userName(account.name), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        val balance = book.balance(account.id)
                        if (account.type == AccountType.CREDIT && balance < 0L && !LocalHideMoney.current) {
                            MoneyText(-balance, color = LocalFinanceColors.current.expense, prefix = tr("待还 ", "Due "),
                                style = MaterialTheme.typography.titleMedium)
                        } else MoneyText(balance, style = MaterialTheme.typography.titleMedium)
                    }
                    if (account.type == AccountType.CREDIT) {
                        val dates = listOfNotNull(
                            account.billingDay?.let { strings.choose("每月 $it 日出账", "Statement on day $it") },
                            account.repaymentDay?.let { strings.choose("每月 $it 日还款", "Payment due on day $it") }
                        )
                        if (dates.isNotEmpty()) Muted(dates.joinToString(" · "))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SubtleTonalButton(onClick = { reconcile = account }) { Text(tr("余额平账", "Reconcile Balance")) }
                        SubtleOutlinedButton(onClick = { accountForm = account }) { Text(tr("账户设置", "Account Settings")) }
                    }
                }
            }
        }
        item(key = "budget-section") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(tr("信封预算", "Envelope Budgets"))
                SubtleTonalButton(
                    onClick = { budgetForm = Budget(ledgerId = book.ledger.id, yearMonth = month.toString(), limitCents = 0) },
                    modifier = if (monthIsFocused && budgets.isNotEmpty() && budgets.none { it.categoryId == null }) {
                        Modifier.budgetFocus(focusColor, 24.dp) { focusStrength.value }
                    } else Modifier
                ) { Text(tr("+ 添加预算", "+ Add Budget")) }
            }
            MonthPickerBar(month, onMonthSelected, { pickingMonth = true }, Modifier.fillMaxWidth())
        }
        if (budgets.isEmpty()) item {
            InfoCard(if (monthIsFocused) Modifier.budgetFocus(focusColor) { focusStrength.value } else Modifier) {
                Muted(tr("可设全月总预算，也可为某个支出分类单独设定额度。", "Set a total monthly budget or a limit for an expense category."))
            }
        }
        items(budgets, key = { "budget-${it.id}" }) { budget ->
            val category = book.categories.firstOrNull { it.id == budget.categoryId }
            val children = book.categories.filter { it.parentId == budget.categoryId }.map { it.id }.toSet()
            val spent = monthlyEntries.filter { budget.categoryId == null || it.categoryId == budget.categoryId || it.categoryId in children }
                .sumOf(Entry::expenseImpact)
            val used = spent.coerceAtLeast(0)
            val fraction = ratio(used, budget.limitCents)
            InfoCard(if (monthIsFocused && budget.categoryId == null) Modifier.budgetFocus(focusColor) { focusStrength.value } else Modifier) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(category?.let(strings::categoryName) ?: tr("月度总预算", "Total Monthly Budget"))
                    SubtleTonalButton(onClick = { budgetForm = budget }) { Text(tr("调整", "Edit")) }
                }
                val hidden = LocalHideMoney.current
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    MoneyText(used, prefix = tr("已用 ", "Used "), color = LocalFinanceColors.current.expense)
                    Muted("/")
                    MoneyText(budget.limitCents, prefix = tr("额度 ", "Limit "))
                    if (!hidden) Muted("· ${progressPercent(used, budget.limitCents)}")
                }
                if (!hidden) {
                    val left = budget.limitCents - used
                    MoneyText(kotlin.math.abs(left), prefix = if (left < 0) tr("超支 ", "Over by ") else tr("剩余 ", "Remaining "),
                        color = if (left < 0) LocalFinanceColors.current.budgetDanger else MaterialTheme.colorScheme.onSurface)
                    BudgetTrack(fraction)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(tr("心愿存钱罐", "Savings Goals"))
                SubtleTonalButton(onClick = { goalForm = Goal(ledgerId = book.ledger.id, name = "", targetCents = 0) }) { Text(tr("+ 添加心愿", "+ Add Goal")) }
            }
        }
        items(book.goals, key = { "goal-${it.id}" }) { goal ->
            InfoCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(strings.userName(goal.name))
                    SubtleTonalButton(onClick = { goalForm = goal }) { Text(tr("更新进度", "Update Progress")) }
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MoneyText(goal.savedCents, prefix = tr("已存 ", "Saved "))
                    if (!LocalHideMoney.current) Muted("（${progressPercent(goal.savedCents, goal.targetCents)}）")
                    MoneyText(goal.targetCents, prefix = tr("目标 ", "Target "))
                }
                if (!LocalHideMoney.current) LinearProgressIndicator(
                    progress = { ratio(goal.savedCents, goal.targetCents).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(7.dp)
                )
            }
        }
        if (!tracking) item {
            InfoCard {
                Muted(tr("需要分别查看银行卡和零钱余额？可在「我的」开启资产模式。", "To track balances for individual accounts, turn on asset mode in Settings."))
                SubtleOutlinedButton(onClick = onOpenModeSettings) { Text(tr("查看记账模式", "View Tracking Mode")) }
            }
        }
    }

    if (pickingMonth) {
        YearMonthPickerDialog(month, book.earliestEntryYear(), { pickingMonth = false }) {
            onMonthSelected(it)
            pickingMonth = false
        }
    }
    accountForm?.takeIf { tracking }?.let { item ->
        var name by remember(item.id) { mutableStateOf(item.name) }
        var type by remember(item.id) { mutableStateOf(item.type) }
        var opening by remember(item.id) { mutableStateOf(Money.format(item.initialBalanceCents)) }
        var limit by remember(item.id) { mutableStateOf(Money.format(item.creditLimitCents)) }
        var billing by remember(item.id) { mutableStateOf(item.billingDay?.toString().orEmpty()) }
        var repayment by remember(item.id) { mutableStateOf(item.repaymentDay?.toString().orEmpty()) }
        var included by remember(item.id) { mutableStateOf(item.includeInNetWorth) }
        FormDialog(
            title = if (item.id == 0L) tr("添加账户", "Add Account") else tr("账户设置", "Account Settings"),
            onClose = { accountForm = null },
            onSubmit = {
                require(billing.isBlank() || billing.toIntOrNull() in 1..31) { "账单日须为 1 至 31 日" }
                require(repayment.isBlank() || repayment.toIntOrNull() in 1..31) { "还款日须为 1 至 31 日" }
                repository.saveAccount(item.copy(
                    name = name, type = type, initialBalanceCents = requiredAmount(opening, "初始余额"),
                    creditLimitCents = if (type == AccountType.CREDIT) requiredAmount(limit, "信用额度") else 0L,
                    billingDay = billing.toIntOrNull().takeIf { type == AccountType.CREDIT },
                    repaymentDay = repayment.toIntOrNull().takeIf { type == AccountType.CREDIT },
                    includeInNetWorth = included
                ))
            }
        ) {
            OutlinedTextField(name, { name = it.take(40) }, label = { Text(tr("名称", "Name")) }, singleLine = true)
            OptionChip(type, AccountType.entries, { strings.text(it.label) }) { type = it }
            AmountField(opening, { opening = it }, "初始余额", "Opening Balance")
            if (type == AccountType.CREDIT) {
                AmountField(limit, { limit = it }, "信用额度", "Credit Limit")
                OutlinedTextField(billing, { billing = it.take(2) }, label = { Text(tr("账单日（可留空）", "Statement Day (Optional)")) }, singleLine = true)
                OutlinedTextField(repayment, { repayment = it.take(2) }, label = { Text(tr("还款日（可留空）", "Payment Day (Optional)")) }, singleLine = true)
                ContextHelp(tr("账单与还款提醒", "Statement and Payment Reminders"), tr("例如把账单日填为 5、还款日填为 15，开启本地提醒后每月在这两天提醒。遇到没有该日期的月份，按月末提醒。", "For example, set the statement day to 5 and the payment day to 15. Local reminders run on those days or on the last day of a shorter month."))
            }
            val interaction = remember { MutableInteractionSource() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(included, { included = it }, modifier = Modifier.pressScale(interaction), interactionSource = interaction)
                Text(tr("计入净资产", "Include in Net Worth"))
            }
        }
    }

    reconcile?.takeIf { tracking }?.let { item ->
        var actual by remember(item.id) { mutableStateOf("") }
        val balance = book.balance(item.id)
        FormDialog(title = tr("余额平账", "Reconcile Balance"), onClose = { reconcile = null }, onSubmit = {
            val changed = repository.reconcile(book.ledger.id, item.id, requiredAmount(actual, "实际余额"))
            onMessage(if (changed == null) strings.choose("账面余额一致", "Balances match")
                else strings.choose("已保存平账调整", "Balance adjustment saved"))
        }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(strings.userName(item.name), Modifier.weight(1f))
                ContextHelp(tr("余额平账", "Reconcile Balance"), tr(
                    "账面 ${symbol}112，实际 ${symbol}100，平账会生成 −${symbol}12 调整并更新余额。调整独立于收支统计。",
                    "A book balance of ${symbol}112 and an actual balance of ${symbol}100 create a −${symbol}12 adjustment. Adjustments update the account balance and are excluded from income and expenses."
                ))
            }
            Muted(tr("当前账面余额", "Current Book Balance"))
            MoneyText(balance)
            AmountField(actual, { actual = it }, "实际余额", "Actual Balance")
            Money.parse(actual)?.let {
                val delta = it - balance
                MoneyText(delta, prefix = when { delta > 0 -> tr("调增 +", "Increase +"); delta < 0 -> tr("调减 ", "Decrease "); else -> tr("无需调整 ", "No adjustment ") },
                    color = when { delta > 0 -> LocalFinanceColors.current.income; delta < 0 -> LocalFinanceColors.current.expense
                        else -> MaterialTheme.colorScheme.onSurface })
            }
        }
    }

    budgetForm?.let { item ->
        var category by remember(item.id) { mutableStateOf(item.categoryId) }
        var limit by remember(item.id) { mutableStateOf(if (item.id == 0L) "" else Money.format(item.limitCents)) }
        val categories = book.categories.filter { it.type == EntryType.EXPENSE }.associate { it.id to strings.categoryName(it) }
        val totalLabel = tr("月度总预算", "Total Monthly Budget")
        FormDialog(title = tr("设置预算", "Set Budget"), onClose = { budgetForm = null }, onSubmit = {
            repository.putBudget(item.copy(categoryId = category, limitCents = requiredAmount(limit, "预算")))
        }, onRemove = if (item.id == 0L) null else ({ repository.deleteBudget(book.ledger.id, item.id) })) {
            Text(strings.month(YearMonth.parse(item.yearMonth)))
            if (item.id == 0L) OptionChip(category, listOf(null) + categories.keys, { categories[it] ?: totalLabel }) { category = it }
            else Text(categories[category] ?: totalLabel)
            AmountField(limit, { limit = it }, "预算额度", "Budget Limit")
        }
    }

    goalForm?.let { item ->
        var name by remember(item.id) { mutableStateOf(item.name) }
        var target by remember(item.id) { mutableStateOf(if (item.id == 0L) "" else Money.format(item.targetCents)) }
        var saved by remember(item.id) { mutableStateOf(Money.format(item.savedCents)) }
        FormDialog(title = tr("心愿存钱罐", "Savings Goals"), onClose = { goalForm = null }, onSubmit = {
            repository.saveGoal(item.copy(name = name, targetCents = requiredAmount(target, "目标金额"), savedCents = requiredAmount(saved, "已存金额")))
        }, onRemove = if (item.id == 0L) null else ({ repository.deleteGoal(book.ledger.id, item.id) })) {
            OutlinedTextField(name, { name = it.take(40) }, label = { Text(tr("心愿名称", "Goal Name")) }, singleLine = true)
            AmountField(target, { target = it }, "目标金额", "Target Amount")
            AmountField(saved, { saved = it }, "已存金额", "Saved Amount")
        }
    }
}

private class BudgetFocusRequest(val month: YearMonth)

private fun Modifier.budgetFocus(color: Color, radius: Dp = 20.dp, strength: () -> Float): Modifier = drawWithContent {
    drawContent()
    val alpha = strength() * .65f
    val stroke = 1.5.dp.toPx()
    if (alpha > 0f && size.width > stroke && size.height > stroke) {
        drawRoundRect(
            color = color.copy(alpha = alpha),
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius(radius.toPx()),
            style = Stroke(stroke)
        )
    }
}

@Composable
fun CategoryManager(book: BookData, repository: LedgerRepository, onDismiss: () -> Unit, onMessage: (String) -> Unit) {
    val strings = LocalAppStrings.current
    var editing by remember { mutableStateOf<Category?>(null) }
    var removing by remember { mutableStateOf<Category?>(null) }
    val scope = rememberCoroutineScope()
    Sheet(tr("分类管理", "Manage Categories"), onDismiss) {
        Row {
            SubtleTonalButton(onClick = { editing = Category(ledgerId = book.ledger.id, name = "", type = EntryType.EXPENSE) }) { Text(tr("+ 支出分类", "+ Expense Category")) }
            Spacer(Modifier.width(8.dp))
            SubtleTonalButton(onClick = { editing = Category(ledgerId = book.ledger.id, name = "", type = EntryType.INCOME) }) { Text(tr("+ 收入分类", "+ Income Category")) }
        }
        Muted(tr("长按分类并向上或向下拖动，可在同级内调整顺序。", "Hold and drag to reorder categories within the same level."))
        book.categories.groupBy { it.type }.forEach { (type, groups) ->
            SectionTitle(strings.text(type.label))
            groups.groupBy { it.parentId }.forEach { (parent, categoryGroup) ->
                if (parent != null) Muted(groups.firstOrNull { it.id == parent }?.let(strings::categoryName).orEmpty())
                val ordered = categoryGroup.sortedWith(compareBy(Category::sortOrder, Category::id))
                ordered.forEachIndexed { index, category ->
                    Row(
                        Modifier.fillMaxWidth().pointerInput(category.id, ordered) {
                            var dy = 0f
                            detectDragGesturesAfterLongPress(
                                onDragStart = { dy = 0f },
                                onDrag = { change, amount -> change.consume(); dy += amount.y },
                                onDragEnd = {
                                    val shift = (dy / 46.dp.toPx()).toInt()
                                    val destination = (index + shift).coerceIn(0, ordered.lastIndex)
                                    if (destination != index) scope.launch {
                                        try {
                                            val reordered = ordered.toMutableList().apply { add(destination, removeAt(index)) }
                                            repository.reorderCategories(book.ledger.id, reordered.map { it.id })
                                        } catch (cancelled: CancellationException) { throw cancelled }
                                        catch (failure: Exception) { onMessage(strings.text(friendlyError(failure))) }
                                    }
                                }
                            )
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryMark(category, modifier = Modifier.padding(end = 8.dp), size = 34.dp)
                        Text(strings.categoryName(category), Modifier.weight(1f))
                        if (category.presetAppearance() == null) SubtleTextButton(onClick = { removing = category }) {
                            Text(tr("删除", "Delete"), color = MaterialTheme.colorScheme.error)
                        }
                        SubtleOutlinedButton(onClick = { editing = category }) { Text(tr("编辑", "Edit")) }
                    }
                }
            }
        }
    }
    editing?.let { item ->
        CategoryEditor(item, book, allowMove = true, onClose = { editing = null }) { repository.saveCategory(it) }
    }
    removing?.let { item ->
        FormDialog(tr("删除自定义分类？", "Delete Custom Category?"), { removing = null }, { repository.deleteCustomCategory(book.ledger.id, item.id) }) {
            val name = strings.categoryName(item)
            Text(tr("删除「$name」后，已关联的账单会保留并变为未分类。",
                "Entries in “$name” will be kept and moved to Uncategorized."))
            if (book.categories.any { it.parentId == item.id }) Muted(tr("它的子分类会保留，成为一级分类。", "Subcategories will become top-level categories."))
            if (book.budgets.any { it.categoryId == item.id }) Muted(tr("这个分类的专属预算会一并移除。", "This category’s budget will also be removed."))
            if (book.recurringRules.any { it.categoryId == item.id }) Muted(tr("关联的周期规则会保留，后续按未分类入账。", "Linked recurring rules will be kept and will post under Uncategorized."))
        }
    }
}

@Composable
fun RulesManager(book: BookData, repository: LedgerRepository, onDismiss: () -> Unit, onMessage: (String) -> Unit) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<RecurringRule?>(null) }
    Sheet(tr("周期 / 分期", "Recurring / Installments"), onDismiss) {
        if (book.recurringRules.isEmpty()) Muted(tr("在记账面板选择「周期/分期」创建规则。", "Create a rule using Recurring / Installments when adding an entry."))
        book.recurringRules.sortedBy { it.nextDate }.forEach { rule ->
            InnerPanel {
                val category = book.categories.firstOrNull { it.id == rule.categoryId }
                val income = rule.entryType == EntryType.INCOME
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryMark(category, size = 34.dp)
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val label = category?.let(strings::categoryName) ?: tr("周期规则", "Recurring Rule")
                        Text(strings.userText(rule.note).ifBlank { label }, style = MaterialTheme.typography.titleSmall)
                        KindBadge(strings.text(rule.entryType.label), if (income) LocalFinanceColors.current.income else LocalFinanceColors.current.expense)
                    }
                    FlowMoney(rule.amountCents, income, Modifier.widthIn(max = 122.dp))
                }
                val status = if (rule.isActive) {
                    val date = runCatching { LocalDate.parse(rule.nextDate) }.getOrNull()?.let(strings::day) ?: rule.nextDate
                    tr("下次 $date", "Next $date")
                } else tr("已暂停或完成", "Paused or Completed")
                val remaining = rule.remainingOccurrences?.let { strings.choose("余 $it 期", "$it remaining") }
                Muted(listOfNotNull(strings.text(rule.interval.label), status, remaining).joinToString(" · "))
                Row {
                    if (rule.isActive || rule.remainingOccurrences != 0) SubtleTonalButton(onClick = {
                        scope.launch {
                            try { repository.saveRecurringRule(rule.copy(isActive = !rule.isActive)) }
                            catch (cancelled: CancellationException) { throw cancelled }
                            catch (failure: Exception) { onMessage(strings.text(friendlyError(failure))) }
                        }
                    }) { Text(if (rule.isActive) tr("暂停", "Pause") else tr("启用", "Enable")) }
                    SubtleOutlinedButton(onClick = { editing = rule }) { Text(tr("删除", "Delete")) }
                }
            }
        }
    }
    editing?.let { rule ->
        FormDialog(title = tr("删除周期规则？", "Delete Recurring Rule?"), onClose = { editing = null }, onSubmit = { repository.deleteRecurringRule(book.ledger.id, rule.id) }) {
            Text(tr("已入账的记录会保留。", "Entries already posted will be kept."))
        }
    }
}

@Composable
fun FormDialog(
    title: String,
    onClose: () -> Unit,
    onSubmit: suspend () -> Unit,
    onRemove: (suspend () -> Unit)? = null,
    submitEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val strings = LocalAppStrings.current
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            try { action(); onClose() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = friendlyError(failure) }
            finally { busy = false }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
                if (error.isNotBlank()) Text(strings.text(error), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { SubtleButton(onClick = { run(onSubmit) }, enabled = !busy && submitEnabled) { Text(tr("确定", "OK")) } },
        dismissButton = {
            Row {
                if (onRemove != null) SubtleOutlinedButton(onClick = { run(onRemove) }, enabled = !busy) { Text(tr("删除", "Delete"), color = MaterialTheme.colorScheme.error) }
                SubtleOutlinedButton(onClick = onClose, enabled = !busy) { Text(tr("取消", "Cancel")) }
            }
        }
    )
}

@Composable
private fun AmountField(value: String, onChange: (String) -> Unit, chineseLabel: String, englishLabel: String) {
    val symbol = LocalCurrencySymbol.current
    OutlinedTextField(
        value, { onChange(it.take(17)) },
        label = { Text(tr("$chineseLabel（$symbol）", "$englishLabel ($symbol)")) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
        singleLine = true,
        isError = value.isNotBlank() && Money.parse(value) == null
    )
}

private fun requiredAmount(value: String, name: String): Long =
    requireNotNull(Money.parse(value)) { "请输入有效的$name" }
