package com.localify.app.domain.ai

/** Kondisi perangkat saat ini. Nilai yang tidak terbaca diberi null (aturan terkait dilewati). */
data class DeviceStatus(
    val batteryPercent: Int?,
    val isCharging: Boolean,
    val isPowerSaveMode: Boolean,
    /** Nilai PowerManager.THERMAL_STATUS_* (API 29+); null bila tidak tersedia. */
    val thermalStatus: Int?,
    val freeBytes: Long
)

data class ProtectionSettings(
    val chargingOnly: Boolean = false,
    val pauseOnThermal: Boolean = true
)

enum class BlockReason { NOT_CHARGING, POWER_SAVE, LOW_BATTERY, TOO_HOT, NOT_ENOUGH_SPACE }

sealed interface ProtectionDecision {
    data object Go : ProtectionDecision
    /** Sementara: pekerjaan kembali ke antrean dan dicoba lagi nanti. */
    data class Wait(val reason: BlockReason) : ProtectionDecision
    /** Tidak dikerjakan: pekerjaan ditandai gagal dengan alasan. */
    data class Refuse(val reason: BlockReason) : ProtectionDecision
}

/** Aturan "boleh jalan sekarang?" (desain bagian 7). Angka ambang adalah tebakan wajar, bukan hasil ukur. */
object ProtectionPolicy {
    const val LOW_BATTERY_PERCENT = 20
    /** Sama dengan PowerManager.THERMAL_STATUS_MODERATE. */
    const val THERMAL_MODERATE = 2
    const val DEFAULT_MIN_FREE_BYTES = 200L * 1024 * 1024

    fun evaluate(
        status: DeviceStatus,
        settings: ProtectionSettings = ProtectionSettings(),
        minFreeBytes: Long = DEFAULT_MIN_FREE_BYTES
    ): ProtectionDecision {
        if (status.freeBytes < minFreeBytes) return ProtectionDecision.Refuse(BlockReason.NOT_ENOUGH_SPACE)
        if (settings.chargingOnly && !status.isCharging) return ProtectionDecision.Wait(BlockReason.NOT_CHARGING)
        if (status.isPowerSaveMode) return ProtectionDecision.Wait(BlockReason.POWER_SAVE)
        val battery = status.batteryPercent
        if (battery != null && battery < LOW_BATTERY_PERCENT && !status.isCharging) {
            return ProtectionDecision.Wait(BlockReason.LOW_BATTERY)
        }
        val thermal = status.thermalStatus
        if (settings.pauseOnThermal && thermal != null && thermal >= THERMAL_MODERATE) {
            return ProtectionDecision.Wait(BlockReason.TOO_HOT)
        }
        return ProtectionDecision.Go
    }
}
