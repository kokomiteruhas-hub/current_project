package com.localify.app.core.util

/** 125000 -> "2:05". Nilai negatif dianggap 0. */
fun formatDuration(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L)) / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
