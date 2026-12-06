package com.moremoney.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test fun amountsRemainExactToTheCent() {
        assertEquals(2350L, Money.evaluate("15.5 + 8"))
        assertEquals(30L, Money.evaluate("0.10 + .20"))
        assertEquals(725L, Money.evaluate("10.50 − 3.25"))
        assertEquals(-122L, Money.parse("-1.22"))
        assertEquals("-0.01", Money.format(-1))
        assertEquals("-92233720368547758.08", Money.format(Long.MIN_VALUE))
    }

    @Test fun multiplicationAndDivisionRespectPrecedenceAndRoundToCents() {
        assertEquals(1750L, Money.evaluate("12.5 + 2 × 2.5"))
        assertEquals(1L, Money.evaluate("0.01 ÷ 2"))
        assertEquals(-1L, Money.evaluate("-0.01 ÷ 2"))
        assertEquals(333L, Money.evaluate("10 / 3"))
        assertNull(Money.evaluate("12÷0"))
    }

    @Test fun invalidPartialAndOverflowInputCannotBeBooked() {
        for (input in listOf("1+", "1..2", "1.001", "9x2", "1 2", "--1", "+", "1e3", " ")) {
            assertNull(input, Money.evaluate(input))
        }
        assertEquals(Money.MAX_CENTS, Money.evaluate("9999999999.99"))
        assertNull(Money.evaluate("9999999999.99 + .01"))
        assertNull(Money.evaluate("9999999999.99 × 9999999999.99"))
    }
}
