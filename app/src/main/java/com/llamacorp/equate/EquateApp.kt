package com.llamacorp.equate

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import com.llamacorp.equate.data.LocalStore
import com.llamacorp.equate.data.LanguageController
import com.llamacorp.equate.data.MarketRepository
import kotlinx.coroutines.flow.MutableStateFlow
import com.llamacorp.equate.data.RatesRepository
import com.llamacorp.equate.data.RatesWorker
import com.llamacorp.equate.data.Sync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class EquateApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val rates by lazy { RatesRepository(this) }
    val store by lazy { LocalStore(this) }
    val language by lazy { LanguageController(this) }
    val market by lazy { MarketRepository(this) }
    val connection = MutableStateFlow<android.net.Network?>(null)

    override fun onCreate() {
        super.onCreate()
        language.restoreBeforeActivity()
        AppCompatDelegate.setDefaultNightMode(store.nightMode)
        DynamicColors.applyToActivitiesIfAvailable(
            this, DynamicColorsOptions.Builder().setPrecondition { _, _ -> store.dynamic }.build()
        )
        scope.launch { market.refresh(background = true) }
        scope.launch {
            val initial = rates.refresh(force = false)
            val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val work = WorkManager.getInstance(this@EquateApp)
            if (initial == Sync.OFFLINE || initial == Sync.FAILED) {
                // Catch up as soon as the device reconnects, even if the activity is no longer open.
                work.enqueueUniqueWork("ecb-catch-up", ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequestBuilder<RatesWorker>().setConstraints(connected).build())
            }
            val update = PeriodicWorkRequestBuilder<RatesWorker>(6, TimeUnit.HOURS)
                .setInitialDelay(6, TimeUnit.HOURS)
                .setConstraints(connected)
                .build()
            work.enqueueUniquePeriodicWork("ecb-reference", ExistingPeriodicWorkPolicy.UPDATE, update)
            rates.observeConnectivity { route ->
                if (route != connection.value) {
                    connection.value = route
                    scope.launch { market.refresh(background = true) }
                }
            }
        }
    }
}
