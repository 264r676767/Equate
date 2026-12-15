package com.llamacorp.equate.core

import java.math.BigDecimal

enum class Basis { CURRENT, PURCHASING_POWER, ANNUAL_RATE }
enum class Side { FROM, TO }

data class Selection(
    val from: String,
    val to: String,
    val year: Int = 1975,
    val basis: Basis = Basis.CURRENT
) {
    val historical get() = basis != Basis.CURRENT
    fun label(symbol: String) = if (symbol == PAST) "USD ($year)" else symbol
    fun fromLabel() = label(from)
    fun toLabel() = label(to)
    fun swap() = copy(from = to, to = from)

    fun chooseYear(value: Int, method: Basis = Basis.PURCHASING_POWER): Selection {
        val other = when {
            from == PAST -> to
            to == PAST -> from
            else -> to
        }
        return if (method == Basis.CURRENT) {
            val target = if (other == "USD") "EUR" else other
            if (to == PAST) Selection(target, "USD", value) else Selection("USD", target, value)
        } else Selection(PAST, other, value, method)
    }

    /** The USD shortcut always means the selected vintage until "Current rates" is chosen. */
    fun shortcut(symbol: String): Selection {
        if (historical && symbol == "USD") return if (to == PAST) swap() else this
        if (symbol == from || symbol == to) return this
        return if (to == PAST) copy(from = symbol) else copy(to = symbol)
    }

    fun select(symbol: String, side: Side): Selection {
        if (side == Side.TO) return swap().select(symbol, Side.FROM).swap()
        if (symbol == from) return this
        if (symbol == to) return swap()
        val target = if (from == PAST) from else to
        return copy(from = symbol, to = target)
    }

    /** A freshly discovered source is measured against the previous source. */
    fun discover(symbol: String): Selection = when {
        from == symbol -> this
        to == symbol -> swap()
        to == PAST -> copy(from = symbol)
        else -> copy(from = symbol, to = from)
    }

    fun validFor(category: Category): Boolean {
        if (from == to || year !in 1913..2025) return false
        if (historical != (from == PAST || to == PAST)) return false
        if (basis == Basis.ANNUAL_RATE && year < 1960) return false
        if (historical && category != Category.CURRENCY) return false
        return listOf(from, to).all { it == PAST || category.contains(it) }
    }

    companion object {
        const val PAST = "USD@"
    }
}

object Conversion {
    fun convert(
        amount: BigDecimal,
        category: Category,
        units: Selection,
        rates: RateBook? = null
    ): BigDecimal {
        if (category == Category.CURRENCY) {
            val book = rates ?: throw CalculationError(Problem.RATE_UNAVAILABLE)
            return DecimalMath.checked(book.convert(amount, units))
        }
        val source = category.unit(units.from)
        val target = category.unit(units.to)
        if (category == Category.FUEL && amount.signum() < 0) throw CalculationError(Problem.NEGATIVE_FUEL)
        val shifted = amount.add(source.offset)
        if (category == Category.TEMPERATURE && shifted.signum() * source.numerator.signum() < 0) {
            throw CalculationError(Problem.BELOW_ABSOLUTE_ZERO)
        }

        // Cross-multiply before division to avoid introducing repeating intermediate factors.
        val n = if (source.reciprocal) source.numerator else shifted.multiply(source.numerator)
        val d = if (source.reciprocal) source.denominator.multiply(shifted) else source.denominator
        val result = when {
            target.reciprocal -> DecimalMath.divide(
                target.numerator.multiply(d), target.denominator.multiply(n)
            )
            else -> {
                val den = d.multiply(target.numerator)
                val num = n.multiply(target.denominator).subtract(target.offset.multiply(den))
                DecimalMath.divide(num, den)
            }
        }
        return DecimalMath.checked(result)
    }
}
