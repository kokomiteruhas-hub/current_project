package com.localify.app.domain.video

/**
 * Pengaturan seek video: [exact] = seek presisi (ke bingkai tepat, bukan keyframe terdekat; lebih lambat di video berinterval keyframe
 * panjang), [skipSeconds] = lompatan ketuk dua kali kiri/kanan.
 */
data class VideoSeekSettings(val exact: Boolean = false, val skipSeconds: Int = 10) {
    val skipMs: Long get() = skipSeconds * 1000L

    companion object {
        val SKIP_OPTIONS = listOf(5, 10, 15, 30)
        fun fromStored(exact: String?, skip: String?) = VideoSeekSettings(
            exact = exact == "1",
            skipSeconds = skip?.toIntOrNull()?.takeIf { it in SKIP_OPTIONS } ?: 10
        )
    }
}
