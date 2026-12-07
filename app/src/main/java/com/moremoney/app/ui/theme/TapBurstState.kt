package com.moremoney.app.ui.theme

import kotlin.random.Random

internal class TapBurstGesture(touchSlopPx: Float) {
    private val touchSlopSquared = touchSlopPx.toDouble() * touchSlopPx
    private var startX = 0f
    private var startY = 0f
    private var startedMillis = 0L
    private var eligible = false

    fun start(xPx: Float, yPx: Float, uptimeMillis: Long) {
        startX = xPx
        startY = yPx
        startedMillis = uptimeMillis
        eligible = true
    }

    fun track(xPx: Float, yPx: Float, pointerCount: Int) {
        if (eligible && (pointerCount > 1 || !withinSlop(xPx, yPx))) eligible = false
    }

    fun finish(xPx: Float, yPx: Float, uptimeMillis: Long): Boolean {
        val tapped = eligible && uptimeMillis - startedMillis in 0L until 280L && withinSlop(xPx, yPx)
        cancel()
        return tapped
    }

    fun cancel() {
        eligible = false
    }

    private fun withinSlop(xPx: Float, yPx: Float): Boolean {
        val dx = xPx.toDouble() - startX
        val dy = yPx.toDouble() - startY
        return dx * dx + dy * dy < touchSlopSquared
    }
}

internal class TapBurstGroup(
    var xPx: Float = 0f,
    var yPx: Float = 0f,
    var startedNanos: Long = 0L,
    var count: Int = 0,
    var seed: Int = 0,
    var lifetimeMillis: Long = 420L
)

internal class TapBurstPool {
    private val groups = Array(4) { TapBurstGroup() }
    var size = 0
        private set

    operator fun get(index: Int): TapBurstGroup {
        if (index < 0 || index >= size) throw IndexOutOfBoundsException(index.toString())
        return groups[index]
    }

    fun add(xPx: Float, yPx: Float, startedNanos: Long, saved: Boolean) {
        prune(startedNanos)
        if (size == groups.size) removeAt(0)
        val group = groups[size++]
        group.xPx = xPx
        group.yPx = yPx
        group.startedNanos = startedNanos
        group.seed = Random.nextInt()
        group.count = if (saved) Random.nextInt(5, 8) else Random.nextInt(3, 5)
        group.lifetimeMillis = if (saved) 500L else 420L
    }

    fun prune(nowNanos: Long) {
        // A newer tap can expire before an older save burst.
        for (index in size - 1 downTo 0) {
            val group = groups[index]
            if (nowNanos - group.startedNanos >= group.lifetimeMillis * 1_000_000L) removeAt(index)
        }
    }

    fun clear() {
        size = 0
    }

    private fun removeAt(index: Int) {
        val recycled = groups[index]
        for (next in index + 1 until size) groups[next - 1] = groups[next]
        size--
        groups[size] = recycled
    }
}
