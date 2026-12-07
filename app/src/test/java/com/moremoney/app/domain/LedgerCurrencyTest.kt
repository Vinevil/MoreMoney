package com.moremoney.app.domain

import com.moremoney.app.ui.moneyLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerCurrencyTest {
    @Test
    fun allPresetSymbolsFormatTheSameExactCents() {
        assertEquals(listOf("¥", "$", "€", "HK$", "£", "JP¥", "NT$", "S$", "A$", "C$", "₩"),
            LedgerCurrency.entries.map { it.symbol })
        for (currency in LedgerCurrency.entries) {
            assertEquals("${currency.symbol}123.45", moneyLabel(12_345, currency.symbol))
            assertEquals("−${currency.symbol}123.45", moneyLabel(-12_345, currency.symbol))
        }
    }

    @Test
    fun legacySymbolsAndExtremeCentsKeepTheirSignAndDigits() {
        assertEquals("¥0.00", moneyLabel(0))
        assertEquals("¥0.00", moneyLabel(0, " "))
        assertEquals("CHF0.01", moneyLabel(1, "CHF"))
        assertEquals("−€92233720368547758.08", moneyLabel(Long.MIN_VALUE, "€"))
    }
}
