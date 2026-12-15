package com.localify.app.domain.scanner

/** Lokasi sebuah lagu di database (volume dan path relatif sudah dibakukan; null = penyedia tanpa kunci). */
data class LocatedSong(val id: String, val volume: String?, val relativePath: String?, val isExcluded: Boolean)

/** Perubahan flag isExcluded yang perlu ditulis. Baris tidak pernah dihapus (SCANNER_DESIGN 5.5). */
data class ExclusionPlan(val toExclude: List<String>, val toRestore: List<String>)

/**
 * Mengevaluasi ulang semua lagu terhadap aturan folder. Dipakai setelah pindai dan setelah aturan berubah:
 * aturan ditambah -> lagu yang cocok dikecualikan; aturan dihapus atau dipersempit -> lagu dipulihkan bila tidak
 * lagi cocok aturan mana pun. Lagu tanpa lokasi (penyedia cloud, dsb.) tidak pernah dikecualikan.
 */
object ExclusionPlanner {
    fun plan(songs: Collection<LocatedSong>, rules: Collection<FolderRule>, kind: MediaKind = MediaKind.AUDIO): ExclusionPlan {
        val exclude = ArrayList<String>()
        val restore = ArrayList<String>()
        for (s in songs) {
            val should = s.volume != null && s.relativePath != null &&
                FolderRuleMatcher.isExcluded(rules, s.volume, s.relativePath, kind)
            if (should && !s.isExcluded) exclude += s.id
            if (!should && s.isExcluded) restore += s.id
        }
        return ExclusionPlan(exclude, restore)
    }

    /** Jumlah lagu yang akan tersembunyi bila [rule] ditambahkan (untuk pratinjau sebelum disimpan). */
    fun countAffected(songs: Collection<LocatedSong>, rule: FolderRule, kind: MediaKind = MediaKind.AUDIO): Int =
        songs.count {
            it.volume != null && it.relativePath != null && !it.isExcluded &&
                FolderRuleMatcher.matches(rule, it.volume, it.relativePath, kind)
        }
}
