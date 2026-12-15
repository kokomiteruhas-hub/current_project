package com.localify.app.playback

import com.localify.app.domain.video.SeekReason

/**
 * Petunjuk satu-kali dari lapisan tampilan ke pemutar untuk seek BERIKUTNYA (satu proses dengan MusicService, seperti VideoDecoderPrefs).
 * Dikonsumsi dan dihapus oleh [FadingPlayer] tepat sebelum seek dijalankan.
 */
object SeekHints {
    @Volatile private var reason: SeekReason = SeekReason.NORMAL

    /** Pengaturan "Seek presisi" (ditulis MusicService); dibaca pratinjau bilah waktu agar bingkai saat jari diam = tempat mendarat. */
    @Volatile var userExact: Boolean = false

    fun set(r: SeekReason) { reason = r }

    fun take(): SeekReason { val r = reason; reason = SeekReason.NORMAL; return r }
}
