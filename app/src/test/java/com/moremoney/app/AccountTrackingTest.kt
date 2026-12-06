package com.moremoney.app

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import com.moremoney.app.data.Account
import com.moremoney.app.data.AccountType
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryType
import com.moremoney.app.data.Ledger
import com.moremoney.app.ui.defaultAccountId
import com.moremoney.app.ui.visibleInJournal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountTrackingTest {
    @Test fun freshAndPreV02PreferencesDefaultToSimpleMode() {
        assertFalse(AppSettings().trackAccounts)
        assertFalse(emptyPreferences().readAccountTracking())
        assertFalse(preferencesOf(AppPreferences.ONBOARDED to true).readAccountTracking())
        assertTrue(preferencesOf(AppPreferences.TRACK_ACCOUNTS to true).readAccountTracking())
        assertFalse(preferencesOf(AppPreferences.TRACK_ACCOUNTS to false).readAccountTracking())
    }

    @Test fun simpleModePrefersNamedDefaultThenOldestAccount() {
        val wechat = Account(id = 3L, ledgerId = 1L, name = "微信零钱", type = AccountType.WECHAT)
        val cash = Account(id = 4L, ledgerId = 1L, name = "现金", type = AccountType.CASH)
        val default = Account(id = 8L, ledgerId = 1L, name = "日常账户", type = AccountType.CASH)
        val legacy = BookData(Ledger(1L, "日常账本"), accounts = listOf(cash, wechat))
        assertEquals(3L, legacy.defaultAccountId())
        assertEquals(8L, legacy.copy(accounts = legacy.accounts + default).defaultAccountId())
    }

    @Test fun simpleJournalFiltersInternalMovementWithoutMutatingRows() {
        val entries = EntryType.entries.mapIndexed { index, type ->
            Entry(id = index.toLong() + 1L, ledgerId = 1L, type = type, amountCents = 1250L, accountId = 3L)
        }
        assertEquals(setOf(EntryType.EXPENSE, EntryType.INCOME, EntryType.REFUND),
            entries.filter { it.visibleInJournal(false) }.map(Entry::type).toSet())
        assertEquals(entries, entries.filter { it.visibleInJournal(true) })
        assertTrue(entries.all { it.amountCents == 1250L && it.accountId == 3L })
    }
}
