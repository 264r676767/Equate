package com.llamacorp.equate

import android.content.Context
import android.util.AtomicFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.llamacorp.equate.core.Category
import com.llamacorp.equate.core.RegionRules
import com.llamacorp.equate.data.CountryService
import com.llamacorp.equate.data.LanguageController
import com.llamacorp.equate.data.MarketFeed
import com.llamacorp.equate.data.MarketRepository
import com.llamacorp.equate.data.Sync
import com.llamacorp.equate.data.readBounded
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Synthetic quotes for parser, clock and cache tests. Never modify the real market cache. */
@RunWith(AndroidJUnit4::class)
class NetworkDataTest {
    private val app get() = ApplicationProvider.getApplicationContext<EquateApp>()
    private val testPrefs by lazy { app.getSharedPreferences("regional-fixture", Context.MODE_PRIVATE) }
    private val cache by lazy { AtomicFile(File(app.cacheDir, "indicative-test.json")) }
    private val codes = Category.CURRENCY.units.map { it.symbol }.filterNot { it == "USD" }
    private var now = Instant.parse("2026-06-03T11:20:00Z").toEpochMilli()
    private var connected = true
    private val requests = AtomicInteger()
    private var response: () -> String = { fixture() }
    private fun main(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    private fun fixture(at: Long = now): String {
        fun map(price: (String) -> String) = codes.joinToString(",") { "\"$it\":" + price(it) }
        val stamp = Instant.ofEpochMilli(at)
        val time = stamp.minusSeconds(900)
        return """{"result":"success","base":"USD","timestamp":"$stamp","delayed_minutes":15,
            "market_session":"open","rates":{${map { if (it == "HKD") "7.1000000000000000001" else "2.5" }}},
            "stale":{${map { "false" }}},"sources":{${map { "\"live\"" }}},
            "effective_at":{${map { "\"$time\"" }}},"future_field":[] }"""
    }

    private fun repo() = MarketRepository(app, { connected }, { requests.incrementAndGet(); response() },
        cache, testPrefs, { now })

    @Before @After fun reset() {
        testPrefs.edit().clear().commit()
        cache.delete()
    }

    @Test fun countryValidationIgnoresIPAndRejectsExtraOrMalformedAnswers() {
        assertEquals("HK", CountryService.parse("""{"ip":"192.0.2.7","country":"HK","v":1}"""))
        listOf("""{"country":"ZZ"}""", """{"country":"US","country":"DE"}""",
            """{"country":"cn"}""", """{}""", """{"country":null}""", """{"country":"US"}[]""")
            .forEach { assertTrue(it, runCatching { CountryService.parse(it) }.isFailure) }
        assertEquals("abcd", ByteArrayInputStream("abcd".toByteArray()).readBounded(4))
        assertTrue(runCatching { ByteArrayInputStream(ByteArray(5)).readBounded(4) }.isFailure)
        assertTrue(runCatching { ByteArrayInputStream(byteArrayOf(-1)).readBounded(4) }.isFailure)
    }

    @Test fun nothingIsLookedUpUntilOptInAndFailuresKeepTheRegion() = runBlocking {
        var fail = false
        val controller = LanguageController(app, { connected }, {
            requests.incrementAndGet()
            if (fail) throw IOException("unavailable")
            "SE" // No language override, but a supported currency (SEK).
        }, testPrefs)
        main { controller.refresh(force = true) }
        assertEquals(0, requests.get())
        main { controller.select(RegionRules.IP) }
        val first = withTimeout(4000L) { controller.state.first { !it.checking } }
        assertEquals("SE", first.region)
        assertEquals("SEK", first.localCurrency)
        assertEquals(1, requests.get())
        assertTrue(testPrefs.all.keys.all { it in setOf("mode", "region", "resolved", "tag") })
        main { controller.refresh(changedNetwork = true) }
        assertEquals(1, requests.get())
        fail = true
        main { controller.refresh(force = true) }
        val saved = withTimeout(4000L) { controller.state.first { !it.checking } }
        assertTrue(saved.failed)
        assertEquals(first.region, saved.region)
        assertEquals(first.checkedAt, saved.checkedAt)
        assertEquals(first.region, LanguageController(app, prefs = testPrefs).state.value.region)
        connected = false
        main { controller.refresh(force = true); controller.select(RegionRules.SYSTEM) }
        assertEquals(2, requests.get())
        assertNull(controller.state.value.region)
        assertFalse(testPrefs.contains("region"))
    }

    @Test fun aLateIPResponseCantOverrideAUserChoice() {
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val returned = CountDownLatch(1)
        val controller = LanguageController(app, { true }, {
            started.countDown()
            finish.await(5, TimeUnit.SECONDS)
            returned.countDown()
            "JP"
        }, testPrefs)
        main { controller.select(RegionRules.IP) }
        assertTrue(started.await(5, TimeUnit.SECONDS))
        main { controller.select(RegionRules.SYSTEM) }
        finish.countDown()
        assertTrue(returned.await(5, TimeUnit.SECONDS))
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        assertEquals(RegionRules.SYSTEM, controller.state.value.mode)
        assertNull(controller.state.value.region)
        assertNull(testPrefs.getString("region", null))
    }

    @Test fun fullDecimalQuotesAndConcurrentFetchesUseOneAtomicFile() = runBlocking {
        val first = repo()
        val jobs = List(12) { async { first.refresh(force = true) } }
        assertTrue(jobs.awaitAll().all { it == Sync.READY })
        assertEquals(1, requests.get())
        val sheet = requireNotNull(first.state.value.sheet)
        assertEquals(29, sheet.points.size)
        assertEquals("7.1000000000000000001", sheet.points.getValue("HKD").value.toPlainString())
        assertEquals(15, sheet.delay)
        assertEquals(now, first.state.value.checkedAt)
        connected = false
        val cold = repo()
        assertEquals(Sync.OFFLINE, cold.refresh())
        assertEquals(sheet, cold.state.value.sheet)
        assertEquals(now, cold.state.value.checkedAt)
        assertEquals(1, requests.get())
    }

    @Test fun foregroundAndScheduledUpdatesRespectIndependentIntervals() = runBlocking {
        val market = repo()
        assertEquals(Sync.READY, market.refresh(background = true))
        now += 299_999
        assertEquals(Sync.READY, market.refresh())
        assertEquals(1, requests.get())
        now += 1
        assertEquals(Sync.READY, market.refresh())
        assertEquals(2, requests.get())
        now += 21_599_999
        assertEquals(Sync.READY, market.refresh(background = true))
        assertEquals(2, requests.get())
        now += 1
        assertEquals(Sync.READY, market.refresh(background = true))
        assertEquals(3, requests.get())
    }

    @Test fun manualRefreshMidCycleReschedulesOnlyTheRemainingTime() = runBlocking {
        val market = repo()
        assertEquals(Sync.READY, market.refresh())
        assertEquals(300_000L, market.nextForegroundCheckMs())
        now += 41_000L
        assertEquals(Sync.READY, market.refresh(force = true))
        now += 259_000L // Original timer fires; we have a cached copy that is still valid.
        assertEquals(Sync.READY, market.refresh())
        assertEquals(2, requests.get())
        assertEquals(41_000L, market.nextForegroundCheckMs())
        now += market.nextForegroundCheckMs()
        assertEquals(Sync.READY, market.refresh())
        assertEquals(3, requests.get())
        assertEquals(300_000L, market.nextForegroundCheckMs())
        connected = false
        assertEquals(Sync.OFFLINE, market.refresh())
        assertEquals(300_000L, market.nextForegroundCheckMs())
    }

    @Test fun badQuoteAndFailedTransportKeepTheLastVerifiedCopy() = runBlocking {
        val initial = fixture()
        val market = repo()
        assertEquals(Sync.READY, market.refresh())
        val original = market.state.value
        val failures = listOf<() -> String>(
            { throw IOException("timeout") },
            { fixture().replaceFirst("2.5", "0") },
            { fixture().replaceFirst("2.5", "1e99") },
            { fixture().replaceFirst("false", "null") },
            { fixture().replaceFirst("success", "error") },
            { fixture().replaceFirst("USD", "NZD") },
            { fixture().replaceFirst("HKD", "EUR") },
            { fixture().replaceFirst("CNY", "ZZZ") },
            { fixture(original.checkedAt - 1) },
            { fixture(now + 301000) },
            { fixture().dropLast(10) },
            { fixture() + "[]" }
        )
        for (fault in failures) {
            response = fault
            now += 10_000
            assertEquals(Sync.FAILED, market.refresh(force = true))
            assertEquals(original.sheet, market.state.value.sheet)
            assertEquals(original.checkedAt, market.state.value.checkedAt)
            assertEquals(initial, cache.baseFile.readText())
        }
        connected = false
        now += TimeUnit.DAYS.toMillis(11)
        val expired = repo()
        assertEquals(Sync.OFFLINE, expired.refresh())
        assertNull(expired.state.value.sheet)
        cache.baseFile.writeText("bad")
        connected = true
        response = { fixture() }
        assertEquals(Sync.READY, repo().refresh())
        assertEquals(fixture(), cache.baseFile.readText())
        assertEquals(29, MarketFeed.load(cache).points.size)
    }
}
