package com.llamacorp.equate.data

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.AtomicFile
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.llamacorp.equate.EquateApp
import com.llamacorp.equate.core.RateBook
import com.llamacorp.equate.core.Snapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

enum class Sync { LOADING, READY, UPDATING, OFFLINE, FAILED }

data class RatesState(val book: RateBook? = null, val sync: Sync = Sync.LOADING, val checkedAt: Long = 0L)

interface RateFeed {
    fun online(): Boolean
    fun download(): String
}

/** One application-scoped writer. Neither networking nor XML parsing touches the main thread. */
class RatesRepository(
    private val context: Context,
    private val feed: RateFeed = EcbFeed(context),
    file: File = File(context.filesDir, "reference-rates.xml"),
    private val metadata: SharedPreferences = context.getSharedPreferences("exchange", Context.MODE_PRIVATE)
) {
    private val cache = AtomicFile(file)
    private var verifiedCache = false
    private val mutex = Mutex()
    private val mutable = MutableStateFlow(RatesState())
    val state = mutable.asStateFlow()

    /** A usable HTTPS route can return before JobScheduler validates the default network. */
    suspend fun observeConnectivity(onRoute: (Network?) -> Unit = {}) {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        callbackFlow<Pair<Network, Boolean>?> {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                        trySend(network to caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                    }
                }
                override fun onLost(network: Network) {
                    trySend(null)
                }
            }
            try {
                cm.registerDefaultNetworkCallback(callback)
            } catch (_: RuntimeException) {
                // Periodic work and explicit refresh remain available if callbacks cannot be registered.
                close()
                return@callbackFlow
            }
            awaitClose { cm.unregisterNetworkCallback(callback) }
        }.distinctUntilChanged().collect { route ->
            onRoute(route?.first)
            if (route == null) mutex.withLock {
                if (!runCatching { feed.online() }.getOrDefault(false)) {
                    mutable.value = mutable.value.copy(sync = Sync.OFFLINE)
                }
            } else if (state.value.sync == Sync.OFFLINE || state.value.sync == Sync.FAILED) {
                refresh(force = false)
            }
        }
    }

    private fun load(): RateBook {
        val bundle = RateBook.read { name ->
            context.assets.open(name).bufferedReader().use { it.readText() }
        }
        val saved = runCatching {
            cache.openRead().use { Snapshot.parse(it.readBounded(Snapshot.MAX_BYTES)) }
        }.getOrNull()
        return if (saved != null && bundle.latest.accepts(saved, LocalDate.now(ZoneOffset.UTC))) {
            verifiedCache = true
            bundle.copy(latest = saved)
        } else bundle
    }

    suspend fun refresh(force: Boolean): Sync = withContext(Dispatchers.IO) {
        mutex.withLock {
            val book = mutable.value.book ?: runCatching { load() }.getOrElse {
                mutable.value = RatesState(sync = Sync.FAILED)
                return@withLock Sync.FAILED
            }
            val checked = if (verifiedCache) runCatching { metadata.getLong("checkedAt", 0L) }.getOrDefault(0L) else 0L
            val saved = RatesState(book, Sync.READY, checked)
            if (!runCatching { feed.online() }.getOrDefault(false)) {
                mutable.value = saved.copy(sync = Sync.OFFLINE)
                return@withLock Sync.OFFLINE
            }
            val age = System.currentTimeMillis() - checked
            if (!force && verifiedCache && cache.baseFile.exists() && age in 0 until TimeUnit.HOURS.toMillis(6)) {
                mutable.value = saved
                return@withLock Sync.READY
            }
            mutable.value = saved.copy(sync = Sync.UPDATING)
            try {
                val xml = feed.download()
                val candidate = Snapshot.parse(xml)
                require(book.latest.accepts(candidate, LocalDate.now(ZoneOffset.UTC)))
                val stream = cache.startWrite()
                try {
                    stream.write(xml.toByteArray(Charsets.UTF_8))
                    cache.finishWrite(stream)
                    verifiedCache = true
                } catch (failure: Exception) {
                    cache.failWrite(stream)
                    throw failure
                }
                val now = System.currentTimeMillis()
                metadata.edit { putLong("checkedAt", now) }
                mutable.value = RatesState(book.copy(latest = candidate), Sync.READY, now)
                Sync.READY
            } catch (cancelled: CancellationException) {
                mutable.value = saved
                throw cancelled
            } catch (_: Exception) {
                mutable.value = saved.copy(sync = Sync.FAILED)
                Sync.FAILED
            }
        }
    }

}

private class EcbFeed(private val context: Context) : RateFeed {
    override fun online() = context.hasInternet()
    override fun download() = downloadPublicData(
        "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml", "application/xml, text/xml", Snapshot.MAX_BYTES
    )
}

class RatesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = coroutineScope {
        val app = applicationContext as EquateApp
        val market = async { app.market.refresh(background = true) }
        val daily = app.rates.refresh(force = false)
        val indicative = market.await()
        when {
            daily == Sync.READY && indicative == Sync.READY -> Result.success()
            runAttemptCount < 3 -> Result.retry()
            else -> Result.failure()
        }
    }
}
