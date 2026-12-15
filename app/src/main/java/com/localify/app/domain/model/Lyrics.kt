package com.localify.app.domain.model

data class LyricLine(val timeMs: Long, val text: String, val words: List<WordTiming>? = null)

/** [isSynced] false = teks biasa tanpa timestamp (tidak ada auto-scroll/seek per baris). */
data class LyricsDocument(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val header: Map<String, String> = emptyMap(),
    val offsetMs: Long = 0L
) {
    val hasWordTiming: Boolean get() = lines.any { !it.words.isNullOrEmpty() }
}

/** Waktu satu kata. [endMs] hanya dipakai untuk kata terakhir di baris; akhir kata lain = awal kata berikutnya. */
data class WordTiming(val startMs: Long, val endMs: Long? = null, val text: String)
