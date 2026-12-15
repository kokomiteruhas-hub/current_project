package com.localify.app.data.scanner

import com.localify.app.data.local.entity.TagOverrideEntity

/** Menerapkan override tag lokal di atas metadata hasil ekstraksi (dipakai scanner supaya pindai ulang tidak menimpa pilihan pengguna). Murni. */
object TagOverrides {
    fun apply(md: ExtractedMetadata, ov: TagOverrideEntity?): ExtractedMetadata {
        if (ov == null) return md
        fun s(o: String?, base: String?) = if (o == null) base else o.ifEmpty { null }
        fun i(o: Int?, base: Int?) = if (o == null) base else o.takeIf { it > 0 }
        return ExtractedMetadata(
            title = s(ov.title, md.title), artist = s(ov.artist, md.artist), album = s(ov.album, md.album), albumArtist = s(ov.albumArtist, md.albumArtist),
            durationMs = md.durationMs, trackNumber = i(ov.trackNumber, md.trackNumber), year = i(ov.year, md.year), genre = s(ov.genre, md.genre),
            artwork = md.artwork, readable = md.readable
        )
    }
}
