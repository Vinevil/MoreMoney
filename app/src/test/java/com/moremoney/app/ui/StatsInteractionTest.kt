package com.moremoney.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatsInteractionTest {
    @Test fun barHitTargetsFollowTheRenderedColumnOrder() {
        assertEquals(0, chartColumnAt(5f, 120f, 4, rtl = false))
        assertEquals(3, chartColumnAt(5f, 120f, 4, rtl = true))
        assertEquals(1, chartColumnAt(30f, 120f, 4, rtl = false))
        assertEquals(0, chartColumnAt(119.9f, 120f, 4, rtl = true))
        assertNull(chartColumnAt(120f, 120f, 4, rtl = false))
        assertNull(chartColumnAt(-1f, 120f, 4, rtl = false))
        assertNull(chartColumnAt(0f, 120f, 0, rtl = false))
    }

    @Test fun heatmapHitTargetsExcludeSpacingAndTheUnusedDaysInPartialWeeks() {
        fun hit(x: Float, y: Float, mirrored: Boolean = false) =
            heatmapDayAt(x, y, 689f, 53, leading = 2, days = 365, gap = 2f, rtl = mirrored)

        assertEquals(0, hit(1f, 27f))
        assertEquals(0, hit(677f, 27f, mirrored = true))
        assertNull(hit(1f, 14f))
        assertNull(hit(11.5f, 27f))
        assertNull(hit(1f, 37.5f))
        assertEquals(364, hit(677f, 27f))
        assertNull(hit(677f, 40f))
    }

    @Test fun ringSegmentsRevealOnlyThePortionReachedByTheSweep() {
        assertEquals(0f, revealedRingSweep(100f, 60f, 75f), 0f)
        assertEquals(23f, revealedRingSweep(100f, 60f, 123f), 0f)
        assertEquals(60f, revealedRingSweep(100f, 60f, 270f), 0f)
    }
}
