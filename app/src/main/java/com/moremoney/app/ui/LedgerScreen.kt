@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.moremoney.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Category
import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryType
import com.moremoney.app.domain.DayFigures
import com.moremoney.app.domain.DailyBudgetResult
import com.moremoney.app.domain.DailyBudgetState
import com.moremoney.app.domain.LedgerMath
import com.moremoney.app.domain.dayFigures
import com.moremoney.app.domain.EntryAmountFilter
import com.moremoney.app.ui.theme.CardRimOverlay
import com.moremoney.app.ui.theme.CardWatermark
import com.moremoney.app.ui.theme.HeroArtwork
import com.moremoney.app.ui.theme.ThemeBadge
import com.moremoney.app.ui.theme.LocalHeroColors
import com.moremoney.app.ui.theme.LocalFinanceColors
import com.moremoney.app.ui.theme.LocalDarkAppearance
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import kotlin.math.abs

@Composable
fun LedgerScreen(book: BookData, onAdd: () -> Unit, onEntry: (Entry) -> Unit, onBudget: (YearMonth) -> Unit, toggleHidden: () -> Unit) {
    val tracking = LocalTrackAccounts.current
    val motion = LocalUiMotion.current
    var monthValue by rememberSaveable(book.ledger.id) { mutableStateOf(YearMonth.now().toString()) }
    var pickingMonth by rememberSaveable(book.ledger.id) { mutableStateOf(false) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var selectedDay by rememberSaveable(book.ledger.id, monthValue) { mutableStateOf<Int?>(null) }
    var search by rememberSaveable { mutableStateOf(false) }
    var query by remember(book.ledger.id) { mutableStateOf("") }
    var selectedCategory by rememberSaveable(book.ledger.id) { mutableStateOf<Long?>(null) }
    var selectedAccount by rememberSaveable(book.ledger.id, tracking) { mutableStateOf<Long?>(null) }
    var minimum by remember(book.ledger.id) { mutableStateOf("") }
    var maximum by remember(book.ledger.id) { mutableStateOf("") }
    var selectedType by rememberSaveable(book.ledger.id) { mutableStateOf<EntryType?>(null) }
    val strings = LocalAppStrings.current
    val hasActiveFilter = query.isNotBlank() || selectedType != null || selectedCategory != null ||
        selectedAccount != null || minimum.isNotBlank() || maximum.isNotBlank()
    val amountFilter = remember(minimum, maximum, selectedType) { EntryAmountFilter(selectedType, minimum, maximum) }
    val month = YearMonth.parse(monthValue)
    val journalEntries = remember(book.entries, tracking) { book.entries.filter { it.visibleInJournal(tracking) } }
    val monthEntries = remember(journalEntries, month) { journalEntries.filter { YearMonth.from(it.date()) == month } }
    val searchStrings = strings.takeIf { query.isNotBlank() }
    val shown = remember(book, journalEntries, monthEntries, selectedDay, calendar, hasActiveFilter, query, selectedCategory, selectedAccount, amountFilter, searchStrings) {
        val candidates = if (hasActiveFilter) journalEntries else monthEntries
        val tagQuery = query.trim().removePrefix("#")
        candidates.filter { entry ->
            (!calendar || selectedDay == null || entry.date() == month.atDay(selectedDay!!)) &&
                (!hasActiveFilter || (
                    (searchStrings == null || searchStrings.matchesUserText(entry.note, query) ||
                        book.tagNames(entry.id).any { tagQuery.isEmpty() || searchStrings.matchesUserText(it, tagQuery) }) &&
                    (selectedCategory == null || entry.categoryId == selectedCategory ||
                        book.categories.any { it.id == entry.categoryId && it.parentId == selectedCategory }) &&
                    (selectedAccount == null || entry.accountId == selectedAccount || entry.targetAccountId == selectedAccount) &&
                    amountFilter.matches(entry)
                ))
        }.groupBy { it.date() }.toSortedMap(compareByDescending { it })
    }
    val expense = monthEntries.sumOf(Entry::expenseImpact)
    val income = monthEntries.sumOf(Entry::incomeImpact)
    val budget = book.budgets.firstOrNull { it.yearMonth == monthValue && it.categoryId == null }
    val today = rememberLedgerToday()
    val budgetSummary = remember(budget, monthEntries, month, today, expense) {
        budget?.let {
            var beforeToday = 0L
            var onToday = 0L
            val days = if (month == YearMonth.from(today)) {
                monthEntries.forEach { entry ->
                    val date = entry.date()
                    if (date < today) beforeToday += entry.expenseImpact()
                    if (date == today) onToday += entry.expenseImpact()
                }
                today.lengthOfMonth() - today.dayOfMonth + 1
            } else null
            LedgerMath.dailyBudget(it.limitCents, beforeToday, onToday, expense, days)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 5.dp, bottom = LocalBottomBarScrollPadding.current),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MonthPickerBar(month, { monthValue = it.toString() }, { pickingMonth = true }, Modifier.weight(1f))
                    JournalSearchButton(search, hasActiveFilter) { search = !search }
                }
                AnimatedVisibility(
                    visible = search,
                    enter = expandVertically(uiTween(motion)) + fadeIn(uiTween(motion)),
                    exit = shrinkVertically(uiTween(motion)) + fadeOut(uiTween(motion))
                ) {
                    InfoCard {
                        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(strings.choose("备注或 #标签", "Note or #tag")) }, singleLine = true)
                        SegmentedChoices(selectedType, listOf(null, EntryType.EXPENSE, EntryType.INCOME, EntryType.REFUND),
                            { it?.let { kind -> strings.text(kind.label) } ?: strings.choose("全部", "All") }, { selectedType = it })
                        val categoryNames = book.categories.associate { it.id to (if (it.type == EntryType.INCOME)
                            strings.choose("[收] ", "[In] ") else strings.choose("[支] ", "[Out] ")) + strings.categoryName(it) }
                        val accountNames = book.accounts.associate { it.id to strings.userName(it.name) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OptionChip(selectedCategory, listOf(null) + categoryNames.keys, { categoryNames[it] ?: strings.choose("所有分类", "All Categories") }) { selectedCategory = it }
                            if (tracking) OptionChip(selectedAccount, listOf(null) + accountNames.keys, { accountNames[it] ?: strings.choose("所有账户", "All Accounts") }) { selectedAccount = it }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(minimum, { minimum = it }, Modifier.weight(1f), label = { Text(strings.choose("最低金额", "Min. Amount")) }, singleLine = true, isError = amountFilter.invalidLow)
                            OutlinedTextField(maximum, { maximum = it }, Modifier.weight(1f), label = { Text(strings.choose("最高金额", "Max. Amount")) }, singleLine = true, isError = amountFilter.invalidHigh)
                        }
                        if (hasActiveFilter) SubtleTextButton(onClick = {
                            query = ""
                            selectedType = null
                            selectedCategory = null
                            selectedAccount = null
                            minimum = ""
                            maximum = ""
                        }) { Text(tr("清空筛选", "Clear Filters")) }
                    }
                }
            }
        }
        item { MonthlyCard(expense, income, budget?.limitCents, budgetSummary, { onBudget(month) }, toggleHidden) }
        item(key = "ledger-display-mode") {
            Column {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SegmentedChoices(calendar, listOf(false, true), { if (it) strings.choose("收支月历", "Calendar") else strings.choose("按日明细", "By Day") }, { calendar = it }, Modifier.weight(1f))
                    SubtleTonalButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                        Text(strings.choose("+ 记一笔", "+ Add Entry"))
                    }
                }
                AnimatedVisibility(
                    visible = calendar,
                    enter = expandVertically(uiTween(motion), expandFrom = Alignment.Top, clip = false) + fadeIn(uiTween(motion)),
                    exit = shrinkVertically(uiTween(motion), shrinkTowards = Alignment.Top, clip = false) + fadeOut(uiTween(motion))
                ) {
                    Box(Modifier.padding(top = 12.dp)) {
                        CalendarCard(month, monthEntries, today, selectedDay) { selectedDay = if (selectedDay == it) null else it }
                    }
                }
            }
        }
        if (shown.isEmpty()) item {
            JournalEmptyState(hasActiveFilter, calendar && selectedDay != null, monthEntries.isEmpty(), onAdd)
        }
        shown.forEach { (day, entries) ->
            item(key = day.toString()) {
                SeasonalCardSurface(if (motion) Modifier.animateItem(
                    fadeInSpec = uiTween(true), placementSpec = uiTween(true), fadeOutSpec = uiTween(true)
                ) else Modifier) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            strings.day(day),
                            Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.titleMedium
                        )
                        val figures = entries.dayFigures()
                        val hidden = LocalHideMoney.current
                        val currencySymbol = LocalCurrencySymbol.current
                        val finance = LocalFinanceColors.current
                        if (hidden) Muted("****") else FlowRow(
                            modifier = Modifier.widthIn(max = 200.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            if (figures.income > 0) Text(strings.choose("收 +", "In +") + moneyLabel(figures.income, currencySymbol), color = finance.income,
                                style = MaterialTheme.typography.labelSmall)
                            if (figures.netExpense != 0L) Text(
                                (if (figures.netExpense < 0) strings.choose("净退 +", "Net refund +") else strings.choose("支 −", "Out −")) +
                                    moneyLabel(figures.netExpense, currencySymbol).removePrefix("−"),
                                color = if (figures.netExpense < 0) finance.transfer else finance.expense,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    entries.sortedByDescending { it.occurredAt }.forEach { entry ->
                        key(entry.id) {
                            HorizontalDivider(Modifier.padding(horizontal = 13.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = .35f))
                            EntryRow(book, entry, onEntry)
                        }
                    }
                }
            }
        }
    }
    if (pickingMonth) {
        YearMonthPickerDialog(month, book.earliestEntryYear(), { pickingMonth = false }) {
            monthValue = it.toString()
            pickingMonth = false
        }
    }
}

@Composable
private fun JournalSearchButton(open: Boolean, filtered: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalUiMotion.current
    val background by animateColorAsState(when {
        open -> colors.primary
        filtered -> colors.primaryContainer
        else -> colors.surface
    }, uiTween(motion), label = "Search background")
    val foreground by animateColorAsState(when {
        open -> colors.onPrimary
        filtered -> colors.onPrimaryContainer
        else -> colors.onSurface
    }, uiTween(motion), label = "Search icon color")
    val scale by animateFloatAsState(if (open && motion) 1.05f else 1f, uiTween(motion), label = "Search scale")
    val rotation by animateFloatAsState(if (open && motion) 90f else 0f, uiTween(motion), label = "Search rotation")
    val interactions = remember { MutableInteractionSource() }
    Box(contentAlignment = Alignment.Center) {
        Surface(onClick = onClick, interactionSource = interactions,
            modifier = Modifier.size(48.dp).graphicsLayer { scaleX = scale; scaleY = scale }.pressScale(interactions, .96f),
            shape = CircleShape, color = background, contentColor = foreground,
            border = if (open) BorderStroke(1.5.dp, colors.primary.copy(alpha = .45f)) else cardBorder()) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(open, transitionSpec = {
                    if (motion) (fadeIn(uiTween(true)) + scaleIn(uiTween(true), initialScale = .9f)) togetherWith
                        (fadeOut(uiTween(true)) + scaleOut(uiTween(true), targetScale = .9f))
                    else EnterTransition.None togetherWith ExitTransition.None
                }, label = "Search icon") { expanded ->
                    Icon(if (expanded) Icons.Rounded.Close else Icons.Outlined.Search,
                        if (expanded) tr("收起搜索", "Close Search") else if (filtered) tr("搜索账单，筛选已启用", "Search Entries, Filters Active")
                        else tr("搜索账单", "Search Entries"), modifier = Modifier.rotate(rotation))
                }
            }
        }
        if (!open && filtered) Box(Modifier.align(Alignment.TopEnd).padding(4.dp)
            .size(8.dp).background(LocalFinanceColors.current.expense, CircleShape))
    }
}

@Composable
private fun JournalEmptyState(searching: Boolean, viewingDay: Boolean, emptyMonth: Boolean, onAdd: () -> Unit) {
    val strings = LocalAppStrings.current
    val colors = MaterialTheme.colorScheme
    InfoCard {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(Modifier.size(52.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(
                    if (searching) Icons.Outlined.Search else Icons.AutoMirrored.Outlined.ReceiptLong,
                    null, Modifier.size(24.dp), tint = colors.onPrimaryContainer
                )
            }
            SectionTitle(when {
                searching -> strings.choose("没有符合条件的账单", "No matching entries")
                viewingDay -> strings.choose("这一天暂无账单", "No entries for this day")
                else -> strings.choose("这个月还没有账单", "No entries this month")
            })
            Text(
                if (searching) strings.choose("可以换个关键词，或放宽筛选范围。", "Try a different keyword or broaden your filters.") else strings.choose("今天的一笔收入或支出，就是一个好开始。", "Add an income or expense entry to get started."),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center
            )
            if (!searching) SubtleTonalButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (emptyMonth) strings.choose("+ 记下第一笔", "+ Add First Entry") else strings.choose("+ 记一笔", "+ Add Entry"))
            }
        }
    }
}

@Composable
private fun rememberLedgerToday(): LocalDate {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(LocalDate.now(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = ZonedDateTime.now()
                value = now.toLocalDate()
                val midnight = value.plusDays(1).atStartOfDay(now.zone)
                delay(Duration.between(now, midnight).toMillis().coerceAtLeast(1))
            }
        }
    }.value
}

@Composable
private fun MonthlyCard(
    expense: Long,
    income: Long,
    budget: Long?,
    budgetSummary: DailyBudgetResult?,
    onBudget: () -> Unit,
    toggleHidden: () -> Unit
) {
    val strings = LocalAppStrings.current
    val hero = LocalHeroColors.current
    val finance = LocalFinanceColors.current
    val hidden = LocalHideMoney.current
    val balance = income - expense
    val visibilityInteractions = remember { MutableInteractionSource() }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = hero.start,
        contentColor = hero.heroText, shadowElevation = 3.dp) {
        Box {
            HeroArtwork(Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 23.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.choose("本月结余", "Monthly Balance"), style = MaterialTheme.typography.labelLarge, color = hero.heroText)
                    Surface(onClick = toggleHidden, interactionSource = visibilityInteractions,
                        modifier = Modifier.pressScale(visibilityInteractions, .96f),
                        shape = CircleShape, color = hero.heroSoft, contentColor = hero.heroText) {
                        Text(if (hidden) strings.choose("显示金额", "Show Amounts") else strings.choose("••• 隐藏", "••• Hide"), Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(shape = CircleShape, color = hero.heroSoft) {
                        Row(Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (LocalTrackAccounts.current) strings.choose("资产", "Assets") else strings.choose("纯收支", "Cash Flow"), color = hero.heroText,
                                style = MaterialTheme.typography.labelMedium)
                            ThemeBadge(Modifier.size(16.dp), tint = hero.heroText)
                        }
                    }
                }
                AnimatedMoney(balance, hero.heroText, MaterialTheme.typography.displaySmall, showPositiveSign = true)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    HeroMetric(if (!hidden && expense < 0) strings.choose("本月净退回", "Monthly Net Refund") else strings.choose("本月支出", "Monthly Expenses"), -expense,
                        if (!hidden && expense < 0) finance.transfer else finance.expense, Modifier.weight(1f))
                    HeroMetric(strings.choose("本月收入", "Monthly Income"), income, finance.income, Modifier.weight(1f))
                }
                if (budget != null && budgetSummary != null) {
                    MonthlyBudgetCapsule(
                        label = if (hidden) strings.choose("预算", "Budget") else budgetSummary.label(strings),
                        cents = budgetSummary.amountCents,
                        fraction = ratio(expense.coerceAtLeast(0L), budget),
                        state = budgetSummary.state,
                        onClick = onBudget,
                    )
                } else {
                    val budgetInteractions = remember { MutableInteractionSource() }
                    Surface(onClick = onBudget, interactionSource = budgetInteractions,
                        modifier = Modifier.pressScale(budgetInteractions, .97f),
                        shape = CircleShape, color = hero.heroSoft) {
                        Text(strings.choose("设置月度预算", "Set Monthly Budget"), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = hero.heroText,
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

private fun DailyBudgetResult.label(strings: AppStrings): String = when (state) {
    DailyBudgetState.OVER_MONTHLY_BUDGET -> strings.choose("本月已超预算", "Over Monthly Budget")
    DailyBudgetState.MONTH_LEFT -> strings.choose("预算剩余", "Budget Left")
    DailyBudgetState.AVAILABLE_TODAY -> strings.choose("今日还可花", "Available Today")
    DailyBudgetState.PACE_MET -> if (monthEndsToday) {
        strings.choose("今日额度已满 · 本月剩余", "Today's Pace Met · Month Left")
    } else {
        strings.choose("今日额度已满 · 明日起日均", "Today's Pace Met · From Tmr")
    }
    DailyBudgetState.OVER_DAILY_PACE -> if (monthEndsToday) {
        strings.choose("今日已超日预算 · 本月剩余", "Over Daily Pace · Month Left")
    } else {
        strings.choose("今日已超日预算 · 明日起日均", "Over Daily Pace · From Tmr")
    }
}

@Composable
private fun HeroMetric(label: String, signedCents: Long, marker: Color, modifier: Modifier) {
    val hero = LocalHeroColors.current
    Surface(modifier, shape = RoundedCornerShape(14.dp), color = hero.heroSoft) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(7.dp).background(marker, CircleShape).border(0.6.dp, hero.heroText, CircleShape))
                Text(label, color = hero.heroText, style = MaterialTheme.typography.labelMedium)
            }
            AnimatedMoney(signedCents, hero.heroText, MaterialTheme.typography.bodyLarge, showPositiveSign = true)
        }
    }
}

@Composable
fun EntryRow(book: BookData, entry: Entry, onEntry: (Entry) -> Unit) {
    val strings = LocalAppStrings.current
    val category = book.categories.firstOrNull { it.id == entry.categoryId }
    val colors = MaterialTheme.colorScheme
    val motion = LocalUiMotion.current
    val actionInteractions = remember { MutableInteractionSource() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val threshold = with(LocalDensity.current) { 56.dp.toPx() }
    val latestThreshold by rememberUpdatedState(threshold)
    val tick = rememberTick()
    val latestTick by rememberUpdatedState(tick)
    val latestEntry by rememberUpdatedState(entry)
    val openEntry by rememberUpdatedState(onEntry)
    val swipe = rememberSwipeToDismissBoxState(
        confirmValueChange = {
            if (it == SwipeToDismissBoxValue.EndToStart) openEntry(latestEntry)
            false
        },
        positionalThreshold = { distance -> minOf(distance, latestThreshold) }
    )
    var rowWidth by remember { mutableIntStateOf(0) }
    var pointerHeld by remember { mutableStateOf(false) }
    val triggerDistance = minOf(rowWidth.toFloat(), threshold)
    val crossed by remember(swipe, triggerDistance) {
        derivedStateOf { swipeActionProgress(swipe.exposedDistance(), triggerDistance) >= 1f }
    }
    LaunchedEffect(swipe, triggerDistance) {
        snapshotFlow { pointerHeld && crossed }.collect { armed ->
            if (armed) latestTick()
        }
    }
    LaunchedEffect(motion, pointerHeld) {
        if (!motion && !pointerHeld && swipe.exposedDistance() > 0f) {
            // Let the release choose its Material target before skipping the return motion.
            withFrameNanos { }
            if (!pointerHeld) swipe.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }
    SwipeToDismissBox(
        state = swipe,
        modifier = Modifier.onSizeChanged { rowWidth = it.width }.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pointerHeld = true
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                    } while (event.changes.any { it.pressed })
                } finally {
                    pointerHeld = false
                }
            }
        },
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    // Only paint the area exposed by the swipe so the card watermark
                    // stays visible through the resting transaction row.
                    val exposed = swipe.exposedDistance().coerceAtMost(size.width)
                    if (exposed > 0f) {
                        if (rtl) clipRect(right = exposed) { this@drawWithContent.drawContent() }
                        else clipRect(left = size.width - exposed) { this@drawWithContent.drawContent() }
                    }
                }.background(if (crossed) colors.primary else colors.primaryContainer)
                    .padding(end = 16.dp).clearAndSetSemantics {},
                contentAlignment = Alignment.CenterEnd
            ) {
                val foreground = if (crossed) colors.onPrimary else colors.onPrimaryContainer
                Row(
                    Modifier.graphicsLayer {
                        alpha = if (motion) swipeActionProgress(swipe.exposedDistance(), triggerDistance) else 1f
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(strings.choose("账单操作", "Entry Actions"), color = foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Outlined.MoreHoriz, null, Modifier.size(22.dp).graphicsLayer {
                        val scale = if (motion) .72f + .28f * swipeActionProgress(swipe.exposedDistance(), triggerDistance) else 1f
                        scaleX = scale
                        scaleY = scale
                    }, tint = foreground)
                }
            }
        }
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { onEntry(entry) }
                .heightIn(min = 62.dp).padding(start = 13.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryMark(category, Icons.AutoMirrored.Outlined.ReceiptLong)
            Column(Modifier.weight(1.5f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        entryTitle(strings, book, entry, category), style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f, false), fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    SpecialEntryBadge(entry.type)
                }
                val note = entry.note.takeIf(String::isNotBlank)?.let(strings::userText)
                val detail = listOfNotNull(note, entryContext(strings, book, entry, LocalTrackAccounts.current)).joinToString(" · ")
                if (detail.isNotBlank()) Text(
                    detail, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                EntryAmount(entry, MaterialTheme.typography.bodyMedium)
            }
            IconButton(
                onClick = { onEntry(entry) },
                interactionSource = actionInteractions,
                modifier = Modifier.pressScale(actionInteractions, .94f),
            ) {
                Icon(Icons.Outlined.MoreHoriz, strings.choose("账单操作", "Entry Actions"))
            }
        }
    }
}

private fun SwipeToDismissBoxState.exposedDistance(): Float =
    if (dismissDirection == SwipeToDismissBoxValue.EndToStart) abs(requireOffset()) else 0f

internal fun swipeActionProgress(exposed: Float, threshold: Float): Float =
    if (exposed.isFinite() && threshold.isFinite() && threshold > 0f) (exposed / threshold).coerceIn(0f, 1f) else 0f

@Composable
fun EntrySummary(book: BookData, entry: Entry) {
    val strings = LocalAppStrings.current
    val category = book.categories.firstOrNull { it.id == entry.categoryId }
    InnerPanel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CategoryMark(category, Icons.AutoMirrored.Outlined.ReceiptLong)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(entryTitle(strings, book, entry, category), Modifier.weight(1f, false), style = MaterialTheme.typography.titleMedium)
                    SpecialEntryBadge(entry.type)
                }
                Muted(entry.date().toString())
            }
        }
        EntryAmount(entry, MaterialTheme.typography.headlineSmall)
        if (entry.note.isNotBlank()) Text(strings.userText(entry.note), style = MaterialTheme.typography.bodyMedium)
        entryContext(strings, book, entry, LocalTrackAccounts.current)?.let { Muted(it) }
    }
}

private fun entryTitle(strings: AppStrings, book: BookData, entry: Entry, category: Category?): String {
    val parent = book.categories.firstOrNull { it.id == category?.parentId }
    return listOfNotNull(parent?.let(strings::categoryName), category?.let(strings::categoryName) ?: strings.text(entry.type.label)).joinToString(" · ")
}

private fun entryContext(strings: AppStrings, book: BookData, entry: Entry, tracking: Boolean): String? {
    val source = if (tracking) book.accounts.firstOrNull { it.id == entry.accountId }?.name else null
    val target = if (tracking) book.accounts.firstOrNull { it.id == entry.targetAccountId }?.name else null
    val account = listOfNotNull(source, target).joinToString(" → ", transform = strings::userName).takeIf(String::isNotBlank)
    val tags = book.tagNames(entry.id).joinToString(" ") { "#${strings.userName(it)}" }.takeIf(String::isNotBlank)
    return listOfNotNull(account, tags).joinToString(" · ").takeIf(String::isNotBlank)
}

@Composable
private fun EntryAmount(entry: Entry, style: TextStyle) {
    val colors = LocalFinanceColors.current
    val color = when (entry.type) {
        EntryType.EXPENSE -> colors.expense
        EntryType.INCOME -> colors.income
        else -> colors.transfer
    }
    MoneyText(
        if (entry.type == EntryType.EXPENSE) -entry.amountCents else entry.amountCents,
        color = color,
        style = style.copy(textAlign = TextAlign.End),
        prefix = if (entry.type in setOf(EntryType.INCOME, EntryType.REFUND, EntryType.ADJUSTMENT) && entry.amountCents > 0) "+" else ""
    )
}

@Composable
private fun SeasonalCardSurface(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = cardBorder(),
            shadowElevation = if (LocalDarkAppearance.current) 0.dp else 1.5.dp
        ) {
            Box(Modifier.fillMaxWidth()) {
                CardWatermark(Modifier.matchParentSize())
                Column(content = content)
            }
        }
        // The ornament crosses the card border and draws into the list's spacing.
        CardRimOverlay(Modifier.matchParentSize())
    }
}

@Composable
private fun CalendarCard(month: YearMonth, entries: List<Entry>, today: LocalDate, selected: Int?, onSelect: (Int) -> Unit) {
    val days = remember(entries) { entries.groupBy { it.date().dayOfMonth }.mapValues { it.value.dayFigures() } }
    val offset = month.atDay(1).dayOfWeek.value - 1
    val todayDay = today.takeIf { YearMonth.from(it) == month }?.dayOfMonth
    val palette = MaterialTheme.colorScheme
    val finance = LocalFinanceColors.current
    val hide = LocalHideMoney.current
    val strings = LocalAppStrings.current
    val motion = LocalUiMotion.current
    val tick = rememberTick()
    val todayDescription = strings.choose("今天", "Today")
    SeasonalCardSurface {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 11.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.End)) {
                Text(strings.month(month), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Text(strings.choose("● 收入(+)", "● Income (+)"), color = finance.income, style = MaterialTheme.typography.labelSmall)
                Text(strings.choose("● 支出(−)", "● Expenses (−)"), color = finance.expense, style = MaterialTheme.typography.labelSmall)
            }
            Row(Modifier.fillMaxWidth()) {
                val weekdays = if (strings.english) listOf("M", "Tu", "W", "Th", "F", "Sa", "Su") else listOf("一", "二", "三", "四", "五", "六", "日")
                weekdays.forEach { weekday ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Muted(weekday) }
                }
            }
            List(offset + month.lengthOfMonth()) { it + 1 - offset }.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(7) { index ->
                        val day = week.getOrNull(index)
                        if (day == null || day < 1) Spacer(Modifier.weight(1f))
                        else {
                            val figures = days[day] ?: DayFigures(0, 0)
                            val selectedDay = selected == day
                            val tint = when {
                                selectedDay -> palette.primaryContainer
                                hide -> palette.surface
                                figures.income > 0 -> finance.income.copy(alpha = .09f)
                                figures.netExpense < 0 -> finance.transfer.copy(alpha = .09f)
                                figures.netExpense > 0 -> finance.expense.copy(alpha = .08f)
                                else -> palette.surface
                            }
                            val animatedTint by animateColorAsState(tint, uiTween(motion, 150), label = "Calendar day tint")
                            val border by animateColorAsState(
                                if (selectedDay) palette.primary else palette.outline.copy(alpha = .32f),
                                uiTween(motion, 150), label = "Calendar day outline"
                            )
                            val shape = RoundedCornerShape(8.dp)
                            val interactions = remember { MutableInteractionSource() }
                            Column(
                                Modifier.weight(1f).heightIn(min = 56.dp)
                                    .then(if (day == todayDay) Modifier.semantics { stateDescription = todayDescription } else Modifier)
                                    .selectable(selected = selectedDay, role = Role.Button,
                                        interactionSource = interactions, indication = null) {
                                        tick()
                                        onSelect(day)
                                    }
                                    .selectionPop(selectedDay, pulseScale = .96f)
                                    .pressScale(interactions, .96f)
                                    .clip(shape).background(if (hide) tint else animatedTint).border(1.dp, border, shape)
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Top
                            ) {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(day.toString(), style = MaterialTheme.typography.labelMedium)
                                    if (day == todayDay) Box(
                                        Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 2.dp)
                                            .size(5.dp).background(palette.primary, CircleShape)
                                    )
                                }
                                if (hide && day in days) Muted("****")
                                if (!hide) {
                                    figures.calendarIncome(strings.english)?.let { CalendarAmount(it, finance.income) }
                                    figures.calendarExpense(strings.english)?.let { CalendarAmount(it, if (figures.netExpense < 0) finance.transfer else finance.expense) }
                                }
                            }
                        }
                    }
                }
            }
            if (selected != null) Muted(strings.choose("查看 ${month.monthValue} 月 ${selected} 日，点同一天取消筛选。", "Showing ${strings.day(month.atDay(selected))}. Tap the day again to clear."))
        }
    }
}

@Composable
private fun CalendarAmount(label: String, color: androidx.compose.ui.graphics.Color) {
    // A measured single line also fits six-character values on narrow seven-column phones.
    androidx.compose.foundation.text.BasicText(
        label, color = { color }, maxLines = 1, softWrap = false,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 11.sp, stepSize = .5.sp)
    )
}
