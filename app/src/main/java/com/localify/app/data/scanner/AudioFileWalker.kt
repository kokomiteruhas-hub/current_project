package com.localify.app.data.scanner

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.localify.app.domain.scanner.DirectoryDecision
import com.localify.app.domain.scanner.DirectoryPolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import javax.inject.Inject

data class AudioFile(
    val uri: Uri,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val lastModified: Long,
    /** ID dokumen folder induk (untuk mencocokkan file .lrc sebaris). */
    val parentId: String
)

data class LrcFile(val uri: Uri, val parentId: String, val baseName: String, val lastModified: Long)

/** [skippedNoMedia]: jumlah folder (beserta subfoldernya) yang dilewati karena berisi `.nomedia`. */
data class WalkResult(
    val audio: List<AudioFile>,
    val lyrics: List<LrcFile>,
    val skippedNoMedia: Int = 0,
    /** File video yang terlihat (Phase 9.1); memakai tipe yang sama dengan [audio]. */
    val video: List<AudioFile> = emptyList()
)

/**
 * Menelusuri pohon SAF (rekursif, termasuk subfolder) tanpa membaca isi file audio.
 * Folder berisi `.nomedia` dilewati bersama seluruh subfoldernya, dan folder yang namanya diawali titik dilewati
 * (kecuali akar yang dipilih pengguna); lihat [DirectoryPolicy] (keputusan D4). Dengan [includeHidden] (saklar global) keduanya ikut dipindai.
 */
class AudioFileWalker @Inject constructor(@ApplicationContext private val context: Context) {

    private class Pending(val id: String, val name: String, val isRoot: Boolean)

    suspend fun walk(treeUri: Uri, includeHidden: Boolean = false): WalkResult {
        val resolver = context.contentResolver
        val audio = ArrayList<AudioFile>()
        val lyrics = ArrayList<LrcFile>()
        val video = ArrayList<AudioFile>()
        var skippedNoMedia = 0
        val pending = ArrayDeque<Pending>()
        // Pelindung siklus/duplikasi: satu ID dokumen hanya ditelusuri sekali (mis. tautan yang mengarah ke induk).
        val visited = HashSet<String>()
        pending.addLast(Pending(DocumentsContract.getTreeDocumentId(treeUri), "", isRoot = true))
        val projection = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED
        )
        while (pending.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val dir = pending.removeLast()
            if (!visited.add(dir.id)) continue
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dir.id)
            val cursor = resolver.query(childrenUri, projection, null, null, null) ?: continue
            // Daftar anak dikumpulkan dulu: keberadaan .nomedia menentukan apakah folder ini dipakai.
            val names = ArrayList<String>()
            val subDirs = ArrayList<Pending>()
            val audioHere = ArrayList<AudioFile>()
            val lyricsHere = ArrayList<LrcFile>()
            val videoHere = ArrayList<AudioFile>()
            cursor.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2)
                    names += name
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    if (mime == Document.MIME_TYPE_DIR) {
                        subDirs += Pending(id, name, isRoot = false)
                    } else if (isSupportedAudio(name, mime)) {
                        audioHere += AudioFile(docUri, name, mime, c.getLong(3), c.getLong(4), dir.id)
                    } else if (isSupportedVideo(name, mime)) {
                        videoHere += AudioFile(docUri, name, mime, c.getLong(3), c.getLong(4), dir.id)
                    } else if (fileExtension(name) == "lrc") {
                        lyricsHere += LrcFile(docUri, dir.id, titleFromFileName(name).lowercase(), c.getLong(4))
                    }
                }
            }
            when (DirectoryPolicy.decide(dir.isRoot, dir.name, names, includeHidden)) {
                DirectoryDecision.SKIP_NOMEDIA -> { skippedNoMedia++; continue }
                DirectoryDecision.SKIP_HIDDEN -> continue
                DirectoryDecision.SCAN -> Unit
            }
            audio += audioHere
            lyrics += lyricsHere
            video += videoHere
            for (sub in subDirs) if (DirectoryPolicy.shouldDescend(sub.name, includeHidden)) pending.addLast(sub)
        }
        return WalkResult(audio, lyrics, skippedNoMedia, video)
    }
}
