package com.localify.app.domain.ai

/** Lama catatan pekerjaan AI yang sudah final disimpan sebelum dibersihkan (FU-35). */
object AiJobRetention {
    const val RETENTION_DAYS = 30
    private const val DAY_MS = 86_400_000L

    /** Catatan final yang selesai sebelum nilai ini boleh dibersihkan. */
    fun cutoffMs(nowMs: Long): Long = nowMs - RETENTION_DAYS * DAY_MS
}
