package com.localify.app.domain.video

/** Audio tambahan untuk satu video, dipilih pengguna dari penyimpanan. [uri] = URI dokumen (izin persisten), [name] = nama berkas untuk label. */
data class ExternalAudio(val uri: String, val name: String) {
    /** Satu nilai teks untuk disimpan di app_settings: baris pertama URI, baris kedua nama. */
    fun encode(): String = uri + "\n" + name.replace('\n', ' ')

    companion object {
        /** Kunci extras di MediaItem.RequestMetadata untuk jalur media. */
        const val EXTRA_URI = "ext_audio_uri"
        const val EXTRA_NAME = "ext_audio_name"

        fun decode(stored: String?): ExternalAudio? {
            if (stored.isNullOrBlank()) return null
            val parts = stored.split('\n', limit = 2)
            val uri = parts[0].trim()
            if (uri.isEmpty()) return null
            return ExternalAudio(uri, parts.getOrNull(1)?.trim().orEmpty().ifEmpty { "Audio eksternal" })
        }
    }
}
