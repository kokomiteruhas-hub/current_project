package com.localify.app.domain.ai

/**
 * Saran berdasarkan RAM perangkat. Model small memakai sekitar 0,8 GB puncak (PHASE8_REPORT.md bagian 9); pada
 * perangkat ber-RAM kecil sistem bisa mematikan aplikasi. Hanya informasi, tidak memblokir apa pun.
 */
object RamAdvice {
    /**
     * Ambang pada RAM yang DILAPORKAN Android (ActivityManager.MemoryInfo.totalMem), 4 GiB sesuai keputusan pengguna.
     * Catatan: Android melaporkan sedikit di bawah nominal (ponsel 4 GB biasanya melapor sekitar 3,6 sampai 3,9 GiB),
     * jadi ponsel 4 GB nominal ikut mendapat peringatan.
     */
    const val LOW_RAM_BYTES = 4_294_967_296L   // 4 GiB

    fun smallModelWarning(spec: AiModelSpec, totalRamBytes: Long?): Boolean =
        spec.id == ModelCatalog.SMALL.id && totalRamBytes != null && totalRamBytes in 1 until LOW_RAM_BYTES
}
