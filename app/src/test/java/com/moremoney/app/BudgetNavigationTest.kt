package com.moremoney.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.YearMonth

class BudgetNavigationTest {
    @Test fun homeRequestUsesItsMonthOnceAndDirectTabRetainsTheLaterSelection() {
        val navigation = LedgerNavigationState(null)
        val requested = YearMonth.of(2026, 10)
        val laterSelection = YearMonth.of(2026, 11)

        navigation.openBudget(1L, requested)
        assertEquals(Tab.ASSETS, navigation.tab.value)
        assertEquals(requested, navigation.budgetTargetFor(1L))

        navigation.selectBudgetMonth(1L, requested)
        assertNull(navigation.budgetTargetFor(1L))
        assertEquals(requested, navigation.budgetMonthFor(1L))

        navigation.selectBudgetMonth(1L, laterSelection)
        navigation.tab.value = Tab.LEDGER
        navigation.tab.value = Tab.ASSETS
        assertNull(navigation.budgetTargetFor(1L))
        assertEquals(laterSelection, navigation.budgetMonthFor(1L))
    }

    @Test fun budgetNavigationDoesNotShareMonthsAcrossLedgersAndClearsDeletedLedgerState() {
        val navigation = LedgerNavigationState(null)
        val primaryMonth = YearMonth.of(2026, 10)
        val otherMonth = YearMonth.of(2025, 4)

        navigation.selectBudgetMonth(1L, primaryMonth)
        navigation.openBudget(2L, otherMonth)
        assertNull(navigation.budgetTargetFor(1L))
        assertEquals(otherMonth, navigation.budgetTargetFor(2L))
        navigation.selectBudgetMonth(2L, otherMonth)
        assertEquals(primaryMonth, navigation.budgetMonthFor(1L))
        assertEquals(otherMonth, navigation.budgetMonthFor(2L))

        navigation.openBudget(2L, otherMonth.plusMonths(1))
        navigation.retainBudgetLedgers(setOf(1L))
        assertNull(navigation.budgetTargetFor(2L))
        assertNull(navigation.budgetMonthFor(2L))
        assertEquals(primaryMonth, navigation.budgetMonthFor(1L))
    }
}
