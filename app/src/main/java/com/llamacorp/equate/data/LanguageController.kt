package com.llamacorp.equate.data

import android.content.Context
import android.os.Build
import android.net.Network
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.LocaleManagerCompat
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import com.llamacorp.equate.core.AppLanguage
import com.llamacorp.equate.core.RegionRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LanguageState(
    val mode: String,
    val region: String?,
    val checkedAt: Long,
    val checking: Boolean = false,
    val failed: Boolean = false
) {
    val localCurrency get() = region?.let(RegionRules::currency)
}

/** Only the foreground UI applies a locale. An in-flight lookup cannot override a manual choice. */
class LanguageController(
    private val app: Context,
    private val online: () -> Boolean = app::hasInternet,
    private val lookup: () -> String = CountryService::lookup,
    private val prefs: android.content.SharedPreferences = app.getSharedPreferences("display-language", Context.MODE_PRIVATE)
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutable = MutableStateFlow(LanguageState(
        prefs.getString("mode", RegionRules.SYSTEM) ?: RegionRules.SYSTEM,
        prefs.getString("region", null)?.takeIf(RegionRules::valid),
        prefs.getLong("resolved", 0L)
    ))
    val state = mutable.asStateFlow()
    private val current get() = mutable.value
    private var job: Job? = null
    private var attempt = 0L
    private var route: Network? = null

    fun networkAvailable(network: Network) {
        val changed = route != null && route != network
        route = network
        refresh(changedNetwork = changed)
    }

    fun restoreBeforeActivity() {
        if (Build.VERSION.SDK_INT < 33) {
            val tag = prefs.getString("tag", "").orEmpty()
            if (tag.isNotBlank()) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }
    }

    private fun currentTag(): String = AppCompatDelegate.getApplicationLocales().get(0)
        ?.let(AppLanguage::forLocale)?.tag.orEmpty()

    private fun match(country: String?): String {
        if (country == null) return ""
        val system = LocaleManagerCompat.getSystemLocales(app)
        return RegionRules.language(country, List(system.size()) { system[it]!! })
    }

    fun onForeground() {
        if (Build.VERSION.SDK_INT >= 33) {
            val actual = currentTag()
            if (actual != prefs.getString("tag", "").orEmpty()) {
                // Respect OS Settings and existing per-app choices made on 3.1.
                select(actual.ifBlank { RegionRules.SYSTEM })
                return
            }
        }
        if (current.mode == RegionRules.IP) {
            if (current.region != null) apply(match(current.region))
            refresh()
        }
    }

    fun select(mode: String) {
        require(mode == RegionRules.SYSTEM || mode == RegionRules.IP || AppLanguage.fromTag(mode) != null)
        job?.cancel()
        job = null
        if (mode == RegionRules.IP) {
            val next = current.copy(mode = mode, failed = false, checking = false)
            save(next)
            if (next.region == null) apply("")
            refresh(force = true)
        } else {
            save(LanguageState(mode, null, 0))
            apply(if (mode == RegionRules.SYSTEM) "" else mode)
        }
    }

    fun refresh(force: Boolean = false, changedNetwork: Boolean = false) {
        if (current.mode != RegionRules.IP || job?.isActive == true) return
        val now = System.currentTimeMillis()
        if (!force && !RegionRules.due(now, current.checkedAt, attempt, changedNetwork)) return
        if (!runCatching { online() }.getOrDefault(false)) {
            mutable.value = current.copy(checking = false, failed = true)
            return
        }
        attempt = now
        mutable.value = current.copy(checking = true, failed = false)
        job = scope.launch {
            try {
                val country = withContext(Dispatchers.IO) { lookup() }
                if (current.mode != RegionRules.IP) return@launch
                require(RegionRules.valid(country))
                save(LanguageState(RegionRules.IP, country, System.currentTimeMillis()))
                apply(match(country))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutable.value = current.copy(checking = false, failed = true)
            }
        }
    }

    private fun save(value: LanguageState) {
        prefs.edit {
            putString("mode", value.mode)
            putString("region", value.region)
            putLong("resolved", value.checkedAt)
        }
        mutable.value = value
    }

    private fun apply(tag: String) {
        if (prefs.getString("tag", "") != tag) prefs.edit { putString("tag", tag) }
        if (currentTag() != tag) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }
}
