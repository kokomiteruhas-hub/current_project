package com.localify.app.domain.lyrics

import com.localify.app.domain.ai.AiModelSpec

/**
 * Kamus kanji lengkap opsional (FU-37), dipasang pengguna seperti model AI. Hanya berkas yang ukuran dan
 * SHA-256-nya persis cocok yang diterima. Memakai ulang tipe [AiModelSpec] dan ModelInstaller yang sudah ada.
 */
object KanjiDictionaryCatalog {
    /**
     * kuromoji-ipadic-0.9.0.jar dari Maven Central (https://repo1.maven.org/maven2/com/atilika/kuromoji/kuromoji-ipadic/0.9.0/).
     * Ukuran dan SHA-256 dari berkas yang diuji (16 Nov 2026). Lisensi: kode Apache-2.0; data kamus dari
     * mecab-ipadic-2.7.0 (NAIST/ICOT, syarat tanpa-garansi ada di NOTICE.md dalam jar).
     */
    val IPADIC = AiModelSpec(
        id = "kuromoji-ipadic-0.9.0",
        displayName = "Kamus kanji lengkap (kuromoji-ipadic 0.9.0)",
        tier = "Opsional",
        fileName = "kuromoji-ipadic-0.9.0.jar",
        sizeBytes = 13_343_016L,
        sha256 = "24909fd751c0b439f7af5131b080eb65bc85062f0c4977ca4a71c76abe74e0b6",
        license = "Apache-2.0 (kode), mecab-ipadic NAIST/ICOT (data)"
    )
}
