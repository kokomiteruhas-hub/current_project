package com.localify.app.playback

/** Preferensi dekoder audio video yang dibaca pemilih codec di MusicService saat dekoder dibuat ("Gunakan dekoder audio SW"). Satu proses, jadi cukup satu objek. */
object AudioDecoderPrefs {
    @Volatile var software = false
}
