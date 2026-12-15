package com.localify.app.domain.scanner

import java.security.MessageDigest

/** Cakupan aturan sebagai bitmask [MediaKind.bit]. */
object RuleScope {
    const val AUDIO = 1
    const val VIDEO = 2
    /** Foto (Media Feed). Terpisah dari [ALL] (audio+video): aturan foto tidak memengaruhi indeks audio/video dan sebaliknya. */
    const val IMAGE = 4
    const val ALL = AUDIO or VIDEO

    fun covers(scope: Int, kind: MediaKind): Boolean = scope and kind.bit != 0
    fun isValid(scope: Int): Boolean = scope in 1..(ALL or IMAGE)
}

/**
 * Aturan blacklist folder. [path] sudah dibakukan ([CanonicalKey.normalizePath]): huruf kecil, diakhiri `/`,
 * kosong = akar volume. [volume] null = semua volume. Aturan terdalam (path terpanjang) yang cocok menentukan hasil: folder mewarisi status
 * induknya dan boleh punya aturan eksplisit sendiri (izinkan/kecualikan). Tanpa aturan = diizinkan.
 */
data class FolderRule(
    val volume: String?,
    val path: String,
    val scope: Int,
    val label: String = path,
    /** false = folder DIKECUALIKAN (blacklist, perilaku lama); true = folder DIIZINKAN secara eksplisit (override anak terhadap induk yang dikecualikan). */
    val allow: Boolean = false
)

/** Satu pencocok untuk semua sumber: MediaStore dan SAF sama-sama menghasilkan (volume, path relatif). */
object FolderRuleMatcher {

    /**
     * Buat aturan dari masukan mentah. Null bila path memuat `..`, cakupan tidak sah, atau path = akar volume
     * padahal [allowRoot] false (mencegah mengecualikan semuanya tanpa sengaja).
     */
    fun createRule(volume: String?, rawPath: String, scope: Int, label: String? = null, allowRoot: Boolean = false, allow: Boolean = false): FolderRule? {
        if (!RuleScope.isValid(scope)) return null
        val path = CanonicalKey.normalizePath(rawPath) ?: return null
        if (path.isEmpty() && !allowRoot) return null
        val vol = if (volume == null) null else CanonicalKey.normalizeVolume(volume) ?: return null
        return FolderRule(vol, path, scope, label?.takeIf { it.isNotBlank() } ?: rawPath, allow)
    }

    /** Aturan berlaku bila volume cocok, jenis media tercakup, dan path file diawali path aturan pada batas segmen. */
    fun matches(rule: FolderRule, volume: String?, relativePath: String?, kind: MediaKind): Boolean {
        if (!RuleScope.covers(rule.scope, kind)) return false
        if (rule.volume != null && rule.volume != CanonicalKey.normalizeVolume(volume)) return false
        val path = CanonicalKey.normalizePath(relativePath) ?: return false
        // Keduanya berakhir "/", jadi "music/rec/" cocok "music/rec/sub/" tetapi tidak "music/records/".
        return path.startsWith(rule.path)
    }

    fun isExcluded(rules: Collection<FolderRule>, volume: String?, relativePath: String?, kind: MediaKind): Boolean =
        isExcludedForScope(rules, volume, relativePath, kind.bit)

    /**
     * Folder ([volume], [relativePath]) dikecualikan untuk cakupan [scopeBit] ([RuleScope])? Aturan TERDALAM (path terpanjang) yang cocok menentukan:
     * kecualikan = true, izinkan = false; sama panjang: aturan berlaku-volume-spesifik menang, lalu izinkan menang. Tanpa aturan cocok = diizinkan.
     * Tanpa aturan izinkan, hasilnya sama dengan perilaku lama (ada aturan kecualikan yang cocok = dikecualikan).
     */
    fun isExcludedForScope(rules: Collection<FolderRule>, volume: String?, relativePath: String?, scopeBit: Int): Boolean {
        if (rules.isEmpty()) return false
        val path = CanonicalKey.normalizePath(relativePath) ?: return false
        val vol = CanonicalKey.normalizeVolume(volume)
        var best: FolderRule? = null
        for (r in rules) {
            if (r.scope and scopeBit == 0) continue
            if (r.volume != null && r.volume != vol) continue
            if (!path.startsWith(r.path)) continue
            val b = best
            if (b == null || r.path.length > b.path.length ||
                (r.path.length == b.path.length && ((r.volume != null && b.volume == null) || (r.volume != null == (b.volume != null) && r.allow && !b.allow)))
            ) best = r
        }
        return best != null && !best.allow
    }

    /** Status efektif folder untuk UI: null = tidak ada aturan yang cocok (default diizinkan). */
    fun effectiveRule(rules: Collection<FolderRule>, volume: String?, relativePath: String?, scopeBit: Int): FolderRule? {
        val path = CanonicalKey.normalizePath(relativePath) ?: return null
        val vol = CanonicalKey.normalizeVolume(volume)
        return rules.filter { r -> r.scope and scopeBit != 0 && (r.volume == null || r.volume == vol) && path.startsWith(r.path) }
            .maxWithOrNull(compareBy<FolderRule> { it.path.length }.thenBy { if (it.volume != null) 1 else 0 }.thenBy { if (it.allow) 1 else 0 })
    }

    fun isExcluded(rules: Collection<FolderRule>, media: DiscoveredMedia): Boolean =
        isExcluded(rules, media.volume, media.relativePath, media.kind)

    /**
     * Pemindai SAF boleh tidak turun ke folder ini hanya bila ada aturan yang mencakup SEMUA jenis media dan
     * path-nya mengawali folder tersebut. Aturan satu jenis (mis. hanya audio) tidak memangkas, karena jenis lain
     * di folder itu tetap harus ditemukan.
     */
    fun shouldPruneDirectory(rules: Collection<FolderRule>, volume: String?, directoryPath: String?): Boolean {
        val dir = CanonicalKey.normalizePath(directoryPath) ?: return false
        val vol = CanonicalKey.normalizeVolume(volume)
        // Ada aturan izinkan di dalam folder ini (atau di folder ini sendiri): jangan dipangkas, anak yang diizinkan harus tetap ditemukan.
        if (rules.any { it.allow && (it.volume == null || it.volume == vol) && it.path.startsWith(dir) }) return false
        return rules.filter { !it.allow || it.path.length <= dir.length }.let { rs -> isExcludedForScope(rs, volume, directoryPath, RuleScope.AUDIO) && isExcludedForScope(rs, volume, directoryPath, RuleScope.VIDEO) }
    }

    /**
     * Sidik jari daftar aturan (tidak bergantung urutan dan label). Disimpan bersama generasi MediaStore agar
     * perubahan aturan membatalkan pintasan "tidak ada perubahan".
     */
    fun fingerprint(rules: Collection<FolderRule>): String {
        val lines = rules.map { "${it.volume.orEmpty()}|${it.path}|${it.scope}" + if (it.allow) "|A" else "" }.sorted().joinToString("\n")
        return MessageDigest.getInstance("SHA-1").digest(lines.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
