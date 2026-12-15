package com.llamacorp.equate

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.llamacorp.equate.data.RateFeed
import com.llamacorp.equate.data.RatesRepository
import com.llamacorp.equate.data.Sync
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/** Exercise Android AtomicFile and SharedPreferences without changing the app's live quotes. */
@RunWith(AndroidJUnit4::class)
class RatesRepositoryTest {
    private val app get() = ApplicationProvider.getApplicationContext<EquateApp>()
    private val directory by lazy { File(app.cacheDir, "repository-test") }
    private val file by lazy { File(directory, "rates-test.xml") }
    private val settings by lazy { app.getSharedPreferences("rates-test", Context.MODE_PRIVATE) }
    private val source by lazy { app.assets.open("ecb-daily.xml").bufferedReader().use { it.readText() } }
    private val count = AtomicInteger()
    private var connected = true
    private var response: () -> String = { source }
    private val feed = object : RateFeed {
        override fun online() = connected
        override fun download(): String {
            count.incrementAndGet()
            return response()
        }
    }
    private fun open() = RatesRepository(app, feed, file, settings)

    @Before fun setup() {
        cleanup()
        assertTrue(directory.mkdirs())
    }

    @After fun cleanup() {
        settings.edit().clear().commit()
        directory.deleteRecursively()
    }

    @Test fun concurrentRefreshesWriteOneVerifiedFileAndRespectTtl() = runBlocking {
        val first = open()
        val states = coroutineScope { List(10) { async { first.refresh(force = false) } }.awaitAll() }
        assertTrue(states.all { it == Sync.READY })
        assertEquals(1, count.get())
        assertEquals(source, file.readText())
        assertEquals(Sync.READY, open().refresh(force = false))
        assertEquals(1, count.get())
        assertEquals(Sync.READY, first.refresh(force = true))
        assertEquals(2, count.get())
    }

    @Test fun correctedQuoteSurvivesBadUpdatesProcessReloadAndLostNetwork() = runBlocking {
        val corrected = source.replace("8.4751", "8.4752")
        response = { corrected }
        val repo = open()
        assertEquals(Sync.READY, repo.refresh(force = true))
        val saved = requireNotNull(repo.state.value.book).latest
        assertEquals("8.4752", saved.perEuro.getValue("HKD").toPlainString())
        val failures = listOf<() -> String>(
            { throw IOException("interrupted transport") },
            { source.replace("2026-12-11", "2025-01-02") },
            { source.replace("HKD", "XOO") },
            { source.take(15) },
            { source.replace("1.0820", "0") }
        )
        for (bad in failures) {
            response = bad
            assertEquals(Sync.FAILED, repo.refresh(force = true))
            assertEquals(saved, repo.state.value.book?.latest)
            assertEquals(corrected, file.readText())
        }
        connected = false
        val next = open()
        assertEquals(Sync.OFFLINE, next.refresh(force = true))
        assertEquals(saved, next.state.value.book?.latest)
        assertEquals(1 + failures.size, count.get())
    }

    @Test fun corruptDiskCopyFallsBackOfflineAndRepairsImmediatelyOnline() = runBlocking {
        assertEquals(Sync.READY, open().refresh(force = true))
        file.writeText("<truncated>")
        connected = false
        val repo = open()
        assertEquals(Sync.OFFLINE, repo.refresh(force = false))
        assertEquals("8.4751", repo.state.value.book!!.latest.perEuro.getValue("HKD").toPlainString())
        connected = true
        assertEquals(Sync.READY, repo.refresh(force = false))
        assertEquals(2, count.get())
        assertEquals(source, file.readText())
    }
}
