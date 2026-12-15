package com.localify.app.data.ai

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import com.localify.app.domain.ai.DeviceStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Membaca kondisi perangkat saat ini. Nilai yang tidak terbaca ditandai tidak diketahui (tidak memblokir). */
@Singleton
class DeviceStatusReader @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun read(): DeviceStatus = withContext(Dispatchers.IO) { readNow() }

    fun readNow(): DeviceStatus {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else null
        val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val power = context.getSystemService(PowerManager::class.java)
        val thermal = if (Build.VERSION.SDK_INT >= 29) power?.currentThermalStatus else null
        val free = try {
            StatFs(context.noBackupFilesDir.path).availableBytes
        } catch (e: IllegalArgumentException) {
            Long.MAX_VALUE
        }
        return DeviceStatus(
            batteryPercent = percent,
            isCharging = plugged,
            isPowerSaveMode = power?.isPowerSaveMode ?: false,
            thermalStatus = thermal,
            freeBytes = free
        )
    }
}
