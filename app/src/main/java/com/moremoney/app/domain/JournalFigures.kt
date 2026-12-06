package com.moremoney.app.domain

import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryType
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/** Positive net expense is spending. A negative net expense is money refunded. */
data class DayFigures(val income: Long, val netExpense: Long) {
    fun calendarIncome(english: Boolean = false): String? = if (income == 0L) null else "+" + compactYuan(income, english)
    fun calendarExpense(english: Boolean = false): String? = when {
        netExpense > 0 -> "−" + compactYuan(netExpense, english)
        netExpense < 0 -> (if (english) "R+" else "退+") + compactYuan(netExpense, english)
        else -> null
    }
}

fun Iterable<Entry>.dayFigures() = DayFigures(sumOf { it.incomeCents }, sumOf { it.netExpenseCents })

/** Formatting only. Totals and sorting always use the original integer cents. */
internal fun compactYuan(cents: Long, english: Boolean = false): String {
    val yuan = BigDecimal.valueOf(cents, 2).abs()
    val (shift, unit) = when {
        english && yuan >= BigDecimal("1000000000") -> 9 to "B"
        english && yuan >= BigDecimal("1000000") -> 6 to "M"
        english && yuan >= BigDecimal("1000") -> 3 to "k"
        yuan >= BigDecimal("100000000") -> 8 to "亿"
        yuan >= BigDecimal("10000") -> 4 to "w"
        yuan >= BigDecimal("1000") -> 3 to "k"
        else -> return yuan.stripTrailingZeros().toPlainString()
    }
    return yuan.movePointLeft(shift).setScale(1, RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString() + unit
}

internal fun progressPercent(part: Long, whole: Long): String = if (whole <= 0L) "—"
    else BigDecimal.valueOf(part).movePointRight(2).divide(BigDecimal.valueOf(whole), 0, RoundingMode.HALF_UP).toPlainString() + "%"

internal data class EntryAmountFilter(val type: EntryType?, val minimum: String, val maximum: String) {
    private val low = Money.parse(minimum)?.takeIf { it >= 0 }
    private val high = Money.parse(maximum)?.takeIf { it >= 0 }
    val invalidLow = minimum.isNotBlank() && low == null
    val invalidHigh = maximum.isNotBlank() && high == null || (low != null && high != null && high < low)
    fun matches(entry: Entry): Boolean {
        if (invalidLow || invalidHigh || (type != null && entry.type != type)) return false
        val magnitude = abs(entry.amountCents)
        return (low == null || magnitude >= low) && (high == null || magnitude <= high)
    }
}

internal data class RankedExpense(val original: Entry, val netCents: Long) {
    val wasRefunded get() = netCents < original.amountCents
}

/** Period selects original purchases. All refunds linked to those purchases count, including across months. */
internal fun topNetExpenses(periodEntries: List<Entry>, ledgerEntries: List<Entry>): List<RankedExpense> {
    val refunds = ledgerEntries.asSequence().filter { it.type == EntryType.REFUND && it.relatedTxId != null }
        .groupingBy { it.relatedTxId!! }.fold(0L) { total, refund -> total + refund.amountCents }
    return periodEntries.asSequence().filter { it.type == EntryType.EXPENSE }
        .map { RankedExpense(it, it.amountCents - refunds.getOrDefault(it.id, 0L)) }
        .filter { it.netCents > 0 }
        .sortedWith(compareByDescending<RankedExpense> { it.netCents }
            .thenByDescending { it.original.occurredAt }.thenByDescending { it.original.id })
        .take(10).toList()
}
