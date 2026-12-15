package com.llamacorp.equate.core

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.math.BigDecimal
import java.time.LocalDate
import javax.xml.parsers.SAXParserFactory

/** Reference prices are local currency units per EUR, as published. */
data class Snapshot(val date: LocalDate, val perEuro: Map<String, BigDecimal>) {
    fun accepts(candidate: Snapshot, today: LocalDate): Boolean =
        candidate.date >= date && candidate.date <= today.plusDays(1) &&
            candidate.perEuro.keys.containsAll(required)

    companion object {
        const val MAX_BYTES = 64 * 1024
        private val code = Regex("[A-Z]{3}")
        private val quote = Regex("[0-9]{1,9}([.][0-9]{1,15})?")
        private val required get() = Category.CURRENCY.units.map(Measure::symbol)

        fun parse(xml: String): Snapshot {
            // The ECB publishes a tiny UTF-8 document with no DOCTYPE, custom entities or DTD.
            require(xml.length in 1..MAX_BYTES && "<!" !in xml && '\u0000' !in xml)
            val values = mutableMapOf("EUR" to BigDecimal.ONE)
            var day: LocalDate? = null
            var inDay = false
            var depth = 0
            var dateDepth = -1
            val handler = object : DefaultHandler() {
                override fun resolveEntity(publicId: String?, systemId: String?): InputSource =
                    throw IllegalArgumentException("External reference")

                override fun startElement(uri: String, local: String, qName: String, a: Attributes) {
                    require(++depth <= 12)
                    if (local != "Cube") return
                    a.getValue("time")?.let {
                        require(day == null)
                        day = LocalDate.parse(it)
                        inDay = true
                        dateDepth = depth
                    }
                    val symbol = a.getValue("currency") ?: return
                    require(inDay && depth == dateDepth + 1 && symbol.matches(code) && symbol !in values)
                    val text = requireNotNull(a.getValue("rate"))
                    require(text.matches(quote))
                    values[symbol] = text.toBigDecimal().also { require(it.signum() > 0) }
                }

                override fun endElement(uri: String, local: String, qName: String) {
                    if (depth == dateDepth) inDay = false
                    depth--
                }
            }
            val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
            factory.newSAXParser().parse(InputSource(StringReader(xml)), handler)
            require(values.keys.containsAll(required))
            return Snapshot(requireNotNull(day), values.toMap())
        }
    }
}

data class RateBook(
    val latest: Snapshot,
    val cpi: Map<Int, BigDecimal>,
    val annual: Map<Int, Map<String, BigDecimal>>
) {
    val referenceYear = cpi.keys.max()
    private val referenceIndex = cpi.getValue(referenceYear)

    fun convert(amount: BigDecimal, pair: Selection): BigDecimal {
        fun code(symbol: String) = if (symbol == Selection.PAST) "USD" else symbol
        val prices = if (pair.basis == Basis.ANNUAL_RATE) annual[pair.year] ?: missing() else latest.perEuro
        var n = amount.multiply(prices[code(pair.to)] ?: missing())
        var d = prices[code(pair.from)] ?: missing()
        if (pair.basis == Basis.PURCHASING_POWER) {
            val index = cpi[pair.year] ?: missing()
            val historicalSource = pair.from == Selection.PAST
            n = n.multiply(if (historicalSource) referenceIndex else index)
            d = d.multiply(if (historicalSource) index else referenceIndex)
        }
        return DecimalMath.divide(n, d)
    }

    private fun missing(): Nothing = throw CalculationError(Problem.RATE_UNAVAILABLE)

    companion object {
        fun read(asset: (String) -> String): RateBook {
            val cpi = asset("cpi-us.csv").lineSequence().drop(1).filter { it.isNotBlank() }.associate {
                val (year, value) = it.split(',')
                year.toInt() to value.toBigDecimal().also { n -> require(n.signum() > 0) }
            }
            require(cpi.keys == (1913..2025).toSet())
            val rows = asset("wdi-usd.csv").lineSequence().filter { it.isNotBlank() }.iterator()
            val symbols = rows.next().split(',').drop(1)
            require(symbols.toSet() == Category.CURRENCY.units.map { it.symbol }.toSet())
            val annual = rows.asSequence().associate { row ->
                val fields = row.split(',')
                require(fields.size == symbols.size + 1)
                val values = buildMap {
                    symbols.forEachIndexed { i, currency ->
                        val quote = fields[i + 1]
                        if (quote.isNotEmpty()) {
                            put(currency, quote.toBigDecimal().also { require(it.signum() > 0) })
                        }
                    }
                }
                require(values["USD"] == BigDecimal.ONE)
                fields.first().toInt() to values
            }
            require(annual.keys == (1960..2025).toSet())
            return RateBook(Snapshot.parse(asset("ecb-daily.xml")), cpi, annual)
        }
    }
}
