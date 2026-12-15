package com.localify.app.domain.repository

import kotlinx.coroutines.flow.Flow

/** Bookmark posisi video. [name] kosong = tampilkan waktunya saja. */
data class VideoBookmark(val id: Long, val positionMs: Long, val name: String)

interface BookmarkRepository {
    /** Kunci media video (kunci kanonik, atau id bila belum ada). */
    suspend fun mediaKeyOf(videoId: String): String

    /** Terurut menurut posisi. */
    fun observe(mediaKey: String): Flow<List<VideoBookmark>>

    /** Menambah bookmark; false bila sudah ada bookmark dalam jarak 1 detik dari posisi itu. */
    suspend fun add(mediaKey: String, positionMs: Long): Boolean

    suspend fun rename(id: Long, name: String)
    suspend fun delete(id: Long)
}
