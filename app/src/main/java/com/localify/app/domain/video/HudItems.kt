package com.localify.app.domain.video

/**
 * Item HUD layar penuh yang bisa ditampilkan atau disembunyikan pengguna (tombol prev/putar/next selalu tampil di tengah HUD).
 * Semua item tetap tersedia di menu ⋮; "tampil di HUD" hanya mengatur apakah tombolnya ada di HUD.
 */
enum class HudItem(val id: String, val label: String) {
    SPEED("speed", "Kecepatan"),
    AB("ab", "Ulang A-B"),
    BACKGROUND("bg", "Putar di latar"),
    AUDIO("audio", "Audio"),
    ROTATE("rotate", "Putar layar"),
    SUBTITLE("subtitle", "Subtitle"),
    EQUALIZER("eq", "Equalizer"),
    VISUALIZER("viz", "Visualizer"),
    ENHANCE("enhance", "Peningkat video"),
    LOCK("lock", "Kunci layar"), // selalu di pojok kiri bawah
    SCALE("scale", "Skala video"),
    REPEAT("repeat", "Ulangi"),
    PIP("pip", "Gambar dalam gambar"),
    PLAYLIST("playlist", "Simpan ke playlist");

    /** Tempat bawaan: delapan alat di baris atas, empat kontrol di baris bawah (sama seperti sebelum penempatan bisa diatur). */
    val defaultPlace: HudPlace get() = when (this) {
        LOCK, SCALE, REPEAT, PIP -> HudPlace.BOTTOM
        else -> HudPlace.TOP
    }

    /** Sisi tengah baris bawah bila ditaruh di bawah (kunci layar tidak termasuk: selalu kiri bawah). */
    val defaultSide: HudSide get() = if (this == SCALE) HudSide.LEFT else HudSide.RIGHT

    companion object {
        /** Sisi tersimpan "id:l,id:r"; id/kode tak dikenal diabaikan; yang tak tercatat kanan. */
        fun parseSides(stored: String?): Map<HudItem, HudSide> {
            val m = entries.associateWith { it.defaultSide }.toMutableMap()
            stored?.split(',')?.forEach { part ->
                val kv = part.split(':')
                if (kv.size != 2) return@forEach
                val item = entries.firstOrNull { it.id == kv[0].trim() } ?: return@forEach
                HudSide.entries.firstOrNull { it.code == kv[1].trim() }?.let { m[item] = it }
            }
            return m
        }

        fun encodeSides(s: Map<HudItem, HudSide>): String = entries.joinToString(",") { "${it.id}:${(s[it] ?: it.defaultSide).code}" }

        /** Penempatan tersimpan "id:a,id:b,id:h" (a atas, b bawah, h sembunyi); id/kode tak dikenal diabaikan; yang tak tercatat memakai bawaan. */
        fun parsePlacements(stored: String?, legacyHidden: String? = null): Map<HudItem, HudPlace> {
            val m = entries.associateWith { it.defaultPlace }.toMutableMap()
            // Pengaturan lama: daftar id yang disembunyikan.
            legacyHidden?.split(',')?.map { it.trim() }?.forEach { id -> entries.firstOrNull { it.id == id }?.let { m[it] = HudPlace.HIDDEN } }
            stored?.split(',')?.forEach { part ->
                val kv = part.split(':')
                if (kv.size != 2) return@forEach
                val item = entries.firstOrNull { it.id == kv[0].trim() } ?: return@forEach
                HudPlace.entries.firstOrNull { it.code == kv[1].trim() }?.let { m[item] = it }
            }
            m[LOCK] = HudPlace.BOTTOM // kunci layar selalu di pojok kiri bawah, tidak bisa dipindah atau disembunyikan
            return m
        }

        fun encodePlacements(p: Map<HudItem, HudPlace>): String = entries.joinToString(",") { "${it.id}:${(p[it] ?: it.defaultPlace).code}" }
    }
}

/** Sisi tombol di baris bawah terhadap kelompok prev/putar/next di tengah. */
enum class HudSide(val code: String) { LEFT("l"), RIGHT("r") }

/** Tempat sebuah item HUD: baris alat atas (bisa digeser), baris kontrol bawah (jumlahnya terbatas), atau disembunyikan (tetap ada di menu ⋮). */
enum class HudPlace(val code: String, val label: String) {
    TOP("a", "Atas"), BOTTOM("b", "Bawah"), HIDDEN("h", "Sembunyi");

    /** Putaran pilihan di menu: Atas → Bawah → Sembunyi → Atas. */
    fun next(): HudPlace = entries[(ordinal + 1) % entries.size]
}

/**
 * Kapasitas baris bawah. Ukuran prev/putar/next (48/60/48 dp) dan tombol (40 dp) tetap, jadi tempat sisi kiri dan kanan tengah terbatas:
 * kanan = ruang kanan tengah dikurangi tombol kembali; kiri = ruang kiri tengah dikurangi tombol kunci bila kunci ada di bawah.
 */
object HudBottomLayout {
    const val ITEM_DP = 40f
    const val CENTER_HALF_DP = 78f

    /** Mode rotasi (layar lebar, lanskap): ikon baris bawah, termasuk prev/putar/next, diperbesar dengan faktor ini. Potret tetap 1. */
    const val LANDSCAPE_SCALE = 1.3f
    const val LANDSCAPE_MIN_WIDTH_DP = 500f
    fun scaleFor(contentWidthDp: Float): Float = if (contentWidthDp >= LANDSCAPE_MIN_WIDTH_DP) LANDSCAPE_SCALE else 1f

    /** [contentWidthDp] = lebar baris (lebar layar dikurangi bantalan). Hasil: (kapasitas kanan, kapasitas kiri). */
    fun capacity(contentWidthDp: Float, lockAtBottom: Boolean): Pair<Int, Int> {
        val k = scaleFor(contentWidthDp)
        val sideFree = contentWidthDp / 2f - CENTER_HALF_DP * k
        val right = ((sideFree - ITEM_DP * k) / (ITEM_DP * k)).toInt().coerceAtLeast(0)
        val left = ((sideFree - if (lockAtBottom) ITEM_DP * k else 0f) / (ITEM_DP * k)).toInt().coerceAtLeast(0)
        return right to left
    }

    /** Jumlah item bawah selain kunci yang muat. */
    fun slots(contentWidthDp: Float, lockAtBottom: Boolean): Int = capacity(contentWidthDp, lockAtBottom).let { it.first + it.second }

    /** Jumlah item bawah (selain kunci) di tiap sisi untuk penempatan [p] dan sisi [sides]: (kanan, kiri). */
    fun counts(p: Map<HudItem, HudPlace>, sides: Map<HudItem, HudSide>): Pair<Int, Int> {
        var r = 0; var l = 0
        for (it in HudItem.entries) {
            if (it == HudItem.LOCK || p[it] != HudPlace.BOTTOM) continue
            if ((sides[it] ?: it.defaultSide) == HudSide.LEFT) l++ else r++
        }
        return r to l
    }

    /**
     * Bolehkah [item] berada di [place] pada sisi [side]? Hanya baris bawah dibatasi: tiap sisi punya kapasitasnya sendiri (kiri dikurangi kunci, kanan dikurangi
     * tombol kembali). Kunci selalu boleh (tempatnya tetap). Atas dan sembunyi selalu boleh.
     */
    fun canAssign(p: Map<HudItem, HudPlace>, sides: Map<HudItem, HudSide>, item: HudItem, place: HudPlace, side: HudSide, contentWidthDp: Float): Boolean {
        if (item == HudItem.LOCK || place != HudPlace.BOTTOM) return true
        val (r, l) = counts(p + (item to place), sides + (item to side))
        val (rc, lc) = capacity(contentWidthDp, true)
        return r <= rc && l <= lc
    }

    /** Sisi yang boleh untuk [item] di bawah: sisi pilihannya, lalu sisi lain; null bila keduanya penuh. */
    fun sideForBottom(p: Map<HudItem, HudPlace>, sides: Map<HudItem, HudSide>, item: HudItem, contentWidthDp: Float): HudSide? {
        val pref = sides[item] ?: item.defaultSide
        val other = if (pref == HudSide.LEFT) HudSide.RIGHT else HudSide.LEFT
        return listOf(pref, other).firstOrNull { canAssign(p, sides, item, HudPlace.BOTTOM, it, contentWidthDp) }
    }
}

/** Pengaturan tampilan jendela dan HUD (bukan pengaturan pemutaran). */
object HudDefaults {
    const val HUD_SECONDS_MIN = 1f
    const val HUD_SECONDS_MAX = 10f
    const val HUD_SECONDS_DEFAULT = 3.5f
    const val ALPHA_MIN = 0.55f
    const val ALPHA_MAX = 1f

    fun clampHudSeconds(v: Float): Float = if (v.isNaN()) HUD_SECONDS_DEFAULT else (Math.round(v * 2f) / 2f).coerceIn(HUD_SECONDS_MIN, HUD_SECONDS_MAX)
    fun clampAlpha(v: Float): Float = if (v.isNaN()) ALPHA_MAX else v.coerceIn(ALPHA_MIN, ALPHA_MAX)
}
