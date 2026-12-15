package com.llamacorp.equate.data

import android.content.Context
import android.util.AtomicFile
import android.util.JsonReader
import android.util.JsonToken
import androidx.core.content.edit
import com.llamacorp.equate.core.Category
import com.llamacorp.equate.core.MarketRates
import com.llamacorp.equate.core.RatePoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.StringReader
import java.math.BigDecimal
import java.time.Instant
import java.util.concurrent.TimeUnit

data class MarketState(val sheet: MarketRates? = null, val sync: Sync = Sync.LOADING, val checkedAt: Long = 0L)

/** Only a complete, consistent response replaces the last good file. Never persist raw user input. */
internal object MarketFeed {
    private const val MAX = 48 * 1024
    private val codes = Category.CURRENCY.units.map { it.symbol }.filter { it != "USD" }
    private val url = "https://api.exchangerate.dev/v1/latest/USD?symbols=" + codes.joinToString(",")
    fun fetch() = downloadPublicData(url, "application/json", MAX)
    fun load(file: AtomicFile) = file.openRead().use { parse(it.readBounded(MAX)) }

    fun parse(input: String): MarketRates {
        require(input.length in 1..MAX)
        var ok = false
        var usd = false
        var time: Instant? = null
        var delay = 15
        var open = false
        val values = mutableMapOf<String, BigDecimal>()
        val times = mutableMapOf<String, Instant>()
        val stale = mutableMapOf<String, Boolean>()
        val sources = mutableMapOf<String, String>()
        // Android JsonReader.nextString preserves the original decimal token.
        JsonReader(StringReader(input)).use { json ->
            json.fields { key ->
                when (key) {
                    "result" -> ok = json.nextString() == "success"
                    "base" -> usd = json.nextString() == "USD"
                    "timestamp" -> time = Instant.parse(json.nextString())
                    "delayed_minutes" -> delay = json.nextInt()
                    "market_session" -> open = json.nextString() == "open"
                    "rates" -> json.fields { currency ->
                        val token = json.nextString()
                        require(token.length <= 42)
                        values[currency] = token.toBigDecimal()
                    }
                    "effective_at" -> json.fields { times[it] = Instant.parse(json.nextString()) }
                    "stale" -> json.fields { stale[it] = json.nextBoolean() }
                    "sources" -> json.fields { sources[it] = json.nextString() }
                    else -> json.skipValue()
                }
            }
            require(json.peek() == JsonToken.END_DOCUMENT)
        }
        require(ok && usd && values.keys.containsAll(codes))
        val points = codes.associateWith { code ->
            RatePoint(values.getValue(code), requireNotNull(times[code]), requireNotNull(stale[code]),
                requireNotNull(sources[code]) == "live")
        }
        return MarketRates(requireNotNull(time), delay, open, points)
    }
}

class MarketRepository(
    context: Context,
    private val online: () -> Boolean = context::hasInternet,
    private val fetch: () -> String = MarketFeed::fetch,
    private val cache: AtomicFile = AtomicFile(File(context.filesDir, "market-reference.json")),
    private val metadata: android.content.SharedPreferences = context.getSharedPreferences("market", Context.MODE_PRIVATE),
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val mutex = Mutex()
    private val mutable = MutableStateFlow(MarketState())
    val state = mutable.asStateFlow()
    private var lastRequest: Long? = null
    private var loaded = false
    private val foregroundPeriod = TimeUnit.MINUTES.toMillis(5)

    /** A manual refresh or a background download may shift the next deadline mid-cycle.
     * Recompute the remaining TTL after every check so a cache hit never skips a full period.
     */
    fun nextForegroundCheckMs(): Long {
        val saved = state.value
        if (saved.sync != Sync.READY || saved.sheet == null) return foregroundPeriod
        val age = clock() - saved.checkedAt
        if (age < 0L) return foregroundPeriod
        return (foregroundPeriod - age).coerceAtLeast(1_000L)
    }

    suspend fun refresh(force: Boolean = false, background: Boolean = false): Sync = withContext(Dispatchers.IO) {
        mutex.withLock {
            val now = clock()
            val instant = Instant.ofEpochMilli(now)
            if (!loaded) {
                val previous = runCatching { MarketFeed.load(cache) }.getOrNull()?.takeIf {
                    it.acceptable(instant, null)
                }
                val checked = if (previous != null) metadata.getLong("checked", 0L) else 0
                mutable.value = MarketState(previous, if (previous == null) Sync.LOADING else Sync.READY, checked)
                loaded = true
            }
            val saved = mutable.value
            if (!runCatching { online() }.getOrDefault(false)) {
                mutable.value = saved.copy(sync = Sync.OFFLINE)
                return@withLock Sync.OFFLINE
            }
            val ttl = if (background) TimeUnit.HOURS.toMillis(6) else foregroundPeriod
            if (!force && saved.sheet != null && now - saved.checkedAt in 0 until ttl) {
                mutable.value = saved.copy(sync = Sync.READY)
                return@withLock Sync.READY
            }
            // Bound repeated taps as well as the foreground and periodic checks racing each other.
            val last = lastRequest
            if (last != null && now - last in 0L until 7_000L && saved.sync != Sync.OFFLINE) {
                return@withLock saved.sync
            }
            lastRequest = now
            mutable.value = saved.copy(sync = Sync.UPDATING)
            try {
                val body = fetch()
                val next = MarketFeed.parse(body)
                val checkedAt = clock()
                require(next.acceptable(Instant.ofEpochMilli(checkedAt), saved.sheet))
                val stream = cache.startWrite()
                try {
                    stream.write(body.toByteArray(Charsets.UTF_8))
                    cache.finishWrite(stream)
                } catch (e: Exception) {
                    cache.failWrite(stream)
                    throw e
                }
                metadata.edit { putLong("checked", checkedAt) }
                mutable.value = MarketState(next, Sync.READY, checkedAt)
                Sync.READY
            } catch (e: CancellationException) {
                mutable.value = saved
                throw e
            } catch (_: Exception) {
                mutable.value = saved.copy(sync = Sync.FAILED)
                Sync.FAILED
            }
        }
    }
}
