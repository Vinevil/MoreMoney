package com.moremoney.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Entry
import java.time.LocalDate
import java.time.Month
import java.time.Year
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

internal fun BookData.earliestEntryYear(): Int? =
    entries.minByOrNull(Entry::occurredAt)?.date()?.year

internal fun pickerYearRange(selectedYear: Int, currentYear: Int, earliestEntryYear: Int?): IntRange {
    val firstYear = minOf(currentYear - 9, earliestEntryYear?.minus(1) ?: currentYear, selectedYear)
    val lastYear = maxOf(currentYear + 2, selectedYear)
    return firstYear.coerceAtLeast(Year.MIN_VALUE)..lastYear.coerceAtMost(Year.MAX_VALUE)
}

internal fun moveAnchorToMonth(anchor: LocalDate, month: YearMonth): LocalDate =
    month.atDay(minOf(anchor.dayOfMonth, month.lengthOfMonth()))

internal fun currentMonthSelection(today: LocalDate = LocalDate.now()): YearMonth = YearMonth.from(today)

@Composable
internal fun PeriodPickerButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("$label ▾", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun MonthPickerBar(
    month: YearMonth,
    onStep: (YearMonth) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surface, border = cardBorder()) {
        Row(Modifier.padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onStep(month.minusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, tr("上个月", "Previous month"))
            }
            PeriodPickerButton(LocalAppStrings.current.month(month), onOpen, Modifier.weight(1f))
            IconButton(onClick = { onStep(month.plusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, tr("下个月", "Next month"))
            }
        }
    }
}

@Composable
internal fun YearMonthPickerDialog(
    selectedMonth: YearMonth,
    earliestEntryYear: Int?,
    onDismiss: () -> Unit,
    onSelect: (YearMonth) -> Unit,
) {
    val today = currentMonthSelection()
    val years = pickerYearRange(selectedMonth.year, today.year, earliestEntryYear)
    var year by rememberSaveable(selectedMonth.year) { mutableStateOf(selectedMonth.year) }
    var showYears by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("选择年月", "Select month")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { year-- },
                        enabled = year > years.first,
                    ) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, tr("上一年", "Previous year")) }
                    PeriodPickerButton(tr("$year 年", "$year"), { showYears = !showYears }, Modifier.weight(1f))
                    IconButton(
                        onClick = { year++ },
                        enabled = year < years.last,
                    ) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, tr("下一年", "Next year")) }
                }
                if (showYears) {
                    YearGrid(years, year, today.year) { chosenYear ->
                        year = chosenYear
                        showYears = false
                    }
                } else {
                    for (row in 0 until 3) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (column in 1..4) {
                                val number = row * 4 + column
                                val month = YearMonth.of(year, number)
                                PickerCell(
                                    tr("${number}月", Month.of(number).getDisplayName(TextStyle.SHORT, Locale.ENGLISH)),
                                    selected = month == selectedMonth,
                                    isCurrent = month == today,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSelect(month) },
                                )
                            }
                        }
                    }
                }
            }
        },
        // Material's dialog button row places dismiss before confirm.
        dismissButton = {
            TextButton(onClick = { onSelect(today) }, enabled = selectedMonth != today || year != today.year) {
                Text(tr("回到本月", "This Month"))
            }
        },
        confirmButton = { OutlinedButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } },
    )
}

@Composable
internal fun YearPickerDialog(
    selectedYear: Int,
    earliestEntryYear: Int?,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val currentYear = currentMonthSelection().year
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("选择年份", "Select year")) },
        text = { YearGrid(pickerYearRange(selectedYear, currentYear, earliestEntryYear), selectedYear, currentYear, onSelect) },
        confirmButton = { OutlinedButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } },
    )
}

@Composable
private fun YearGrid(years: IntRange, activeYear: Int, currentYear: Int, onSelect: (Int) -> Unit) {
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = ((years.last - activeYear) / 3 * 3 - 3).coerceAtLeast(0))
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxWidth().heightIn(max = 202.dp),
        state = gridState,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(years.last - years.first + 1, key = { years.last - it }) { index ->
            val year = years.last - index
            PickerCell("$year", selected = year == activeYear, isCurrent = year == currentYear, onClick = { onSelect(year) })
        }
    }
}

@Composable
private fun PickerCell(
    label: String,
    selected: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.heightIn(min = 48.dp).semantics { this.selected = selected }
            .clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        shape = CircleShape,
        color = if (selected) colors.primary else colors.surfaceVariant,
        contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        border = if (isCurrent && !selected) BorderStroke(1.dp, colors.primary) else null,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            if (isCurrent && selected) {
                Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(3.dp), CircleShape, color = colors.onPrimary) {}
            }
        }
    }
}
