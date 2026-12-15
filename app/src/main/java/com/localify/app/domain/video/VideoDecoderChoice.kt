package com.localify.app.domain.video

/**
 * Pilihan dekoder VIDEO (Otomatis atau Software). Murni, tanpa Android, supaya aturannya bisa dites di JVM.
 * Otomatis tidak mengubah apa pun (daftar dekoder bawaan sistem). Software hanya berlaku untuk mime video dan hanya menyisakan dekoder software;
 * bila perangkat tidak punya dekoder software untuk mime itu, daftar menjadi kosong sehingga pemutar melapor galat jelas, BUKAN diam-diam memakai hardware.
 */
object VideoDecoderChoice {
    /** Daftar dekoder yang boleh dipakai untuk [mimeType] pada mode [software]. */
    fun <T> pick(mimeType: String, software: Boolean, infos: List<T>, isSoftware: (T) -> Boolean): List<T> =
        if (software && mimeType.startsWith("video/")) infos.filter(isSoftware) else infos

    /** true bila ada setidaknya satu dekoder software di [infos]. */
    fun <T> hasSoftware(infos: List<T>, isSoftware: (T) -> Boolean): Boolean = infos.any(isSoftware)

    /** Pesan untuk pengguna saat Software diminta tetapi tidak tersedia untuk format video ini. */
    fun unavailableMessage(mimeType: String?): String =
        "Dekoder software untuk ${mimeType ?: "format video ini"} tidak tersedia di perangkat; tetap memakai Otomatis."

    /** Pesan galat pemutaran saat mode Software aktif dan dekoder gagal dibuat. */
    const val SOFTWARE_FAILED_MESSAGE = "Dekoder video software tidak tersedia atau gagal untuk format ini. Ubah ke Otomatis di menu ⋮."
}
