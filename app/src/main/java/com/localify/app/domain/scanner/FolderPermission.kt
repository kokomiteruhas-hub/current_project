package com.localify.app.domain.scanner

/** Status izin satu folder untuk UI (kotak centang tiga keadaan). */
enum class TriState { CHECKED, UNCHECKED, INDETERMINATE }

/** Aturan yang perlu ditulis: hapus aturan ber-[deleteKeys] ("volume|path"), lalu tambah [insert]. */
data class RuleChange(val deleteKeys: List<String>, val insert: List<FolderRule>)

/**
 * Model izin folder berpewarisan (murni, dites JVM). Satu folder (volume, path) punya status EFEKTIF yang diwarisi dari induk terdekat yang punya aturan
 * eksplisit (akar volume bernilai bawaan "diizinkan"). Anak boleh punya aturan eksplisit sendiri (override) dan TIDAK terkunci oleh induk. Hanya aturan
 * dengan cakupan [scopeBit] (audio+video = [RuleScope.ALL], foto = [RuleScope.IMAGE]) yang dilihat/diubah; cakupan lain tidak tersentuh.
 */
object FolderPermission {
    private fun key(volume: String?, path: String) = "${volume.orEmpty()}|$path"
    fun keyOf(r: FolderRule) = key(r.volume, r.path)

    private fun mine(rules: Collection<FolderRule>, scopeBit: Int) = rules.filter { it.scope == scopeBit }

    /** Diizinkan secara efektif (mewarisi atau eksplisit)? */
    fun isAllowed(rules: Collection<FolderRule>, volume: String, path: String, scopeBit: Int): Boolean =
        FolderRuleMatcher.effectiveRule(mine(rules, scopeBit), volume, path, scopeBit)?.allow ?: true

    /** Folder punya aturan eksplisit sendiri (override/ditetapkan langsung)? */
    fun hasExplicit(rules: Collection<FolderRule>, volume: String, path: String, scopeBit: Int): Boolean {
        val p = CanonicalKey.normalizePath(path) ?: return false
        val v = CanonicalKey.normalizeVolume(volume)
        return mine(rules, scopeBit).any { it.path == p && (it.volume == null || it.volume == v) }
    }

    /**
     * Tiga keadaan: CHECKED = folder dan seluruh turunannya diizinkan; UNCHECKED = folder dan seluruh turunannya dikecualikan;
     * INDETERMINATE = ada turunan beraturan eksplisit yang statusnya berbeda dari folder ini.
     */
    fun triState(rules: Collection<FolderRule>, volume: String, path: String, scopeBit: Int): TriState {
        val own = isAllowed(rules, volume, path, scopeBit)
        val p = CanonicalKey.normalizePath(path) ?: ""
        val v = CanonicalKey.normalizeVolume(volume)
        val mixed = mine(rules, scopeBit).any { r ->
            (r.volume == null || r.volume == v) && r.path != p && r.path.startsWith(p) && r.allow != own
        }
        return if (mixed) TriState.INDETERMINATE else if (own) TriState.CHECKED else TriState.UNCHECKED
    }

    /**
     * Ubah status SATU folder: aturan eksplisit di folder ini diganti (atau dihapus bila sama dengan warisan dari induk, supaya daftar aturan tetap
     * ramping). Turunan yang punya override sendiri TIDAK diubah; yang tidak beraturan ikut mewarisi status baru ("massal" lewat pewarisan).
     */
    fun setFolder(rules: Collection<FolderRule>, volume: String, path: String, scopeBit: Int, allowed: Boolean): RuleChange {
        val p = CanonicalKey.normalizePath(path) ?: return RuleChange(emptyList(), emptyList())
        val v = CanonicalKey.normalizeVolume(volume) ?: return RuleChange(emptyList(), emptyList())
        val scoped = mine(rules, scopeBit)
        val del = scoped.filter { it.path == p && it.volume == v }.map(::keyOf)
        val without = scoped.filterNot { it.path == p && it.volume == v }
        val inherited = FolderRuleMatcher.effectiveRule(without, v, p, scopeBit)?.allow ?: true
        val insert = if (inherited == allowed) emptyList()
        else listOfNotNull(FolderRuleMatcher.createRule(v, p, scopeBit, allowRoot = true, allow = allowed))
        return RuleChange(del, insert)
    }

    /** "Pilih semua": status folder DAN seluruh turunannya disamakan; aturan eksplisit turunan dihapus. Aturan di luar subpohon tidak tersentuh. */
    fun setSubtree(rules: Collection<FolderRule>, volume: String, path: String, scopeBit: Int, allowed: Boolean): RuleChange {
        val p = CanonicalKey.normalizePath(path) ?: return RuleChange(emptyList(), emptyList())
        val v = CanonicalKey.normalizeVolume(volume) ?: return RuleChange(emptyList(), emptyList())
        val scoped = mine(rules, scopeBit)
        val under = scoped.filter { it.volume == v && it.path.startsWith(p) && it.path != p }
        val rest = scoped - under.toSet()
        val own = setFolder(rest, v, p, scopeBit, allowed)
        return RuleChange((under.map(::keyOf) + own.deleteKeys).distinct(), own.insert)
    }

    /** Terapkan perubahan ke daftar aturan (dipakai tes dan pratinjau); persistensi dilakukan repositori. Hanya aturan ber-[scopeBit] yang bisa terhapus. */
    fun apply(rules: List<FolderRule>, scopeBit: Int, change: RuleChange): List<FolderRule> =
        rules.filterNot { it.scope == scopeBit && keyOf(it) in change.deleteKeys } + change.insert

    /** Susun pohon folder dari daftar (volume, path) yang dikenal: setiap induk disertakan agar hierarki utuh; hasil terurut. */
    fun withAncestors(paths: Collection<String>): List<String> {
        val out = sortedSetOf<String>()
        for (raw in paths) {
            val p = CanonicalKey.normalizePath(raw) ?: continue
            var acc = ""
            for (seg in p.split('/').filter { it.isNotEmpty() }) { acc += "$seg/"; out += acc }
        }
        return out.toList()
    }

    /** Anak langsung dari [parent] ("" = akar) di antara [all] (path terbakukan, sudah termasuk induk-induknya). */
    fun childrenOf(all: Collection<String>, parent: String): List<String> {
        val depth = parent.count { it == '/' } + 1
        return all.filter { it.startsWith(parent) && it != parent && it.count { c -> c == '/' } == depth }.sorted()
    }
}
