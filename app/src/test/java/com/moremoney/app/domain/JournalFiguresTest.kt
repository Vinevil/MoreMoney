package com.moremoney.app.domain

import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryType
import com.moremoney.app.platform.WidgetEntry
import com.moremoney.app.platform.amountLabel
import org.junit.Assert.*
import org.junit.Test

class JournalFiguresTest {
    private fun entry(id: Long, type: EntryType, cents: Long, related: Long? = null) =
        Entry(id, 1, type, cents, accountId = 1, occurredAt = id, relatedTxId = related)

    @Test fun calendarShowsBothFlowsEvenWhenTheyCancelOut() {
        val rows = listOf(entry(1, EntryType.INCOME, 580000), entry(2, EntryType.EXPENSE, 580000))
        assertEquals("+5.8k", rows.dayFigures().calendarIncome())
        assertEquals("−5.8k", rows.dayFigures().calendarExpense())
        assertEquals("−43.5", DayFigures(0, 4350).calendarExpense())
        assertEquals("+1.2w", DayFigures(1200000, 0).calendarIncome())
        assertEquals("+12k", DayFigures(1200000, 0).calendarIncome(english = true))
        assertEquals("R+12k", DayFigures(0, -1200000).calendarExpense(english = true))
    }

    @Test fun calendarKeepsNetRefundDistinctFromIncomeAndOmitsZero() {
        val rows = listOf(entry(1, EntryType.REFUND, 4000), entry(2, EntryType.EXPENSE, 2000),
            entry(3, EntryType.TRANSFER, 90000), entry(4, EntryType.ADJUSTMENT, -300L))
        assertEquals("退+20", rows.dayFigures().calendarExpense())
        assertNull(rows.dayFigures().calendarIncome())
        assertNull(DayFigures(160099, 0).calendarExpense())
        assertEquals("+0.01", DayFigures(1, 0).calendarIncome())
    }

    @Test fun topTenUsesNetOrdersIncludingMultipleAndOutOfPeriodRefunds() {
        val orders = (1L..12).map { entry(it, EntryType.EXPENSE, it * 100) }
        val refunds = listOf(entry(100, EntryType.REFUND, 1200, 12), entry(101, EntryType.REFUND, 250, 11),
            entry(102, EntryType.REFUND, 300, 11), entry(103, EntryType.REFUND, 250, null))
        val ranked = topNetExpenses(orders, orders + refunds)
        assertEquals(listOf(10L,9L,8L,7L,6L,11L,5L,4L,3L,2L), ranked.map { it.original.id })
        assertEquals(550L, ranked.single { it.original.id == 11L }.netCents)
        assertTrue(ranked.single { it.original.id == 11L }.wasRefunded)
        assertFalse(ranked.first().wasRefunded)
    }

    @Test fun searchUsesAbsoluteCentsAndIndependentType() {
        val debit = entry(1, EntryType.ADJUSTMENT, -450)
        val credit = entry(2, EntryType.REFUND, 450)
        assertTrue(EntryAmountFilter(null, "4.5", "4.50").matches(debit))
        assertFalse(EntryAmountFilter(EntryType.REFUND, "", "").matches(debit))
        assertTrue(EntryAmountFilter(EntryType.REFUND, "4", "5").matches(credit))
        assertFalse(EntryAmountFilter(null, "", "4.49").matches(debit))
        assertFalse(EntryAmountFilter(null, "-5", "").matches(debit))
        assertFalse(EntryAmountFilter(null, "4.51", "4.50").matches(debit))
        assertFalse(EntryAmountFilter(null, "", "malformed").matches(credit))
    }

    @Test fun widgetsUseCreditAndDebitSignsAndNeutralTransfer() {
        assertEquals("+¥12.01", WidgetEntry("购物", 1201, EntryType.REFUND).amountLabel())
        assertEquals("+¥12.01", WidgetEntry("工资", 1201, EntryType.INCOME).amountLabel())
        assertEquals("−¥12.01", WidgetEntry("购物", -1201, EntryType.EXPENSE).amountLabel())
        assertEquals("¥12.01", WidgetEntry("转账", 1201, EntryType.TRANSFER).amountLabel())
    }

    @Test fun progressPercentRemainsVisibleAboveBudget() {
        assertEquals("68%", progressPercent(6800, 10000))
        assertEquals("101%", progressPercent(10050, 10000))
        assertEquals("—", progressPercent(0, 0))
    }
}
