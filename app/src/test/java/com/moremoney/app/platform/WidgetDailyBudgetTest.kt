package com.moremoney.app.platform

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.moremoney.app.R
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Budget
import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryType
import com.moremoney.app.data.Ledger
import com.moremoney.app.domain.DailyBudgetResult
import com.moremoney.app.domain.DailyBudgetState
import com.moremoney.app.domain.formatLedgerMoney
import com.moremoney.app.platform.PlatformWidgets.widgetSnapshot
import com.moremoney.app.ui.AppStrings
import com.moremoney.app.ui.EffectiveLanguage
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetDailyBudgetTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 4, 11)
    private val book = BookData(
        ledger = Ledger(1, "Daily"),
        budgets = listOf(Budget(1, ledgerId = 1, yearMonth = "2026-04", limitCents = 300_000)),
    )

    @Test
    fun widgetUsesLocalDayAndOnlyCountsFutureSpendingInMonthlyTotal() {
        val past = expense(1, today.minusDays(1), 140_000)
        val current = expense(2, today, 3_000)
        val future = expense(3, today.plusDays(1), 6_000)
        val priorMonth = expense(4, today.minusMonths(1), 1_000_000)
        val currentSnapshot = snapshot(past, current, future, priorMonth)
        assertEquals(DailyBudgetResult(DailyBudgetState.AVAILABLE_TODAY, 5_000), currentSnapshot.budget)
        assertEquals(1, currentSnapshot.todayEntryCount)

        val overLimit = snapshot(past, current, future.copy(amountCents = 160_000), priorMonth)
        assertEquals(DailyBudgetResult(DailyBudgetState.OVER_MONTHLY_BUDGET, 3_000), overLimit.budget)
    }

    @Test
    fun currentLegacyAmountIsCompatibleAndStaleBudgetStatusIsDiscarded() {
        assertEquals(
            DailyBudgetResult(DailyBudgetState.AVAILABLE_TODAY, 500),
            readWidgetBudget(500, null, monthEndsToday = false, snapshotIsCurrent = true)
        )
        assertNull(readWidgetBudget(500, "OVER_MONTHLY_BUDGET", monthEndsToday = false, snapshotIsCurrent = false))
        assertNull(readWidgetBudget(null, "OVER_MONTHLY_BUDGET", monthEndsToday = false, snapshotIsCurrent = true))
        assertNull(readWidgetBudget(500, "FUTURE_STATE", monthEndsToday = false, snapshotIsCurrent = true))
    }

    @Test
    fun widgetUsesRemainingMonthWordingForBothLastDayPaceStatuses() {
        for (state in listOf(DailyBudgetState.PACE_MET, DailyBudgetState.OVER_DAILY_PACE)) {
            assertEquals(
                R.string.platform_widget_budget_month_left,
                widgetBudgetTitle(DailyBudgetResult(state, 100, monthEndsToday = true))
            )
        }
        assertEquals(
            R.string.platform_widget_budget_over_month,
            widgetBudgetTitle(DailyBudgetResult(DailyBudgetState.OVER_MONTHLY_BUDGET, 100, monthEndsToday = true))
        )
    }

    @Test
    fun widgetSnapshotPersistsLedgerCurrencyWithExactAmountsAndReadsLegacySnapshots() {
        val euroBook = book.copy(ledger = book.ledger.copy(currencySymbol = "€"), entries = listOf(expense(1, today, 300)))
        val euro = euroBook.widgetSnapshot(false, false, AppStrings(EffectiveLanguage.ZH), zone, today)
        val prefs = mutablePreferencesOf()
        PlatformWidgets.writeSnapshot(prefs, euro, today)
        val restored = PlatformWidgets.readSnapshot(prefs, today)
        assertEquals(euro, restored)
        assertEquals("−€3.00", restored.recent.single().amountLabel(restored.currencySymbol))
        assertEquals("€147.00", formatLedgerMoney(restored.budget!!.amountCents, restored.currencySymbol))

        prefs.remove(stringPreferencesKey("currency_symbol"))
        assertEquals("¥", PlatformWidgets.readSnapshot(prefs, today).currencySymbol)

        PlatformWidgets.writeSnapshot(prefs, WidgetSnapshot(), today)
        assertEquals(WidgetSnapshot(), PlatformWidgets.readSnapshot(prefs, today))
    }

    private fun expense(id: Long, day: LocalDate, cents: Long): Entry = Entry(
        id = id, ledgerId = 1, type = EntryType.EXPENSE, amountCents = cents, accountId = 1,
        occurredAt = day.atStartOfDay(zone).toInstant().toEpochMilli()
    )

    private fun snapshot(vararg entries: Entry): WidgetSnapshot = book.copy(entries = entries.toList())
        .widgetSnapshot(false, false, AppStrings(EffectiveLanguage.ZH), zone, today)
}
