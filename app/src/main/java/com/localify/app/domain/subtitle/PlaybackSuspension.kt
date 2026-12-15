package com.localify.app.domain.subtitle

/**
 * Aturan penangguhan playback selama AI Subtitle berjalan (murni, dites JVM).
 * - Pekerjaan yang dimulai/dilanjutkan OLEH PENGGUNA dan tidak charging menahan pemutaran (video dijeda dan tidak bisa diputar) selama pekerjaan RUNNING.
 * - Pekerjaan yang lanjut otomatis tidak pernah menjeda video yang sedang ditonton: ia menunggu (PAUSED/WAIT_PLAYBACK) sampai video dijeda atau charging.
 * - Charger yang dipasang di tengah proses hanya MENGIZINKAN putar; tidak ada pemutaran otomatis.
 */
object PlaybackSuspension {
    /** Pemutaran harus ditahan sekarang. */
    fun blocksPlayback(running: Boolean, userInitiated: Boolean, charging: Boolean): Boolean = running && userInitiated && !charging

    /** Pekerjaan otomatis harus menunggu di batas potongan karena ada pemutaran. */
    fun mustWaitForPlayback(userInitiated: Boolean, charging: Boolean, playbackActive: Boolean): Boolean = !userInitiated && !charging && playbackActive

    /**
     * Memulihkan pemutaran setelah blokir dilepas HANYA bila niat terakhir pengguna adalah memutar (tindakan jelas, bukan jeda oleh sistem), video yang sama masih
     * dimuat, dan aplikasi di latar depan.
     */
    fun shouldRestore(lastUserIntentPlay: Boolean, sameVideo: Boolean, foreground: Boolean): Boolean = lastUserIntentPlay && sameVideo && foreground
}

/** Teks alasan jeda/blokir/gagal untuk pengguna (notifikasi dan lembar). Kode tak dikenal ditampilkan apa adanya. */
object SubtitleReasons {
    fun text(code: String): String = when (code) {
        "NOT_CHARGING" -> "menunggu pengisi daya"
        "POWER_SAVE" -> "mode hemat daya aktif"
        "LOW_BATTERY" -> "baterai rendah"
        "TOO_HOT" -> "perangkat terlalu panas"
        "NOT_ENOUGH_SPACE" -> "ruang penyimpanan kurang"
        "ENGINE_BUSY" -> "mesin AI sedang sibuk"
        "LYRICS_PRIORITY" -> "AI Lirik sedang berjalan (diutamakan)"
        "WAIT_PLAYBACK" -> "menunggu video dijeda atau pengisi daya"
        "INTERRUPTED" -> "terhenti, akan dilanjutkan"
        "PERMISSION_REVOKED" -> "izin akses video dicabut"
        "FILE_MISSING" -> "berkas video hilang"
        "FILE_CHANGED" -> "berkas video berubah"
        "NO_AUDIO" -> "video tanpa trek audio"
        "CANNOT_OPEN" -> "video tidak bisa dibuka"
        "STUCK" -> "pekerjaan berulang kali macet"
        "ENGINE_UNAVAILABLE" -> "mesin AI tidak tersedia di perangkat ini"
        "MODEL_MISSING" -> "model AI belum terpasang"
        "RECOGNITION_FAILED" -> "pengenalan suara gagal"
        "AUDIO_UNREADABLE" -> "audio video tidak terbaca"
        "NO_SPEECH" -> "tidak ada ucapan yang terdeteksi"
        "IO_ERROR" -> "gagal menulis data pekerjaan"
        "RETRY" -> "akan dicoba lagi"
        "" -> ""
        else -> code
    }
}
