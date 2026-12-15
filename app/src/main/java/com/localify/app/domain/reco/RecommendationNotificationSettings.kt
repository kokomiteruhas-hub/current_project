package com.localify.app.domain.reco

/** Jenis media rekomendasi. Musik dan video selalu punya pool, riwayat, dan antrean putar sendiri-sendiri (tidak pernah digabung). */
enum class RecoKind(val id: String) {
    SONG("song"), VIDEO("video");

    companion object {
        fun fromId(id: String?): RecoKind? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Pengaturan notifikasi rekomendasi acak. Opt-in (master mati bawaan); lagu dan video menyala bawaan begitu master dinyalakan. Fitur hanya ada di Android 13 (API 33)
 * ke atas: di bawahnya tidak aktif, tanpa memengaruhi fitur lain. Interval dan batas harian tetap (bukan pengaturan pengguna).
 */
data class RecommendationNotificationSettings(
    val enabled: Boolean = false,
    val songs: Boolean = true,
    val videos: Boolean = true
) {
    fun supported(sdkInt: Int): Boolean = sdkInt >= MIN_SDK

    /** Notifikasi benar-benar boleh dijadwalkan dan dikirim: didukung, master hidup, dan sedikitnya satu jenis media dipilih. */
    fun isActive(sdkInt: Int): Boolean = supported(sdkInt) && enabled && (songs || videos)

    fun allows(kind: RecoKind): Boolean = when (kind) { RecoKind.SONG -> songs; RecoKind.VIDEO -> videos }

    /** Kandidat lagu untuk pemilih: null bila lagu dimatikan (pemilih lagu tidak boleh menghasilkan apa pun). */
    fun songCandidates(ids: Collection<String>): Collection<String>? = if (songs) ids else null

    /** Kandidat video untuk pemilih: null bila video dimatikan. */
    fun videoCandidates(ids: Collection<String>): Collection<String>? = if (videos) ids else null

    companion object {
        const val MIN_SDK = 33
        const val MAX_PER_DAY = 10

        /** Nilai tersimpan "1"/"0": master mati bila bukan "1"; lagu/video menyala kecuali "0". */
        fun fromStored(enabled: String?, songs: String?, videos: String?) =
            RecommendationNotificationSettings(enabled = enabled == "1", songs = songs != "0", videos = videos != "0")
    }
}

/** Tindakan penjadwalan WorkManager untuk satu pengaturan. Satu pekerjaan periodik unik: tidak pernah ada jadwal ganda. */
enum class ScheduleAction { ENQUEUE, KEEP, CANCEL, NONE }

object RecommendationSchedulePlan {
    /** Jadwal seharusnya ada hanya bila fitur benar-benar aktif (Android 13+, master hidup, sedikitnya satu jenis). */
    fun desired(settings: RecommendationNotificationSettings, sdkInt: Int): Boolean = settings.isActive(sdkInt)

    /** [scheduled] = pekerjaan periodik unik sudah ada. Nyala saat sudah terjadwal = KEEP (jadwal dan waktu tidak digeser, tanpa duplikat); mati = batalkan. */
    fun action(desired: Boolean, scheduled: Boolean): ScheduleAction = when {
        desired && !scheduled -> ScheduleAction.ENQUEUE
        desired -> ScheduleAction.KEEP
        scheduled -> ScheduleAction.CANCEL
        else -> ScheduleAction.NONE
    }
}
