package com.localify.app.domain.scanner

/** Satu entri audio dari MediaStore (hanya data yang dibutuhkan untuk menggabungkan). */
data class StoreItem(val mediaStoreId: Long, val uri: String, val canonicalKey: String?)

/** Baris lagu di database (semua sumber). */
data class KnownSong(
    val id: String,
    val uri: String,
    val canonicalKey: String?,
    val mediaStoreId: Long?,
    val sourceFlags: Int,
    val isMissing: Boolean
)

/** Hubungkan baris yang sudah ada dengan entri MediaStore (id dan uri baris TIDAK berubah). */
data class LinkUpdate(val songId: String, val mediaStoreId: Long, val newFlags: Int, val restore: Boolean)

data class DropVisibility(val songId: String, val newFlags: Int)

/**
 * [link]: baris yang ketemu di MediaStore. [toAdd]: entri tanpa pasangan (lagu baru yang hanya ada di MediaStore).
 * [markMissing]: baris khusus-MediaStore yang tidak terlihat lagi. [dropVisibility]: baris yang juga dikenal SAF
 * tetapi tidak terlihat lagi di MediaStore (hanya bit MediaStore dilepas; baris tetap).
 */
data class MergePlan(
    val link: List<LinkUpdate>,
    val toAdd: List<StoreItem>,
    val markMissing: List<String>,
    val dropVisibility: List<DropVisibility>,
    /** Semua pasangan (id baris, uri item) yang cocok, termasuk yang tidak perlu ubah bendera: dipakai memperbarui lokasi. */
    val matched: List<Pair<String, String>> = emptyList()
)

/**
 * Aturan gabung SCANNER_DESIGN 4.2, murni agar dapat diuji di JVM.
 * - Pasangan dicari lewat uri persis, lalu kunci kanonik. Satu kunci = satu lagu logis (tanpa duplikat SAF vs MediaStore).
 * - Id dan uri baris lama tidak pernah diubah.
 * - Hilang hanya bila SEMUA sumber tidak melihatnya: baris yang juga dikenal SAF tidak menjadi hilang karena
 *   MediaStore. Bila [complete] false (izin dicabut, volume tidak terpasang, query gagal), tidak ada yang dilepas atau ditandai hilang.
 */
object MediaStoreMergePlanner {
    fun plan(items: List<StoreItem>, known: Collection<KnownSong>, complete: Boolean): MergePlan {
        val byUri = HashMap<String, KnownSong>()
        val byKey = HashMap<String, KnownSong>()
        for (k in known) {
            byUri.putIfAbsent(k.uri, k)
            val key = k.canonicalKey ?: continue
            val current = byKey[key]
            // Utamakan baris yang belum hilang.
            if (current == null || (current.isMissing && !k.isMissing)) byKey[key] = k
        }

        val seenIds = HashSet<String>()
        val seenUris = HashSet<String>()
        val seenKeys = HashSet<String>()
        val link = ArrayList<LinkUpdate>()
        val toAdd = ArrayList<StoreItem>()
        val matched = ArrayList<Pair<String, String>>()

        for (item in items) {
            if (!seenUris.add(item.uri)) continue
            // MediaStore bisa memuat dua entri untuk lokasi yang sama: ambil yang pertama.
            if (item.canonicalKey != null && !seenKeys.add(item.canonicalKey)) continue
            val match = byUri[item.uri] ?: item.canonicalKey?.let { byKey[it] }
            if (match == null) {
                toAdd += item
                continue
            }
            if (!seenIds.add(match.id)) continue
            matched += match.id to item.uri
            val newFlags = SourceFlags.add(match.sourceFlags, SourceFlags.MEDIASTORE)
            // Baris khusus-MediaStore yang pernah hilang dan kini terlihat lagi dipulihkan. Baris yang dikenal SAF
            // tetap mengikuti SAF (uri-nya uri SAF), jadi tidak dipulihkan oleh MediaStore.
            val restore = match.isMissing && !SourceFlags.has(match.sourceFlags, SourceFlags.SAF)
            if (match.mediaStoreId != item.mediaStoreId || newFlags != match.sourceFlags || restore) {
                link += LinkUpdate(match.id, item.mediaStoreId, newFlags, restore)
            }
        }

        val markMissing = ArrayList<String>()
        val drop = ArrayList<DropVisibility>()
        if (complete) {
            for (k in known) {
                if (k.id in seenIds || !SourceFlags.has(k.sourceFlags, SourceFlags.MEDIASTORE)) continue
                if (SourceFlags.has(k.sourceFlags, SourceFlags.SAF)) {
                    drop += DropVisibility(k.id, SourceFlags.remove(k.sourceFlags, SourceFlags.MEDIASTORE))
                } else if (!k.isMissing) {
                    markMissing += k.id
                }
            }
        }
        return MergePlan(link, toAdd, markMissing, drop, matched)
    }
}
