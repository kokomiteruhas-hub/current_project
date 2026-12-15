package com.localify.app.data.scanner

import android.content.Context
import android.net.Uri
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.dao.VideoDao
import com.localify.app.data.local.entity.AppSetting
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import javax.inject.Inject
import javax.inject.Singleton

/** Sumber ukuran tampil trek video (setelah PAR dan rotasi); dipisah supaya logika koreksi dapat diuji tanpa MediaExtractor. */
interface VideoDimsSource {
    /** Null bila berkas tidak terbaca atau tanpa trek video. */
    fun read(uri: String): VideoTrackDims?
}

/** Implementasi produksi: [VideoTrackReader] (MediaExtractor). */
class MediaExtractorDimsSource @Inject constructor(@ApplicationContext private val context: Context) : VideoDimsSource {
    override fun read(uri: String): VideoTrackDims? = VideoTrackReader.read(context, Uri.parse(uri))
}

/** Hitungan hasil satu proses koreksi (untuk log). */
data class DimFixStats(
    val checked: Int = 0, val updated: Int = 0, val skipped: Int = 0, val unreadable: Int = 0, val gaveUp: Int = 0,
    /** Hanya diisi [VideoDimensionCorrector.runOnce]: true bila pass awal sudah selesai (sekarang atau sebelumnya). */
    val initialPassDone: Boolean = false
) {
    operator fun plus(o: DimFixStats) = DimFixStats(checked + o.checked, updated + o.updated, skipped + o.skipped, unreadable + o.unreadable, gaveUp + o.gaveUp, initialPassDone || o.initialPassDone)
}

/**
 * Koreksi width/height video yang tersimpan mentah dari MediaStore (video anamorfik/PAR != 1 dan video berotasi 90/270).
 * Hanya kolom width/height yang diperbarui, dan hanya bila hasilnya berbeda (VideoDao.updateDisplaySize); id, uri, judul,
 * thumbnail, riwayat, playlist, favorit, bookmark, isExcluded, dan isMissing tidak tersentuh.
 *
 * - [runOnce]: pass awal sekali, dapat dilanjutkan (kursor id per halaman). Mencakup baris excluded (berkas masih ada); baris
 *   hilang dilewati dan dikoreksi saat dipulihkan lewat [runFor]. Penanda selesai ditulis hanya setelah seluruh halaman berhasil.
 * - [runFor]: baris yang baru ditambahkan atau dipulihkan pemindaian.
 * - [retryPending]: berkas yang gagal dibaca dicoba lagi pada scan berikutnya, paling banyak [MAX_ATTEMPTS] kali, lalu dilepas.
 * Kegagalan DAO/penyimpanan melempar exception ke pemanggil; kursor tidak maju melewati halaman yang gagal.
 */
@Singleton
class VideoDimensionCorrector @Inject constructor(
    private val source: VideoDimsSource,
    private val videoDao: VideoDao,
    private val settings: SettingsDao
) {
    suspend fun runOnce(): DimFixStats {
        if (settings.get(SettingKeys.VIDEO_DIM_FIX_DONE) == "1") return DimFixStats(initialPassDone = true)
        val pending = loadPending()
        var cursor = settings.get(SettingKeys.VIDEO_DIM_FIX_CURSOR).orEmpty()
        var stats = DimFixStats()
        while (true) {
            currentCoroutineContext().ensureActive()
            val page = videoDao.getNonMissingRefsAfter(cursor, PAGE)
            if (page.isEmpty()) break
            for (ref in page) {
                currentCoroutineContext().ensureActive()
                stats += apply(ref.id, ref.uri, pending)
            }
            savePending(pending) // sebelum kursor: halaman yang gagal disimpan tidak melewati data
            cursor = page.last().id
            settings.put(AppSetting(SettingKeys.VIDEO_DIM_FIX_CURSOR, cursor))
            if (page.size < PAGE) break
        }
        settings.put(AppSetting(SettingKeys.VIDEO_DIM_FIX_DONE, "1"))
        return stats.copy(initialPassDone = true)
    }

    suspend fun runFor(ids: List<String>): DimFixStats {
        if (ids.isEmpty()) return DimFixStats()
        val pending = loadPending()
        var stats = DimFixStats()
        for (chunk in ids.chunked(PAGE)) {
            for (ref in videoDao.getRefsByIds(chunk)) {
                currentCoroutineContext().ensureActive()
                stats += apply(ref.id, ref.uri, pending)
            }
        }
        savePending(pending)
        return stats
    }

    suspend fun retryPending(): DimFixStats {
        val pending = loadPending()
        if (pending.isEmpty()) return DimFixStats()
        var stats = DimFixStats()
        val live = pending.keys.toList().chunked(PAGE).flatMap { videoDao.getRefsByIds(it) }.associateBy { it.id }
        for (id in pending.keys.toList()) {
            currentCoroutineContext().ensureActive()
            val ref = live[id]
            if (ref == null) { pending.remove(id); continue } // hilang/terhapus: dikoreksi saat dipulihkan (runFor)
            val attempts = pending.getValue(id)
            when (val r = correct(ref.id, ref.uri)) {
                Outcome.UPDATED, Outcome.SKIPPED -> { pending.remove(id); stats += tally(r) }
                Outcome.UNREADABLE ->
                    if (attempts + 1 >= MAX_ATTEMPTS) { pending.remove(id); stats += DimFixStats(checked = 1, gaveUp = 1) }
                    else { pending[id] = attempts + 1; stats += tally(r) }
            }
        }
        savePending(pending)
        return stats
    }

    private enum class Outcome { UPDATED, SKIPPED, UNREADABLE }

    private fun tally(o: Outcome) = DimFixStats(
        checked = 1, updated = if (o == Outcome.UPDATED) 1 else 0, skipped = if (o == Outcome.SKIPPED) 1 else 0, unreadable = if (o == Outcome.UNREADABLE) 1 else 0
    )

    /** Koreksi satu baris; kegagalan baca masuk daftar ulang (attempts 1) bila belum ada. */
    private suspend fun apply(id: String, uri: String, pending: MutableMap<String, Int>): DimFixStats {
        val o = correct(id, uri)
        if (o == Outcome.UNREADABLE) { if (pending.size < MAX_PENDING) pending.putIfAbsent(id, 1) } else pending.remove(id)
        return tally(o)
    }

    private suspend fun correct(id: String, uri: String): Outcome {
        val d = try { source.read(uri) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } ?: return Outcome.UNREADABLE
        return if (videoDao.updateDisplaySize(id, d.width, d.height) > 0) Outcome.UPDATED else Outcome.SKIPPED
    }

    private suspend fun loadPending(): MutableMap<String, Int> {
        val out = LinkedHashMap<String, Int>()
        settings.get(SettingKeys.VIDEO_DIM_FIX_RETRY)?.split(',')?.forEach { e ->
            val p = e.split(':')
            val n = p.getOrNull(1)?.toIntOrNull()
            if (p.size == 2 && p[0].isNotEmpty() && n != null) out[p[0]] = n
        }
        return out
    }

    private suspend fun savePending(pending: Map<String, Int>) {
        val v = pending.entries.joinToString(",") { "${it.key}:${it.value}" }
        if (v.isEmpty()) { if (settings.get(SettingKeys.VIDEO_DIM_FIX_RETRY) != null) settings.delete(SettingKeys.VIDEO_DIM_FIX_RETRY) }
        else if (settings.get(SettingKeys.VIDEO_DIM_FIX_RETRY) != v) settings.put(AppSetting(SettingKeys.VIDEO_DIM_FIX_RETRY, v))
    }

    companion object {
        private const val PAGE = 100
        /** Percobaan baca per baris (termasuk yang pertama) sebelum dilepas; satu percobaan per scan. */
        const val MAX_ATTEMPTS = 3
        private const val MAX_PENDING = 300
    }
}
