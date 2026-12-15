package com.localify.app.feature.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Status Battery Saver Android (PowerManager.isPowerSaveMode). Receiver didaftarkan hanya selagi ada yang mengumpulkan [state] dan dilepas
 * otomatis saat pengumpulan berhenti (awaitClose), jadi tidak ada kebocoran. Hanya membaca; tidak menyentuh pemutar atau visualizer.
 */
@Singleton
class BatterySaverMonitor @Inject constructor(@ApplicationContext private val context: Context) {
    private val power = context.getSystemService(PowerManager::class.java)

    fun current(): Boolean = power?.isPowerSaveMode ?: false

    val state: Flow<Boolean> = callbackFlow {
        trySend(current())
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) { trySend(current()) }
        }
        // Siaran sistem terlindungi: tidak perlu diekspor.
        context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        awaitClose { runCatching { context.unregisterReceiver(receiver) } }
    }.distinctUntilChanged()
}
