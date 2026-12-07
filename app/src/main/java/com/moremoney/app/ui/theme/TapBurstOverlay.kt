package com.moremoney.app.ui.theme

import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.channels.Channel

private val LocalTapBurstController = staticCompositionLocalOf<TapBurstController?> { null }
private val LocalTapBurstWindow = staticCompositionLocalOf<TapBurstWindow?> { null }

@Composable
internal fun SeasonalTapBurstHost(content: @Composable () -> Unit) {
    val theme = LocalThemeStyle.current
    val dark = LocalDarkAppearance.current
    val enabled = LocalThemeMotion.current && theme != AppThemeStyle.DYNAMIC_WALLPAPER
    val controller = if (enabled) remember(theme, dark) { TapBurstController(theme, dark) } else null
    val window = controller?.let { rememberTapBurstWindow(it, modal = false) }
    LaunchedEffect(controller) { controller?.runFrames() }
    CompositionLocalProvider(LocalTapBurstController provides controller, LocalTapBurstWindow provides window) {
        Box(Modifier.fillMaxSize().observeTapBursts(window)) { content() }
    }
}

@Composable
internal fun TapBurstSheetContent(content: @Composable () -> Unit) {
    val window = LocalTapBurstController.current?.let { rememberTapBurstWindow(it, modal = true) }
    CompositionLocalProvider(LocalTapBurstWindow provides window) {
        Box(Modifier.fillMaxWidth().observeTapBursts(window)) { content() }
    }
}

@Composable
private fun rememberTapBurstWindow(controller: TapBurstController, modal: Boolean): TapBurstWindow {
    val view = LocalView.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val window = remember(controller, view, modal) { TapBurstWindow(controller, view, modal) }
    SideEffect {
        window.density = density
        window.direction = direction
    }
    DisposableEffect(window) {
        controller.attach(window)
        onDispose { controller.detach(window) }
    }
    return window
}

private fun Modifier.observeTapBursts(window: TapBurstWindow?): Modifier {
    if (window == null) return this
    return pointerInput(window) {
        val gesture = TapBurstGesture(viewConfiguration.touchSlop)
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val start = window.screenPoint(down.position)
            if (down.type != PointerType.Touch || currentEvent.changes.size != 1 || window.exempts(start)) {
                return@awaitEachGesture
            }
            gesture.start(start.x, start.y, down.uptimeMillis)
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                val point = window.screenPoint(change.position)
                if (!point.isFiniteScreenPoint()) break
                for (historical in change.historical) {
                    val earlier = window.screenPoint(historical.position)
                    if (earlier.isFiniteScreenPoint()) gesture.track(earlier.x, earlier.y, event.changes.size)
                }
                gesture.track(point.x, point.y, event.changes.size)
                if (change.pressed) continue
                if (!change.isConsumed && gesture.finish(point.x, point.y, change.uptimeMillis)) {
                    if (!window.exempts(point)) window.emit(point, saved = false)
                }
                break
            }
        }
    }.onGloballyPositioned { window.inputCoordinates = it }
}

@Composable
internal fun Modifier.exemptTapBurst(): Modifier {
    val window = LocalTapBurstWindow.current ?: return this
    val region = remember(window) { TapBurstRegion() }
    DisposableEffect(window, region) {
        window.exemptions.add(region)
        onDispose { window.exemptions.remove(region) }
    }
    return onGloballyPositioned(region::position)
}

@Composable
internal fun rememberSavedTapBurst(): SavedTapBurst {
    val window = LocalTapBurstWindow.current
    return remember(window) { SavedTapBurst(window) }
}

internal class SavedTapBurst(private val window: TapBurstWindow?) {
    private var coordinates: LayoutCoordinates? = null

    fun position(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }

    fun show() {
        val layout = coordinates?.takeIf { it.isAttached } ?: return
        val center = Offset(layout.size.width / 2f, layout.size.height / 2f)
        window?.emit(layout.localToScreen(center), saved = true)
    }
}

internal class TapBurstRegion {
    private var coordinates: LayoutCoordinates? = null

    fun position(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }

    fun contains(screen: Offset): Boolean {
        val layout = coordinates?.takeIf { it.isAttached } ?: return false
        val point = screen - layout.localToScreen(Offset.Zero) + layout.positionInWindow()
        return layout.boundsInWindow().contains(point)
    }
}

internal class TapBurstWindow(private val controller: TapBurstController, val view: View, val modal: Boolean) {
    var inputCoordinates: LayoutCoordinates? = null
    var density = Density(1f)
    var direction = LayoutDirection.Ltr
    val exemptions = ArrayList<TapBurstRegion>(4)

    fun screenPoint(point: Offset): Offset = inputCoordinates?.takeIf { it.isAttached }
        ?.localToScreen(point) ?: Offset.Unspecified

    fun exempts(point: Offset): Boolean = !point.isFiniteScreenPoint() || exemptions.any { it.contains(point) }

    fun emit(point: Offset, saved: Boolean) {
        if (point.isFiniteScreenPoint()) controller.emit(this, point, saved)
    }
}

private fun Offset.isFiniteScreenPoint(): Boolean = isSpecified && x.isFinite() && y.isFinite()

internal class TapBurstController(private val theme: AppThemeStyle, private val dark: Boolean) {
    private val pool = TapBurstPool()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val windows = ArrayList<TapBurstWindow>(3)
    private val screenOrigin = IntArray(2)
    private val drawScope = CanvasDrawScope()
    private var attached: TapBurstWindow? = null
    private var frameTimeNanos = 0L
    private val artwork = object : Drawable() {
        override fun draw(canvas: android.graphics.Canvas) {
            val window = attached ?: return
            window.view.getLocationOnScreen(screenOrigin)
            drawScope.draw(window.density, window.direction, Canvas(canvas), Size(bounds.width().toFloat(), bounds.height().toFloat())) {
                translate(-screenOrigin[0].toFloat(), -screenOrigin[1].toFloat()) {
                    for (index in 0 until pool.size) {
                        val group = pool[index]
                        val ageMillis = (frameTimeNanos - group.startedNanos).coerceAtLeast(0L) / 1_000_000f
                        drawSeasonalTapBurst(theme, dark, group, ageMillis)
                    }
                }
            }
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit
        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    fun attach(window: TapBurstWindow) {
        if (window.modal) windows.add(window) else windows.add(0, window)
        if (pool.size > 0) moveArtwork(windows.lastOrNull())
    }

    fun detach(window: TapBurstWindow) {
        windows.remove(window)
        if (attached === window) moveArtwork(windows.lastOrNull())
        if (windows.isEmpty()) pool.clear()
    }

    fun emit(from: TapBurstWindow, point: Offset, saved: Boolean) {
        if (windows.lastOrNull() !== from) return
        val now = System.nanoTime()
        pool.add(point.x, point.y, now, saved)
        wake.trySend(Unit)
    }

    suspend fun runFrames() {
        try {
            while (true) {
                wake.receive()
                while (pool.size > 0) {
                    withFrameNanos { now ->
                        frameTimeNanos = now
                        pool.prune(now)
                        val window = windows.lastOrNull()?.takeIf { pool.size > 0 }
                        moveArtwork(window)
                        if (window != null) {
                            val view = window.view
                            artwork.setBounds(0, 0, view.width, view.height)
                            artwork.invalidateSelf()
                        }
                    }
                }
            }
        } finally {
            moveArtwork(null)
            pool.clear()
        }
    }

    private fun moveArtwork(next: TapBurstWindow?) {
        if (attached === next) return
        attached?.view?.overlay?.remove(artwork)
        attached = next
        if (next != null) {
            val view = next.view
            artwork.setBounds(0, 0, view.width, view.height)
            view.overlay.add(artwork)
        }
    }
}
