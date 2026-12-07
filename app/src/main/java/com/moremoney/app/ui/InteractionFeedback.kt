package com.moremoney.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.moremoney.app.platform.PlatformFeedback
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal val LocalUiMotion = compositionLocalOf { false }
internal val LocalHaptics = compositionLocalOf { false }

internal fun <T> uiTween(enabled: Boolean, millis: Int = 180): FiniteAnimationSpec<T> =
    if (enabled) tween(millis) else snap()

internal fun motionDirection(order: Int, rightToLeft: Boolean): Int =
    order.coerceIn(-1, 1) * if (rightToLeft) -1 else 1

@Composable
internal fun rememberTick(): () -> Unit {
    val enabled = LocalHaptics.current
    val view = LocalView.current
    return remember(enabled, view) { { if (enabled) PlatformFeedback.tick(view) } }
}

private fun feedbackSpring() = spring<Float>(dampingRatio = .83f, stiffness = Spring.StiffnessHigh)

internal fun Modifier.pressScale(interactions: MutableInteractionSource, pressedScale: Float = .94f): Modifier = composed {
    val motion = LocalUiMotion.current
    val pressed by interactions.collectIsPressedAsState()
    val focused by interactions.collectIsFocusedAsState()
    val target = if (pressed) pressedScale else if (focused) .98f else 1f
    val animated by animateFloatAsState(
        target,
        if (motion) feedbackSpring() else snap(), label = "press scale"
    )
    drawWithContent {
        // Transform the drawing, leaving the clickable node and its minimum hit area in place.
        drawPressedContent(if (motion) animated else target)
    }
}

internal object ContentPressIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = ContentPressNode(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = javaClass.hashCode()
}

private class ContentPressNode(private val interactions: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private val presses = mutableSetOf<PressInteraction.Press>()
    private var focus: FocusInteraction.Focus? = null

    override fun onAttach() {
        coroutineScope.launch {
            interactions.interactions.collect { event ->
                when (event) {
                    is PressInteraction.Press -> presses.add(event)
                    is PressInteraction.Release -> presses.remove(event.press)
                    is PressInteraction.Cancel -> presses.remove(event.press)
                    is FocusInteraction.Focus -> focus = event
                    is FocusInteraction.Unfocus -> if (focus == event.focus) focus = null
                    else -> return@collect
                }
                invalidateDraw()
            }
        }
    }

    override fun onDetach() {
        presses.clear()
        focus = null
    }

    override fun ContentDrawScope.draw() {
        drawPressedContent(if (presses.isNotEmpty()) .96f else if (focus != null) .98f else 1f)
    }
}

private fun ContentDrawScope.drawPressedContent(fraction: Float) {
    if (fraction >= 1f) drawContent()
    else scale(fraction.coerceAtLeast(0f)) { this@drawPressedContent.drawContent() }
}

internal fun Modifier.selectionPop(
    selected: Boolean, baseScale: Float = 1f, pulseScale: Float = 1.08f
): Modifier = composed {
    val motion = LocalUiMotion.current
    val scale = remember { Animatable(1f) }
    var wasSelected by remember { mutableStateOf(selected) }
    LaunchedEffect(selected, motion) {
        val activate = selected && !wasSelected
        wasSelected = selected
        if (motion && activate) {
            scale.snapTo(pulseScale)
            scale.animateTo(1f, feedbackSpring())
        } else if (motion) {
            scale.animateTo(1f, feedbackSpring())
        } else scale.snapTo(1f)
    }
    graphicsLayer {
        scaleX = if (motion) baseScale * scale.value else 1f
        scaleY = scaleX
    }
}

/** Physical coordinates inside the track. Logical indices stay the same in RTL. */
internal data class CapsuleSlot(val left: Float, val right: Float) {
    val width get() = right - left
    val center get() = left + width / 2f
    val isUsable get() = left.isFinite() && right.isFinite() && width.isFinite() && width > 0f
}

internal fun capsuleSlotAt(slots: List<CapsuleSlot?>, x: Float): Int? {
    if (!x.isFinite()) return null
    return slots.indexOfFirst { it != null && it.isUsable && x >= it.left && x < it.right }.takeIf { it >= 0 }
}

internal enum class CapsuleDragAxis { UNDECIDED, HORIZONTAL, VERTICAL }

internal fun capsuleDragAxis(dx: Float, dy: Float, slop: Float): CapsuleDragAxis {
    val x = abs(dx)
    val y = abs(dy)
    return when {
        !x.isFinite() || !y.isFinite() -> CapsuleDragAxis.UNDECIDED
        y >= slop && y >= x -> CapsuleDragAxis.VERTICAL
        x >= slop && x > y -> CapsuleDragAxis.HORIZONTAL
        else -> CapsuleDragAxis.UNDECIDED
    }
}

internal class LiquidCapsuleGesture {
    var pressed by mutableStateOf(false)
        private set
    var pointerX by mutableStateOf<Float?>(null)
        private set
    internal var release by mutableStateOf<Release?>(null)
        private set

    internal fun press() { pressed = true }
    internal fun drag(x: Float) { pointerX = x }
    internal fun end() {
        pointerX?.let { release = Release(it) }
        pointerX = null
        pressed = false
    }

    // Identity matters when a second gesture ends at the same screen coordinate.
    internal class Release(val x: Float)
}

@Composable
internal fun Modifier.liquidCapsuleDrag(
    slots: List<CapsuleSlot?>,
    gesture: LiquidCapsuleGesture,
    onTick: () -> Unit,
    onSelect: (Int) -> Unit,
): Modifier {
    val latestSlots by rememberUpdatedState(slots)
    val tick by rememberUpdatedState(onTick)
    val select by rememberUpdatedState(onSelect)
    return pointerInput(gesture) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Touch || latestSlots.count { it?.isUsable == true } < 2) return@awaitEachGesture
            var dragged = false
            var hovered = capsuleSlotAt(latestSlots, down.position.x)
            if (hovered != null) gesture.press()
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (event.changes.size != 1) {
                        if (dragged) event.changes.forEach { it.consume() }
                        break
                    }
                    if (change.isConsumed) break
                    if (!change.pressed) {
                        if (dragged) {
                            change.consume()
                            val target = capsuleSlotAt(latestSlots, change.position.x) ?: hovered
                            if (target != hovered) tick()
                            target?.let(select)
                        }
                        break
                    }
                    if (!dragged) {
                        val distance = change.position - down.position
                        when (capsuleDragAxis(distance.x, distance.y, viewConfiguration.touchSlop)) {
                            CapsuleDragAxis.VERTICAL -> break
                            CapsuleDragAxis.HORIZONTAL -> {
                                dragged = true
                                gesture.press()
                            }
                            CapsuleDragAxis.UNDECIDED -> {
                                // A parent scrolling or a child taking the movement wins before we claim it.
                                awaitPointerEvent(PointerEventPass.Final)
                                if (change.position != change.previousPosition && change.isConsumed) break
                                continue
                            }
                        }
                    }
                    change.consume()
                    for (sample in change.historical) {
                        val hit = capsuleSlotAt(latestSlots, sample.position.x)
                        if (hit != null && hit != hovered) { hovered = hit; tick() }
                    }
                    val x = change.position.x
                    val hit = capsuleSlotAt(latestSlots, x)
                    if (hit != null && hit != hovered) { hovered = hit; tick() }
                    if (x.isFinite()) gesture.drag(x)
                }
            } finally {
                gesture.end()
            }
        }
    }
}

internal data class CapsuleSpring(val dampingRatio: Float, val stiffness: Float)
internal data class CapsuleEdgeSprings(val left: CapsuleSpring, val right: CapsuleSpring)

internal fun capsuleEdgeSprings(from: CapsuleSlot, target: CapsuleSlot): CapsuleEdgeSprings {
    val leading = CapsuleSpring(.72f, 500f)
    val trailing = CapsuleSpring(.80f, 285f)
    return if (target.center >= from.center) CapsuleEdgeSprings(trailing, leading)
    else CapsuleEdgeSprings(leading, trailing)
}

internal fun draggedCapsuleSlot(slots: List<CapsuleSlot?>, x: Float): CapsuleSlot? {
    if (!x.isFinite()) return null
    var before: CapsuleSlot? = null
    var after: CapsuleSlot? = null
    for (slot in slots) {
        if (slot?.isUsable != true) continue
        if (slot.center <= x && (before == null || slot.center > before.center)) before = slot
        if (slot.center >= x && (after == null || slot.center < after.center)) after = slot
    }
    val left = before ?: after ?: return null
    val right = after ?: left
    val center = x.coerceIn(left.center, right.center)
    val width = if (right.center == left.center) left.width else
        left.width + (right.width - left.width) * ((center - left.center) / (right.center - left.center))
    return CapsuleSlot(center - width / 2f, center + width / 2f)
}

internal data class LiquidCapsuleFrame(val slot: CapsuleSlot, val scaleY: Float)

internal fun liquidCapsuleFrame(
    position: CapsuleSlot,
    slotWidth: Float,
    trackWidth: Float,
    growth: Float = 1f,
): LiquidCapsuleFrame? {
    if (!slotWidth.isFinite() || slotWidth <= 0f || !trackWidth.isFinite() || trackWidth <= 0f ||
        !position.left.isFinite() || !position.right.isFinite() || !growth.isFinite()) return null
    val elasticWidth = position.width.coerceIn(slotWidth * .82f, slotWidth * 1.28f)
    val stretch = ((elasticWidth - slotWidth) / slotWidth).coerceIn(0f, .45f)
    val width = (elasticWidth * growth).coerceIn(0f, trackWidth)
    val left = (position.center - width / 2f).coerceIn(0f, trackWidth - width)
    return LiquidCapsuleFrame(CapsuleSlot(left, left + width), (1f - .05f * stretch) * growth)
}

internal class LiquidCapsuleState(private val frameAt: (Float) -> LiquidCapsuleFrame?, private val trackWidth: Float) {
    fun frame(width: Float) = frameAt(width)

    fun coverage(slot: CapsuleSlot?): Float {
        if (slot == null || !slot.isUsable) return 0f
        val painted = frameAt(trackWidth)?.slot ?: return 0f
        return ((min(painted.right, slot.right) - max(painted.left, slot.left)) / slot.width).coerceIn(0f, 1f)
    }
}

@Composable
internal fun rememberLiquidCapsule(
    slots: List<CapsuleSlot?>,
    selectedIndex: Int,
    gesture: LiquidCapsuleGesture,
): LiquidCapsuleState {
    val motion = LocalUiMotion.current
    val target = slots.getOrNull(selectedIndex)?.takeIf(CapsuleSlot::isUsable)
    val left = remember { Animatable(0f) }
    val right = remember { Animatable(0f) }
    var initialized by remember { mutableStateOf(false) }
    var handledRelease by remember { mutableStateOf<LiquidCapsuleGesture.Release?>(null) }
    val dragging = gesture.pointerX != null
    val release = gesture.release
    val growth = animateFloatAsState(if (motion && gesture.pressed) 1.02f else 1f, uiTween(motion, 150), label = "capsule press")
    val trackWidth = slots.maxOfOrNull { it?.right ?: 0f } ?: 0f
    LaunchedEffect(target, motion, dragging, release) {
        if (target == null) { initialized = false; return@LaunchedEffect }
        if (dragging) return@LaunchedEffect
        val releasedAt = release?.takeUnless { it === handledRelease }?.let { draggedCapsuleSlot(slots, it.x) }
        if (releasedAt != null && motion) {
            left.snapTo(releasedAt.left)
            right.snapTo(releasedAt.right)
        }
        handledRelease = release
        if (!motion || !initialized && releasedAt == null) {
            left.snapTo(target.left)
            right.snapTo(target.right)
            initialized = true
            return@LaunchedEffect
        }
        initialized = true
        val edgeSprings = capsuleEdgeSprings(CapsuleSlot(left.value, right.value), target)
        coroutineScope {
            launch { left.animateTo(target.left, spring(edgeSprings.left.dampingRatio, edgeSprings.left.stiffness)) }
            launch { right.animateTo(target.right, spring(edgeSprings.right.dampingRatio, edgeSprings.right.stiffness)) }
        }
    }
    return remember(slots, target, motion, gesture, growth) {
        LiquidCapsuleState(frameAt = { width ->
            if (target == null) null else {
                val finger = gesture.pointerX?.let { draggedCapsuleSlot(slots, it) }
                val waitingForRelease = gesture.release?.takeUnless { it === handledRelease }
                    ?.let { if (motion) draggedCapsuleSlot(slots, it.x) else null }
                val raw = finger ?: waitingForRelease ?: if (motion && initialized) CapsuleSlot(left.value, right.value) else target
                liquidCapsuleFrame(raw, finger?.width ?: target.width, width, if (motion) growth.value else 1f)
            }
        }, trackWidth = trackWidth)
    }
}

internal fun Modifier.drawLiquidCapsule(
    indicator: LiquidCapsuleState,
    color: Color,
    outline: Color,
    lightShadow: Boolean,
) = drawBehind {
    val frame = indicator.frame(size.width) ?: return@drawBehind
    val height = size.height * frame.scaleY
    if (height <= 0f || frame.slot.width <= 0f) return@drawBehind
    val top = (size.height - height) / 2f
    val offset = Offset(frame.slot.left, top)
    val capsuleSize = Size(frame.slot.width, height)
    val radius = CornerRadius(height / 2f)
    if (lightShadow) drawRoundRect(Color.Black.copy(alpha = .07f), Offset(offset.x, top + .8.dp.toPx()), capsuleSize, radius)
    drawRoundRect(color, offset, capsuleSize, radius)
    val stroke = .7.dp.toPx()
    if (outline.alpha > 0f && capsuleSize.width > stroke && capsuleSize.height > stroke) {
        drawRoundRect(outline, offset + Offset(stroke / 2f, stroke / 2f),
            Size(capsuleSize.width - stroke, capsuleSize.height - stroke), CornerRadius((height - stroke) / 2f), style = Stroke(stroke))
    }
}
