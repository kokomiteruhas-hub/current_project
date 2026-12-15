package com.localify.app.domain.ai

/** Satu model AI resmi yang dikenal aplikasi. Hanya model di katalog ini yang diterima saat impor. */
data class AiModelSpec(
    val id: String,
    val displayName: String,
    val tier: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val license: String
)

object ModelCatalog {
    /**
     * Kandidat H1 (Spike 8.0): Whisper base multilingual q5_1.
     * Ukuran dan SHA-256 diverifikasi pada berkas yang diimpor di HP uji.
     */
    val BASE = AiModelSpec(
        id = "whisper-base-q5_1",
        displayName = "Whisper base (q5_1)",
        tier = "Hemat",
        fileName = "ggml-base-q5_1.bin",
        sizeBytes = 59_707_625L,
        sha256 = "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898",
        license = "MIT"
    )

    /**
     * Whisper small multilingual q5_1 (tier Standar). Ukuran dan SHA-256 dari repositori resmi
     * ggerganov/whisper.cpp; dicocokkan pada berkas di HP uji (16 Nov 2026).
     */
    val SMALL = AiModelSpec(
        id = "whisper-small-q5_1",
        displayName = "Whisper small (q5_1)",
        tier = "Standar",
        fileName = "ggml-small-q5_1.bin",
        sizeBytes = 190_085_487L,
        sha256 = "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb",
        license = "MIT"
    )

    val all: List<AiModelSpec> = listOf(BASE, SMALL)

    fun byId(id: String): AiModelSpec? = all.firstOrNull { it.id == id }
}
