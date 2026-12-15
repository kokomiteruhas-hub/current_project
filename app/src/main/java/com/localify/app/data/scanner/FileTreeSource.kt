package com.localify.app.data.scanner

import android.net.Uri
import android.webkit.MimeTypeMap
import com.localify.app.domain.scanner.CanonicalKey
import com.localify.app.domain.scanner.DirectoryPolicy
import com.localify.app.domain.scanner.FileScanPolicy
import com.localify.app.domain.scanner.FolderRule
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import javax.inject.Inject

/**
 * Penelusuran pohon folder lewat jalur file (`java.io.File`) untuk folder yang dipilih dengan penjelajah berkas Localify. Memerlukan izin
 * "Akses semua berkas"; PEMANGGIL memeriksanya (tanpa izin tidak boleh ada yang ditandai hilang). Mengembalikan [WalkResult] yang sama dengan
 * [AudioFileWalker], sehingga sink, deduplikasi, dan penandaan isMissing yang ada dipakai apa adanya. URI berkas = `file:///jalur/penuh`.
 * Folder khusus (bertitik / ber-.nomedia) opt-in lewat [FileScanPolicy].
 */
class FileTreeSource @Inject constructor() : MediaSource {

    /** Tanpa aturan: sama dengan SAF dengan saklar (folder khusus tidak pernah dipindai karena tidak ada aturan izin eksplisit). */
    override suspend fun enumerate(root: Uri, includeHidden: Boolean): WalkResult = enumerate(root, includeHidden, emptyList())

    private class Pending(val dir: File, val isRoot: Boolean, val special: String?)

    suspend fun enumerate(root: Uri, includeHidden: Boolean, rules: Collection<FolderRule>): WalkResult {
        val rootFile = File(root.path ?: throw IOException("URI folder tidak valid"))
        if (!rootFile.isDirectory) throw IOException("Folder tidak ditemukan: ${rootFile.path}")
        val (volume, rootRel) = CanonicalKey.folderFromFileUri(Uri.fromFile(rootFile).toString()) ?: throw IOException("Folder di luar penyimpanan bersama: ${rootFile.path}")
        val audio = ArrayList<AudioFile>(); val video = ArrayList<AudioFile>(); val lyrics = ArrayList<LrcFile>()
        var skippedNoMedia = 0
        val visited = HashSet<String>()
        val pending = ArrayDeque<Pending>()
        pending.addLast(Pending(rootFile, true, null))
        val relOf = { f: File -> CanonicalKey.folderFromFileUri(Uri.fromFile(f).toString())?.second ?: rootRel }
        while (pending.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val cur = pending.removeLast()
            val dir = cur.dir
            // Pelindung siklus (tautan simbolik): jalur kanonik ditelusuri sekali.
            if (!visited.add(runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath))) continue
            if (isForbidden(dir)) continue
            val children = dir.listFiles()
            if (children == null) {
                if (cur.isRoot) throw IOException("Folder tidak dapat dibaca: ${dir.path}") // akar gagal dibaca: JANGAN menandai apa pun hilang
                continue // subfolder tak terbaca (izin/FUSE): dilewati
            }
            val names = children.map { it.name }
            val rel = relOf(dir)
            val decision = FileScanPolicy.decide(
                cur.isRoot, dir.name, DirectoryPolicy.hasNoMedia(names), includeHidden, volume, rel, cur.special, rules
            )
            if (!decision.descend) { if (DirectoryPolicy.hasNoMedia(names)) skippedNoMedia++; continue }
            for (child in children) {
                if (child.isDirectory) { pending.addLast(Pending(child, false, decision.specialPrefix)); continue }
                if (!decision.indexHere || !child.isFile) continue
                val name = child.name
                val uri = Uri.fromFile(child)
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileExtension(name))
                when {
                    isSupportedAudio(name, mime) -> audio += AudioFile(uri, name, mime, child.length(), child.lastModified(), dir.absolutePath)
                    isSupportedVideo(name, mime) -> video += AudioFile(uri, name, mime, child.length(), child.lastModified(), dir.absolutePath)
                    fileExtension(name) == "lrc" -> lyrics += LrcFile(uri, dir.absolutePath, titleFromFileName(name).lowercase(), child.lastModified())
                }
            }
        }
        return WalkResult(audio, lyrics, skippedNoMedia, video)
    }

    /** Android 11+ menutup Android/data dan Android/obb bahkan dengan Akses semua berkas; dilewati tanpa galat. */
    private fun isForbidden(dir: File): Boolean {
        val p = dir.absolutePath.lowercase().replace('\\', '/')
        return p.endsWith("/android/data") || p.endsWith("/android/obb") || p.contains("/android/data/") || p.contains("/android/obb/")
    }
}
