package com.llamacorp.equate.core

import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant

class MarketRatesTest {
    private val now = Instant.parse("2026-04-15T09:00:00Z")
    private fun sheet(time: Instant = now, old: Boolean = false, live: Boolean = true) =
        MarketRates(time, 15, true, mapOf(
            "CNY" to RatePoint("6.40".toBigDecimal(), time.minusSeconds(900), false, live),
            "EUR" to RatePoint("0.8".toBigDecimal(), time.minusSeconds(960), old, true),
            "HKD" to RatePoint("7.90123456789123456789".toBigDecimal(), time.minusSeconds(901), false, true)
        ))

    @Test fun decimalCrossRatesUseOneSnapshotAndTheOlderOfTheTwoTimestamps() {
        fun value(from: String, to: String, amount: String): String =
            sheet().quote(from, to, now)!!.convert(amount.toBigDecimal()).toPlainString()
        assertEquals("8", value("EUR", "CNY", "1"))
        assertEquals("0.125", value("CNY", "EUR", "1"))
        assertEquals("1", value("CNY", "USD", "6.4"))
        assertEquals("0.790123456789123456789", value("USD", "HKD", "0.1"))
        assertEquals("0", value("EUR", "USD", "0"))
        val quote = requireNotNull(sheet().quote("EUR", "CNY", now))
        assertEquals(now.minusSeconds(960), quote.asOf)
        assertFalse(quote.old)
        assertTrue(quote.intraday)
        assertNull(sheet().quote("USD", "USD", now))
        assertNull(sheet().quote("CAD", "EUR", now))
    }

    @Test fun providerStalenessTimeAndDailyFallbackAffectEitherLeg() {
        assertTrue(sheet(old = true).quote("EUR", "CNY", now)!!.old)
        assertTrue(sheet(old = true).quote("CNY", "EUR", now)!!.old)
        assertTrue(sheet().quote("USD", "HKD", now.plusSeconds(7200))!!.old)
        assertFalse(sheet(live = false).quote("CNY", "USD", now)!!.intraday)
        assertTrue(sheet(live = false).quote("HKD", "USD", now)!!.intraday)
        assertTrue(sheet().quote("HKD", "USD", now.minusSeconds(7200))!!.old)
    }

    @Test fun badDatesMissingCodesAndRollbackCantOverwriteAValidSnapshot() {
        val valid = sheet()
        assertTrue(valid.acceptable(now, null))
        assertTrue(valid.acceptable(now, valid))
        assertTrue(sheet(now.plusSeconds(1)).acceptable(now, valid))
        assertFalse(sheet(now.minusSeconds(1)).acceptable(now, valid))
        assertFalse(sheet(now.plusSeconds(301)).acceptable(now, null))
        assertFalse(sheet(now.minusSeconds(864001)).acceptable(now, null))
        assertFalse(valid.copy(points = valid.points - "EUR").acceptable(now, valid))
        val older = valid.points.getValue("EUR").copy(time = now.minusSeconds(9999))
        assertFalse(valid.copy(points = valid.points + ("EUR" to older)).acceptable(now, valid))
        for (value in listOf("0", "-1", "1e99", "1e-99", "123456789012345678901234567890123")) {
            assertThrows(IllegalArgumentException::class.java) {
                valid.copy(points = mapOf("EUR" to older.copy(value = BigDecimal(value))))
            }
        }
        assertThrows(IllegalArgumentException::class.java) { valid.copy(delay = -1) }
        assertThrows(IllegalArgumentException::class.java) { valid.copy(points = mapOf("USD" to older)) }
        assertThrows(IllegalArgumentException::class.java) { valid.copy(points = mapOf("ZZZ" to older)) }
    }

    @Test fun favoritesAndRegionReorderTargetsWithoutDisplacingTheSelectedOne() {
        val codes = CurrencyOrder.arrange("EUR", "JPY", listOf("CAD", "CAD", "CHF", "EUR", "BAD"), "BRL")
        assertEquals(listOf("JPY", "CAD", "CHF", "BRL"), codes.take(4))
        assertEquals(29, codes.size)
        assertEquals(Category.CURRENCY.units.map { it.symbol }.toSet() - "EUR", codes.toSet())
    }
}
