package com.moremoney.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TapBurstStateTest {
    @Test fun tapRequiresDurationStrictlyBelow280Milliseconds() {
        val gesture = TapBurstGesture(10f)
        gesture.start(20f, 10f, 1000L)
        assertTrue(gesture.finish(23f, 14f, 1279L))
        assertFalse(gesture.finish(23f, 14f, 1279L))

        gesture.start(20f, 10f, 1000L)
        assertFalse(gesture.finish(20f, 10f, 1280L))
    }

    @Test fun returningInsideTouchSlopCannotRestoreEligibility() {
        val gesture = TapBurstGesture(5f)
        gesture.start(0f, 0f, 1L)
        gesture.track(3f, 4f, pointerCount = 1)
        gesture.track(0f, 0f, pointerCount = 1)
        assertFalse(gesture.finish(0f, 0f, 20L))

        gesture.start(0f, 0f, 1L)
        assertFalse(gesture.finish(0f, 5f, 20L))
    }

    @Test fun secondPointerAndCancellationSuppressTheBurstEvenAfterReturningToOnePointer() {
        val gesture = TapBurstGesture(10f)
        gesture.start(10f, 10f, 1L)
        gesture.track(10f, 10f, pointerCount = 2)
        gesture.track(10f, 10f, pointerCount = 1)
        assertFalse(gesture.finish(10f, 10f, 20L))

        gesture.start(10f, 10f, 1L)
        gesture.cancel()
        assertFalse(gesture.finish(10f, 10f, 20L))
        gesture.start(10f, 10f, 20L)
        assertTrue(gesture.finish(10f, 10f, 25L))
    }

    @Test fun poolKeepsTheFourNewestGroupsAndReusesEvictedStorage() {
        val pool = TapBurstPool()
        pool.add(0f, 0f, 1L, saved = false)
        val first = pool[0]
        for (index in 1..4) pool.add(index.toFloat(), 6f, index + 1L, saved = false)

        assertEquals(4, pool.size)
        assertEquals(listOf(1f, 2f, 3f, 4f), (0 until pool.size).map { pool[it].xPx })
        assertSame(first, pool[3])
        assertEquals(6f, pool[3].yPx, 0f)
        assertEquals(5L, pool[3].startedNanos)
        assertTrue(pool[3].count in 3..4)
    }

    @Test fun youngerTapCanExpireBeforeOlderSaveBurst() {
        val pool = TapBurstPool()
        pool.add(1f, 1f, 0L, saved = true)
        val saved = pool[0]
        pool.add(2f, 2f, 20_000_000L, saved = false)
        val tap = pool[1]
        assertTrue(saved.count in 5..7)
        assertTrue(saved.lifetimeMillis in 400L..520L)
        assertTrue(tap.lifetimeMillis in 400L..520L)

        val tapDeadline = tap.startedNanos + tap.lifetimeMillis * 1_000_000L
        pool.prune(tapDeadline - 1L)
        assertEquals(2, pool.size)
        pool.prune(tapDeadline)
        assertEquals(1, pool.size)
        assertSame(saved, pool[0])
        pool.prune(saved.startedNanos + saved.lifetimeMillis * 1_000_000L)
        assertEquals(0, pool.size)
    }

    @Test fun clearMakesAllStorageImmediatelyAvailableForReuse() {
        val pool = TapBurstPool()
        pool.add(0f, 0f, 1L, saved = false)
        val first = pool[0]
        pool.clear()
        assertEquals(0, pool.size)
        pool.add(11f, 12f, 2L, saved = true)
        assertSame(first, pool[0])
        assertEquals(11f, pool[0].xPx, 0f)
    }
}
