package com.localify.app.domain.scanner

/** Jenis media yang dikenal pemindai. [bit] dipakai sebagai bitmask pada [RuleScope]. */
enum class MediaKind(val bit: Int) {
    AUDIO(1),
    VIDEO(2)
}

/** Asal sebuah temuan. Disimpan sebagai bitmask (satu file bisa terlihat dari dua sumber). */
object SourceFlags {
    const val SAF = 1
    const val MEDIASTORE = 2

    fun has(flags: Int, flag: Int): Boolean = flags and flag != 0
    fun add(flags: Int, flag: Int): Int = flags or flag
    fun remove(flags: Int, flag: Int): Int = flags and flag.inv()

    /** Kosong = tidak terlihat di sumber mana pun (kandidat "hilang"). */
    fun isGone(flags: Int): Boolean = flags and (SAF or MEDIASTORE) == 0
}

/**
 * Satu file media yang ditemukan sebuah sumber (SAF atau MediaStore), sebelum dibandingkan dengan database.
 * [volume] dan [relativePath] boleh berbeda penulisannya antar sumber; bandingkan lewat [canonicalKey].
 */
data class DiscoveredMedia(
    val kind: MediaKind,
    val source: Int,
    val volume: String?,
    val relativePath: String?,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val durationMs: Long?,
    val uri: String,
    val mediaStoreId: Long? = null,
    val width: Int? = null,
    val height: Int? = null
) {
    /** Null bila lokasi tidak bisa dibakukan (mis. penyedia cloud): hanya [uri] yang dapat dipakai mencocokkan. */
    val canonicalKey: String? by lazy {
        if (volume == null || relativePath == null) null
        else CanonicalKey.build(volume, relativePath, displayName)
    }
}
