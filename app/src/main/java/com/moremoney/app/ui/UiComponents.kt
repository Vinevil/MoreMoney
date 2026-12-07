package com.moremoney.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moremoney.app.data.Entry
import com.moremoney.app.data.Category
import com.moremoney.app.domain.DEFAULT_CURRENCY_SYMBOL
import com.moremoney.app.domain.formatLedgerMoney
import com.moremoney.app.ui.theme.AppThemeStyle
import com.moremoney.app.ui.theme.LocalDarkAppearance
import com.moremoney.app.ui.theme.LocalFinanceColors
import com.moremoney.app.ui.theme.LocalThemeStyle
import com.moremoney.app.ui.theme.TapBurstSheetContent
import java.math.BigInteger
import java.time.*
import kotlin.math.pow

val LocalHideMoney = staticCompositionLocalOf { false }
internal val LocalCurrencySymbol = staticCompositionLocalOf { DEFAULT_CURRENCY_SYMBOL }
internal val LocalBottomBarScrollPadding = staticCompositionLocalOf { 104.dp }
private val Zone get() = ZoneId.systemDefault()

fun Entry.date(): LocalDate = Instant.ofEpochMilli(occurredAt).atZone(Zone).toLocalDate()
fun LocalDate.startMillis(): Long = atStartOfDay(Zone).toInstant().toEpochMilli()
fun Entry.expenseImpact(): Long = netExpenseCents
fun Entry.incomeImpact(): Long = incomeCents
fun moneyLabel(cents: Long, symbol: String = DEFAULT_CURRENCY_SYMBOL): String = formatLedgerMoney(cents, symbol)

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
        text = if (hidden) "****" else prefix + moneyLabel(cents, LocalCurrencySymbol.current),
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
internal fun rememberAnimatedMoneyCents(cents: Long, hidden: Boolean): Long {
    val motion = LocalUiMotion.current
    var displayed by remember { mutableLongStateOf(cents) }
    LaunchedEffect(cents, motion, hidden) {
        if (!motion || hidden || displayed == cents) {
            displayed = cents
            return@LaunchedEffect
        }
        val start = BigInteger.valueOf(displayed)
        val delta = BigInteger.valueOf(cents).subtract(start)
        Animatable(0f).animateTo(1000f, animationSpec = uiTween(true, 200)) {
            displayed = start.add(delta.multiply(BigInteger.valueOf(value.toLong()))
                .divide(BigInteger.valueOf(1000))).toLong()
        }
        displayed = cents
    }
    return if (motion && !hidden) displayed else cents
}

@Composable
fun AnimatedMoney(cents: Long, color: Color, style: TextStyle, showPositiveSign: Boolean = false) {
    val motion = LocalUiMotion.current
    val hidden = LocalHideMoney.current
    val amount = rememberAnimatedMoneyCents(cents, hidden)
    val visibility = remember { Animatable(1f) }
    var wasHidden by remember { mutableStateOf(hidden) }
    LaunchedEffect(hidden, motion) {
        val changed = hidden != wasHidden
        wasHidden = hidden
        if (motion && changed) {
            visibility.snapTo(.70f)
            visibility.animateTo(1f, uiTween(true, 150))
        } else visibility.snapTo(1f)
    }
    // Only the current representation enters the render tree. A concealed amount never fades out.
    MoneyText(amount, modifier = Modifier.graphicsLayer {
        alpha = if (motion) visibility.value else 1f
        scaleX = .96f + .04f * alpha
        scaleY = scaleX
    }, color = color, style = style, prefix = if (showPositiveSign && amount > 0) "+" else "", hidden = hidden)
}

@Composable
fun Sheet(
    title: String,
    onDismiss: () -> Unit,
    help: (@Composable () -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalDarkAppearance.current
    val sheetBackdrop = if (footer == null) colors.surface
        else lerp(colors.background, colors.surface, if (dark) .35f else .45f)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = sheetBackdrop
    ) {
        TapBurstSheetContent {
            if (footer == null) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SheetHeading(title, help)
                    content()
                }
            } else {
                FloatingFooterSheet(sheetBackdrop, footer) {
                    SheetHeading(title, help)
                    content()
                }
            }
        }
    }
}

private enum class FloatingSheetSlot { Footer, Content }

@Composable
private fun FloatingFooterSheet(
    sheetBackdrop: Color,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val keypadScroll = rememberScrollState()
    val keypadTopPadding = 6.dp
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val keypad = subcompose(FloatingSheetSlot.Footer) {
            // The sheet already reserves the system navigation and IME insets.
            CalculatorGlassIsland(
                Modifier.padding(start = 12.dp, end = 12.dp, top = keypadTopPadding, bottom = 10.dp),
                scrollState = keypadScroll,
                content = footer,
            )
        }.single().measure(constraints.copy(minHeight = 0))
        val keypadHeight = keypad.height.toDp()
        val islandTopFromBottom = (keypad.height - keypadTopPadding.roundToPx()).coerceAtLeast(0).toDp()
        val scrollingContent = subcompose(FloatingSheetSlot.Content) {
            ProgressiveBottomBlur(
                modifier = Modifier.fillMaxWidth(),
                mistColor = sheetBackdrop,
                bandHeight = islandTopFromBottom,
                maxRadius = 16.dp,
            ) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(scroll)
                        .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = keypadHeight + 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content,
                )
            }
        }.single().measure(constraints)
        layout(scrollingContent.width, scrollingContent.height) {
            scrollingContent.placeRelative(0, 0)
            keypad.placeRelative(0, (scrollingContent.height - keypad.height).coerceAtLeast(0))
        }
    }
}

@Composable
internal fun CalculatorGlassIsland(
    modifier: Modifier = Modifier,
    scrollState: ScrollState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalDarkAppearance.current
    val theme = LocalThemeStyle.current
    val shape = RoundedCornerShape(24.dp)
    val rim = when {
        !dark -> Color.White.copy(alpha = .90f)
        theme == AppThemeStyle.OBSIDIAN_GOLD -> colors.primary.copy(alpha = .32f)
        else -> colors.outline.copy(alpha = .42f)
    }
    val shadow = if (dark) Color.Black.copy(alpha = .44f) else Color(0xFF0F172A).copy(alpha = .09f)
    Column(
        modifier.fillMaxWidth()
            .drawOuterSoftShadow(shape, shadow, offsetY = 6.dp, spread = 17.dp)
            .background(colors.surface.copy(alpha = if (dark) .86f else .88f), shape)
            .border(BorderStroke(.8.dp, rim), shape)
            // A short window with the IME open can still scroll to every 48dp action.
            .then(if (scrollState == null) Modifier else Modifier.verticalScroll(scrollState))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

private data class OuterShadowLayer(val offset: Offset, val size: Size, val corner: CornerRadius, val color: Color)

private fun Modifier.drawOuterSoftShadow(shape: RoundedCornerShape, color: Color, offsetY: Dp, spread: Dp) = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this) as? Outline.Rounded
    if (outline == null) {
        onDrawBehind {}
    } else {
        val island = outline.roundRect
        val islandPath = Path().apply { addRoundRect(island) }
        val radius = island.topLeftCornerRadius
        val feather = spread.toPx()
        val drop = offsetY.toPx()
        val opacityWeights = floatArrayOf(.06f, .09f, .12f, .17f, .24f, .32f)
        val layers = List(opacityWeights.size) { index ->
            val edge = feather * (opacityWeights.size - index) / opacityWeights.size
            // Source-over composition of the rings reaches color.alpha at full overlap.
            val opacity = 1f - (1f - color.alpha).pow(opacityWeights[index])
            OuterShadowLayer(
                offset = Offset(island.left - edge, island.top + drop - edge),
                size = Size(island.width + 2f * edge, island.height + 2f * edge),
                corner = CornerRadius(radius.x + edge, radius.y + edge),
                color = color.copy(alpha = opacity),
            )
        }
        onDrawBehind {
            clipPath(islandPath, ClipOp.Difference) {
                layers.forEach { drawRoundRect(it.color, it.offset, it.size, it.corner) }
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
        TapBurstSheetContent {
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
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().pressScale(press, .96f),
        interactionSource = press,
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
    if (options.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val light = !LocalDarkAppearance.current
    val tick = rememberTick()
    val activeIndex = options.indexOf(selected)
    val measuredSlots = remember(options.size) { mutableStateListOf<CapsuleSlot?>().apply { repeat(options.size) { add(null) } } }
    val slots = measuredSlots.toList()
    val gesture = remember { LiquidCapsuleGesture() }
    val indicator = rememberLiquidCapsule(slots, activeIndex, gesture)
    Surface(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        shape = CircleShape,
        color = colors.surfaceVariant,
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.60f))
    ) {
        Box(
            Modifier.padding(3.dp)
                .liquidCapsuleDrag(slots, gesture, onTick = tick, onSelect = { index ->
                    if (index in options.indices) onSelect(options[index])
                })
                .drawLiquidCapsule(
                    indicator, colors.primaryContainer,
                    outline = colors.primary.copy(alpha = if (light) .32f else .48f),
                    lightShadow = light
                )
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                options.forEachIndexed { index, option ->
                    val active = index == activeIndex
                    Box(
                        Modifier.weight(1f).onPlaced { coordinates ->
                            val left = coordinates.positionInParent().x
                            val width = coordinates.size.width
                            measuredSlots[index] = if (width > 0) CapsuleSlot(left, left + width) else null
                        }.selectable(
                            selected = active,
                            interactionSource = null,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = {
                                if (!active) tick()
                                onSelect(option)
                            }
                        ).heightIn(min = 48.dp).padding(horizontal = 5.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            label(option),
                            color = { lerp(colors.onSurfaceVariant, colors.onPrimaryContainer, indicator.coverage(slots[index])) },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                            ),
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
    SubtleTonalIconButton(onClick = { open = true }) {
        Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = strings.choose("关于$title", "About $title"))
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = { Text(explanation) },
        confirmButton = { SubtleTonalButton(onClick = { open = false }) { Text(strings.choose("知道了", "Got It")) } }
    )
}

@Composable
fun <T> OptionChip(value: T, options: List<T>, label: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        SubtleAssistChip(
            onClick = { expanded = true },
            label = { Text(label(value) + "  ▾") },
            shape = CircleShape,
            colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        )
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                SubtleMenuItem(text = { Text(label(option)) }, onClick = {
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
    val motion = LocalUiMotion.current
    val accent = accentOverride ?: when (budgetTone(fraction)) {
        BudgetTone.DANGER -> colors.budgetDanger
        BudgetTone.WARNING -> colors.warning
        BudgetTone.NORMAL -> MaterialTheme.colorScheme.primary
    }
    val normalized = normalizedBudgetProgress(fraction)
    val progress by animateFloatAsState(normalized, uiTween(motion, 200), label = "budget fill")
    val accentColor by animateColorAsState(accent, uiTween(motion, 180), label = "budget tone")
    LinearProgressIndicator(
        progress = { if (motion) progress else normalized },
        modifier = modifier.fillMaxWidth().height(8.dp).semantics { contentDescription = strings.choose("预算使用进度", "Budget Usage") },
        color = if (motion) accentColor else accent,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {}
    )
}

internal enum class BudgetTone { NORMAL, WARNING, DANGER }

internal fun budgetTone(fraction: Float) = when {
    fraction > 1f -> BudgetTone.DANGER
    fraction >= .7f -> BudgetTone.WARNING
    else -> BudgetTone.NORMAL
}

internal fun normalizedBudgetProgress(fraction: Float): Float =
    if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)

fun ratio(numerator: Long, denominator: Long): Float =
    if (denominator > 0L) (numerator.toDouble() / denominator).toFloat() else 0f
