package com.localify.app.playback

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioManager
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.IntentCompat
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.QueueDao
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.domain.bluetooth.AutoPlayGate
import com.localify.app.domain.bluetooth.BluetoothAudioRoute
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Setelan "Putar otomatis saat Bluetooth tersambung" (default MATI). Saat perangkat audio Bluetooth
 * tersambung dan setelan aktif, antrean terakhir diputar lewat event Play ke MediaSession yang sama
 * (jalur yang sama dengan widget/headset), sehingga tidak ada pemutar kedua.
 *
 * Syarat: setelan aktif, perangkat audio, bukan event ganda (gerbang 15 detik per perangkat, juga melewati
 * putus-sambung singkat), rute media Bluetooth sudah ada (ditunggu maks 6 dtk), tidak sedang panggilan,
 * tidak ada audio lain aktif, dan ada antrean tersimpan. Diagnosis: `adb logcat -s LocalifyBtAutoPlay`.
 * Android 12+ memberi izin sementara start foreground service saat menerima broadcast Bluetooth yang
 * membutuhkan BLUETOOTH_CONNECT; perilaku vendor tetap bisa berbeda (penghemat baterai agresif).
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AutoPlayEntryPoint {
    fun settingsDao(): SettingsDao
    fun queueDao(): QueueDao
}

class BluetoothAutoPlayReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != BluetoothDevice.ACTION_ACL_CONNECTED && action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
        val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        val address = device?.address
        if (action == BluetoothDevice.ACTION_ACL_DISCONNECTED) {
            // Jeda saat terputus ditangani ExoPlayer (setHandleAudioBecomingNoisy -> AUDIO_BECOMING_NOISY).
            // Gerbang anti-duplikat SENGAJA tidak direset agar koneksi flapping (< 15 dtk) tidak memutar ulang.
            Log.d(TAG, "ACL_DISCONNECTED $address")
            return
        }
        if (device == null || address == null) {
            Log.d(TAG, "ACL_CONNECTED tanpa perangkat: abaikan")
            return
        }
        if (!isAudioDevice(device)) {
            Log.d(TAG, "ACL_CONNECTED $address: bukan perangkat audio, abaikan")
            return
        }
        val appContext = context.applicationContext
        val entryPoint = EntryPointAccessors.fromApplication(appContext, AutoPlayEntryPoint::class.java)
        val settingsDao = entryPoint.settingsDao()
        val queueDao = entryPoint.queueDao()
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                if (settingsDao.get(SettingKeys.BT_AUTOPLAY) != "1") {
                    Log.d(TAG, "ACL_CONNECTED $address: setelan mati")
                    return@launch
                }
                if (!passGate(prefs, address)) {
                    Log.d(TAG, "ACL_CONNECTED $address: event ganda dalam ${AutoPlayGate.DEFAULT_WINDOW_MS} ms, abaikan")
                    return@launch
                }
                val audio = appContext.getSystemService(AudioManager::class.java) ?: return@launch
                if (!awaitBluetoothRoute(audio)) {
                    Log.d(TAG, "ACL_CONNECTED $address: rute media Bluetooth tidak siap dalam $ROUTE_TIMEOUT_MS ms, batal")
                    return@launch
                }
                val reason = blockReason(audio, queueDao)
                if (reason != null) {
                    Log.d(TAG, "ACL_CONNECTED $address: tidak memutar ($reason)")
                    return@launch
                }
                Log.d(TAG, "ACL_CONNECTED $address: kirim PLAY ke MediaSession")
                // Jalur yang sama dengan widget/headset: MediaButtonReceiver -> MusicService -> onPlaybackResumption.
                appContext.sendBroadcast(MediaKeys.intent(appContext, KeyEvent.KEYCODE_MEDIA_PLAY))
            } catch (e: Exception) {
                Log.w(TAG, "auto-play gagal", e)
            } finally {
                pending.finish()
            }
        }
    }

    /** Satu perangkat memicu beberapa ACL_CONNECTED hampir bersamaan; cek + catat secara atomik. */
    private fun passGate(prefs: SharedPreferences, address: String): Boolean = synchronized(GATE_LOCK) {
        val now = System.currentTimeMillis()
        val allowed = AutoPlayGate.shouldTrigger(address, now, prefs.getString(KEY_ADDRESS, null), prefs.getLong(KEY_TIME, 0L))
        if (allowed) prefs.edit().putString(KEY_ADDRESS, address).putLong(KEY_TIME, now).commit()
        allowed
    }

    /** ACL tersambung lebih dulu daripada profil A2DP/LE Audio: tunggu rute media Bluetooth benar-benar ada. */
    private suspend fun awaitBluetoothRoute(audio: AudioManager): Boolean {
        var waited = 0L
        while (waited <= ROUTE_TIMEOUT_MS) {
            val types = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }
            if (BluetoothAudioRoute.hasBluetoothMediaOutput(types)) {
                delay(ROUTE_SETTLE_MS) // beri waktu sistem memindahkan rute media
                return true
            }
            delay(ROUTE_POLL_MS)
            waited += ROUTE_POLL_MS
        }
        return false
    }

    private suspend fun blockReason(audio: AudioManager, queueDao: QueueDao): String? = when {
        audio.mode != AudioManager.MODE_NORMAL -> "sedang panggilan/dering"
        audio.isMusicActive -> "audio lain sedang aktif"
        queueDao.getAll().isEmpty() -> "tidak ada antrean tersimpan"
        else -> null
    }

    private fun isAudioDevice(device: BluetoothDevice): Boolean = try {
        // Kelas null (sebagian perangkat LE Audio): lanjut, keputusan akhir oleh pengecekan rute audio.
        val cls = device.bluetoothClass
        cls == null || cls.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO ||
            cls.hasService(BluetoothClass.Service.RENDER)
    } catch (e: SecurityException) {
        Log.d(TAG, "izin Bluetooth tidak ada/dicabut")
        false
    }

    private companion object {
        const val TAG = "LocalifyBtAutoPlay"
        const val PREFS = "localify_bt_autoplay"
        const val KEY_ADDRESS = "lastAddress"
        const val KEY_TIME = "lastTriggerMs"
        const val ROUTE_POLL_MS = 500L
        const val ROUTE_TIMEOUT_MS = 6_000L // total < 10 dtk (batas goAsync / jendela izin start service)
        const val ROUTE_SETTLE_MS = 500L
        val GATE_LOCK = Any()
    }
}
