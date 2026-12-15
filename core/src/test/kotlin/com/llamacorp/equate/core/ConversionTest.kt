package com.llamacorp.equate.core

import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class ConversionTest {
    private fun asset(name: String) = checkNotNull(javaClass.getResourceAsStream("/$name")).bufferedReader()
        .use { it.readText() }
    private val book by lazy { RateBook.read(::asset) }
    private fun convert(value: String, category: Category, from: String, to: String) =
        Conversion.convert(value.toBigDecimal(), category, Selection(from, to), book)
    private fun exact(expected: String, actual: BigDecimal) = assertEquals("$expected vs $actual",
        0, expected.toBigDecimal().compareTo(actual))
    private fun near(expected: String, actual: BigDecimal, tolerance: String = "1e-45") =
        assertTrue("$expected vs $actual", actual.subtract(expected.toBigDecimal()).abs() < tolerance.toBigDecimal())

    @Test fun areaAcceptanceChain() {
        val area = Draft(Category.AREA).shortcut(0).key("1").key("0").shortcut(3)
        assertEquals(Selection("IN²", "ACRE"), area.selection)
        val value = area.preview(book).result!!
        near("0.000001594225079073563922048770533619018467503315988164473", value)
        assertEquals("1.59422507907e-6", DecimalMath.display(value))
        exact("10", area.preview(book).source!!)
        exact("6272640", convert("1", Category.AREA, "ACRE", "IN²"))
    }

    @Test fun extendedUnitsAndSearch() {
        assertEquals("Nanometers", Category.LENGTH.search("").first().name)
        assertEquals("Grains", Category.WEIGHT.search("").first().name)
        listOf("nm", "纳米", "NanoMetres", "nnmtr").forEach {
            assertTrue(Category.LENGTH.search(it).any { m -> m.symbol == "nm" })
        }
        assertEquals("gr", Category.WEIGHT.search("格令").single().symbol)
        assertEquals("IN²", Category.AREA.search("in^2").first().symbol)
        assertTrue(Category.LENGTH.search("不存在").isEmpty())
        exact("0.000000001", convert("1", Category.LENGTH, "nm", "m"))
        exact("1000000000", convert("1", Category.LENGTH, "m", "nm"))
        exact("0.06479891", convert("1", Category.WEIGHT, "gr", "g"))
        exact("7000", convert("1", Category.WEIGHT, "lb", "gr"))
    }

    @Test fun historicalAcceptanceChainIsSticky() {
        val start = Draft().chooseYear(1975).shortcut(8)
        assertEquals("USD (1975)", start.selection.fromLabel())
        assertEquals("HKD", start.selection.toLabel())
        near("46.87208596396594493193796425454720365013158889293543", start.preview(book).result!!)
        val cad = start.shortcut(0).shortcut(0).shortcut(2)
        assertEquals("USD (1975)", cad.selection.fromLabel())
        assertEquals("CAD", cad.selection.toLabel())
        near("8.58564810450150829044382906499735447917597179943516", cad.preview(book).result!!)
        near("1", cad.swap(book).preview(book).result!!)
        assertEquals("USD", cad.chooseYear(1975, Basis.CURRENT).selection.fromLabel())
    }

    @Test fun independentAnnualRatesNeverStackInflation() {
        val d = Draft().chooseYear(1975, Basis.ANNUAL_RATE)
        exact("4.93516666658333", d.shortcut(8).preview(book).result!!)
        exact("1.01715926333333", d.shortcut(2).preview(book).result!!)
        assertEquals(Problem.RATE_UNAVAILABLE, d.preview(book).problem) // EUR did not exist
        assertEquals(Problem.RATE_UNAVAILABLE, d.chooseYear(1913, Basis.ANNUAL_RATE).shortcut(8).preview(book).problem)
        val adjusted = Selection(Selection.PAST, "USD", 1975, Basis.PURCHASING_POWER)
        near("5.98407063197026022304832713754646840148698884758364",
            book.convert(BigDecimal.ONE, adjusted))
        exact("1", book.convert(BigDecimal.ONE, adjusted.copy(year = 2025)))
    }

    @Test fun snapshotsHaveNoMissingRequiredCurrencyOrCpiYear() {
        assertEquals(113, book.cpi.size)
        exact("9.9", book.cpi.getValue(1913))
        exact("53.8", book.cpi.getValue(1975))
        exact("321.943", book.cpi.getValue(2025))
        assertEquals(66, book.annual.size)
        assertEquals(1615, book.annual.values.sumOf { it.size })
        assertEquals(30, book.latest.perEuro.size)
        assertEquals(LocalDate.parse("2026-12-11"), book.latest.date)
        assertEquals(book.latest.perEuro.keys, Category.CURRENCY.units.map { it.symbol }.toSet())
        for (year in 1913..2025) {
            val p = Selection(Selection.PAST, "HKD", year, Basis.PURCHASING_POWER)
            near("1", book.convert(book.convert(BigDecimal.ONE, p), p.swap()))
        }
    }

    @Test fun invalidOrOlderUpdatesCannotReplaceCache() {
        val xml = asset("ecb-daily.xml")
        listOf(xml.replace("HKD", "XXX"), xml.replace("HKD", "CAD"),
            xml.replace("1.0820", "-1"), xml.replace("1.0820", "0"),
            xml.replace("1.0820", "NaN"), xml.replace("2026-12-11", "2026-02-31"),
            "<!DOCTYPE x>$xml", "x".repeat(65537)).forEach { body ->
            assertTrue(runCatching { Snapshot.parse(body) }.isFailure)
        }
        val current = book.latest
        assertFalse(current.accepts(current.copy(date = current.date.minusDays(1)), current.date))
        assertFalse(current.accepts(current.copy(date = current.date.plusDays(2)), current.date))
        assertTrue(current.accepts(current.copy(date = current.date.plusDays(1)), current.date.plusDays(1)))
    }

    @Test fun temperaturesRespectAbsoluteZero() {
        exact("32", convert("0", Category.TEMPERATURE, "°C", "°F"))
        exact("-40", convert("-40", Category.TEMPERATURE, "°F", "°C"))
        exact("0", convert("-459.67", Category.TEMPERATURE, "°F", "K"))
        exact("0", convert("-273.15", Category.TEMPERATURE, "°C", "K"))
        assertEquals(Problem.BELOW_ABSOLUTE_ZERO, assertThrows(CalculationError::class.java) {
            convert("-273.15001", Category.TEMPERATURE, "°C", "K")
        }.kind)
        assertEquals(Problem.BELOW_ABSOLUTE_ZERO, assertThrows(CalculationError::class.java) {
            convert("-1", Category.TEMPERATURE, "K", "°F")
        }.kind)
    }

    @Test fun ratiosReciprocalsAndDataUnits() {
        exact("10", convert("10", Category.FUEL, "km/L", "L/100km"))
        near("7.840486111111", convert("30", Category.FUEL, "mpg", "L/100km"), "1e-11")
        assertEquals(Problem.DIVISION_BY_ZERO, assertThrows(CalculationError::class.java) {
            convert("0", Category.FUEL, "mpg", "L/100km")
        }.kind)
        assertEquals(Problem.NEGATIVE_FUEL, assertThrows(CalculationError::class.java) {
            convert("-1", Category.FUEL, "mpg", "km/L")
        }.kind)
        exact("1024", convert("1", Category.DATA, "GiB", "MiB"))
        exact("1000", convert("1", Category.DATA, "GB", "MB"))
        exact("8", convert("1", Category.DATA, "B", "bit"))
        exact("100", convert("360", Category.SPEED, "km/h", "m/s"))
        exact("16", convert("1", Category.COOKING, "cup", "tbsp"))
        exact("3785.411784", convert("1", Category.VOLUME, "gal", "mL"))
    }

    @Test fun everyUnitRoundTripsAgainstEveryPeer() {
        for (category in Category.entries) {
            val units = category.units
            assertTrue(units.size >= 10)
            assertEquals(units.size, units.map { it.symbol }.distinct().size)
            for (a in units) for (b in units) {
                val interim = convert("12.5", category, a.symbol, b.symbol)
                val back = convert(interim.toString(), category, b.symbol, a.symbol)
                near("12.5", back, "1e-65")
            }
        }
    }

    @Test fun extendedSelectionsNeverOverwritePinnedSlots() {
        for (c in Category.entries) {
            for (unit in c.units) {
                val draft = Draft(c, c.initial.discover(unit.symbol))
                val shortcuts = draft.shortcuts()
                assertEquals(9, shortcuts.distinct().size)
                assertTrue(shortcuts.containsAll(listOf(draft.selection.from, draft.selection.to)))
                if (c == Category.CURRENCY) {
                    assertEquals("USD", shortcuts[0])
                    assertEquals("CAD", shortcuts[2])
                    assertNull(shortcuts[5])
                    assertEquals("HKD", shortcuts[8])
                }
                if (c == Category.AREA) {
                    assertEquals("IN²", shortcuts[0])
                    assertEquals("ACRE", shortcuts[3])
                }
            }
        }
    }

    @Test fun changingEitherSidePreservesTheSelectedYearAndDirection() {
        val historical = Selection(Selection.PAST, "CAD", 1975, Basis.PURCHASING_POWER)
        for (method in listOf(Basis.PURCHASING_POWER, Basis.ANNUAL_RATE)) {
            val reference = historical.copy(basis = method)
            for (pair in listOf(reference, reference.swap())) for (unit in Category.CURRENCY.units) {
                val symbol = unit.symbol
                val choices = listOf(pair.shortcut(symbol), pair.select(symbol, Side.FROM),
                    pair.select(symbol, Side.TO), pair.discover(symbol))
                choices.forEach { updated ->
                    assertTrue(updated.toString(), updated.validFor(Category.CURRENCY))
                    assertEquals(method, updated.basis)
                    assertEquals(1975, updated.year)
                    assertEquals(updated, updated.swap().swap())
                    assertEquals(Selection.PAST, updated.shortcut("USD").from)
                }
            }
        }
        assertEquals(Selection("USD", "CAD"), historical.chooseYear(1975, Basis.CURRENT))
        assertFalse(historical.copy(basis = Basis.ANNUAL_RATE, year = 1913).validFor(Category.CURRENCY))
    }

    @Test fun missingAnnualObservationsAreExplicitAndNeverInferred() {
        val codes = Category.CURRENCY.units.map { it.symbol }
        for ((year, values) in book.annual) for (currency in codes) {
            val pair = Selection(Selection.PAST, currency, year, Basis.ANNUAL_RATE)
            if (currency in values) {
                exact(values.getValue(currency).toPlainString(), book.convert(BigDecimal.ONE, pair))
            } else {
                assertEquals(Problem.RATE_UNAVAILABLE, assertThrows(CalculationError::class.java) {
                    book.convert(BigDecimal.ONE, pair)
                }.kind)
            }
        }
    }
}
