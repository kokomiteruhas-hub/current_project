package com.localify.app.domain.video

import com.localify.app.domain.scanner.CanonicalKey

/** Akar folder SAF yang ditambahkan pengguna: volume dan path relatif (sudah dibakukan, diakhiri "/" atau kosong). */
data class FolderRoot(val id: Long, val volume: String, val path: String)

/**
 * Menentukan video termasuk folder SAF mana lewat LOKASI-nya, bukan lewat penanda folder di baris. Video yang
 * ditemukan lewat MediaStore tidak punya penanda folder, padahal berada di dalam folder yang ditambahkan pengguna.
 * Bila beberapa akar cocok (folder bersarang), akar TERDALAM (path terpanjang) menang.
 */
object FolderMembership {
    /** Dari URI pohon SAF, mis. `content://com.android.externalstorage.documents/tree/primary%3AMusic`. */
    fun rootOf(id: Long, treeUri: String): FolderRoot? {
        val (volume, path) = CanonicalKey.locationFromSafTreeUri(treeUri) ?: return null
        return FolderRoot(id, volume, path)
    }

    fun resolve(volume: String?, relativePath: String?, roots: Collection<FolderRoot>): Long? {
        val vol = CanonicalKey.normalizeVolume(volume) ?: return null
        val path = CanonicalKey.normalizePath(relativePath) ?: return null
        return roots.filter { it.volume == vol && path.startsWith(it.path) }.maxByOrNull { it.path.length }?.id
    }
}
