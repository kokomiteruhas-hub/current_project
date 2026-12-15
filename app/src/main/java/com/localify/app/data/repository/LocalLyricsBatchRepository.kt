package com.localify.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.localify.app.data.local.dao.LyricsDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.domain.repository.BatchPlan
import com.localify.app.domain.repository.BatchResult
import com.localify.app.domain.repository.ImportResult
import com.localify.app.domain.repository.KnownDir
import com.localify.app.domain.repository.LyricsBatchRepository
import com.localify.app.domain.repository.LyricsRepository
import com.localify.app.domain.scanner.LrcBatchMatcher
import com.localify.app.domain.scanner.LrcEntry
import com.localify.app.domain.scanner.MatchSong
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class LocalLyricsBatchRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val songDao: SongDao,
    private val lyricsDao: LyricsDao,
    private val lyrics: LyricsRepository
) : LyricsBatchRepository {

    override suspend fun foldersNeedingAccess(): List<KnownDir> =
        songDao.getMediaStoreOnlyDirs().map { KnownDir(it.volumeName, it.relativePath, it.trackCount) }

    override suspend fun plan(uris: List<String>): BatchPlan = withContext(Dispatchers.IO) {
        val files = uris.map { LrcEntry(it, displayName(it)) }
        val songs = songDao.getMatchRows().map {
            MatchSong(it.id, LrcBatchMatcher.songBaseNameFromKey(it.canonicalKey).lowercase(), it.title)
        }
        val match = LrcBatchMatcher.match(files, songs)
        val has = match.matched.count { (_, songId) -> lyricsDao.get(songId) != null }
        BatchPlan(match, has, uris)
    }

    override suspend fun apply(plan: BatchPlan): BatchResult = withContext(Dispatchers.IO) {
        var imported = 0
        var skipped = 0
        var invalid = 0
        for ((entry, songId) in plan.match.matched) {
            if (lyricsDao.get(songId) != null) { skipped++; continue }
            when (lyrics.importWithRules(songId, entry.uri, confirmedOverwrite = false)) {
                ImportResult.IMPORTED -> imported++
                ImportResult.INVALID -> invalid++
                ImportResult.NEEDS_CONFIRMATION -> skipped++
            }
        }
        BatchResult(imported, skipped, invalid)
    }

    private fun displayName(uri: String): String = runCatching {
        context.contentResolver.query(Uri.parse(uri), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: Uri.parse(uri).lastPathSegment.orEmpty().substringAfterLast('/')
}
