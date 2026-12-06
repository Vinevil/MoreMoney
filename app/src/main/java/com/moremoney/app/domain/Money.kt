package com.moremoney.app.domain

object Money {
    const val MAX_CENTS = 999_999_999_999L
    private val amount = Regex("""[+-]?(?:[0-9]+(?:\.[0-9]{0,2})?|\.[0-9]{1,2})""")
    private val token = Regex("""(?:[0-9]+(?:\.[0-9]{0,2})?|\.[0-9]{1,2})|[+\-*/×÷−]""")

    fun parse(input: String): Long? {
        val value = input.trim().replace('−', '-')
        if (value.length > 24 || !amount.matches(value)) return null
        val unsigned = value.removePrefix("-").removePrefix("+")
        val whole = unsigned.substringBefore('.').ifEmpty { "0" }.toLongOrNull() ?: return null
        if (whole > MAX_CENTS / 100) return null
        val fraction = unsigned.substringAfter('.', "").padEnd(2, '0').toLong()
        val cents = whole * 100 + fraction
        return if (value.startsWith('-')) -cents else cents
    }

    /** Returns null for incomplete, invalid, out-of-range and division-by-zero expressions. */
    fun evaluate(input: String): Long? {
        if (input.length > 120) return null
        val tokens = token.findAll(input).toList()
        if (tokens.isEmpty()) return null
        var previousEnd = 0
        for (match in tokens) {
            if (input.substring(previousEnd, match.range.first).any { !it.isWhitespace() }) return null
            previousEnd = match.range.last + 1
        }
        if (input.substring(previousEnd).any { !it.isWhitespace() }) return null

        val leadingSign = tokens[0].value in listOf("-", "−", "+")
        var index = if (leadingSign) 1 else 0
        val first = tokens.getOrNull(index++)?.value ?: return null
        var term = parse(first) ?: return null
        if (leadingSign && tokens[0].value != "+") term = -term
        var total = 0L
        while (index < tokens.size) {
            val operator = tokens[index++].value
            val next = parse(tokens.getOrNull(index++)?.value ?: return null) ?: return null
            when (operator) {
                "+" -> { total += term; term = next }
                "-", "−" -> { total += term; term = -next }
                "*", "×" -> {
                    val product = try {
                        Math.multiplyExact(term, next)
                    } catch (_: ArithmeticException) {
                        return null
                    }
                    term = divideRounded(product, 100)
                }
                "/", "÷" -> {
                    if (next == 0L) return null
                    term = divideRounded(term * 100, next)
                }
                else -> return null
            }
            if (term !in -MAX_CENTS..MAX_CENTS || total !in -MAX_CENTS..MAX_CENTS) return null
        }
        return (total + term).takeIf { it in -MAX_CENTS..MAX_CENTS }
    }

    private fun divideRounded(numerator: Long, denominator: Long): Long {
        val quotient = numerator / denominator
        val remainder = kotlin.math.abs(numerator % denominator)
        val roundsAwayFromZero = remainder >= (denominator + 1) / 2
        return if (!roundsAwayFromZero) quotient else quotient + if (numerator < 0) -1 else 1
    }

    fun format(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val whole = kotlin.math.abs(cents / 100)
        val fraction = kotlin.math.abs(cents % 100).toString().padStart(2, '0')
        return "$sign$whole.$fraction"
    }
}

object LedgerMath {
    fun balanceDelta(actualCents: Long, recordedCents: Long): Long =
        Math.subtractExact(actualCents, recordedCents)

    fun availableRefund(originalCents: Long, refunds: Iterable<Long>): Long =
        refunds.fold(originalCents, Math::subtractExact)

    fun dailyAllowance(limitCents: Long, netSpendCents: Long, daysIncludingToday: Int): Long {
        require(daysIncludingToday > 0 && limitCents >= 0)
        val spentAgainstBudget = netSpendCents.coerceIn(0, limitCents)
        return (limitCents - spentAgainstBudget) / daysIncludingToday
    }
}
