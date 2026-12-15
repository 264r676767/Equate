package com.llamacorp.equate.core

import java.math.BigDecimal

enum class Suggestion { REQUESTED, RECENT, LOCAL, SCALE, COMMON }

data class SmartOffer(
    val draft: Draft,
    val amount: BigDecimal,
    val result: BigDecimal,
    val reason: Suggestion
)

data class SmartResponse(
    val offers: List<SmartOffer> = emptyList(),
    val issue: SmartIssue? = null,
    val problem: Problem? = null,
    val mixed: Boolean = false
)

/** A local, deterministic query. No input text, rates or history are sent to any service. */
object SmartConverter {
    const val MAX_QUERY = SmartParser.MAX_QUERY
    private const val MAX_RESULTS = 4

    fun resolve(
        query: String,
        context: Draft,
        rates: RateBook?,
        recent: List<Draft> = emptyList(),
        localCurrency: String? = null,
        language: AppLanguage? = null
    ): SmartResponse = try {
        val request = SmartParser.parse(query, context, language)
        val amount = Expression.evaluate(request.expression)
        val targets = linkedMapOf<String, Suggestion>()
        fun offer(to: String, reason: Suggestion) {
            if (to != request.source && to !in targets) targets[to] = reason
        }
        request.target?.let { offer(it, Suggestion.REQUESTED) }
        recent.firstOrNull {
            val pair = it.selection
            it.category == request.category && pair.from == request.source &&
                pair.basis == request.basis && (!pair.historical || pair.year == request.year) &&
                pair.validFor(it.category)
        }?.let { offer(it.selection.to, Suggestion.RECENT) }
        if (request.category == Category.CURRENCY && localCurrency != null &&
            Category.CURRENCY.contains(localCurrency)) offer(localCurrency, Suggestion.LOCAL)
        fit(request, amount)?.let { offer(it, Suggestion.SCALE) }
        common.getValue(request.category).forEach { offer(it, Suggestion.COMMON) }
        request.category.units.forEach { offer(it.symbol, Suggestion.COMMON) }
        val offers = mutableListOf<SmartOffer>()
        var failure = Problem.RATE_UNAVAILABLE
        for ((to, reason) in targets) {
            val pair = Selection(request.source, to, request.year, request.basis)
            if (!pair.validFor(request.category)) continue
            val result = try {
                Conversion.convert(amount, request.category, pair, rates)
            } catch (e: CalculationError) {
                // Never substitute a different target when the user explicitly asks for a missing rate.
                if (reason == Suggestion.REQUESTED) throw e
                failure = e.kind
                continue
            }
            val draft = Draft(request.category, pair, request.expression, solved = true)
            offers += SmartOffer(draft, amount, result, reason)
            if (offers.size == MAX_RESULTS) break
        }
        if (offers.isEmpty()) throw CalculationError(failure)
        SmartResponse(offers, mixed = request.mixed)
    } catch (e: SmartFailure) {
        SmartResponse(issue = e.issue)
    } catch (e: CalculationError) {
        SmartResponse(problem = e.kind)
    } catch (_: IllegalArgumentException) {
        SmartResponse(issue = SmartIssue.UNKNOWN)
    } catch (_: ArithmeticException) {
        SmartResponse(problem = Problem.RANGE)
    }

    // Pick the largest common unit that leaves at least one whole unit. Keep IEC and SI separate.
    private fun fit(q: SmartRequest, amount: BigDecimal): String? {
        if (amount.signum() == 0) return null
        val family = when (q.category) {
            Category.LENGTH -> "km m cm mm µm nm pm fm"
            Category.WEIGHT -> "t kg g mg µg ng"
            Category.TIME -> "d h min s ms µs ns ps fs"
            Category.VOLUME -> "m³ L mL µL"
            Category.AREA -> "KM² M² CM² MM² µm²"
            Category.DATA -> if (q.source.endsWith("iB")) "PiB TiB GiB MiB KiB B" else "EB PB TB GB MB kB B"
            Category.ENERGY -> "GJ MJ kJ J"
            Category.POWER -> "GW MW kW W mW µW"
            Category.FREQUENCY -> "THz GHz MHz kHz Hz mHz µHz"
            Category.PRESSURE -> "GPa MPa kPa Pa"
            else -> return null
        }
        val source = q.category.unit(q.source)
        val numerator = amount.abs().multiply(source.numerator)
        return family.split(' ').firstOrNull {
            val target = q.category.unit(it)
            numerator.multiply(target.denominator) >= source.denominator.multiply(target.numerator)
        }
    }

    private val common = mapOf(
        Category.CURRENCY to "CNY USD EUR HKD CAD JPY GBP",
        Category.LENGTH to "m cm ft in km mi mm",
        Category.WEIGHT to "kg lb g 斤 oz",
        Category.AREA to "M² FT² ACRE 亩 HA",
        Category.TEMPERATURE to "°C °F K °R",
        Category.VOLUME to "L mL gal m³",
        Category.SPEED to "km/h mph m/s kn",
        Category.TIME to "h min s d",
        Category.FUEL to "L/100km mpg km/L L/km",
        Category.DATA to "GB MB GiB MiB B",
        Category.PRESSURE to "bar kPa psi atm",
        Category.ENERGY to "kJ kcal J kWh",
        Category.POWER to "kW W hp MW",
        Category.ANGLE to "° rad gon turn",
        Category.FREQUENCY to "Hz rpm kHz MHz",
        Category.COOKING to "mL cup tbsp tsp L"
    ).mapValues { it.value.split(' ') }
}
