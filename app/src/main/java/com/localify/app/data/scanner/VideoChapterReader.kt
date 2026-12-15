package com.localify.app.data.scanner

import android.content.Context
import android.net.Uri
import com.localify.app.domain.video.Chapter
import com.localify.app.domain.video.ChapterReader
import com.localify.app.domain.video.RandomAccessSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileInputStream
import javax.inject.Inject

/** Membaca bab video langsung dari berkas lewat deskriptor berkas (tanpa menyalin); kegagalan = daftar kosong. */
class VideoChapterReader @Inject constructor(@ApplicationContext private val context: Context) {
    fun read(uri: String): List<Chapter> = runCatching {
        context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { pfd ->
            FileInputStream(pfd.fileDescriptor).use { input ->
                val ch = input.channel
                ChapterReader.read(object : RandomAccessSource {
                    override val length: Long get() = ch.size()
                    override fun read(pos: Long, len: Int): ByteArray {
                        val buf = java.nio.ByteBuffer.allocate(len)
                        ch.position(pos)
                        var n = 0
                        while (buf.hasRemaining()) { val r = ch.read(buf); if (r <= 0) break; n += r }
                        return buf.array().copyOf(n)
                    }
                })
            }
        }.orEmpty()
    }.getOrDefault(emptyList())
}
