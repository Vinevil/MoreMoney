package com.moremoney.app.data

import com.moremoney.app.domain.LedgerMath
import java.time.LocalDate
import org.junit.Assert.assertEquals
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

    @Test fun remainingBudgetIsDistributedAcrossDaysIncludingToday() {
        assertEquals(1_001L, LedgerMath.dailyAllowance(20_006, 15_000, 5))
        assertEquals(0L, LedgerMath.dailyAllowance(20_006, 25_000, 5))
        assertEquals(4_001L, LedgerMath.dailyAllowance(20_006, -500, 5))
    }

    private fun book(entries: List<Entry>) =
        BookData(Ledger(1, "日常账本"), accounts = listOf(wallet, bank), entries = entries)
}
