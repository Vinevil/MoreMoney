package com.moremoney.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class DatePickersTest {
    @Test
    fun yearGridCoversRecentYearsAndOneYearBeforeTheEarliestTransaction() {
        assertEquals(2017..2028, pickerYearRange(2026, 2026, null))
        assertEquals(1989..2028, pickerYearRange(2026, 2026, 1990))
        assertEquals(2017..2031, pickerYearRange(2031, 2026, 2025))
        assertEquals(2002..2028, pickerYearRange(2002, 2026, null))
    }

    @Test
    fun monthJumpAcrossYearsKeepsOrClampsTheDay() {
        val december = LocalDate.of(2026, 12, 31)
        assertEquals(LocalDate.of(2027, 1, 31), moveAnchorToMonth(december, YearMonth.of(2027, 1)))
        assertEquals(LocalDate.of(2024, 2, 29), moveAnchorToMonth(december, YearMonth.of(2024, 2)))
        assertEquals(LocalDate.of(2025, 2, 28), moveAnchorToMonth(december, YearMonth.of(2025, 2)))
    }

    @Test
    fun thisMonthUsesTheCalendarDateAtTheYearBoundary() {
        assertEquals(YearMonth.of(2026, 12), currentMonthSelection(LocalDate.of(2026, 12, 31)))
        assertEquals(YearMonth.of(2027, 1), currentMonthSelection(LocalDate.of(2027, 1, 1)))
    }
}
