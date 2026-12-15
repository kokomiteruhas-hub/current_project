package com.localify.app.domain.feed

/** Pengaturan Media Feed (Tahap F). Disimpan di app_settings (tanpa migrasi); bawaan = perilaku sebelum ada pengaturan. */
data class MediaFeedSettings(
    val enabled: Boolean = true,
    val previewEnabled: Boolean = true,
    val previewSeconds: Int = FramePreview.DEFAULT_SECONDS,
    val community: Boolean = true,
    val music: Boolean = true,
    val shorts: Boolean = true,
    val randomPhotos: Boolean = true,
    val avoidDuplicates: Boolean = true,
    val order: FeedOrder = FeedOrder.RANDOM,
    val showFileInfo: Boolean = true,
    val miniLayout: MiniPlayerLayout = MiniPlayerLayout.LEFT_TEXT,
    val previewFps: Int = FramePreview.DEFAULT_FPS,
    /** Refresh otomatis saat feed diakses lagi dan umurnya >= [FeedAutoRefresh.MIN_AGE_MS]. Tidak memengaruhi isi feed (tidak menyusun ulang). */
    val autoRefresh: Boolean = true
) {
    /** Bagian yang mengubah ISI feed (perlu menyusun ulang); sisanya hanya tampilan dan tidak menyusun ulang daftar. */
    val config: FeedConfig get() = FeedConfig(order = order, shorts = shorts, music = music, shortsMusic = music, avoidDuplicates = avoidDuplicates, community = community, randomPhotos = randomPhotos)

    companion object {
        val PREVIEW_OPTIONS = listOf(3, 5, 8, 10)

        private fun flag(v: String?, default: Boolean) = when (v) { "1" -> true; "0" -> false; else -> default }

        fun fromStored(
            enabled: String?, previewEnabled: String?, previewSeconds: String?, community: String?, music: String?, shorts: String?,
            randomPhotos: String?, avoidDuplicates: String?, order: String?, showFileInfo: String?, miniLayout: String?, previewFps: String? = null, autoRefresh: String? = null
        ) = MediaFeedSettings(
            enabled = flag(enabled, true), previewEnabled = flag(previewEnabled, true),
            previewSeconds = previewSeconds?.toIntOrNull()?.let(FramePreview::clampSeconds) ?: FramePreview.DEFAULT_SECONDS,
            previewFps = previewFps?.toIntOrNull()?.let(FramePreview::clampFps) ?: FramePreview.DEFAULT_FPS,
            community = flag(community, true), music = flag(music, true), shorts = flag(shorts, true),
            randomPhotos = flag(randomPhotos, true), avoidDuplicates = flag(avoidDuplicates, true),
            order = FeedOrder.entries.firstOrNull { it.name == order } ?: FeedOrder.RANDOM,
            showFileInfo = flag(showFileInfo, true), autoRefresh = flag(autoRefresh, true),
            miniLayout = MiniPlayerLayout.entries.firstOrNull { it.name == miniLayout } ?: MiniPlayerLayout.LEFT_TEXT
        )
    }
}
