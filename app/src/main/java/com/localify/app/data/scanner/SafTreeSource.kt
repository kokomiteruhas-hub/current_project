package com.localify.app.data.scanner

import android.net.Uri
import javax.inject.Inject

/**
 * Sumber media yang dapat dipasang pada mesin pindai (SCANNER_DESIGN bagian 3). Hasil berupa file audio dan
 * file `.lrc` yang terlihat; sumber TIDAK membaca isi file dan TIDAK mengubah database.
 */
interface MediaSource {
    suspend fun enumerate(root: Uri, includeHidden: Boolean = false): WalkResult
}

/** Penelusuran pohon SAF pilihan pengguna (perilaku sama dengan [AudioFileWalker]). */
class SafTreeSource @Inject constructor(private val walker: AudioFileWalker) : MediaSource {
    override suspend fun enumerate(root: Uri, includeHidden: Boolean): WalkResult = walker.walk(root, includeHidden)
}
