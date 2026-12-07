package com.moremoney.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moremoney.app.data.Entry
import com.moremoney.app.data.Category
import com.moremoney.app.domain.Money
import com.moremoney.app.ui.theme.LocalDarkAppearance
import com.moremoney.app.ui.theme.LocalFinanceColors
import java.math.BigInteger
import java.time.*

val LocalHideMoney = staticCompositionLocalOf { false }
internal val LocalBottomBarScrollPadding = staticCompositionLocalOf { 104.dp }
private val Zone get() = ZoneId.systemDefault()

fun Entry.date(): LocalDate = Instant.ofEpochMilli(occurredAt).atZone(Zone).toLocalDate()
fun LocalDate.startMillis(): Long = atStartOfDay(Zone).toInstant().toEpochMilli()
fun Entry.expenseImpact(): Long = netExpenseCents
fun Entry.incomeImpact(): Long = incomeCents
fun moneyLabel(cents: Long): String =
    if (cents < 0) "−¥" + Money.format(cents).removePrefix("-") else "¥" + Money.format(cents)

fun Category.customColor(): Color? = colorHex.removePrefix("#").takeIf { it.length == 6 }
    ?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }

@Composable
fun MoneyText(
    cents: Long,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    prefix: String = "",
    hidden: Boolean = LocalHideMoney.current
) {
    Text(
        text = if (hidden) "****" else prefix + moneyLabel(cents),
        modifier = modifier,
        color = color,
        style = style.copy(
            fontFeatureSettings = "tnum",
            fontWeight = style.fontWeight?.takeIf { it >= FontWeight.SemiBold } ?: FontWeight.SemiBold
        ),
        softWrap = true
    )
}

@Composable
fun AnimatedMoney(cents: Long, color: Color, style: TextStyle, showPositiveSign: Boolean = false) {
    var displayed by remember { mutableLongStateOf(cents) }
    LaunchedEffect(cents) {
        val start = BigInteger.valueOf(displayed)
        val delta = BigInteger.valueOf(cents).subtract(start)
        Animatable(0f).animateTo(1000f, animationSpec = tween(220)) {
            displayed = start.add(delta.multiply(BigInteger.valueOf(value.toLong()))
                .divide(BigInteger.valueOf(1000))).toLong()
        }
        displayed = cents
    }
    MoneyText(displayed, color = color, style = style, prefix = if (showPositiveSign && displayed > 0) "+" else "")
}

@Composable
fun Sheet(
    title: String,
    onDismiss: () -> Unit,
    help: (@Composable () -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        if (footer == null) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SheetHeading(title, help)
                content()
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                SheetHeading(title, help)
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp), content = content
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .42f))
                Column(
                    Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp), content = footer
                )
            }
        }
    }
}

@Composable
fun LazySheet(title: String, onDismiss: () -> Unit, content: LazyListScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SheetHeading(title) }
            content()
        }
    }
}

@Composable
private fun SheetHeading(title: String, help: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        help?.invoke()
    }
}

@Composable
fun cardBorder(): BorderStroke = BorderStroke(
    1.dp,
    MaterialTheme.colorScheme.outline.copy(alpha = if (LocalDarkAppearance.current) 0.55f else 0.50f)
)

@Composable
fun InfoCard(modifier: Modifier = Modifier, highlighted: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (highlighted) colors.primaryContainer else colors.surface,
        contentColor = if (highlighted) colors.onPrimaryContainer else colors.onSurface,
        border = cardBorder(),
        shadowElevation = if (LocalDarkAppearance.current) 0.dp else 1.5.dp
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun InnerPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceVariant.copy(alpha = 0.65f),
        contentColor = colors.onSurface,
        border = BorderStroke(0.5.dp, colors.outline.copy(alpha = 0.44f))
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    tint: Color = Color.Unspecified,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val destructive = tint == colors.error
    val iconColor = tint.takeOrElse { colors.onPrimaryContainer }
    val titleColor = (if (destructive) colors.error else colors.onSurface)
        .copy(alpha = if (enabled) 1f else 0.42f)
    val badgeColor = if (destructive) colors.errorContainer else colors.primaryContainer
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        color = if (destructive && enabled) colors.errorContainer.copy(alpha = 0.44f) else Color.Transparent,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(36.dp).background(badgeColor.copy(alpha = if (enabled) 0.82f else 0.40f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, Modifier.size(19.dp), tint = iconColor.copy(alpha = if (enabled) 1f else 0.42f))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = titleColor, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                if (subtitle != null) Text(
                    subtitle, color = colors.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.42f),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (trailingText != null) Text(trailingText, color = colors.primary, style = MaterialTheme.typography.labelLarge)
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(22.dp), tint = titleColor)
        }
    }
}

@Composable
fun ActionDivider() {
    HorizontalDivider(Modifier.padding(start = 54.dp, end = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
}

@Composable
fun <T> SegmentedChoices(
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        shape = CircleShape,
        color = colors.surfaceVariant,
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.60f))
    ) {
        Row(Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            options.forEach { option ->
                val active = option == selected
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                    color = if (active) colors.primaryContainer else Color.Transparent,
                    border = if (active) BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)) else null
                ) {
                    Box(
                        Modifier.selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(option) })
                            .heightIn(min = 48.dp).padding(horizontal = 5.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label(option),
                            color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun ContextHelp(title: String, explanation: String) {
    val strings = LocalAppStrings.current
    var open by remember { mutableStateOf(false) }
    FilledTonalIconButton(onClick = { open = true }) {
        Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = strings.choose("关于$title", "About $title"))
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = { Text(explanation) },
        confirmButton = { FilledTonalButton(onClick = { open = false }) { Text(strings.choose("知道了", "Got It")) } }
    )
}

@Composable
fun <T> OptionChip(value: T, options: List<T>, label: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(label(value) + "  ▾") },
            shape = CircleShape,
            colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        )
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(label(option)) }, onClick = {
                    onSelect(option)
                    expanded = false
                })
            }
        }
    }
}

@Composable
fun ColorMark(symbol: String, color: Color, background: Color) {
    Box(Modifier.size(42.dp).background(background, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Text(symbol, color = color, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun BudgetTrack(fraction: Float, modifier: Modifier = Modifier, accentOverride: Color? = null) {
    val strings = LocalAppStrings.current
    val colors = LocalFinanceColors.current
    val accent = accentOverride ?: when {
        fraction >= 1f -> colors.budgetDanger
        fraction >= .7f -> colors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(8.dp).semantics { contentDescription = strings.choose("预算使用进度", "Budget Usage") },
        color = accent,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {}
    )
}

fun ratio(numerator: Long, denominator: Long): Float =
    if (denominator > 0L) (numerator.toDouble() / denominator).toFloat() else 0f
