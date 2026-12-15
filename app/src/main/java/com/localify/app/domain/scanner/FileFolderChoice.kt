package com.localify.app.domain.scanner

/** Akar pindai berbasis jalur file yang sudah terdaftar (folder `file:///...`): volume dan path folder terbakukan. */
data class FileRoot(val id: Long, val volume: String, val path: String)

enum class FolderCheck { CHECKED, UNCHECKED, PARTIAL }

/**
 * Model kotak centang penjelajah folder jalur file (murni, dites JVM). Memakai ulang [FolderPermission] (aturan izin tiga keadaan berpewarisan)
 * dan [FileScanPolicy] (folder bertitik / ber-.nomedia bersifat opt-in lewat aturan IZINKAN eksplisit + saklar global).
 *
 * Centang = folder itu muncul di perpustakaan: berada di bawah sebuah akar terdaftar dan diizinkan. Mencentang folder di luar semua akar mendaftarkannya
 * sebagai akar baru; membuang centang menambah aturan KECUALIKAN (tidak ada yang dihapus: media hanya ditandai tidak tersedia).
 */
object FileFolderChoice {
    private const val SCOPE = RuleScope.ALL

    private fun rootFor(roots: Collection<FileRoot>, vol: String?, rel: String) =
        roots.filter { it.volume == vol && rel.startsWith(it.path) }.maxByOrNull { it.path.length }

    /** Awalan folder khusus pertama pada rantai relatif terhadap akar (nama bertitik), atau [rel] sendiri bila berisi `.nomedia`; null bila biasa. Nama akar tidak dinilai. */
    fun specialPrefix(rootPath: String, rel: String, hasNoMedia: Boolean): String? {
        val tail = rel.removePrefix(rootPath)
        var acc = rootPath
        for (seg in tail.split('/').filter { it.isNotEmpty() }) {
            acc += "$seg/"
            if (DirectoryPolicy.isHiddenName(seg)) return acc
        }
        return if (hasNoMedia) rel else null
    }

    fun check(roots: Collection<FileRoot>, rules: Collection<FolderRule>, includeHidden: Boolean, volume: String, relPath: String, hasNoMedia: Boolean): FolderCheck {
        val vol = CanonicalKey.normalizeVolume(volume)
        val rel = CanonicalKey.normalizePath(relPath) ?: return FolderCheck.UNCHECKED
        val root = rootFor(roots, vol, rel)
        if (root == null) return if (roots.any { it.volume == vol && it.path.startsWith(rel) && it.path != rel }) FolderCheck.PARTIAL else FolderCheck.UNCHECKED
        val special = specialPrefix(root.path, rel, hasNoMedia)
        if (special != null) {
            val eligible = includeHidden && rules.any { it.allow && (it.volume == null || it.volume == vol) && it.path.startsWith(special) }
            if (!eligible) return FolderCheck.UNCHECKED
        }
        return when (FolderPermission.triState(rules, vol ?: return FolderCheck.UNCHECKED, rel, SCOPE)) {
            TriState.CHECKED -> FolderCheck.CHECKED
            TriState.UNCHECKED -> FolderCheck.UNCHECKED
            TriState.INDETERMINATE -> FolderCheck.PARTIAL
        }
    }

    /** [newRoot]: folder didaftarkan sebagai akar pindai baru. [change]: perubahan aturan yang ditulis. [needsHidden]: saklar global harus menyala agar folder ini dipindai. */
    data class Toggle(val newRoot: Boolean, val change: RuleChange, val needsHidden: Boolean)

    fun toggle(roots: Collection<FileRoot>, rules: Collection<FolderRule>, volume: String, relPath: String, hasNoMedia: Boolean, makeChecked: Boolean): Toggle {
        val vol = CanonicalKey.normalizeVolume(volume) ?: return Toggle(false, RuleChange(emptyList(), emptyList()), false)
        val rel = CanonicalKey.normalizePath(relPath) ?: return Toggle(false, RuleChange(emptyList(), emptyList()), false)
        val root = rootFor(roots, vol, rel)
        val none = RuleChange(emptyList(), emptyList())
        if (!makeChecked) return if (root == null) Toggle(false, none, false) else Toggle(false, FolderPermission.setSubtree(rules, vol, rel, SCOPE, false), false)
        fun allowRule(): RuleChange {
            val del = rules.filter { it.scope == SCOPE && it.path == rel && it.volume == vol }.map(FolderPermission::keyOf)
            return RuleChange(del, listOfNotNull(FolderRuleMatcher.createRule(vol, rel, SCOPE, allowRoot = true, allow = true)))
        }
        if (root == null) return Toggle(true, if (hasNoMedia) allowRule() else none, hasNoMedia)
        val special = specialPrefix(root.path, rel, hasNoMedia)
        return if (special != null) Toggle(false, allowRule(), true) else Toggle(false, FolderPermission.setFolder(rules, vol, rel, SCOPE, true), false)
    }
}
