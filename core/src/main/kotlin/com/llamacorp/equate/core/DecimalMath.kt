package com.llamacorp.equate.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** All quantities and rates enter as decimal strings. Rounding happens at division or presentation. */
object DecimalMath {
    const val MAX_POWER = 999
    const val MAX_DIGITS = 128
    const val MAX_LENGTH = 512
    private val precision = MathContext(MAX_DIGITS, RoundingMode.HALF_EVEN)

    fun divide(numerator: BigDecimal, denominator: BigDecimal): BigDecimal {
        if (denominator.signum() == 0) throw CalculationError(Problem.DIVISION_BY_ZERO)
        return numerator.divide(denominator, precision)
    }

    fun checked(number: BigDecimal): BigDecimal {
        if (number.signum() == 0) return BigDecimal.ZERO
        val clean = number.round(precision).stripTrailingZeros()
        val exponent = clean.precision() - clean.scale() - 1
        if (exponent !in -MAX_POWER..MAX_POWER) throw CalculationError(Problem.RANGE)
        return clean
    }

    /** Never serialize the abbreviated number back into a calculation. */
    fun display(number: BigDecimal, digits: Int = 12): String {
        if (number.signum() == 0) return "0"
        val clean = number.round(MathContext(digits, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        val exponent = clean.precision() - clean.scale() - 1
        return if (exponent < -4 || exponent >= 12) scientific(clean, exponent) else clean.toPlainString()
    }

    fun exact(number: BigDecimal): String {
        val value = number.stripTrailingZeros()
        // A leading zero still counts against the keypad's literal length. Even a 128-digit
        // fraction or a value at the exponent limit has to survive equals, swap and recall.
        val exponent = value.precision() - value.scale() - 1
        val digits = maxOf(value.precision(), value.scale() + 1, exponent + 1)
        return if (digits <= MAX_DIGITS && exponent >= -24) value.toPlainString()
        else scientific(value, exponent)
    }

    private fun scientific(value: BigDecimal, exponent: Int) =
        value.movePointLeft(exponent).stripTrailingZeros().toPlainString() + "e" + exponent
}

enum class Problem {
    DIVISION_BY_ZERO, INCOMPLETE, SYNTAX, RANGE, TOO_LONG, BELOW_ABSOLUTE_ZERO,
    NEGATIVE_FUEL, RATE_UNAVAILABLE
}

class CalculationError(val kind: Problem) : IllegalArgumentException(kind.name)
