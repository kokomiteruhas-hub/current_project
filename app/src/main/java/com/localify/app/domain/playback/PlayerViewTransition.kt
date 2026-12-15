package com.localify.app.domain.playback

/** Jenis media yang sedang tampil di pemutar. */
enum class MediaKind { MUSIC, VIDEO }

/**
 * Aturan layar penuh saat jenis media berganti (model murni; tidak menyentuh pemutar, antrean, atau layanan).
 * Orientasi sendiri diatur terpisah oleh [OrientationPolicy].
 */
object PlayerViewTransition {
    /**
     * Fullscreen setelah pergantian: Video -> Video yang sudah fullscreen tetap fullscreen; Video -> Music tidak pernah fullscreen;
     * Music -> Video membuka fullscreen hanya bila Music sedang mewarisi lanskap ([inheritedLandscape]); selain itu tidak pernah dibuka otomatis.
     */
    fun fullscreenAfter(prevKind: MediaKind, prevFullscreen: Boolean, nextKind: MediaKind, inheritedLandscape: Boolean = false): Boolean =
        (prevKind == MediaKind.VIDEO && nextKind == MediaKind.VIDEO && prevFullscreen) ||
            (prevKind == MediaKind.MUSIC && nextKind == MediaKind.VIDEO && inheritedLandscape)
}
