package com.localify.app.domain.bluetooth

/** Mencegah pemutaran berulang akibat event koneksi Bluetooth ganda (satu perangkat memicu banyak ACL/profil). */
object AutoPlayGate {
    const val DEFAULT_WINDOW_MS = 15_000L

    fun shouldTrigger(
        address: String,
        nowMs: Long,
        lastAddress: String?,
        lastTriggerMs: Long,
        windowMs: Long = DEFAULT_WINDOW_MS
    ): Boolean {
        if (address != lastAddress) return true
        val elapsed = nowMs - lastTriggerMs
        // elapsed < 0 = jam sistem diubah mundur: izinkan.
        return elapsed < 0 || elapsed >= windowMs
    }
}
