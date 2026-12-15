package com.localify.app.domain.reco

/**
 * Status tampil Localify untuk aturan notifikasi rekomendasi. [started] = Activity utama sedang started (terlihat); [pip] = sedang dalam Picture-in-Picture. Nilai awal `false`
 * (proses yang baru dibuat WorkManager tanpa Activity BUKAN foreground). PiP tidak dianggap foreground: Activity PiP hanya ter-pause, belum ter-stop, jadi `started` saja
 * keliru. Hanya satu Activity utama, jadi dua tanda ini cukup.
 */
object ForegroundGate {
    @Volatile var started: Boolean = false
    @Volatile var pip: Boolean = false

    fun isForeground(): Boolean = isForeground(started, pip)

    fun isForeground(started: Boolean, pip: Boolean): Boolean = started && !pip
}
