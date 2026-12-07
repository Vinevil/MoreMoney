@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.moremoney.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Category
import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryType
import com.moremoney.app.domain.topNetExpenses
import com.moremoney.app.ui.theme.LocalFinanceColors
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters.previousOrSame
import kotlin.math.atan2
import kotlin.math.sqrt

private enum class Period(val zh: String, val en: String) {
    WEEK("按周", "Week"), MONTH("按月", "Month"), YEAR("按年", "Year"), CUSTOM("自定义", "Custom")
}

private data class DateRange(val start: LocalDate, val end: LocalDate) {
    val days: Long get() = ChronoUnit.DAYS.between(start, end) + 1
    operator fun contains(date: LocalDate) = date >= start && date <= end
    fun label(strings: AppStrings): String {
        val first = strings.shortDate(start)
        if (start == end) return first
        val last = strings.shortDate(end)
        return strings.choose("$first 至 $last", "$first – $last")
    }
}

private fun AppStrings.shortDate(date: LocalDate): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date)

private fun Period.range(anchor: LocalDate): DateRange = when (this) {
    Period.WEEK -> anchor.with(previousOrSame(DayOfWeek.MONDAY)).let { DateRange(it, it.plusDays(6)) }
    Period.MONTH, Period.CUSTOM -> DateRange(anchor.withDayOfMonth(1), YearMonth.from(anchor).atEndOfMonth())
    Period.YEAR -> DateRange(anchor.withDayOfYear(1), LocalDate.of(anchor.year, 12, 31))
}

private fun Period.move(anchor: LocalDate, offset: Long): LocalDate = when (this) {
    Period.WEEK -> anchor.plusWeeks(offset)
    Period.MONTH, Period.CUSTOM -> anchor.plusMonths(offset)
    Period.YEAR -> anchor.plusYears(offset)
}

private data class CategoryTotal(
    val id: Long?,
    val cents: Long,
    val previousCents: Long,
    val entries: List<Entry>,
    val children: List<CategoryTotal> = emptyList(),
    val incomeMode: Boolean = false,
    val directEntries: Boolean = false,
) {
    fun label(strings: AppStrings, category: Category?): String = when {
        directEntries -> strings.choose("直接归类", "Direct Entries")
        category != null -> strings.categoryName(category)
        else -> strings.choose("未分类", "Uncategorized")
    }
}

private data class StatDetail(
    val title: (AppStrings) -> String,
    val entries: List<Entry>,
    val categories: List<CategoryTotal> = emptyList(),
)

private data class TrendBin(val range: DateRange, val entries: List<Entry>) {
    val income = entries.sumOf(Entry::incomeImpact)
    val expense = entries.sumOf(Entry::expenseImpact)
}

@Composable
fun StatsScreen(book: BookData, onEntry: (Entry) -> Unit) {
    val strings = LocalAppStrings.current
    val tick = rememberTick()
    val today = LocalDate.now()
    var period by rememberSaveable(book.ledger.id) { mutableStateOf(Period.MONTH) }
    var anchorDay by rememberSaveable(book.ledger.id) { mutableStateOf(today.toEpochDay()) }
    var customStartDay by rememberSaveable(book.ledger.id) { mutableStateOf(today.withDayOfMonth(1).toEpochDay()) }
    var customEndDay by rememberSaveable(book.ledger.id) { mutableStateOf(today.toEpochDay()) }
    var pickingDate by remember { mutableStateOf<String?>(null) }
    var pickingPeriod by rememberSaveable(book.ledger.id) { mutableStateOf(false) }
    var incomeMode by rememberSaveable(book.ledger.id) { mutableStateOf(false) }
    var detail by remember(book.ledger.id) { mutableStateOf<StatDetail?>(null) }
    val anchor = LocalDate.ofEpochDay(anchorDay)
    val range = if (period == Period.CUSTOM) {
        DateRange(LocalDate.ofEpochDay(customStartDay), LocalDate.ofEpochDay(customEndDay))
    } else period.range(anchor)
    val previousRange = if (period == Period.CUSTOM) {
        DateRange(range.start.minusDays(range.days), range.start.minusDays(1))
    } else period.range(period.move(anchor, -1L))
    val trackAccounts = LocalTrackAccounts.current
    val entriesByDate = remember(book.entries, trackAccounts) {
        book.entries.filter { it.visibleInJournal(trackAccounts) }.groupBy(Entry::date)
    }
    val current = remember(entriesByDate, range) { entriesByDate.filterKeys { it in range }.values.flatten() }
    val previous = remember(entriesByDate, previousRange) { entriesByDate.filterKeys { it in previousRange }.values.flatten() }
    val categoryById = remember(book.categories) { book.categories.associateBy(Category::id) }
    val ranked = remember(current, previous, categoryById, incomeMode) {
        categoryTotals(categoryById, current, previous, incomeMode)
    }
    val trends = remember(current, period, range) { trendBins(current, period, range) }
    val netExpense = remember(current) { current.sumOf(Entry::expenseImpact) }
    val income = remember(current) { current.sumOf(Entry::incomeImpact) }
    val hide = LocalHideMoney.current
    val colors = LocalFinanceColors.current

    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalBottomBarScrollPadding.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            InfoCard {
                SectionTitle(tr("收支统计", "Income & Expenses"))
                SegmentedChoices(period, Period.entries, { strings.choose(it.zh, it.en) }, { period = it })
                if (period == Period.CUSTOM) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SubtleOutlinedButton(onClick = { pickingDate = "start" }, modifier = Modifier.heightIn(min = 48.dp)) {
                            val date = strings.shortDate(range.start)
                            Text(tr("起始 $date", "From $date"))
                        }
                        SubtleOutlinedButton(onClick = { pickingDate = "end" }, modifier = Modifier.heightIn(min = 48.dp)) {
                            val date = strings.shortDate(range.end)
                            Text(tr("结束 $date", "To $date"))
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val previousInteractions = remember { MutableInteractionSource() }
                        val nextInteractions = remember { MutableInteractionSource() }
                        FilledTonalIconButton(onClick = {
                            tick()
                            anchorDay = period.move(LocalDate.ofEpochDay(anchorDay), -1).toEpochDay()
                        }, interactionSource = previousInteractions, modifier = Modifier.pressScale(previousInteractions, .96f)) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, tr("上期", "Previous period"))
                        }
                        val label = when (period) {
                            Period.MONTH -> LocalAppStrings.current.month(YearMonth.from(anchor))
                            Period.YEAR -> tr("${anchor.year} 年", "${anchor.year}")
                            Period.WEEK, Period.CUSTOM -> range.label(strings)
                        }
                        PeriodPickerButton(label, { pickingPeriod = true }, Modifier.weight(1f),
                            periodStart = range.start, periodEnd = range.end)
                        FilledTonalIconButton(onClick = {
                            tick()
                            anchorDay = period.move(LocalDate.ofEpochDay(anchorDay), 1).toEpochDay()
                        }, interactionSource = nextInteractions, modifier = Modifier.pressScale(nextInteractions, .96f)) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, tr("下期", "Next period"))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Muted(if (!hide && netExpense < 0) tr("净退回", "Net Refunds") else tr("净支出", "Net Expenses"))
                        FlowMoney(netExpense, false)
                    }
                    Column(Modifier.weight(1f)) {
                        Muted(tr("收入", "Income"))
                        FlowMoney(income, true)
                    }
                }
                ActionDivider()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Muted(tr("结余（收入 − 净支出）", "Balance (Income − Net Expenses)"), Modifier.weight(1f))
                    val balance = income - netExpense
                    MoneyText(balance, color = if (hide || balance == 0L) MaterialTheme.colorScheme.onSurface
                        else if (balance < 0) colors.expense else colors.income,
                        prefix = if (balance > 0) "+" else "")
                }
            }
        }
        item {
            InfoCard {
                SectionTitle(tr("分类构成", "By Category"))
                SegmentedChoices(incomeMode, listOf(false, true),
                    { if (it) strings.choose("收入", "Income") else strings.choose("支出", "Expenses") }, { incomeMode = it })
                val hasShares = ranked.any { it.cents > 0 }
                if (hide || hasShares) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CategoryRings(ranked, categoryById, range, period, incomeMode,
                            if (incomeMode) income else netExpense) { detail = it.details(categoryById[it.id]) }
                    }
                    if (!hide) Muted(tr("外环为一级分类，内环为二级分类。点按图表或排行查看流水。", "The outer ring shows categories. The inner ring shows subcategories. Tap the chart or a ranking to see entries."))
                }
                if (!hide && ranked.any { it.cents < 0 }) Muted(tr("净退回用「净退 +」标注，单独列在排行中。", "Net refunds appear separately in the ranking with a plus sign."))
                if (ranked.isEmpty()) Muted(if (incomeMode) tr("这段时间没有收入。", "No income for this period.")
                    else tr("这段时间没有支出或退款。", "No expenses or refunds for this period."))
                val positiveTotal = ranked.sumOf { it.cents.coerceAtLeast(0) }
                ranked.forEachIndexed { index, category ->
                    key(category.id, incomeMode) {
                        if (index > 0) ActionDivider()
                        CategoryRankingRow(category, categoryById[category.id], positiveTotal) {
                            detail = category.details(categoryById[category.id])
                        }
                    }
                }
            }
        }
        item {
            TrendCard(trends, period) { bin -> detail = StatDetail(bin.range::label, bin.entries) }
        }
        item {
            HeatmapCard(range.end.year, entriesByDate) { day ->
                detail = StatDetail({ labels ->
                    val date = labels.shortDate(day)
                    labels.choose("$date 流水", "Entries for $date")
                }, entriesByDate[day].orEmpty())
            }
        }
        item {
            TagAndTopCard(book, current, { detail = it }, onEntry)
        }
    }

    if (pickingPeriod) {
        val close = { pickingPeriod = false }
        when (period) {
            Period.MONTH -> YearMonthPickerDialog(YearMonth.from(anchor), book.earliestEntryYear(), close) {
                anchorDay = moveAnchorToMonth(anchor, it).toEpochDay()
                close()
            }
            Period.YEAR -> YearPickerDialog(anchor.year, book.earliestEntryYear(), close) {
                anchorDay = anchor.withYear(it).toEpochDay()
                close()
            }
            Period.WEEK -> DateDialog(anchor, close, earliestYear = book.earliestEntryYear()) {
                anchorDay = it.toEpochDay()
                close()
            }
            Period.CUSTOM -> Unit
        }
    }
    pickingDate?.let { target ->
        DateDialog(if (target == "start") range.start else range.end, { pickingDate = null }) { date ->
            val day = date.toEpochDay()
            if (target == "start") {
                customStartDay = day
                customEndDay = maxOf(customEndDay, day)
            } else {
                customEndDay = day
                customStartDay = minOf(customStartDay, day)
            }
            pickingDate = null
        }
    }
    detail?.let { selected ->
        StatDetails(book, selected, categoryById, { detail = null }) {
            detail = null
            onEntry(it)
        }
    }
}

private fun categoryTotals(
    metadata: Map<Long, Category>,
    current: List<Entry>,
    previous: List<Entry>,
    incomeMode: Boolean,
): List<CategoryTotal> {
    val amount: (Entry) -> Long = if (incomeMode) Entry::incomeImpact else Entry::expenseImpact
    fun parents(entries: List<Entry>) = entries.filter { amount(it) != 0L }.groupBy { entry ->
        val category = metadata[entry.categoryId]
        category?.parentId ?: category?.id
    }
    val priorParents = parents(previous)
    return parents(current).map { (parent, entries) ->
        val prior = priorParents[parent].orEmpty()
        val children = entries.groupBy { it.categoryId }.map { (id, list) ->
            CategoryTotal(id, list.sumOf(amount), prior.filter { it.categoryId == id }.sumOf(amount), list,
                incomeMode = incomeMode, directEntries = id == parent)
        }.sortedByDescending { it.cents }
        CategoryTotal(
            parent, entries.sumOf(amount), prior.sumOf(amount), entries, children, incomeMode,
        )
    }.sortedByDescending { it.cents }
}

private fun CategoryTotal.details(category: Category?): StatDetail = StatDetail(
    { strings -> label(strings, category) },
    entries,
    children.takeIf { totals -> totals.any { it.id != id } }.orEmpty(),
)

private fun trendBins(entries: List<Entry>, period: Period, range: DateRange): List<TrendBin> {
    val windows = if (period == Period.YEAR) {
        (1..12).map { month ->
            val ym = YearMonth.of(range.start.year, month)
            DateRange(ym.atDay(1), ym.atEndOfMonth())
        }
    } else {
        val daysPerBin = (range.days + 30L) / 31L
        generateSequence(range.start) { it.plusDays(daysPerBin).takeIf { next -> next <= range.end } }
            .map { start -> DateRange(start, minOf(range.end, start.plusDays(daysPerBin - 1L))) }.toList()
    }
    val buckets = entries.groupBy { entry ->
        val date = entry.date()
        windows.indexOfFirst { date in it }
    }
    return windows.mapIndexed { index, window -> TrendBin(window, buckets[index].orEmpty()) }
}

private const val OUTER_RING_RADIUS = .43f
private const val INNER_RING_RADIUS = .29f
private const val RING_STROKE = .084f

private data class RingSelection(val inner: Boolean, val categoryId: Long?)

private data class Wedge(val category: CategoryTotal, val start: Float, val sweep: Float, val color: Color) {
    private val gap = if (sweep >= 359.99f) 0f else minOf(sweep * .15f, 1.8f)
    val arcStart = start + gap / 2f
    val arcSweep = sweep - gap
}

internal fun revealedRingSweep(start: Float, sweep: Float, reveal: Float): Float =
    (reveal - start).coerceIn(0f, sweep)

private fun ringWedges(totals: List<CategoryTotal>, accentById: Map<Long?, Color>): Pair<List<Wedge>, List<Wedge>> {
    val positive = totals.sumOf { it.cents.coerceAtLeast(0L) }
    var angle = 0f
    val parents = totals.mapNotNull { category ->
        if (category.cents <= 0L) return@mapNotNull null
        val sweep = ratio(category.cents, positive) * 360f
        Wedge(category, angle, sweep, accentById.getValue(category.id)).also { angle += sweep }
    }
    val children = parents.flatMap { parent ->
        val visibleChildren = parent.category.children.filter { it.cents > 0L }
        val total = visibleChildren.sumOf { it.cents }
        var start = parent.start
        visibleChildren.map { child ->
            val sweep = ratio(child.cents, total) * parent.sweep
            Wedge(child, start, sweep, accentById.getValue(child.id)).also { start += sweep }
        }
    }
    return parents to children
}

@Composable
private fun CategoryRings(
    totals: List<CategoryTotal>, categories: Map<Long, Category>, range: DateRange, period: Period,
    incomeMode: Boolean, totalCents: Long, onSelect: (CategoryTotal) -> Unit,
) {
    val motion = LocalUiMotion.current
    val hidden = LocalHideMoney.current
    val chartTotals = if (hidden) emptyList() else totals
    val accentById = (chartTotals.flatMap { parent -> listOf(parent.id) + parent.children.map { it.id } }).distinct()
        .associateWith { categoryAccent(categories[it]) }
    val (parents, children) = remember(chartTotals, accentById) { ringWedges(chartTotals, accentById) }
    val centerTrack = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.onSurface
    val select by rememberUpdatedState(onSelect)
    val tick by rememberUpdatedState(rememberTick())
    var chosen by remember(range, period, incomeMode, chartTotals) { mutableStateOf<RingSelection?>(null) }
    val reveal = remember { Animatable(0f) }
    val emphasis = remember(chosen) { Animatable(if (chosen == null) 1f else 0f) }
    LaunchedEffect(range, period, incomeMode, motion, hidden) {
        if (!motion || hidden) reveal.snapTo(360f) else {
            reveal.snapTo(0f)
            reveal.animateTo(360f, uiTween(true, 200))
        }
    }
    LaunchedEffect(emphasis, motion) {
        if (!motion) emphasis.snapTo(1f)
        else emphasis.animateTo(1f, uiTween(true, 150))
    }
    val description = if (hidden) tr("金额已隐藏", "Amounts Hidden")
        else tr("分类双环图，分类排行也可选择", "Category chart. You can also select from the ranking.")

    Box(Modifier.size(184.dp), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.matchParentSize()
                .semantics { contentDescription = description }
                .pointerInput(parents, children, hidden, motion) {
                    if (hidden) return@pointerInput
                    detectTapGestures { tap ->
                        val x = tap.x - size.width / 2f
                        val y = tap.y - size.height / 2f
                        val radius = sqrt(x * x + y * y) / minOf(size.width, size.height)
                        val outer = radius in (OUTER_RING_RADIUS - .055f)..(OUTER_RING_RADIUS + .055f)
                        val inner = radius in (INNER_RING_RADIUS - .055f)..(INNER_RING_RADIUS + .055f)
                        if (outer || inner) {
                            val degrees = ((Math.toDegrees(atan2(y.toDouble(), x.toDouble())) + 450.0) % 360.0).toFloat()
                            val limit = if (motion) reveal.value else 360f
                            (if (inner) children else parents).firstOrNull { slice ->
                                degrees >= slice.arcStart && degrees < slice.arcStart +
                                    revealedRingSweep(slice.arcStart, slice.arcSweep, limit)
                            }?.let { slice ->
                                chosen = RingSelection(inner, slice.category.id)
                                tick()
                                select(slice.category)
                            }
                        }
                    }
                },
        ) {
            val outerRadius = size.minDimension * OUTER_RING_RADIUS
            val innerRadius = size.minDimension * INNER_RING_RADIUS
            val strokeWidth = size.minDimension * RING_STROKE
            drawCircle(centerTrack, radius = outerRadius, style = Stroke(strokeWidth))
            drawCircle(centerTrack, radius = innerRadius, style = Stroke(strokeWidth))
            val limit = if (motion) reveal.value else 360f
            fun drawSlices(slices: List<Wedge>, radius: Float, inner: Boolean) {
                val selected = chosen
                slices.forEach { slice ->
                    val sweep = revealedRingSweep(slice.arcStart, slice.arcSweep, limit)
                    if (sweep > 0f) {
                        val amount = if (selected != null && selected.inner == inner && selected.categoryId == slice.category.id) {
                            if (motion) emphasis.value else 1f
                        } else 0f
                        drawArc(lerp(slice.color, highlight, .14f * amount), slice.arcStart - 90f, sweep,
                            useCenter = false, topLeft = center - Offset(radius, radius),
                            size = Size(radius * 2f, radius * 2f), style = Stroke(strokeWidth * (1f + .21f * amount)))
                    }
                }
            }
            drawSlices(parents, outerRadius, false)
            drawSlices(children, innerRadius, true)
        }
        Column(Modifier.widthIn(max = 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (incomeMode) tr("总收入", "Total Income") else tr("总净支出", "Total Net Expenses"),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (hidden) "****" else moneyLabel(totalCents, LocalCurrencySymbol.current), color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CategoryRankingRow(total: CategoryTotal, category: Category?, positiveTotal: Long, onClick: () -> Unit) {
    val hide = LocalHideMoney.current
    val strings = LocalAppStrings.current
    val fraction = ratio(total.cents.coerceAtLeast(0), positiveTotal).coerceIn(0f, 1f)
    val motion = LocalUiMotion.current
    val bar by animateFloatAsState(fraction, uiTween(motion), label = "category share")
    val share = (fraction * 100).toInt()
    val change = changeLabel(total.cents, total.previousCents, strings)
    val colors = MaterialTheme.colorScheme
    val color = categoryAccent(category)
    val interactions = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .pressScale(interactions, .98f).clip(RoundedCornerShape(10.dp)).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(8.dp)) { drawCircle(color) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(total.label(strings, category), fontWeight = FontWeight.SemiBold)
            val count = strings.choose("${total.entries.size} 笔",
                if (total.entries.size == 1) "1 entry" else "${total.entries.size} entries")
            Muted(if (hide) count else strings.choose("$count · 占 $share% · $change", "$count · $share% share · $change"))
            if (!hide) Canvas(
                Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(colors.surfaceVariant)
            ) {
                val width = size.width * (if (motion) bar else fraction)
                if (width > 0f) drawRoundRect(color, size = Size(width, size.height), cornerRadius = CornerRadius(size.height / 2f))
            }
        }
        FlowMoney(total.cents, total.incomeMode, Modifier.widthIn(max = 112.dp), withLabel = !total.incomeMode && total.cents < 0)
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
    }
}

private fun changeLabel(now: Long, before: Long, strings: AppStrings): String {
    if (before <= 0L) return if (now > 0L) strings.choose("上期无正额", "No positive amount last period")
        else strings.choose("较上期 —", "— vs last period")
    val previous = BigDecimal.valueOf(before)
    val percent = BigDecimal.valueOf(now).subtract(previous).movePointRight(2)
        .divide(previous, 0, RoundingMode.HALF_UP).toPlainString()
    val signed = if (percent.startsWith('-') || percent == "0") percent else "+$percent"
    return strings.choose("较上期 $signed%", "$signed% vs last period")
}

private fun visualColumn(index: Int, columns: Int, rtl: Boolean): Int = if (rtl) columns - 1 - index else index

internal fun chartColumnAt(x: Float, width: Float, columns: Int, rtl: Boolean): Int? {
    if (columns <= 0 || width <= 0f || !x.isFinite() || x < 0f || x >= width) return null
    val column = (x / width * columns).toInt().coerceIn(0, columns - 1)
    return visualColumn(column, columns, rtl)
}

private data class TrendPoint(val expense: Float, val income: Float)

private data class TrendHeights(val zero: Float, val average: Float, val points: List<TrendPoint>) {
    fun interpolate(target: TrendHeights, progress: Float) = TrendHeights(
        lerpChart(zero, target.zero, progress), lerpChart(average, target.average, progress),
        target.points.mapIndexed { index, next ->
            val previous = points.getOrNull(index)
            TrendPoint(lerpChart(previous?.expense ?: zero, next.expense, progress),
                lerpChart(previous?.income ?: zero, next.income, progress))
        }
    )
}

private fun lerpChart(start: Float, end: Float, progress: Float): Float = start + (end - start) * progress

private fun trendHeights(bins: List<TrendBin>): TrendHeights {
    val low = minOf(0L, bins.minOfOrNull { it.expense } ?: 0L).toDouble()
    val high = maxOf(1L, bins.maxOfOrNull { maxOf(it.expense, it.income) } ?: 0L).toDouble()
    fun y(cents: Long): Float = ((high - cents.toDouble()) / (high - low)).toFloat()
    val average = bins.sumOf { it.expense } / bins.size.coerceAtLeast(1)
    return TrendHeights(y(0), y(average), bins.map { TrendPoint(y(it.expense), y(it.income)) })
}

@Composable
private fun TrendCard(bins: List<TrendBin>, period: Period, onBin: (TrendBin) -> Unit) {
    val strings = LocalAppStrings.current
    val hide = LocalHideMoney.current
    val finance = LocalFinanceColors.current
    val guide = MaterialTheme.colorScheme.outline
    val highlight = MaterialTheme.colorScheme.primary
    val motion = LocalUiMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tick by rememberUpdatedState(rememberTick())
    var selected by remember(bins) { mutableIntStateOf(-1) }
    InfoCard {
        SectionTitle(tr("收支趋势", "Income & Expense Trends"))
        if (hide) {
            Muted(tr("金额已隐藏", "Amounts Hidden"))
            return@InfoCard
        }
        if (bins.isEmpty()) return@InfoCard
        val intervalLabel = when {
            period == Period.YEAR -> tr("月均", "Monthly Average")
            bins.all { it.range.days == 1L } -> tr("日均", "Daily Average")
            else -> tr("每组平均", "Average per Group")
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("净支出", "Net Expenses"), color = finance.expense, style = MaterialTheme.typography.bodySmall)
            Text(tr("收入", "Income"), color = finance.income, style = MaterialTheme.typography.bodySmall)
            Muted(tr("虚线 · ${intervalLabel}净支出", "Dashed Line · $intervalLabel Net Expenses"))
        }
        val next = remember(bins) { trendHeights(bins) }
        val progress = remember { Animatable(1f) }
        var from by remember { mutableStateOf(next) }
        var target by remember { mutableStateOf(next) }
        LaunchedEffect(next, motion) {
            if (!motion) {
                from = next
                target = next
                progress.snapTo(1f)
            } else if (target != next) {
                from = from.interpolate(target, progress.value)
                target = next
                progress.snapTo(0f)
                progress.animateTo(1f, uiTween(true))
            }
        }
        val inactiveAlpha by animateFloatAsState(if (selected < 0) 1f else .42f, uiTween(motion, 150), label = "trend selection")
        val description = tr("收支趋势柱状图，点按一组可查看", "Income and expenses bar chart. Select a group to view entries.")
        Canvas(
            Modifier.fillMaxWidth().height(128.dp)
                .semantics { contentDescription = description }
                .pointerInput(bins, rtl) {
                    detectTapGestures { position ->
                        chartColumnAt(position.x, size.width.toFloat(), bins.size, rtl)?.let { index ->
                            selected = if (selected == index) -1 else index
                            tick()
                        }
                    }
                },
        ) {
            val source = if (motion) from else next
            val destination = if (motion) target else next
            val fraction = if (motion) progress.value else 1f
            val slot = size.width / bins.size
            val zero = lerpChart(source.zero, destination.zero, fraction) * size.height
            val average = lerpChart(source.average, destination.average, fraction) * size.height
            val picked = selected
            if (picked in bins.indices) {
                val column = visualColumn(picked, bins.size, rtl)
                drawRoundRect(highlight.copy(alpha = .15f), Offset((column + .05f) * slot, 0f),
                    Size(slot * .90f, size.height), CornerRadius(4.dp.toPx()))
            }
            drawLine(guide, Offset(0f, zero), Offset(size.width, zero), 1.dp.toPx())
            drawLine(guide, Offset(0f, average), Offset(size.width, average), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
            bins.forEachIndexed { index, bin ->
                val previous = source.points.getOrNull(index)
                val nextPoint = destination.points.getOrNull(index)
                val column = visualColumn(index, bins.size, rtl)
                val alpha = if (index == picked) 1f else if (motion) inactiveAlpha else if (picked < 0) 1f else .42f
                fun bar(oldY: Float?, newY: Float?, color: Color, offset: Float) {
                    val position = lerpChart(oldY ?: source.zero, newY ?: destination.zero, fraction) * size.height
                    val top = minOf(zero, position)
                    val height = maxOf(zero, position) - top
                    if (height > 0f) drawRoundRect(color.copy(alpha = alpha), Offset((column + offset) * slot, top),
                        Size(slot * .32f, height), CornerRadius(2.dp.toPx()))
                }
                bar(previous?.expense, nextPoint?.expense, if (bin.expense < 0) finance.transfer else finance.expense, .14f)
                bar(previous?.income, nextPoint?.income, finance.income, .52f)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Muted(strings.shortDate(bins.first().range.start))
            Muted(strings.shortDate(bins.last().range.end))
        }
        bins.getOrNull(selected)?.let { bin ->
            val interactions = remember { MutableInteractionSource() }
            Muted(bin.range.label(strings))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowMoney(bin.expense, false, withLabel = true)
                FlowMoney(bin.income, true, withLabel = true)
            }
            FilledTonalButton(
                onClick = { onBin(bin) },
                modifier = Modifier.heightIn(min = 48.dp).pressScale(interactions, .96f),
                interactionSource = interactions,
            ) {
                val count = bin.entries.size
                Text(tr("查看 $count 笔流水", if (count == 1) "View 1 Entry" else "View $count Entries"))
            }
        }
    }
}

internal fun heatmapDayAt(
    x: Float, y: Float, width: Float, weeks: Int, leading: Int, days: Int, gap: Float, rtl: Boolean
): Int? {
    val column = chartColumnAt(x, width, weeks, rtl) ?: return null
    val slot = width / weeks
    if (!y.isFinite() || y < 0f || y >= slot * 7) return null
    val row = (y / slot).toInt()
    val visual = visualColumn(column, weeks, rtl)
    if (x - visual * slot >= slot - gap || y - row * slot >= slot - gap) return null
    return (column * 7 + row - leading).takeIf { it in 0 until days }
}

@Composable
private fun HeatmapCard(year: Int, entriesByDate: Map<LocalDate, List<Entry>>, onDay: (LocalDate) -> Unit) {
    val strings = LocalAppStrings.current
    val first = LocalDate.of(year, 1, 1)
    val leading = first.dayOfWeek.ordinal
    val weeks = (first.lengthOfYear() + leading + 6) / 7
    val totals = remember(year, entriesByDate) {
        entriesByDate.filterKeys { it.year == year }.mapValues { it.value.sumOf(Entry::expenseImpact).coerceAtLeast(0L) }
    }
    val max = totals.values.maxOrNull() ?: 0L
    val base = MaterialTheme.colorScheme.surfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.onSurface
    val hidden = LocalHideMoney.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val motion = LocalUiMotion.current
    var picker by remember { mutableStateOf(false) }
    var selected by remember(year) { mutableStateOf<LocalDate?>(null) }
    val select by rememberUpdatedState(onDay)
    val tick by rememberUpdatedState(rememberTick())
    val selectionAlpha by animateFloatAsState(if (selected != null) 1f else 0f, uiTween(motion, 150), label = "heatmap selection")
    fun selectDay(day: LocalDate) {
        selected = day.takeIf { it.year == year }
        tick()
        select(day)
    }
    InfoCard {
        SectionTitle(tr("$year 年度消费热力图", "$year Spending Heatmap"))
        if (hidden) {
            Muted(tr("金额已隐藏", "Amounts Hidden"))
            return@InfoCard
        }
        Muted(tr("颜色越深，当天净支出越高。横向滑动查看全年。", "Darker cells mean higher net expenses. Swipe sideways to view the full year."))
        Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Box(Modifier.width((weeks * 13).dp)) {
                (1..12).forEach { month ->
                    val index = (first.withMonth(month).dayOfYear - 1 + leading) / 7
                    Muted(tr("${month}月", Month.of(month).getDisplayName(TextStyle.SHORT, strings.locale)),
                        Modifier.offset(x = (index * 13).dp))
                }
            }
            val description = tr("$year 年消费热力图，点按日期查看流水", "$year spending heatmap. Select a date to view entries.")
            Canvas(
                Modifier.width((weeks * 13).dp).height(91.dp)
                    .semantics { contentDescription = description }
                    .pointerInput(year, weeks, rtl) {
                        detectTapGestures { position ->
                            val day = heatmapDayAt(position.x, position.y, size.width.toFloat(), weeks,
                                leading, first.lengthOfYear(), 2.dp.toPx(), rtl)
                            day?.let { selectDay(first.plusDays(it.toLong())) }
                        }
                    }
            ) {
                val slot = size.width / weeks
                val cell = slot - 2.dp.toPx()
                val selectedDate = selected
                val stroke = 1.5.dp.toPx()
                val corners = CornerRadius(2.dp.toPx())
                repeat(first.lengthOfYear()) { day ->
                    val date = first.plusDays(day.toLong())
                    val value = totals[date] ?: 0L
                    val position = day + leading
                    val color = if (value == 0L) base else lerp(base, accent, .24f + .76f * ratio(value, max))
                    val topLeft = Offset(visualColumn(position / 7, weeks, rtl) * slot, (position % 7) * slot)
                    drawRoundRect(color, topLeft, Size(cell, cell), corners)
                    if (date == selectedDate) {
                        val alpha = if (motion) selectionAlpha else 1f
                        drawRoundRect(outline.copy(alpha = alpha), topLeft + Offset(stroke / 2f, stroke / 2f),
                            Size(cell - stroke, cell - stroke), corners, style = Stroke(stroke))
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.End),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Muted(tr("少", "Less"))
            repeat(5) { index ->
                Box(
                    Modifier.size(10.dp)
                        .background(lerp(base, accent, index * 0.25f), RoundedCornerShape(2.dp))
                        .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                )
            }
            Muted(tr("多", "More"))
        }
        val interactions = remember { MutableInteractionSource() }
        FilledTonalButton(
            onClick = { picker = true },
            modifier = Modifier.heightIn(min = 48.dp).pressScale(interactions, .96f),
            interactionSource = interactions,
        ) {
            Text(tr("按日期查看流水", "View Entries by Date"))
        }
    }
    if (picker) DateDialog(LocalDate.now().takeIf { it.year == year } ?: first, { picker = false }) {
        picker = false
        selectDay(it)
    }
}

@Composable
private fun TagAndTopCard(book: BookData, entries: List<Entry>, onDetail: (StatDetail) -> Unit, onEntry: (Entry) -> Unit) {
    val strings = LocalAppStrings.current
    val tagged = remember(entries, book.tagRefs, book.tags) {
        entries.flatMap { entry ->
            val tags = book.tagNames(entry.id).ifEmpty { entry.relatedTxId?.let(book::tagNames).orEmpty() }
            tags.map { it to entry }
        }.groupBy({ it.first }, { it.second })
    }
    var tag by rememberSaveable(book.ledger.id) { mutableStateOf("") }
    val activeTag = tag.takeIf(tagged::containsKey) ?: tagged.keys.minOrNull()
    InfoCard {
        SectionTitle(tr("标签汇总", "By Tag"))
        if (activeTag == null) {
            Muted(tr("这段时间没有带标签的账单。", "No tagged entries for this period."))
        } else {
            val matches = tagged.getValue(activeTag)
            OptionChip(activeTag, tagged.keys.sorted(), { "#${strings.userName(it)}" }) { tag = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    val net = matches.sumOf(Entry::expenseImpact)
                    Muted(if (!LocalHideMoney.current && net < 0) tr("净退回", "Net Refunds") else tr("净支出", "Net Expenses"))
                    FlowMoney(net, false)
                }
                Column(Modifier.weight(1f)) {
                    Muted(tr("收入", "Income"))
                    FlowMoney(matches.sumOf(Entry::incomeImpact), true)
                }
            }
            SubtleTonalButton(
                onClick = {
                    onDetail(StatDetail({ labels ->
                        val name = labels.userName(activeTag)
                        labels.choose("#$name 流水", "Entries for #$name")
                    }, matches))
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                val count = matches.size
                Text(tr("查看 $count 笔流水", if (count == 1) "View 1 Entry" else "View $count Entries"))
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        SectionTitle(tr("大额支出 Top 10", "Top 10 Expenses"))
        val top = remember(entries, book.entries) { topNetExpenses(entries, book.entries) }
        Muted(tr("按当期原订单的退后净支排序，含跨期关联退款。", "Sorted by net expenses on orders from this period, including linked refunds from other periods."))
        if (top.isEmpty()) Muted(tr("这段时间没有尚余净支出的订单。", "No orders with a remaining net expense for this period."))
        top.forEachIndexed { index, ranked ->
            if (index > 0) ActionDivider()
            StatEntryRow(book, ranked.original, onEntry, ranked.netCents.takeIf { ranked.wasRefunded })
        }
    }
}

@Composable
private fun StatDetails(
    book: BookData,
    detail: StatDetail,
    categoryById: Map<Long, Category>,
    onDismiss: () -> Unit,
    onEntry: (Entry) -> Unit,
) {
    val strings = LocalAppStrings.current
    var child by remember(detail) { mutableStateOf<CategoryTotal?>(null) }
    val filtered = (child?.entries ?: detail.entries).sortedByDescending(Entry::occurredAt)
    LazySheet(detail.title(strings), onDismiss) {
        if (detail.categories.isNotEmpty()) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtleFilterChip(child == null, { child = null }, label = { Text(tr("全部", "All")) })
                    detail.categories.forEach { category ->
                        SubtleFilterChip(child == category, { child = category }, label = { Text(category.label(strings, categoryById[category.id])) })
                    }
                }
            }
        }
        if (filtered.isEmpty()) item { Muted(tr("暂无流水。", "No entries yet.")) }
        itemsIndexed(filtered, key = { _, entry -> entry.id }) { index, entry ->
            if (index > 0) ActionDivider()
            StatEntryRow(book, entry, onEntry)
        }
    }
}

@Composable
private fun StatEntryRow(book: BookData, entry: Entry, onEntry: (Entry) -> Unit, refundAdjusted: Long? = null) {
    val strings = LocalAppStrings.current
    val category = book.categories.firstOrNull { it.id == entry.categoryId }
    val source = if (LocalTrackAccounts.current) {
        book.accounts.firstOrNull { it.id == entry.accountId }?.let { strings.userName(it.name) }
    } else null
    val note = entry.note.takeIf(String::isNotBlank)?.let(strings::userText)
    val finance = LocalFinanceColors.current
    val amountColor = when (entry.type) {
        EntryType.EXPENSE -> finance.expense
        EntryType.INCOME -> finance.income
        else -> finance.transfer
    }
    val interactions = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button) { onEntry(entry) }
            .pressScale(interactions, .98f).clip(RoundedCornerShape(12.dp)).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryMark(category, size = 36.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    category?.let(strings::categoryName) ?: strings.text(entry.type.label),
                    modifier = Modifier.weight(1f, false), fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                SpecialEntryBadge(entry.type)
                if (refundAdjusted != null) KindBadge(tr("退后净支", "Net After Refund"), finance.transfer)
            }
            Text(
                listOfNotNull(strings.day(entry.date()), note, source).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        MoneyText(
            if (entry.type == EntryType.EXPENSE) -(refundAdjusted ?: entry.amountCents) else entry.amountCents,
            Modifier.widthIn(max = 108.dp), amountColor, MaterialTheme.typography.bodyMedium,
            prefix = if (entry.type in setOf(EntryType.INCOME, EntryType.REFUND, EntryType.ADJUSTMENT) && entry.amountCents > 0) "+" else ""
        )
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
