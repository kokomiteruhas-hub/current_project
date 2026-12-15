package com.localify.app.data.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Process
import com.localify.app.domain.diagnostics.RamSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Pembacaan sesaat RAM dan arus baterai (tanpa izin khusus). Dipanggil hanya saat layar Diagnostik terbuka. */
@Singleton
class DiagnosticsSampler @Inject constructor(@ApplicationContext private val context: Context) {
    class PowerSample(val currentRaw: Long, val voltageMv: Int, val charging: Boolean)

    fun ram(): RamSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val pssKb = runCatching { am.getProcessMemoryInfo(intArrayOf(Process.myPid())).firstOrNull()?.totalPss ?: 0 }.getOrDefault(0)
        return RamSnapshot(info.totalMem, info.availMem, pssKb * 1024L)
    }

    fun power(): PowerSample {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val raw = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val intent: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return PowerSample(raw, voltage, charging)
    }
}
