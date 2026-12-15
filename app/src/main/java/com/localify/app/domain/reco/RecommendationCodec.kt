package com.localify.app.domain.reco

/** Penyandian riwayat id terpakai dan teks notifikasi rekomendasi (murni). Id lagu/video berupa sha1 heksadesimal; id berisi pemisah ditolak saat disandikan. */
object RecommendationCodec {
    private const val SEP = ","

    fun encodeIds(ids: List<String>): String = ids.filter { it.isNotBlank() && SEP !in it && '\n' !in it }.joinToString(SEP)

    fun decodeIds(stored: String?): List<String> = stored.orEmpty().split(SEP).map { it.trim() }.filter { it.isNotEmpty() }

    /** "m:ss" atau "h:mm:ss". */
    fun duration(ms: Long): String {
        val total = (ms.coerceAtLeast(0L) / 1000L)
        val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(java.util.Locale.US, h, m, s) else "%d:%02d".format(java.util.Locale.US, m, s)
    }

    /** (judul, isi) notifikasi lagu: "Judul — Artis" (tanpa artis: hanya judul). */
    fun songText(title: String, artist: String?): Pair<String, String> =
        "Rekomendasi lagu" to (if (artist.isNullOrBlank()) title else "$title — $artist")

    /** (judul, isi) notifikasi video: "Judul · m:ss". */
    fun videoText(title: String, durationMs: Long): Pair<String, String> = "Rekomendasi video" to "$title · ${duration(durationMs)}"
}

/** Identitas intent ketuk-notifikasi dan aturan memprosesnya sekali saja (murni; Intent Android dipetakan di MainActivity). */
object RecommendationIntent {
    const val ACTION = "com.localify.app.action.OPEN_RECOMMENDATION"
    const val EXTRA_KIND = "reco_kind"
    const val EXTRA_ID = "reco_id"
    const val EXTRA_NONCE = "reco_nonce"

    data class Request(val kind: RecoKind, val id: String, val nonce: String)

    /** null bila bukan intent rekomendasi atau datanya tidak lengkap. */
    fun parse(action: String?, kind: String?, id: String?, nonce: String?): Request? {
        if (action != ACTION) return null
        val k = RecoKind.fromId(kind) ?: return null
        if (id.isNullOrBlank() || nonce.isNullOrBlank()) return null
        return Request(k, id, nonce)
    }

    /** true bila nonce ini belum pernah diproses (nonce terakhir yang diproses disimpan permanen oleh pemanggil). */
    fun shouldHandle(nonce: String, lastHandled: String?): Boolean = nonce != lastHandled
}
