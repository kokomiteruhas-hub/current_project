package com.localify.app.domain.video

/**
 * Apakah item saat ini boleh di-seek. Pemutar melaporkan seek tidak tersedia bila berkas tidak punya indeks/durasi (mis. MP4 atau MKV tanpa tabel seek);
 * itu keterbatasan format, bukan galat dekoder. Selama item belum siap (menyiapkan/menyangga) hasilnya dianggap boleh agar UI tidak berkedip nonaktif.
 */
object SeekAvailability {
    fun canSeek(commandAvailable: Boolean, ready: Boolean): Boolean = commandAvailable || !ready

    const val UNSUPPORTED_MESSAGE = "Video ini tidak bisa di-seek (berkas tanpa indeks waktu)"
    const val AB_UNSUPPORTED_MESSAGE = "Ulang A-B tidak tersedia: video ini tidak bisa di-seek"
}
