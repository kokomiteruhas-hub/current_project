package com.localify.app.domain.theme

/** Metadata satu wallpaper tersimpan (berkas ada di penyimpanan internal aplikasi; lihat `WallpaperStore`). [luma] 0..1 = rata-rata terang (untuk scrim di 10.1d). */
data class WallpaperMeta(
    val id: String, val name: String, val width: Int, val height: Int, val bytes: Long, val luma: Float, val addedAt: Long
)

/** Aturan murni wallpaper (dites JVM): batas jumlah/ukuran, perhitungan resize, indeks JSON, nama, dan referensi. */
object WallpaperLogic {
    const val MAX_WALLPAPERS = 10
    const val MAX_SIDE = 2048
    const val THUMB_SIDE = 320
    private const val MAX_NAME = 40

    fun canAdd(count: Int) = count < MAX_WALLPAPERS

    /** Ukuran hasil: sisi terpanjang dibatasi [maxSide]; gambar yang lebih kecil TIDAK diperbesar; rasio dipertahankan (minimal 1 px). */
    fun scaledSize(w: Int, h: Int, maxSide: Int = MAX_SIDE): Pair<Int, Int> {
        if (w <= 0 || h <= 0) return 0 to 0
        val longest = maxOf(w, h)
        if (longest <= maxSide) return w to h
        val f = maxSide.toDouble() / longest
        return maxOf(1, Math.round(w * f).toInt()) to maxOf(1, Math.round(h * f).toInt())
    }

    /** Faktor `inSampleSize` (pangkat dua) terbesar yang tetap menghasilkan sisi terpanjang >= [targetSide]; mencegah decode resolusi penuh yang tidak perlu. */
    fun sampleSize(w: Int, h: Int, targetSide: Int): Int {
        var s = 1
        val longest = maxOf(w, h)
        while (longest / (s * 2) >= targetSide) s *= 2
        return s
    }

    fun newId(nowMs: Long, random: Int): String = "w_" + java.lang.Long.toString(nowMs, 36) + "_" + java.lang.Integer.toString(random and 0xFFFF, 36)

    /** Nama tampil dari nama berkas sumber (tanpa ekstensi, dirapikan, <= 40 karakter); kosong -> "Wallpaper N". */
    fun displayName(sourceName: String?, ordinal: Int): String {
        val base = sourceName?.substringBeforeLast('.', sourceName)?.map { if (it.isISOControl()) ' ' else it }?.joinToString("")?.trim()?.split(Regex("""\s+"""))?.joinToString(" ").orEmpty()
        return base.take(MAX_NAME).trim().ifEmpty { "Wallpaper $ordinal" }
    }

    // ---------- indeks JSON ----------
    fun encodeIndex(list: List<WallpaperMeta>): String = MiniJson.write(list.map {
        linkedMapOf("id" to it.id, "name" to it.name, "w" to it.width, "h" to it.height, "bytes" to it.bytes, "luma" to it.luma, "at" to it.addedAt)
    })

    /** Toleran: entri rusak/ganda dibuang, jumlah dibatasi [MAX_WALLPAPERS]; apa pun yang korup -> daftar kosong tanpa melempar. */
    fun decodeIndex(json: String?): List<WallpaperMeta> {
        val arr = MiniJson.parse(json) as? List<*> ?: return emptyList()
        val seen = HashSet<String>(); val out = ArrayList<WallpaperMeta>()
        for (x in arr) {
            val m = x as? Map<*, *> ?: continue
            val id = (m["id"] as? String)?.takeIf { it.isNotBlank() && it.length <= 64 && it.all { c -> c.isLetterOrDigit() || c == '_' } } ?: continue
            if (!seen.add(id)) continue
            val w = (m["w"] as? Double)?.toInt() ?: continue; val h = (m["h"] as? Double)?.toInt() ?: continue
            if (w <= 0 || h <= 0) continue
            out += WallpaperMeta(
                id, (m["name"] as? String)?.take(MAX_NAME)?.ifBlank { null } ?: "Wallpaper", w, h,
                ((m["bytes"] as? Double)?.toLong() ?: 0L).coerceAtLeast(0L), ((m["luma"] as? Double)?.toFloat() ?: 0.5f).coerceIn(0f, 1f), (m["at"] as? Double)?.toLong() ?: 0L
            )
            if (out.size >= MAX_WALLPAPERS) break
        }
        return out
    }

    /**
     * Seperti [decodeIndex] tetapi MEMBEDAKAN "kosong yang valid" dari "tidak terbaca": null/kosong (belum pernah ada indeks) -> daftar kosong; JSON tidak bisa diurai atau bukan
     * daftar -> null (tidak tepercaya). Jangan pernah memperlakukan null sebagai daftar kosong untuk keputusan yang menghapus data.
     */
    fun decodeIndexStrict(json: String?): List<WallpaperMeta>? {
        if (json.isNullOrBlank()) return emptyList()
        return if (MiniJson.parse(json) is List<*>) decodeIndex(json) else null
    }

    /**
     * Berkas yang BOLEH dihapus sebagai yatim, dengan pengaman (bugfix perlindungan data): kosong bila indeks tidak tepercaya ([trusted] = false, mis. DataStore gagal dibaca/korup),
     * atau bila indeks kosong padahal folder masih berisi berkas wallpaper (keadaan mencurigakan: bisa kegagalan baca, pemulihan, atau data hilang; tidak ada penghapusan massal).
     * Selain itu sama dengan [orphans].
     */
    fun safeOrphans(fileNames: Collection<String>, indexIds: Set<String>, trusted: Boolean): List<String> {
        if (!trusted) return emptyList()
        if (indexIds.isEmpty() && fileNames.any { it.startsWith("w_") }) return emptyList()
        return orphans(fileNames, indexIds)
    }

    // ---------- referensi ----------
    /** Tempat sebuah wallpaper dipakai: nama preset (+ " (halaman X)" bila dipakai latar halaman). Preset bawaan tidak pernah memakai wallpaper. */
    fun usages(config: ThemeConfig, wallpaperId: String): List<String> = config.userPresets.flatMap { p ->
        buildList {
            if (p.global.wallpaperId == wallpaperId) add(p.name)
            p.pages.forEach { (page, b) -> if (b.wallpaperId == wallpaperId) add("${p.name} (${page.name.lowercase()})") }
        }
    }

    fun isUsed(config: ThemeConfig, wallpaperId: String) = usages(config, wallpaperId).isNotEmpty()

    /** Lepaskan semua referensi ke [wallpaperId] dari satu preset (latar global dan halaman); bagian lain preset tidak berubah. */
    fun clearReference(p: ThemePreset, wallpaperId: String): ThemePreset {
        fun fix(b: BackgroundSpec) = if (b.wallpaperId == wallpaperId) b.copy(wallpaperId = null) else b
        return p.copy(global = fix(p.global), pages = p.pages.mapValues { fix(it.value) })
    }

    /** Berkas wallpaper (nama berkas) yang tidak ada di indeks = yatim; kembalian = nama berkas yang boleh dihapus. */
    fun orphans(fileNames: Collection<String>, indexIds: Set<String>): List<String> = fileNames.filter { name ->
        val id = name.substringBefore('.') // id tidak memuat titik; turunan memakai ".t."/".b." sehingga tidak ambigu
        name.startsWith("w_") && id !in indexIds
    }
}
