package com.moremoney.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerSwipeFeedbackTest {
    @Test fun progressFollowsTheFingerAndRearmsWhenItReturnsInsideTheThreshold() {
        val threshold = 56f
        assertEquals(0f, swipeActionProgress(0f, threshold), 0f)
        assertEquals(.5f, swipeActionProgress(28f, threshold), 0f)
        assertEquals(1f, swipeActionProgress(56f, threshold), 0f)
        assertEquals(1f, swipeActionProgress(80f, threshold), 0f)
        assertEquals(.5f, swipeActionProgress(28f, threshold), 0f)
        assertEquals(1f, swipeActionProgress(56f, threshold), 0f)
    }

    @Test fun progressStaysHiddenUntilMeasurementsAreAvailable() {
        assertEquals(0f, swipeActionProgress(Float.NaN, 56f), 0f)
        assertEquals(0f, swipeActionProgress(12f, 0f), 0f)
        assertEquals(0f, swipeActionProgress(-2f, 56f), 0f)
    }
}
