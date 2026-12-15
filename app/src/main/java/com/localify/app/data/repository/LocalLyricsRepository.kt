package com.localify.app.data.repository

import android.content.Context
import android.net.Uri
import com.localify.app.data.local.dao.LyricsDao
import com.localify.app.data.local.entity.Lyrics
import com.localify.app.data.scanner.readLrcText
import com.localify.app.domain.lyrics.LrcParser
import com.localify.app.domain.lyrics.LrcSerializer
import com.localify.app.domain.lyrics.LyricsOrigin
import com.localify.app.domain.model.LyricsDocument
import com.localify.app.domain.repository.LyricsRepository
import com.localify.app.domain.repository.ImportResult
import com.localify.app.domain.repository.AiLyricsMeta
import com.localify.app.domain.repository.WriteResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class LocalLyricsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lyricsDao: LyricsDao
) : LyricsRepository {

    override fun observe(songId: String): Flow<LyricsDocument?> =
        lyricsDao.observe(songId)
            .map { entity -> entity?.let { LrcParser.parse(it.lrcText) }?.takeIf { it.lines.isNotEmpty() } }
            .flowOn(Dispatchers.Default)

    override suspend fun importFromUri(songId: String, uri: String): Boolean =
        importWithRules(songId, uri, confirmedOverwrite = false) == ImportResult.IMPORTED

    override suspend fun importWithRules(
        songId: String,
        uri: String,
        confirmedOverwrite: Boolean
    ): ImportResult = withContext(Dispatchers.IO) {
        val text = readLrcText(context, Uri.parse(uri)) ?: return@withContext ImportResult.INVALID
        if (LrcParser.parse(text).lines.isEmpty()) return@withContext ImportResult.INVALID
        val existing = lyricsDao.get(songId)
        if (existing?.origin == "USER_EDITED" && !confirmedOverwrite) {
            return@withContext ImportResult.NEEDS_CONFIRMATION
        }
        val backup = existing
            ?.takeIf { it.origin == LyricsOrigin.AI_GENERATED || it.origin == "USER_EDITED" }
            ?.lrcText
        lyricsDao.upsert(
            Lyrics(
                songId = songId,
                lrcText = text,
                sourceUri = uri,
                origin = "MANUAL_IMPORT",
                createdAt = existing?.createdAt?.takeIf { it > 0 } ?: System.currentTimeMillis(),
                backupLrcText = backup ?: existing?.backupLrcText
            )
        )
        ImportResult.IMPORTED
    }
    override fun observeOrigin(songId: String): Flow<String?> =
        lyricsDao.observe(songId).map { it?.origin }

    override fun observeHasBackup(songId: String): Flow<Boolean> =
        lyricsDao.observe(songId).map { it?.backupLrcText != null }

    override suspend fun exportLrc(songId: String, uri: String): Boolean = withContext(Dispatchers.IO) {
        val text = lyricsDao.get(songId)?.lrcText ?: return@withContext false
        try {
            val out = context.contentResolver.openOutputStream(Uri.parse(uri), "wt") ?: return@withContext false
            out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            true
        } catch (e: java.io.IOException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    override suspend fun getLrcText(songId: String): String? = withContext(Dispatchers.IO) {
        lyricsDao.get(songId)?.lrcText
    }

    override suspend fun saveEdited(songId: String, lrcText: String): Boolean = withContext(Dispatchers.IO) {
        if (LrcParser.parse(lrcText).lines.isEmpty()) return@withContext false
        val existing = lyricsDao.get(songId)
        val base = existing?.let { if (it.origin == "USER_EDITED") it.baseOrigin else it.origin }
        lyricsDao.upsert(
            Lyrics(
                songId = songId,
                lrcText = lrcText,
                sourceUri = existing?.sourceUri,
                updatedAt = System.currentTimeMillis(),
                origin = "USER_EDITED",
                language = existing?.language,
                generator = existing?.generator,
                hasWordTiming = existing?.hasWordTiming ?: false,
                timingQuality = existing?.timingQuality,
                createdAt = existing?.createdAt?.takeIf { it > 0 } ?: System.currentTimeMillis(),
                backupLrcText = existing?.backupLrcText,
                baseOrigin = base
            )
        )
        true
    }

    override suspend fun saveAiGenerated(
        songId: String,
        document: LyricsDocument,
        meta: AiLyricsMeta,
        confirmedReplace: Boolean
    ): WriteResult = withContext(Dispatchers.IO) {
        if (document.lines.isEmpty()) return@withContext WriteResult.INVALID
        val existing = lyricsDao.get(songId)
        if (existing != null && existing.origin != LyricsOrigin.AI_GENERATED && !confirmedReplace) {
            return@withContext WriteResult.SKIPPED_PROTECTED
        }
        val now = System.currentTimeMillis()
        // Backup tertua: versi buatan manusia yang lebih lama tidak boleh hilang oleh penggantian AI berikutnya.
        val keepOldBackup = existing?.origin == LyricsOrigin.AI_GENERATED && existing.backupLrcText != null
        val backup = if (keepOldBackup) existing?.backupLrcText else existing?.lrcText
        val previousOrigin = if (keepOldBackup) existing?.baseOrigin else existing?.origin
        lyricsDao.upsert(
            Lyrics(
                songId = songId,
                lrcText = LrcSerializer.serialize(document),
                sourceUri = null,
                updatedAt = now,
                origin = LyricsOrigin.AI_GENERATED,
                language = meta.language,
                generator = meta.generator,
                hasWordTiming = document.hasWordTiming,
                timingQuality = if (document.hasWordTiming) meta.timingQuality else null,
                createdAt = existing?.createdAt?.takeIf { it > 0 } ?: now,
                backupLrcText = backup,
                baseOrigin = previousOrigin
            )
        )
        WriteResult.WRITTEN
    }

    override suspend fun undoReplace(songId: String): Boolean = withContext(Dispatchers.IO) {
        val existing = lyricsDao.get(songId) ?: return@withContext false
        val backup = existing.backupLrcText ?: return@withContext false
        if (LrcParser.parse(backup).lines.isEmpty()) return@withContext false
        val restoredOrigin = existing.baseOrigin ?: "FILE"
        val isAi = restoredOrigin == LyricsOrigin.AI_GENERATED
        lyricsDao.upsert(
            Lyrics(
                songId = songId,
                lrcText = backup,
                sourceUri = null,
                updatedAt = System.currentTimeMillis(),
                origin = restoredOrigin,
                language = if (isAi) existing.language else null,
                generator = if (isAi) existing.generator else null,
                hasWordTiming = LrcParser.parse(backup).hasWordTiming,
                timingQuality = null,
                createdAt = existing.createdAt.takeIf { it > 0 } ?: System.currentTimeMillis(),
                backupLrcText = existing.lrcText,
                baseOrigin = existing.origin
            )
        )
        true
    }
}
