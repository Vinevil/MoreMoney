package com.moremoney.app.ui

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BackspaceRepeatTest {
    @Test fun deletesOnDownAndRepeatsAfterDelayUntilEmpty() = runTest {
        var expression = "1234"
        val deletes = mutableListOf<Long>()
        launch(start = CoroutineStart.UNDISPATCHED) {
            repeatBackspace {
                deletes += testScheduler.currentTime
                expression = expression.dropLast(1)
                expression.isNotEmpty()
            }
        }
        assertEquals("123", expression)
        advanceTimeBy(359)
        runCurrent()
        assertEquals("123", expression)
        advanceTimeBy(1)
        runCurrent()
        assertEquals("12", expression)
        advanceUntilIdle()
        assertEquals("", expression)
        assertEquals(listOf(0L, 360L, 420L, 480L), deletes)
    }

    @Test fun releasingBeforeTheHoldThresholdCancelsPendingRepeats() = runTest {
        var expression = "1234"
        val gesture = launch(start = CoroutineStart.UNDISPATCHED) {
            repeatBackspace {
                expression = expression.dropLast(1)
                expression.isNotEmpty()
            }
        }
        advanceTimeBy(140)
        gesture.cancel()
        advanceUntilIdle()
        assertEquals("123", expression)
    }
}
