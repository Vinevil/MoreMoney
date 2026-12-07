@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.moremoney.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
                        OutlinedButton(onClick = { pickingDate = "start" }, modifier = Modifier.heightIn(min = 48.dp)) {
                            val date = strings.shortDate(range.start)
                            Text(tr("起始 $date", "From $date"))
                        }
                        OutlinedButton(onClick = { pickingDate = "end" }, modifier = Modifier.heightIn(min = 48.dp)) {
                            val date = strings.shortDate(range.end)
                            Text(tr("结束 $date", "To $date"))
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = { anchorDay = period.move(anchor, -1).toEpochDay() }) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, tr("上期", "Previous period"))
                        }
                        val label = when (period) {
                            Period.MONTH -> LocalAppStrings.current.month(YearMonth.from(anchor))
                            Period.YEAR -> tr("${anchor.year} 年", "${anchor.year}")
                            Period.WEEK, Period.CUSTOM -> range.label(strings)
                        }
                        PeriodPickerButton(label, { pickingPeriod = true }, Modifier.weight(1f))
                        FilledTonalIconButton(onClick = { anchorDay = period.move(anchor, 1).toEpochDay() }) {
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
                if (!hide && ranked.any { it.cents > 0 }) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CategoryRings(ranked, categoryById) { detail = it.details(categoryById[it.id]) }
                    }
                    Muted(tr("外环为一级分类，内环为二级分类。点按图表或排行查看流水。", "The outer ring shows categories. The inner ring shows subcategories. Tap the chart or a ranking to see entries."))
                }
                if (!hide && ranked.any { it.cents < 0 }) Muted(tr("净退回用「净退 +」标注，单独列在排行中。", "Net refunds appear separately in the ranking with a plus sign."))
                if (ranked.isEmpty()) Muted(if (incomeMode) tr("这段时间没有收入。", "No income for this period.")
                    else tr("这段时间没有支出或退款。", "No expenses or refunds for this period."))
                val positiveTotal = ranked.sumOf { it.cents.coerceAtLeast(0) }
                ranked.forEachIndexed { index, category ->
                    if (index > 0) ActionDivider()
                    CategoryRankingRow(category, categoryById[category.id], positiveTotal) {
                        detail = category.details(categoryById[category.id])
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

private data class Wedge(val category: CategoryTotal, val start: Float, val sweep: Float, val color: Color)

@Composable
private fun CategoryRings(totals: List<CategoryTotal>, categories: Map<Long, Category>, onSelect: (CategoryTotal) -> Unit) {
    val positive = totals.sumOf { it.cents.coerceAtLeast(0L) }
    if (positive <= 0L) return
    var angle = 0f
    val accentById = (totals.flatMap { parent -> listOf(parent.id) + parent.children.map { it.id } }).distinct()
        .associateWith { categoryAccent(categories[it]) }
    val parents = totals.mapNotNull { category ->
        if (category.cents <= 0L) return@mapNotNull null
        val sweep = ratio(category.cents, positive) * 360f
        Wedge(category, angle, sweep, accentById.getValue(category.id)).also { angle += sweep }
    }
    val centerTrack = MaterialTheme.colorScheme.surfaceVariant
    val select by rememberUpdatedState(onSelect)
    val description = tr("分类双环图，分类排行也可选择", "Category chart. You can also select from the ranking.")
    Canvas(
        Modifier.size(168.dp)
            .semantics { contentDescription = description }
            .pointerInput(parents) {
                detectTapGestures { tap ->
                    val x = tap.x - size.width / 2f
                    val y = tap.y - size.height / 2f
                    val relativeRadius = sqrt(x * x + y * y) / size.width
                    if (relativeRadius in 0.22f..0.5f) {
                        val degrees = (Math.toDegrees(atan2(y.toDouble(), x.toDouble())) + 450.0) % 360.0
                        parents.firstOrNull { degrees >= it.start && degrees < it.start + it.sweep }
                            ?.let { select(it.category) }
                    }
                }
            },
    ) {
        val outerRadius = size.minDimension * .43f
        val innerRadius = size.minDimension * .29f
        val stroke = Stroke(size.minDimension * .084f)
        drawCircle(centerTrack, radius = outerRadius, style = stroke)
        drawCircle(centerTrack, radius = innerRadius, style = stroke)
        fun ring(start: Float, sweep: Float, radius: Float, color: Color) {
            val gap = if (sweep >= 359.99f) 0f else minOf(sweep * .15f, 1.8f)
            drawArc(color, start - 90f + gap / 2f, sweep - gap, useCenter = false,
                topLeft = center - Offset(radius, radius), size = Size(radius * 2f, radius * 2f), style = stroke)
        }
        parents.forEach { wedge ->
            ring(wedge.start, wedge.sweep, outerRadius, wedge.color)
            val children = wedge.category.children.filter { it.cents > 0L }
            val childTotal = children.sumOf { it.cents }
            var start = wedge.start
            children.forEach { child ->
                val sweep = ratio(child.cents, childTotal) * wedge.sweep
                ring(start, sweep, innerRadius, accentById.getValue(child.id))
                start += sweep
            }
        }
    }
}

@Composable
private fun CategoryRankingRow(total: CategoryTotal, category: Category?, positiveTotal: Long, onClick: () -> Unit) {
    val hide = LocalHideMoney.current
    val strings = LocalAppStrings.current
    val fraction = ratio(total.cents.coerceAtLeast(0), positiveTotal).coerceIn(0f, 1f)
    val share = (fraction * 100).toInt()
    val change = changeLabel(total.cents, total.previousCents, strings)
    val colors = MaterialTheme.colorScheme
    val color = categoryAccent(category)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 50.dp).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(8.dp)) { drawCircle(color) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(total.label(strings, category), fontWeight = FontWeight.SemiBold)
            val count = strings.choose("${total.entries.size} 笔",
                if (total.entries.size == 1) "1 entry" else "${total.entries.size} entries")
            Muted(if (hide) count else strings.choose("$count · 占 $share% · $change", "$count · $share% share · $change"))
            if (!hide) Box(
                Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(colors.surfaceVariant)
            ) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape).background(color))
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

@Composable
private fun TrendCard(bins: List<TrendBin>, period: Period, onBin: (TrendBin) -> Unit) {
    val strings = LocalAppStrings.current
    val hide = LocalHideMoney.current
    val finance = LocalFinanceColors.current
    val guide = MaterialTheme.colorScheme.outline
    val mean = bins.sumOf { it.expense } / bins.size.coerceAtLeast(1)
    var selected by remember(bins) { mutableStateOf<TrendBin?>(null) }
    InfoCard {
        SectionTitle(tr("收支趋势", "Income & Expense Trends"))
        if (hide) {
            Muted(tr("金额已隐藏", "Amounts Hidden"))
            return@InfoCard
        }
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
        val low = minOf(0L, bins.minOfOrNull { it.expense } ?: 0L)
        val high = maxOf(1L, bins.maxOfOrNull { maxOf(it.expense, it.income) } ?: 0L)
        val description = tr("收支趋势柱状图，点按一组可查看", "Income and expenses bar chart. Select a group to view entries.")
        Canvas(
            Modifier.fillMaxWidth().height(128.dp)
                .semantics { contentDescription = description }
                .pointerInput(bins) {
                    detectTapGestures { position ->
                        val index = (position.x / size.width * bins.size).toInt().coerceIn(bins.indices)
                        selected = bins[index]
                    }
                },
        ) {
            fun y(cents: Long): Float = ((high.toDouble() - cents.toDouble()) / (high.toDouble() - low.toDouble())).toFloat() * size.height
            val slot = size.width / bins.size
            val zero = y(0)
            val average = y(mean)
            drawLine(guide, Offset(0f, zero), Offset(size.width, zero), 1.dp.toPx())
            drawLine(guide, Offset(0f, average), Offset(size.width, average), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
            bins.forEachIndexed { index, bin ->
                fun bar(cents: Long, color: Color, offset: Float) {
                    if (cents == 0L) return
                    val position = y(cents)
                    val top = minOf(zero, position)
                    val height = maxOf(zero, position) - top
                    drawRoundRect(color, Offset(index * slot + offset * slot, top), Size(slot * .32f, height),
                        CornerRadius(2.dp.toPx()))
                }
                bar(bin.expense, if (bin.expense < 0) finance.transfer else finance.expense, .14f)
                bar(bin.income, finance.income, .52f)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Muted(strings.shortDate(bins.first().range.start))
            Muted(strings.shortDate(bins.last().range.end))
        }
        selected?.let { bin ->
            Muted(bin.range.label(strings))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowMoney(bin.expense, false, withLabel = true)
                FlowMoney(bin.income, true, withLabel = true)
            }
            FilledTonalButton(onClick = { onBin(bin) }, modifier = Modifier.heightIn(min = 48.dp)) {
                val count = bin.entries.size
                Text(tr("查看 $count 笔流水", if (count == 1) "View 1 Entry" else "View $count Entries"))
            }
        }
    }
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
    val hidden = LocalHideMoney.current
    var picker by remember { mutableStateOf(false) }
    val selectDay by rememberUpdatedState(onDay)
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
                    .pointerInput(year, weeks) {
                        detectTapGestures { position ->
                            val column = (position.x / (size.width.toFloat() / weeks)).toInt()
                            val row = (position.y / (size.height.toFloat() / 7)).toInt()
                            val day = column * 7 + row - leading
                            if (day in 0 until first.lengthOfYear()) selectDay(first.plusDays(day.toLong()))
                        }
                    }
            ) {
                val slot = size.width / weeks
                val cell = slot - 2.dp.toPx()
                repeat(first.lengthOfYear()) { day ->
                    val value = totals[first.plusDays(day.toLong())] ?: 0L
                    val position = day + leading
                    val color = if (value == 0L) base else lerp(base, accent, .24f + .76f * ratio(value, max))
                    drawRoundRect(color, Offset((position / 7) * slot, (position % 7) * slot),
                        Size(cell, cell), CornerRadius(2.dp.toPx()))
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
        FilledTonalButton(onClick = { picker = true }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(tr("按日期查看流水", "View Entries by Date"))
        }
    }
    if (picker) DateDialog(LocalDate.now().takeIf { it.year == year } ?: first, { picker = false }) {
        picker = false
        onDay(it)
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
            FilledTonalButton(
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
                    FilterChip(child == null, { child = null }, label = { Text(tr("全部", "All")) })
                    detail.categories.forEach { category ->
                        FilterChip(child == category, { child = category }, label = { Text(category.label(strings, categoryById[category.id])) })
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
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onEntry(entry) }
            .heightIn(min = 54.dp).padding(horizontal = 4.dp, vertical = 6.dp),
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
