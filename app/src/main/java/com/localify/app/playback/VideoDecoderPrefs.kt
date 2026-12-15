package com.localify.app.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.localify.app.domain.video.VideoDecoderChoice

/** Preferensi dekoder video ("Dekoder video: Software") yang dibaca pemilih codec di MusicService saat dekoder dibuat. Satu proses, jadi cukup satu objek. Terpisah dari [AudioDecoderPrefs]. */
object VideoDecoderPrefs {
    @Volatile var software = false

    /** true bila perangkat punya dekoder software untuk [mimeType]; kegagalan menanyakan daftar dianggap tidak tersedia. */
    @OptIn(UnstableApi::class)
    fun hasSoftwareDecoder(mimeType: String): Boolean =
        runCatching { MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, false, false) }
            .map { infos -> VideoDecoderChoice.hasSoftware(infos) { it.softwareOnly } }
            .getOrDefault(false)
}
