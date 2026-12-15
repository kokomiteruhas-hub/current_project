package com.localify.app.domain.scanner

/** Lagu yang bisa menerima lirik: [baseName] = nama file tanpa ekstensi (huruf kecil; kosong bila tidak diketahui). */
data class MatchSong(val songId: String, val baseName: String, val title: String)

data class LrcEntry(val uri: String, val fileName: String)

/**
 * [matched]: pasangan unik (berkas, lagu). [ambiguous]: lebih dari satu lagu cocok, atau dua berkas untuk lagu yang sama.
 * [unmatched]: tidak ada lagu yang cocok, atau bukan berkas .lrc. Tidak ada yang disimpan di sini: pengguna melihat
 * pratinjau dulu (SCANNER_DESIGN 4.4-C).
 */
data class BatchMatch(
    val matched: List<Pair<LrcEntry, String>>,
    val ambiguous: List<LrcEntry>,
    val unmatched: List<LrcEntry>
)

/** Pencocok impor `.lrc` massal: nama dasar berkas = nama dasar file lagu; cadangan: = judul lagu. Murni dan dapat diuji. */
object LrcBatchMatcher {
    fun baseNameOf(fileName: String): String = fileName.trim().substringBeforeLast('.', fileName.trim()).trim().lowercase()

    /** Nama dasar file lagu dari kunci kanonik (`volume|path/nama.ext`); kosong bila tidak ada kunci. */
    fun songBaseNameFromKey(canonicalKey: String?): String {
        val name = canonicalKey?.substringAfterLast('/')?.substringAfter('|') ?: return ""
        return name.substringBeforeLast('.', name).trim()
    }

    fun match(files: List<LrcEntry>, songs: Collection<MatchSong>): BatchMatch {
        val byBase = songs.filter { it.baseName.isNotEmpty() }.groupBy { it.baseName }
        val byTitle = songs.groupBy { it.title.trim().lowercase() }
        val matched = ArrayList<Pair<LrcEntry, String>>()
        val ambiguous = ArrayList<LrcEntry>()
        val unmatched = ArrayList<LrcEntry>()
        val usedSongs = HashSet<String>()
        for (f in files) {
            if (!f.fileName.trim().lowercase().endsWith(".lrc")) { unmatched += f; continue }
            val base = baseNameOf(f.fileName)
            val candidates = byBase[base] ?: byTitle[base].orEmpty()
            when {
                candidates.isEmpty() -> unmatched += f
                candidates.size > 1 -> ambiguous += f
                !usedSongs.add(candidates.single().songId) -> ambiguous += f
                else -> matched += f to candidates.single().songId
            }
        }
        return BatchMatch(matched, ambiguous, unmatched)
    }
}
