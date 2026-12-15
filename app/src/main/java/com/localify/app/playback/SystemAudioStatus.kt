package com.localify.app.playback

import android.content.Context
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Status "Mono audio" (aksesibilitas) Android: UNKNOWN bila tidak dapat dibaca. */
enum class MonoAudioStatus { ON, OFF, UNKNOWN }

/**
 * Membaca pengaturan sistem yang memengaruhi suara tetapi bukan milik Localify. Hanya membaca; tidak memerlukan izin dan tidak pernah mengubah pengaturan
 * sistem. Kunci `master_mono` adalah pengaturan aksesibilitas "Mono audio" (Settings.System); bila perangkat tidak menyediakannya hasilnya UNKNOWN.
 */
@Singleton
class SystemAudioStatus @Inject constructor(@ApplicationContext private val context: Context) {
    fun monoAudio(): MonoAudioStatus = parseMono(runCatching { Settings.System.getInt(context.contentResolver, MASTER_MONO, -1) }.getOrDefault(-1))

    companion object {
        const val MASTER_MONO = "master_mono"
        fun parseMono(value: Int): MonoAudioStatus = when (value) { 1 -> MonoAudioStatus.ON; 0 -> MonoAudioStatus.OFF; else -> MonoAudioStatus.UNKNOWN }
    }
}
