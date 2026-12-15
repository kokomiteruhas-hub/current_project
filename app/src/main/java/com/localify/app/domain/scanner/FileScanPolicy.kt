package com.localify.app.domain.scanner

/**
 * Keputusan penelusuran folder berbasis jalur file (izin "Akses semua berkas"). Murni, dites di JVM.
 *
 * Folder "khusus" = bernama titik atau berisi `.nomedia` (beserta seluruh subpohonnya). Folder khusus bersifat OPT-IN: hanya dipindai bila
 * saklar global "Sertakan Folder Tersembunyi dan .nomedia" menyala DAN pengguna mencentangnya (aturan izin eksplisit yang mencakup folder itu).
 * Folder biasa mengikuti perilaku yang sudah ada (diizinkan kecuali dikecualikan oleh Folder Rules).
 */
object FileScanPolicy {
    /** [descend]: telusuri isi folder. [indexHere]: berkas media langsung di folder ini boleh diindeks. [specialPrefix]: awalan folder khusus pertama pada rantai (untuk anak). */
    data class Decision(val descend: Boolean, val indexHere: Boolean, val specialPrefix: String?)

    /**
     * @param relPath path folder terbakukan (huruf kecil, diakhiri "/", "" = akar volume)
     * @param inheritedSpecial awalan folder khusus pertama pada rantai induk (null = belum ada)
     */
    fun decide(
        isRoot: Boolean, name: String, hasNoMedia: Boolean, includeHidden: Boolean,
        volume: String, relPath: String, inheritedSpecial: String?, rules: Collection<FolderRule>
    ): Decision {
        val special = inheritedSpecial ?: if (hasNoMedia || (!isRoot && DirectoryPolicy.isHiddenName(name))) relPath else null
        if (special == null) return Decision(descend = true, indexHere = true, specialPrefix = null)
        if (!includeHidden) return Decision(false, false, special)
        val vol = CanonicalKey.normalizeVolume(volume)
        // Eligible: ada aturan IZINKAN eksplisit pada folder khusus itu atau di bawahnya (anak yang diizinkan boleh berada di dalamnya).
        val eligible = rules.any { it.allow && (it.volume == null || it.volume == vol) && it.path.startsWith(special) }
        if (!eligible) return Decision(false, false, special)
        // Berkas di folder ini hanya diindeks bila aturan terdekat yang mencakupnya adalah IZINKAN.
        val effective = FolderRuleMatcher.effectiveRule(rules, volume, relPath, RuleScope.ALL)
        return Decision(descend = true, indexHere = effective?.allow == true, specialPrefix = special)
    }
}
