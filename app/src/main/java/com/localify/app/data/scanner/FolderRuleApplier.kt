package com.localify.app.data.scanner

import androidx.room.withTransaction
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.dao.FolderRuleDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.data.local.entity.toRule
import com.localify.app.domain.scanner.ExclusionPlanner
import com.localify.app.domain.scanner.FolderRule
import com.localify.app.domain.scanner.LocatedSong
import javax.inject.Inject

/**
 * Menerapkan aturan folder ke lagu yang sudah ada: menandai atau melepas `isExcluded` dalam satu transaksi.
 * Tidak ada baris, playlist, favorit, riwayat, atau lirik yang dihapus (SCANNER_DESIGN 5.5).
 */
class FolderRuleApplier @Inject constructor(
    private val db: LocalifyDatabase,
    private val songDao: SongDao,
    private val videoDao: com.localify.app.data.local.dao.VideoDao,
    private val ruleDao: FolderRuleDao
) {
    suspend fun rules(): List<FolderRule> = ruleDao.getAll().map { it.toRule() }

    private suspend fun locations(): List<LocatedSong> =
        songDao.getLocations().map { LocatedSong(it.id, it.volumeName, it.relativePath, it.isExcluded) }

    /** Evaluasi ulang semua lagu terhadap aturan sekarang. Mengembalikan jumlah baris yang berubah. */
    suspend fun reevaluate(): Int {
        val rules = rules()
        val plan = ExclusionPlanner.plan(locations(), rules)
        val videoLocations = videoDao.getLocations().map { LocatedSong(it.id, it.volumeName, it.relativePath, it.isExcluded) }
        val videoPlan = ExclusionPlanner.plan(videoLocations, rules, com.localify.app.domain.scanner.MediaKind.VIDEO)
        val total = plan.toExclude.size + plan.toRestore.size + videoPlan.toExclude.size + videoPlan.toRestore.size
        if (total == 0) return 0
        db.withTransaction {
            plan.toExclude.chunked(CHUNK).forEach { songDao.setExcluded(it, true) }
            plan.toRestore.chunked(CHUNK).forEach { songDao.setExcluded(it, false) }
            videoPlan.toExclude.chunked(CHUNK).forEach { videoDao.setExcluded(it, true) }
            videoPlan.toRestore.chunked(CHUNK).forEach { videoDao.setExcluded(it, false) }
        }
        return total
    }

    /** Folder berisi audio/video (termasuk yang dikecualikan) untuk layar izin folder; volume dibakukan ("primary" atau id kartu SD), path asli (huruf asli). */
    suspend fun knownMediaDirs(): List<com.localify.app.domain.repository.KnownDir> {
        val merged = LinkedHashMap<String, com.localify.app.domain.repository.KnownDir>()
        for (d in songDao.getKnownDirs() + videoDao.getKnownDirs()) {
            val vol = com.localify.app.domain.scanner.CanonicalKey.normalizeVolume(d.volumeName) ?: continue
            val norm = com.localify.app.domain.scanner.CanonicalKey.normalizePath(d.relativePath) ?: continue
            val k = "$vol|$norm"
            val prev = merged[k]
            merged[k] = com.localify.app.domain.repository.KnownDir(vol, d.relativePath.trim('/'), (prev?.trackCount ?: 0) + d.trackCount)
        }
        return merged.values.toList()
    }

    /** Berapa lagu yang akan tersembunyi bila [rule] ditambahkan (pratinjau). */
    suspend fun preview(rule: FolderRule): Int = ExclusionPlanner.countAffected(locations(), rule)

    private companion object { const val CHUNK = 500 }
}
