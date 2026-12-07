package com.moremoney.app.ui

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moremoney.app.LedgerPickerRequest
import com.moremoney.app.LocalLedgerPickers
import com.moremoney.app.PickerPurpose
import com.moremoney.app.data.*
import com.moremoney.app.domain.Money
import com.moremoney.app.offline.OfflineData
import com.moremoney.app.platform.PlatformFeedback
import com.moremoney.app.ui.theme.LocalFinanceColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

data class EntryEditor(val original: Entry? = null, val copy: Boolean = false, val refund: Boolean = false, val practice: Boolean = false)
internal enum class EditMode(val label: String, val type: EntryType) {
    EXPENSE("支出", EntryType.EXPENSE), INCOME("收入", EntryType.INCOME),
    TRANSFER("转账", EntryType.TRANSFER), REFUND("退款/报销", EntryType.REFUND),
    RECURRING("周期/分期", EntryType.EXPENSE)
}

// Only the Activity's in-memory ViewModel owns these fields.
internal class EntryDraft(editor: EntryEditor, book: BookData, lastAccount: Long?, private val discard: (String) -> Unit) {
    private val initial = editor.original
    private val isEditing = initial != null && !editor.copy && !editor.refund
    val mode = mutableStateOf(if (editor.refund) EditMode.REFUND else EditMode.entries.firstOrNull { it.type == initial?.type } ?: EditMode.EXPENSE)
    val refundId = mutableStateOf(if (editor.refund) initial?.id else initial?.relatedTxId)
    val accountId = mutableStateOf(initial?.accountId ?: lastAccount?.takeIf { id -> book.accounts.any { it.id == id } } ?: book.defaultAccountId())
    val targetId = mutableStateOf(initial?.targetAccountId)
    val categoryId = mutableStateOf(initial?.categoryId)
    val date = mutableStateOf(initial?.takeIf { isEditing }?.date() ?: LocalDate.now())
    val recurrence = mutableStateOf(RecurrenceInterval.MONTHLY)
    val installments = mutableStateOf("")
    val recurringIncome = mutableStateOf(false)
    val expression = mutableStateOf(initial?.takeUnless { editor.refund }?.let { Money.format(it.amountCents) }.orEmpty())
    val note = mutableStateOf(initial?.takeUnless { editor.refund }?.note.orEmpty())
    val tags = mutableStateOf(initial?.takeUnless { editor.refund }?.let { book.tagNames(it.id) }.orEmpty())
    val tagInput = mutableStateOf("")
    val showTags = mutableStateOf(tags.value.isNotEmpty())
    private val originalReceipt = initial?.takeIf { isEditing }?.receiptFile
    private val image = mutableStateOf(originalReceipt)
    var receipt: String?
        get() = image.value
        set(value) {
            val previous = image.value
            image.value = value
            if (previous != null && previous != originalReceipt && previous != value) discard(previous)
        }
}

@Composable
internal fun QuickEntry(
    book: BookData,
    editor: EntryEditor,
    draft: EntryDraft,
    haptics: Boolean,
    offline: OfflineData,
    onDismiss: () -> Unit,
    save: suspend (Entry, List<String>) -> Unit,
    saveRule: suspend (RecurringRule) -> Unit,
    createCategory: suspend (Category) -> Long,
    onSaved: (Boolean, Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val tracking = LocalTrackAccounts.current && !editor.practice
    val initial = editor.original
    val isEditing = initial != null && !editor.copy && !editor.refund
    var mode by draft.mode
    val refundables = remember(book.entries, initial, isEditing) {
        book.entries.filter { expense ->
            expense.type == EntryType.EXPENSE && (expense.amountCents > book.entries
                .filter { it.relatedTxId == expense.id && (!isEditing || it.id != initial?.id) }.sumOf { it.amountCents })
        }
    }
    var refundId by draft.refundId
    var accountId by draft.accountId
    var targetId by draft.targetId
    var categoryId by draft.categoryId
    var date by draft.date
    var recurrence by draft.recurrence
    var installments by draft.installments
    var recurringIncome by draft.recurringIncome
    var expression by draft.expression
    var note by draft.note
    var tags by draft.tags
    var showTags by draft.showTags
    var datePicker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var shakeCount by remember { mutableIntStateOf(0) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(shakeCount) {
        if (shakeCount > 0) shake.animateTo(0f, keyframes {
            durationMillis = 180
            -8f at 40
            8f at 85
            -5f at 130
        })
    }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val moneyType = if (mode == EditMode.RECURRING && recurringIncome) EntryType.INCOME else mode.type
    var newCategory by remember { mutableStateOf<Category?>(null) }
    var categoryForm by remember { mutableStateOf<Category?>(null) }
    val categories = (book.categories + listOfNotNull(newCategory?.takeUnless { new -> book.categories.any { it.id == new.id } }))
        .filter { it.type == moneyType }.sortedWith(compareBy(Category::sortOrder, Category::id))
    val currentCategory = categories.firstOrNull { it.id == categoryId }
        ?: categories.firstOrNull { !isEditing && it.parentId == null }
    val parent = currentCategory?.parentId ?: currentCategory?.id
    val showCategories = mode in listOf(EditMode.EXPENSE, EditMode.INCOME, EditMode.RECURRING)
    val activeRefund = refundables.firstOrNull { it.id == refundId }
    val remainingRefund = activeRefund?.let { expense ->
        expense.amountCents - book.entries.filter { it.relatedTxId == expense.id && (!isEditing || it.id != initial?.id) }.sumOf { it.amountCents }
    }
    val entered = Money.evaluate(expression)
    val palette = MaterialTheme.colorScheme
    val finance = LocalFinanceColors.current
    val previewColor = when (moneyType) {
        EntryType.EXPENSE -> finance.expense
        EntryType.INCOME -> finance.income
        else -> finance.transfer
    }
    val pickers = LocalLedgerPickers.current
    val incoming = pickers.result
    LaunchedEffect(incoming) {
        if (incoming != null && incoming.request.purpose == PickerPurpose.RECEIPT &&
            incoming.request.ledgerId == book.ledger.id && incoming.request.entryId == initial?.id &&
            incoming.request.copyEntry == editor.copy && incoming.request.refundEntry == editor.refund
        ) {
            busy = true
            try { draft.receipt = offline.storeReceipt(incoming.uri); pickers.consume(incoming) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { pickers.consume(incoming); error = strings.text(friendlyError(failure)) }
            finally { busy = false }
        }
    }
    fun press(key: String) {
        if (haptics) PlatformFeedback.key(view)
        expression = when (key) {
            "清空" -> ""
            "⌫" -> expression.dropLast(1)
            "+", "−", "×", "÷" -> if (expression.isEmpty()) expression
                else expression.trimEnd('+', '-', '×', '÷') + if (key == "−") "-" else key
            else -> if (expression.length >= 54) expression else expression + key
        }
        error = ""
    }

    fun submit(again: Boolean) {
        if (busy) return
        val amount = entered
        val account = when {
            tracking -> accountId
            isEditing -> initial?.accountId
            mode == EditMode.REFUND -> activeRefund?.accountId ?: book.defaultAccountId()
            else -> book.defaultAccountId()
        }
        val count = installments.toIntOrNull()
        error = when {
            amount == null && expression.contains('÷') -> strings.choose("请检查算式，除数不能为 0", "Check the expression. The divisor must be nonzero.")
            amount == null || amount <= 0L -> strings.choose("请输入有效且大于 0 的金额", "Enter a valid amount greater than zero.")
            account == null -> if (tracking) strings.choose("请选择账户，或先在资产页添加账户", "Select an account or add one under Assets.") else strings.choose("账本正在准备，请稍后再试", "The ledger is loading. Try again shortly.")
            mode == EditMode.TRANSFER && (targetId == null || account == targetId) -> strings.choose("请选择不同的转入账户", "Select a different destination account.")
            mode == EditMode.REFUND && activeRefund == null ->
                if (refundables.isEmpty()) strings.choose("没有可关联的支出原单", "No original expense is available.") else strings.choose("请选择仍有余额可退的原单", "Select an expense with an amount left to refund.")
            mode == EditMode.REFUND && amount > (remainingRefund ?: 0L) -> strings.choose("退款金额超过原单的剩余可退金额", "The refund exceeds the refundable amount.")
            mode == EditMode.RECURRING && installments.isNotBlank() && (count == null || count < 1) -> strings.choose("分期期数必须是正整数", "Enter a positive whole number of installments.")
            else -> ""
        }
        if (error.isNotEmpty()) {
            shakeCount++
            if (haptics) PlatformFeedback.reject(view)
            return
        }
        checkNotNull(amount)
        checkNotNull(account)
        busy = true
        scope.launch {
            try {
                if (mode == EditMode.RECURRING) {
                    saveRule(RecurringRule(
                        ledgerId = book.ledger.id, accountId = account, categoryId = currentCategory?.id,
                        entryType = moneyType, amountCents = amount, note = note.trim(),
                        interval = recurrence, nextDate = date.toString(), dayOfMonth = date.dayOfMonth,
                        remainingOccurrences = count
                    ))
                } else {
                    save(Entry(
                        id = if (isEditing) checkNotNull(initial).id else 0L,
                        ledgerId = book.ledger.id,
                        type = moneyType,
                        accountId = account,
                        amountCents = amount,
                        categoryId = if (showCategories) currentCategory?.id else null,
                        occurredAt = if (isEditing && date == initial?.date()) initial.occurredAt
                            else if (date == LocalDate.now()) System.currentTimeMillis() else date.startMillis(),
                        targetAccountId = targetId.takeIf { mode == EditMode.TRANSFER },
                        relatedTxId = activeRefund?.id.takeIf { mode == EditMode.REFUND },
                        note = note.trim(),
                        receiptFile = draft.receipt,
                        createdAt = if (isEditing) checkNotNull(initial).createdAt else System.currentTimeMillis(),
                        importKey = initial?.importKey.takeIf { isEditing }
                    ), tags)
                }
                if (haptics) PlatformFeedback.confirm(view)
                if (again) { expression = ""; tags = emptyList(); draft.tagInput.value = ""; note = ""; draft.receipt = null }
                onSaved(again, mode == EditMode.RECURRING)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = strings.text(friendlyError(failure))
                if (haptics) PlatformFeedback.reject(view)
            } finally { busy = false }
        }
    }

    val dismiss = { if (!busy) onDismiss() }
    val pinnedCalculator = LocalConfiguration.current.screenHeightDp >= 500
    val calculator: @Composable ColumnScope.() -> Unit = {
        Surface(
            Modifier.fillMaxWidth().graphicsLayer { translationX = shake.value },
            shape = RoundedCornerShape(16.dp), color = palette.surfaceVariant.copy(alpha = .75f), border = cardBorder()
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    note, { note = it.take(500) }, Modifier.weight(1f), label = { Text(strings.choose("备注", "Note")) }, singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
                    )
                )
                Column(Modifier.weight(1f).padding(vertical = 8.dp, horizontal = 12.dp), horizontalAlignment = Alignment.End) {
                    val hidden = LocalHideMoney.current && !editor.practice
                    if (expression.isNotBlank()) {
                        Text(if (hidden) "****" else expression.replace(Regex("[+−×÷-]")) { " ${it.value.replace('-', '−')} " } + " =",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), textAlign = TextAlign.End,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    MoneyText(entered ?: 0, color = previewColor, style = MaterialTheme.typography.headlineSmall, hidden = hidden)
                }
            }
        }
        if (error.isNotBlank()) Text(error, color = palette.error, style = MaterialTheme.typography.bodySmall)
        listOf(
            listOf("7", "8", "9", "⌫"),
            listOf("4", "5", "6", "×"),
            listOf("1", "2", "3", "÷"),
            listOf(".", "0", "+", "−")
        ).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { key ->
                    val numeric = key == "." || key[0].isDigit()
                    Surface(
                        onClick = { press(key) }, enabled = !busy, modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp), color = if (numeric) palette.surface else palette.primaryContainer.copy(alpha = .55f),
                        border = BorderStroke(1.dp, if (numeric) palette.outline.copy(alpha = .62f) else palette.primary.copy(alpha = .32f))
                    ) {
                        Box(Modifier.heightIn(min = 48.dp).padding(5.dp), contentAlignment = Alignment.Center) {
                            Text(key, color = if (numeric) palette.onSurface else palette.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { press("清空") }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)) { Text(strings.choose("清空", "Clear")) }
            if (!isEditing && !editor.practice && mode != EditMode.RECURRING) {
                FilledTonalButton(onClick = { submit(true) }, enabled = !busy, modifier = Modifier.weight(1.1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)) { Text(strings.choose("再记一笔", "Save & Add Another"), textAlign = TextAlign.Center) }
            }
            Button(onClick = { submit(false) }, enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(strings.choose("完成", "Done"), color = if (busy) Color.Unspecified else palette.onPrimary, fontWeight = FontWeight.Bold)
            }
        }
    }
    Sheet(
        title = when { editor.practice -> strings.choose("试记一笔", "Practice Entry"); isEditing -> strings.choose("修改账单", "Edit Entry"); else -> strings.choose("记一笔", "Add Entry") },
        onDismiss = dismiss,
        help = if (mode == EditMode.REFUND) ({
            ContextHelp(strings.choose("退款冲抵", "Refunds and Expenses"), strings.choose("例如网购支出 ¥100，收到 ¥60 退款后关联原单，净支出变为 ¥40。退款回到所选账户，收入统计保持原值。", "For a ¥100 purchase, link a ¥60 refund to the expense to show ¥40 net spending. The refund goes to the selected account and income totals stay the same."))
        }) else null,
        footer = calculator.takeIf { pinnedCalculator }
    ) {
        if (editor.practice) InnerPanel {
            Text(strings.choose("试试按 16.5 ＋ 8，然后点完成。练习记录存入演示沙盒。", "Enter 16.5 + 8 and tap Done. Practice entries go to Demo Sandbox."))
            FilledTonalButton(onClick = { expression = "16.5+8" }) { Text(strings.choose("填入示例算式", "Use Sample Expression")) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val modes = if (editor.practice || isEditing) listOf(mode)
                else EditMode.entries.filter { tracking || it != EditMode.TRANSFER }
            modes.forEach { choice ->
                FilterChip(
                    selected = mode == choice,
                    onClick = {
                        if (mode != choice) {
                            mode = choice
                            categoryId = null
                            error = ""
                            if (choice == EditMode.RECURRING) draft.receipt = null
                        }
                    },
                    label = { Text(strings.text(choice.label)) }
                )
            }
        }
        if (mode == EditMode.RECURRING) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OptionChip(recurrence, RecurrenceInterval.entries, { strings.text(it.label) }) { recurrence = it }
                FilterChip(recurringIncome, { recurringIncome = !recurringIncome }, label = { Text(if (recurringIncome) strings.choose("收入", "Income") else strings.choose("支出", "Expense")) })
                OutlinedTextField(installments, { installments = it.take(4) }, Modifier.weight(1f), label = { Text(strings.choose("分期期数", "Installments")) }, singleLine = true)
            }
            Muted(strings.choose("日期为首次入账日。留空期数可持续按周期入账。", "The selected date is the first posting date. Leave installments blank to repeat indefinitely."))
        }
        if (showCategories) {
            (categories.filter { it.parentId == null } + listOf(null)).chunked(5).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    group.forEach tile@ { item ->
                        if (item == null) {
                            NewCategoryTile(Modifier.weight(1f)) {
                                categoryForm = Category(ledgerId = book.ledger.id, name = "", type = moneyType)
                            }
                            return@tile
                        }
                        val selected = parent == item.id
                        val shape = RoundedCornerShape(14.dp)
                        Surface(
                            Modifier.weight(1f), shape = shape,
                            color = if (selected) palette.primaryContainer.copy(alpha = .55f) else palette.surface,
                            border = BorderStroke(1.dp, if (selected) palette.primary else palette.outline.copy(alpha = .35f))
                        ) {
                            Column(
                                Modifier.heightIn(min = 66.dp).clip(shape).selectable(selected, role = Role.RadioButton) {
                                    categoryId = item.id
                                    item.defaultAccountId?.takeIf { id -> book.accounts.any { it.id == id } }?.let { accountId = it }
                                }.padding(horizontal = 3.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                            ) {
                                CategoryMark(item, size = 38.dp)
                                Text(strings.categoryName(item), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    repeat(5 - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            val children = categories.filter { it.parentId != null && it.parentId == parent }
            if (parent != null) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                children.forEach { child ->
                    FilterChip(child.id == currentCategory?.id, {
                        categoryId = child.id
                        child.defaultAccountId?.takeIf { id -> book.accounts.any { it.id == id } }?.let { accountId = it }
                    }, label = { Text(strings.categoryName(child)) })
                }
                AssistChip(onClick = {
                    categoryForm = Category(ledgerId = book.ledger.id, name = "", type = moneyType, parentId = parent)
                }, label = { Text(strings.choose("+ 子分类", "+ Subcategory")) })
            }
        }
        if (mode == EditMode.REFUND) {
            val hidden = LocalHideMoney.current
            val names = book.categories.associate { it.id to strings.categoryName(it) }
            OptionChip(activeRefund, refundables, { item ->
                if (item == null) if (refundables.isEmpty()) strings.choose("没有可退款原单", "No refundable expense") else strings.choose("请选择支出原单", "Select Original Expense")
                else {
                    val label = strings.userText(item.note).ifBlank { names[item.categoryId] ?: strings.text(EntryType.EXPENSE.label) }
                    "${strings.day(item.date())} · $label · ${if (hidden) "****" else moneyLabel(item.amountCents)}"
                }
            }) { refundId = it?.id; if (it != null) accountId = it.accountId }
            if (remainingRefund != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Muted(strings.choose("余下可退  ", "Refundable  ")); MoneyText(remainingRefund)
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val now = LocalDate.now()
            val dateOptions = listOf("今天", "昨天", "前天", "选日期")
            val dateLabel = when (date) { now -> "今天"; now.minusDays(1) -> "昨天"; now.minusDays(2) -> "前天"; else -> "选日期" }
            OptionChip(dateLabel, dateOptions, { if (it == "选日期" && it == dateLabel && date !in listOf(now, now.minusDays(1), now.minusDays(2))) strings.day(date) else strings.text(it) }) {
                when (it) {
                    "今天" -> date = now
                    "昨天" -> date = now.minusDays(1)
                    "前天" -> date = now.minusDays(2)
                    else -> datePicker = true
                }
            }
            if (tracking) {
                val accounts = book.accounts.associate { it.id to strings.userText(it.name) }
                OptionChip(accountId, accounts.keys.toList(), { accounts[it] ?: strings.choose("选择账户", "Select Account") }) { accountId = it }
                if (mode == EditMode.TRANSFER) OptionChip(targetId, accounts.keys.filter { it != accountId }, { accounts[it] ?: strings.choose("选择转入账户", "Select Destination Account") }) { targetId = it }
            }
            if (mode != EditMode.RECURRING && !editor.practice) {
                AssistChip(onClick = { showTags = !showTags }, label = { Text(strings.choose("# 标签", "# Tags")) })
                AssistChip(onClick = {
                    if (draft.receipt == null) try {
                        pickers.launch(LedgerPickerRequest(PickerPurpose.RECEIPT, book.ledger.id, initial?.id, editor.copy, editor.refund))
                    } catch (failure: RuntimeException) { error = strings.text(friendlyError(failure)) }
                    else draft.receipt = null
                }, label = { Text(if (draft.receipt == null) strings.choose("选小票", "Add Receipt") else strings.choose("移除小票", "Remove Receipt")) }, enabled = !busy)
            }
        }
        if (showTags && mode != EditMode.RECURRING) {
            EntryTags(book.tags, tags, draft.tagInput.value, { draft.tagInput.value = it }, { tags = it })
        }
        if (!pinnedCalculator) calculator()
    }
    if (datePicker) DateDialog(date, onDismiss = { datePicker = false }) { date = it; datePicker = false }
    categoryForm?.let { item ->
        CategoryEditor(item, book, allowMove = false, onClose = { categoryForm = null }) { updated ->
            val id = createCategory(updated)
            newCategory = updated.copy(id = id)
            categoryId = id
            updated.defaultAccountId?.let { accountId = it }
        }
    }
}

@Composable
fun DateDialog(date: LocalDate, onDismiss: () -> Unit, earliestYear: Int? = null, onSelect: (LocalDate) -> Unit) {
    val locale = LocalAppStrings.current.locale
    val base = LocalContext.current
    val configuration = LocalConfiguration.current
    val localized = remember(locale, configuration) { Configuration(configuration).apply { setLocale(locale) } }
    val context = remember(base, localized) { base.createConfigurationContext(localized) }
    val years = DatePickerDefaults.YearRange
    val yearRange = minOf(years.first, date.year, earliestYear ?: date.year)..maxOf(years.last, date.year)
    CompositionLocalProvider(LocalConfiguration provides localized, LocalContext provides context) {
        key(locale, yearRange) {
            val state = rememberDatePickerState(
                initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                yearRange = yearRange,
            )
            DatePickerDialog(
                onDismissRequest = onDismiss,
                confirmButton = {
                    Button(onClick = {
                        state.selectedDateMillis?.let { onSelect(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate()) }
                    }) { Text(tr("确定", "OK")) }
                },
                dismissButton = { OutlinedButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } }
            ) {
                // The dialog owns a separate Android view and provides its own context.
                CompositionLocalProvider(LocalConfiguration provides localized, LocalContext provides context) {
                    DatePicker(state)
                }
            }
        }
    }
}
