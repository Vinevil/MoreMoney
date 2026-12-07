package com.moremoney.app.ui

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractionMotionTest {
    @Test fun leadingAndTrailingEdgesSwapTheirSpringsOnReversal() {
        val left = CapsuleSlot(0f, 80f)
        val right = CapsuleSlot(190f, 270f)
        assertEquals(CapsuleEdgeSprings(CapsuleSpring(.80f, 285f), CapsuleSpring(.72f, 500f)),
            capsuleEdgeSprings(left, right))
        assertEquals(CapsuleEdgeSprings(CapsuleSpring(.72f, 500f), CapsuleSpring(.80f, 285f)),
            capsuleEdgeSprings(right, left))
    }

    @Test fun slotHitTestsPhysicalIntervalsWithoutSelectingTheCentralButton() {
        val slots = listOf(CapsuleSlot(0f, 80f), CapsuleSlot(80f, 160f), CapsuleSlot(220f, 300f), CapsuleSlot(300f, 380f))
        assertEquals(0, capsuleSlotAt(slots, 79.9f))
        assertEquals(1, capsuleSlotAt(slots, 80f))
        assertEquals(2, capsuleSlotAt(slots, 220f))
        assertEquals(3, capsuleSlotAt(slots.reversed(), 0f))
        assertNull(capsuleSlotAt(slots, 190f))
        assertNull(capsuleSlotAt(slots, 380f))
        assertNull(capsuleSlotAt(listOf(null, CapsuleSlot(2f, 2f)), 2f))
        assertNull(capsuleSlotAt(slots, Float.NaN))
    }

    @Test fun dragInterpolatesAcrossGapsAndUsesVerticalPriorityAtTheSlop() {
        val slots = listOf(CapsuleSlot(0f, 60f), CapsuleSlot(140f, 240f))
        assertEquals(CapsuleSlot(70f, 150f), draggedCapsuleSlot(slots.reversed(), 110f))
        assertEquals(slots.first(), draggedCapsuleSlot(slots, -30f))
        assertEquals(slots.last(), draggedCapsuleSlot(slots, 260f))
        assertEquals(CapsuleDragAxis.UNDECIDED, capsuleDragAxis(7f, 5f, 8f))
        assertEquals(CapsuleDragAxis.VERTICAL, capsuleDragAxis(9f, -9f, 8f))
        assertEquals(CapsuleDragAxis.HORIZONTAL, capsuleDragAxis(-14f, 9f, 8f))
    }

    @Test fun stretchConservesHeightAndKeepsTheCapsuleInsideTheTrack() {
        val elongated = liquidCapsuleFrame(CapsuleSlot(0f, 200f), 100f, 400f)!!
        assertEquals(128f, elongated.slot.width, .001f)
        assertEquals(.986f, elongated.scaleY, .001f)
        val held = liquidCapsuleFrame(CapsuleSlot(0f, 100f), 100f, 400f, 1.02f)!!
        assertEquals(102f, held.slot.width, .001f)
        assertEquals(1.02f, held.scaleY, .001f)
        assertEquals(0f, held.slot.left, .001f)
        val overshoot = liquidCapsuleFrame(CapsuleSlot(298f, 410f), 100f, 400f)!!
        assertEquals(400f, overshoot.slot.right, .001f)
        assertNull(liquidCapsuleFrame(CapsuleSlot(Float.NaN, 10f), 100f, 400f))
    }

    @Test fun disabledMotionSnapsAndEnabledMotionUsesTheRequestedDuration() {
        assertTrue(uiTween<Float>(false) is SnapSpec)
        assertEquals(180, (uiTween<Float>(true) as TweenSpec).durationMillis)
        assertEquals(150, (uiTween<Float>(true, 150) as TweenSpec).durationMillis)
    }

    @Test fun directionalSlidesMirrorHorizontalOrderingInRtl() {
        assertEquals(1, motionDirection(3, rightToLeft = false))
        assertEquals(-1, motionDirection(-3, rightToLeft = false))
        assertEquals(-1, motionDirection(1, rightToLeft = true))
        assertEquals(1, motionDirection(-1, rightToLeft = true))
        assertEquals(0, motionDirection(0, rightToLeft = true))
    }

    @Test fun budgetFillClampsButColorUsesTheTrueMonthlyThreshold() {
        assertEquals(BudgetTone.NORMAL, budgetTone(.699f))
        assertEquals(BudgetTone.WARNING, budgetTone(.70f))
        assertEquals(BudgetTone.WARNING, budgetTone(1f))
        assertEquals(BudgetTone.DANGER, budgetTone(1.01f))
        assertEquals(0f, normalizedBudgetProgress(-.3f), 0f)
        assertEquals(0f, normalizedBudgetProgress(Float.NaN), 0f)
        assertEquals(1f, normalizedBudgetProgress(1.25f), 0f)
    }
}
