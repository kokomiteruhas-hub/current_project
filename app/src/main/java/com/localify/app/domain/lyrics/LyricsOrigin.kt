package com.localify.app.domain.lyrics

/**
 * Nilai asal lirik yang tersimpan di database (kolom origin). Satu sumber untuk asal buatan AI; nilainya TIDAK
 * boleh diubah karena sudah tersimpan di data pengguna (tes memakai string mentah sebagai acuan independen).
 */
object LyricsOrigin {
    const val AI_GENERATED = "AI_GENERATED"
}
