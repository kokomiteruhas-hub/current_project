package com.localify.app.data.scanner

import android.content.Context
import android.net.Uri
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.data.local.dao.VideoDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.scanner.Availability
import com.localify.app.domain.scanner.AvailabilityClassifier
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Validasi keberadaan fisik video yang tercatat (MediaStore dan SAF): membuka berkas lewat URI-nya dan menandai `isMissing` HANYA bila penyedia melaporkan
 * berkas tidak ditemukan (FileNotFoundException). Izin dicabut ([Availability.DENIED]) dan galat sementara ([Availability.TRANSIENT]) tidak menandai apa pun.
 * Berbasis anggaran dan kursor (id terakhir disimpan): tiap lintasan memeriksa halaman berikutnya, bukan seluruh perpustakaan; pemindaian manual memakai anggaran besar.
 * Entri yang baru dipulihkan oleh pindai MediaStore diperiksa lebih dulu (entri basi MediaStore tidak berkedip muncul lalu hilang).
 */
class VideoAvailabilitySweep @Inject constructor(
    @ApplicationContext private val context: Context,
    private val videoDao: VideoDao,
    private val songDao: SongDao,
    private val settingsDao: SettingsDao
) {
    suspend fun run(thorough: Boolean, priorityIds: Collection<String> = emptyList()): Int = sweep(
        thorough, priorityIds, KEY_CURSOR, videoDao::getRefsByIds, videoDao::getVisibleRefsAfter, videoDao::markMissing
    )

    /** Sama dengan [run] untuk lagu (kursor terpisah). */
    suspend fun runAudio(thorough: Boolean, priorityIds: Collection<String> = emptyList()): Int = sweep(
        thorough, priorityIds, KEY_CURSOR_AUDIO, songDao::getRefsByIds, songDao::getVisibleRefsAfter, songDao::markMissing
    )

    private suspend fun sweep(
        thorough: Boolean, priorityIds: Collection<String>, cursorKey: String,
        refsByIds: suspend (List<String>) -> List<com.localify.app.data.local.dao.VideoRef>,
        refsAfter: suspend (String, Int) -> List<com.localify.app.data.local.dao.VideoRef>,
        markMissing: suspend (List<String>) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        val maxChecks = if (thorough) THOROUGH_CHECKS else NORMAL_CHECKS
        val deadline = System.currentTimeMillis() + if (thorough) THOROUGH_MS else NORMAL_MS
        val missing = ArrayList<String>()
        var checked = 0
        suspend fun check(refs: List<com.localify.app.data.local.dao.VideoRef>) {
            for (r in refs) {
                currentCoroutineContext().ensureActive()
                if (System.currentTimeMillis() > deadline) return
                checked++
                if (probe(r.uri) == Availability.MISSING) missing += r.id
            }
        }
        priorityIds.chunked(PAGE).forEach { check(refsByIds(it)) }
        var cursor = settingsDao.get(cursorKey).orEmpty()
        var wrapped = false
        while (checked < maxChecks && System.currentTimeMillis() < deadline) {
            val page = refsAfter(cursor, minOf(PAGE, maxChecks - checked))
            if (page.isEmpty()) { if (wrapped || cursor.isEmpty()) break; cursor = ""; wrapped = true; continue }
            check(page)
            cursor = page.last().id
        }
        settingsDao.put(AppSetting(cursorKey, cursor))
        missing.chunked(500).forEach { markMissing(it) }
        missing.size
    }

    private fun probe(uri: String): Availability {
        var error: Throwable? = null
        try {
            val afd = context.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r") ?: return Availability.TRANSIENT
            afd.close()
        } catch (t: Throwable) {
            error = t
        }
        return AvailabilityClassifier.classify(error)
    }

    private companion object {
        const val KEY_CURSOR = "video_validate_cursor"
        const val KEY_CURSOR_AUDIO = "audio_validate_cursor"
        const val PAGE = 200
        const val NORMAL_CHECKS = 300
        const val NORMAL_MS = 1_500L
        const val THOROUGH_CHECKS = 5_000
        const val THOROUGH_MS = 10_000L
    }
}
