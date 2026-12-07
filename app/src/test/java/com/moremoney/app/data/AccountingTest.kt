package com.moremoney.app.data

import com.moremoney.app.domain.DailyBudgetResult
import com.moremoney.app.domain.DailyBudgetState.AVAILABLE_TODAY
import com.moremoney.app.domain.DailyBudgetState.MONTH_LEFT
import com.moremoney.app.domain.DailyBudgetState.OVER_DAILY_PACE
import com.moremoney.app.domain.DailyBudgetState.OVER_MONTHLY_BUDGET
import com.moremoney.app.domain.DailyBudgetState.PACE_MET
import com.moremoney.app.domain.LedgerMath
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AccountingTest {
    private val openingBalance = 11_200L
    private val wallet = Account(1, 1, "微信零钱", AccountType.WECHAT, openingBalance)
    private val bank = Account(2, 1, "银行卡", AccountType.DEBIT, 20_000)

    @Test fun reconciliationOnlyChangesAssetBalances() {
        val difference = LedgerMath.balanceDelta(actualCents = 10_000, recordedCents = openingBalance)
        assertEquals(-1200L, difference)
        val adjustment = Entry(ledgerId = 1, type = EntryType.ADJUSTMENT, amountCents = difference, accountId = 1)
        assertEquals(10_000L, book(listOf(adjustment)).balance(1))
        assertEquals(0L, adjustment.netExpenseCents)
        assertEquals(0L, adjustment.incomeCents)
    }

    @Test fun linkedRefundReducesExpenseAndCreditsItsReceivingAccount() {
        val sale = Entry(1, 1, EntryType.EXPENSE, 10_000, 1)
        val firstRefund = Entry(2, 1, EntryType.REFUND, 4_000, 2, relatedTxId = 1)
        val secondRefund = Entry(3, 1, EntryType.REFUND, 6_000, 1, relatedTxId = 1)
        assertEquals(6_000L, LedgerMath.availableRefund(sale.amountCents, listOf(firstRefund.amountCents)))
        val entries = listOf(sale, firstRefund, secondRefund)
        assertEquals(0L, LedgerMath.availableRefund(sale.amountCents, entries.filter { it.relatedTxId == 1L }.map(Entry::amountCents)))
        assertEquals(0L, entries.sumOf(Entry::netExpenseCents))
        assertEquals(0L, entries.sumOf(Entry::incomeCents))
        assertEquals(7_200L, book(entries).balance(1))
        assertEquals(24_000L, book(entries).balance(2))
    }

    @Test fun transferPreservesNetAssetsAndDoesNotCountAsIncomeOrSpend() {
        val transfer = Entry(1, 1, EntryType.TRANSFER, 2_000, 1, targetAccountId = 2)
        val book = book(listOf(transfer))
        assertEquals(9_200L, book.balance(1))
        assertEquals(22_000L, book.balance(2))
        assertEquals(0L, transfer.netExpenseCents)
        assertEquals(0L, transfer.incomeCents)
    }

    @Test fun monthlyRecurrenceRestoresTheRequestedDayAfterShortMonths() {
        val january = LocalDate.of(2026, 1, 31)
        val february = recurringDate(january, RecurrenceInterval.MONTHLY, 31)
        assertEquals(LocalDate.of(2026, 2, 28), february)
        assertEquals(LocalDate.of(2026, 3, 31), recurringDate(february, RecurrenceInterval.MONTHLY, 31))
    }

    @Test fun todaysSpendingIsDeductedDirectlyFromTheQuotaSetByPriorDays() {
        val atStart = LedgerMath.dailyBudget(300_000, 140_000, 0, 140_000, 20)
        val afterSpending = LedgerMath.dailyBudget(300_000, 140_000, 3_000, 143_000, 20)
        assertEquals(DailyBudgetResult(AVAILABLE_TODAY, 8_000), atStart)
        assertEquals(DailyBudgetResult(AVAILABLE_TODAY, 5_000), afterSpending)
    }

    @Test fun spendingExactlyTheDaysQuotaReturnsThePaceForTomorrow() {
        assertEquals(
            DailyBudgetResult(PACE_MET, 8_000),
            LedgerMath.dailyBudget(300_000, 140_000, 8_000, 148_000, 20)
        )
    }

    @Test fun exceedingTheDaysQuotaRecalculatesTomorrowWithoutFlaggingMonthlyOverage() {
        assertEquals(
            DailyBudgetResult(OVER_DAILY_PACE, 7_000),
            LedgerMath.dailyBudget(300_000, 140_000, 27_000, 167_000, 20)
        )
        assertEquals(
            DailyBudgetResult(AVAILABLE_TODAY, 7_000),
            LedgerMath.dailyBudget(300_000, 167_000, 0, 167_000, 19)
        )
    }

    @Test fun largeFirstDayPurchaseDisplaysTheNewPaceAndRoundsDownToCents() {
        assertEquals(
            DailyBudgetResult(PACE_MET, 10_000),
            LedgerMath.dailyBudget(300_000, 0, 10_000, 10_000, 30)
        )
        assertEquals(
            DailyBudgetResult(OVER_DAILY_PACE, 8_275),
            LedgerMath.dailyBudget(300_000, 0, 60_000, 60_000, 30)
        )
    }

    @Test fun lastDayAtOrOverPaceShowsMonthLeftWithoutDividing() {
        assertEquals(
            DailyBudgetResult(PACE_MET, 10_000, monthEndsToday = true),
            LedgerMath.dailyBudget(300_000, -10_000, 300_000, 290_000, 1)
        )
        assertEquals(
            DailyBudgetResult(OVER_DAILY_PACE, 5_000, monthEndsToday = true),
            LedgerMath.dailyBudget(300_000, -10_000, 305_000, 295_000, 1)
        )
        assertEquals(
            DailyBudgetResult(AVAILABLE_TODAY, 2_000, monthEndsToday = true),
            LedgerMath.dailyBudget(300_000, 297_000, 1_000, 298_000, 1)
        )
    }

    @Test fun monthlyOverageTakesPriorityIncludingWhenCausedByFutureEntries() {
        assertEquals(
            DailyBudgetResult(OVER_MONTHLY_BUDGET, 5_000),
            LedgerMath.dailyBudget(300_000, 290_000, 15_000, 305_000, 20)
        )
        assertEquals(
            DailyBudgetResult(OVER_MONTHLY_BUDGET, 10_000),
            LedgerMath.dailyBudget(300_000, 140_000, 3_000, 310_000, 20)
        )
        assertEquals(
            DailyBudgetResult(OVER_DAILY_PACE, 0),
            LedgerMath.dailyBudget(300_000, 140_000, 160_000, 300_000, 20)
        )
    }

    @Test fun todaysRemainingAllowanceCannotExceedWhatIsLeftAfterFutureEntries() {
        assertEquals(
            DailyBudgetResult(AVAILABLE_TODAY, 100),
            LedgerMath.dailyBudget(300_000, 0, 1_000, 299_900, 30)
        )
    }

    @Test fun refundsKeepQuotaAndMonthPoolWithinTheOriginalLimit() {
        assertEquals(
            DailyBudgetResult(AVAILABLE_TODAY, 10_000),
            LedgerMath.dailyBudget(300_000, -50_000, 0, -50_000, 30)
        )
        assertEquals(
            DailyBudgetResult(AVAILABLE_TODAY, 6_000),
            LedgerMath.dailyBudget(300_000, 280_000, -5_000, 275_000, 20)
        )
        assertEquals(
            DailyBudgetResult(AVAILABLE_TODAY, 10_000),
            LedgerMath.dailyBudget(300_000, 310_000, -20_000, 290_000, 20)
        )
        assertEquals(
            DailyBudgetResult(AVAILABLE_TODAY, 300_000),
            LedgerMath.dailyBudget(300_000, 10_000, -600_000, -590_000, 20)
        )
        assertEquals(
            DailyBudgetResult(AVAILABLE_TODAY, Long.MAX_VALUE),
            LedgerMath.dailyBudget(Long.MAX_VALUE, 0, Long.MIN_VALUE, Long.MIN_VALUE, 2)
        )
    }

    @Test fun zeroLimitAndExhaustedQuotaHaveConsistentStates() {
        assertEquals(
            DailyBudgetResult(PACE_MET, 0),
            LedgerMath.dailyBudget(0, 0, 0, 0, 5)
        )
        assertEquals(
            DailyBudgetResult(OVER_MONTHLY_BUDGET, 1),
            LedgerMath.dailyBudget(0, 0, 1, 1, 5)
        )
        assertEquals(
            DailyBudgetResult(PACE_MET, 0),
            LedgerMath.dailyBudget(300_000, 300_000, 0, 300_000, 5)
        )
    }

    @Test fun historicalOrFutureMonthShowsOnlyTheMonthlyBudget() {
        assertEquals(
            DailyBudgetResult(MONTH_LEFT, 152_000),
            LedgerMath.dailyBudget(300_000, 140_000, 8_000, 148_000, null)
        )
        assertEquals(
            DailyBudgetResult(MONTH_LEFT, 300_000),
            LedgerMath.dailyBudget(300_000, 0, 0, -500, null)
        )
        assertEquals(
            DailyBudgetResult(OVER_MONTHLY_BUDGET, 500),
            LedgerMath.dailyBudget(300_000, 0, 0, 300_500, null)
        )
    }

    @Test fun rejectsInvalidLimitAndCurrentMonthDayCount() {
        assertThrows(IllegalArgumentException::class.java) {
            LedgerMath.dailyBudget(-1, 0, 0, 0, 2)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LedgerMath.dailyBudget(300_000, 0, 0, 0, 0)
        }
    }

    private fun book(entries: List<Entry>) =
        BookData(Ledger(1, "日常账本"), accounts = listOf(wallet, bank), entries = entries)
}
