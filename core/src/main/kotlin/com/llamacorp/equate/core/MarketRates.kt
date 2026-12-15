package com.llamacorp.equate.core

import java.math.BigDecimal
import java.time.Duration
import java.time.Instant

data class RatePoint(val value: BigDecimal, val time: Instant, val stale: Boolean, val live: Boolean)

data class IndicativeQuote(
    val base: String,
    val target: String,
    val asOf: Instant,
    val old: Boolean,
    val intraday: Boolean,
    private val numerator: BigDecimal,
    private val denominator: BigDecimal
) {
    fun convert(amount: BigDecimal) = DecimalMath.checked(
        DecimalMath.divide(amount.multiply(numerator), denominator))
}

/** A single response is used for both legs, never a mixture of providers or snapshots. */
data class MarketRates(
    val at: Instant,
    val delay: Int,
    val open: Boolean,
    val points: Map<String, RatePoint>
) {
    init {
        require(delay in 0..1440 && points.isNotEmpty() && "USD" !in points)
        require(points.all { (symbol, point) ->
            Category.CURRENCY.contains(symbol) && point.value.signum() > 0 &&
                point.value.precision() <= 32 && point.value.scale() in -12..24 &&
                !point.time.isAfter(at.plusSeconds(300))
        })
    }

    fun quote(base: String, target: String, now: Instant): IndicativeQuote? {
        if (base == target) return null
        val usd = RatePoint(BigDecimal.ONE, at, false, true)
        val from = if (base == "USD") usd else points[base] ?: return null
        val to = if (target == "USD") usd else points[target] ?: return null
        val asOf = minOf(from.time, to.time)
        val age = Duration.between(asOf, now).toMinutes()
        val old = from.stale || to.stale || age < -5 || age > (delay + 90)
        return IndicativeQuote(base, target, asOf, old, from.live && to.live, to.value, from.value)
    }

    fun acceptable(now: Instant, previous: MarketRates?): Boolean =
        !at.isAfter(now.plusSeconds(300)) && !at.isBefore(now.minus(Duration.ofDays(10))) &&
            (previous == null || !at.isBefore(previous.at) &&
                previous.points.all { (code, prior) ->
                    val next = points[code]
                    next != null && !next.time.isBefore(prior.time)
                })
}

object CurrencyOrder {
    val defaults = listOf("CNY", "EUR", "HKD", "CAD", "JPY", "GBP", "USD")

    fun arrange(base: String, target: String, pins: List<String>, local: String?): List<String> =
        (listOf(target) + pins + listOfNotNull(local) + defaults + Category.CURRENCY.units.map { it.symbol })
            .filter { it != base && Category.CURRENCY.contains(it) }.distinct()
}
