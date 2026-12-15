package com.localify.app.data.storage

import android.content.Context
import com.localify.app.domain.storage.StorageUsage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Pembungkus Android untuk [StorageFiles]: semua kerja berkas di IO. */
@Singleton
class StorageRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val files get() = StorageFiles(context.cacheDir, context.filesDir, context.getDatabasePath("localify.db").parentFile)

    suspend fun measure(): StorageUsage = withContext(Dispatchers.IO) { files.measure() }
    suspend fun clearVideoThumbs(): Long = withContext(Dispatchers.IO) { files.clearVideoThumbs() }
    suspend fun clearOtherCache(): Long = withContext(Dispatchers.IO) { files.clearOtherCache(System.currentTimeMillis()) }
}
