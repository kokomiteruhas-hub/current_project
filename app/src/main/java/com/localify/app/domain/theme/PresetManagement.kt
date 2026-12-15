package com.localify.app.domain.theme

/** Alasan operasi preset ditolak (10.1f). */
enum class PresetError { EMPTY, TOO_LONG, DUPLICATE, LIMIT, NOT_FOUND, BUILT_IN }

/** Hasil operasi preset: berhasil membawa [preset]; gagal membawa [error]. */
data class PresetOutcome(val preset: ThemePreset? = null, val error: PresetError? = null) {
    val ok get() = preset != null
}

/**
 * Aturan murni pengelolaan preset pengguna (10.1f): nama (rapi, tidak kosong, <= [MAX_NAME], unik tanpa membedakan huruf besar/kecil terhadap preset bawaan
 * dan preset pengguna lain), id, salinan, dan penyusunan preset dari draf. Penyimpanannya di `ThemeRepository` (transaksi DataStore), tanpa penyimpanan kedua.
 */
object PresetManagement {
    const val MAX_NAME = 30

    /** Rapikan nama: karakter kontrol -> spasi, spasi berurutan -> satu, tepi dipangkas. */
    fun normalize(name: String?): String = (name ?: "").map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().split(Regex("""\s+""")).joinToString(" ")

    /** null = sah. [existing] = semua preset (bawaan + pengguna); [exceptId] = preset yang sedang diganti namanya. */
    fun validateName(raw: String?, existing: List<ThemePreset>, exceptId: String? = null): PresetError? {
        val n = normalize(raw)
        if (n.isEmpty()) return PresetError.EMPTY
        if (n.length > MAX_NAME) return PresetError.TOO_LONG
        if (existing.any { it.id != exceptId && it.name.equals(n, ignoreCase = true) }) return PresetError.DUPLICATE
        return null
    }

    fun newId(nowMs: Long, random: Int): String = "u_" + java.lang.Long.toString(nowMs, 36) + "_" + java.lang.Integer.toString(random and 0xFFFF, 36)

    /** id baru yang belum dipakai preset mana pun. */
    fun freshId(existing: List<ThemePreset>, nowMs: Long, random: Int): String {
        var r = random
        var id = newId(nowMs, r)
        while (existing.any { it.id == id }) { r++; id = newId(nowMs, r) }
        return id
    }

    /** Nama salinan: "X (salinan)", lalu "X (salinan 2)", ...; dipangkas agar tetap <= [MAX_NAME] dan unik. */
    fun duplicateName(source: String, existing: List<ThemePreset>): String {
        var i = 1
        while (true) {
            val suffix = if (i == 1) " (salinan)" else " (salinan $i)"
            val cand = source.take(MAX_NAME - suffix.length).trimEnd() + suffix
            if (existing.none { it.name.equals(cand, ignoreCase = true) }) return cand
            i++
        }
    }

    /** Preset pengguna baru dari draf: seluruh konfigurasi (mode, aksen, palet, latar global, halaman). Referensi wallpaper yang tidak ada di [knownWallpapers] dilepas. */
    fun fromDraft(draft: ThemePreset, id: String, name: String, knownWallpapers: Set<String>? = null): ThemePreset {
        fun fix(b: BackgroundSpec) = if (knownWallpapers != null && b.wallpaperId != null && b.wallpaperId !in knownWallpapers) b.copy(wallpaperId = null) else b
        return draft.copy(id = id, name = normalize(name), global = fix(draft.global), pages = draft.pages.mapValues { fix(it.value) }.filterValues { it.wallpaperId != null }, builtIn = false)
    }

    /** Salinan penuh preset pengguna dengan id dan nama baru (wallpaper dan halaman ikut; berkas wallpaper dipakai bersama, tidak digandakan). */
    fun copyOf(src: ThemePreset, id: String, name: String): ThemePreset = src.copy(id = id, name = name, builtIn = false)
}
