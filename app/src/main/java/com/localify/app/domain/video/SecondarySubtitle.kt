package com.localify.app.domain.video

/**
 * Subtitle kedua (tampil bersama subtitle utama, mis. dua bahasa). Pilihan disimpan sebagai teks di pengaturan per video:
 * "id:<n>" = subtitle impor, "lyrics" = lirik lagu tertaut; tidak ada = mati. Murni (tanpa Android) agar bisa diuji di JVM.
 */
object SecondarySubtitle {
    const val LYRICS = "lyrics"

    /** Pilihan terurai: [subtitleId] untuk subtitle impor, atau [lyrics] true untuk lirik lagu tertaut. */
    data class Choice(val subtitleId: Long? = null, val lyrics: Boolean = false)

    fun settingKey(mediaKey: String): String = "video_sub2:$mediaKey"

    fun encodeImported(id: Long): String = "id:$id"

    fun decode(raw: String?): Choice? = when {
        raw == null -> null
        raw == LYRICS -> Choice(lyrics = true)
        raw.startsWith("id:") -> raw.removePrefix("id:").toLongOrNull()?.let { Choice(subtitleId = it) }
        else -> null
    }

    /** Pilihan kedua yang sama dengan yang utama tidak ditampilkan dua kali. */
    fun effective(choice: Choice?, primarySubtitleId: Long?, primaryIsLyrics: Boolean): Choice? = when {
        choice == null -> null
        choice.lyrics && primaryIsLyrics -> null
        choice.subtitleId != null && choice.subtitleId == primarySubtitleId -> null
        else -> choice
    }

    /** Baris yang tampil: subtitle kedua DI ATAS subtitle utama (utama tetap paling dekat dasar layar). */
    fun stack(primary: List<String>, secondary: List<String>): List<Pair<String, Boolean>> =
        secondary.map { it to true } + primary.map { it to false }
}
