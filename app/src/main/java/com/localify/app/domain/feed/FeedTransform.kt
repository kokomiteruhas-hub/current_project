package com.localify.app.domain.feed

/**
 * Matematika murni transformasi pemutar Media Feed. Satu progres `p` (0 = pemutar normal, 1 = Media Feed terbuka penuh) mengendalikan
 * semua properti secara kontinu; jari = `p` langsung (direct manipulation), lalu pegas menyelesaikan ke 0 atau 1 sesuai jarak dan kecepatan.
 */
object FeedTransform {
    /** Jarak swipe (dp) untuk progres 0 -> 1; dibatasi oleh jarak tempuh panel yang sebenarnya. */
    const val DRAG_DISTANCE_DP = 440f

    /** Kekakuan pegas settling (massa 1, redaman kritis = tanpa overshoot). */
    const val STIFFNESS = 190f

    /** Proyeksi ke depan (detik) dari kecepatan lepas jari untuk memutuskan tujuan settling. */
    const val LOOKAHEAD_SEC = 0.12f

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    /** Progres baru setelah jari bergeser [deltaPx] (positif = ke bawah): ke atas menaikkan progres, ke bawah menurunkan. */
    fun progressAfterDrag(p: Float, deltaPx: Float, distancePx: Float): Float =
        if (distancePx <= 0f) p else (p - deltaPx / distancePx).coerceIn(0f, 1f)

    /** Tujuan settling: proyeksi progres [LOOKAHEAD_SEC] ke depan; di atas 0,5 -> buka (1), selain itu tutup (0). [velocityPerSec] dalam progres/detik. */
    fun settleTarget(p: Float, velocityPerSec: Float): Float = if (p + velocityPerSec * LOOKAHEAD_SEC > 0.5f) 1f else 0f

    /** Elemen khusus pemutar normal memudar selama sepertiga awal transformasi. */
    fun alphaOut(p: Float): Float = (1f - p / 0.35f).coerceIn(0f, 1f)

    /** Elemen khusus mini player feed muncul pada separuh akhir transformasi. */
    fun alphaIn(p: Float): Float = ((p - 0.55f) / 0.45f).coerceIn(0f, 1f)
}

enum class MiniPlayerLayout { LEFT_TEXT, FULL_WIDTH }

/**
 * Hasil tata letak mini player video di atas Media Feed (dp). [videoWidthDp] tetap (tidak berubah menurut isi), hanya menyusut bila kolom ikon tidak muat.
 * Kolom di kanan video memuat teks (judul maks 3 baris + folder) dan ikon layar penuh/tutup bertumpuk vertikal; teks disembunyikan bila layar < 340 dp.
 */
data class MiniSpec(
    val videoLeftDp: Float,
    val videoWidthDp: Float,
    val videoHeightDp: Float,
    val columnWidthDp: Float,
    val showText: Boolean,
    /** Ikon layar penuh/tutup digambar di atas video (tata letak lebar penuh) alih-alih di kolom kanan. */
    val iconsOverVideo: Boolean,
    val titleMaxLines: Int
)

object MiniLayout {
    const val MARGIN_DP = 12f
    const val GAP_DP = 12f
    const val VIDEO_WIDTH_DP = 240f
    const val MIN_VIDEO_WIDTH_DP = 160f
    const val ICON_WIDTH_DP = 36f
    const val TEXT_MIN_SCREEN_DP = 340f
    const val MIN_TEXT_COLUMN_DP = 60f
    const val TITLE_MAX_LINES = 3

    /** Tinggi baris handle di atas video. */
    const val HANDLE_ROW_DP = 16f

    fun compute(screenWidthDp: Float, layout: MiniPlayerLayout): MiniSpec {
        if (layout == MiniPlayerLayout.FULL_WIDTH) {
            val w = (screenWidthDp - 2 * MARGIN_DP).coerceAtLeast(MIN_VIDEO_WIDTH_DP)
            return MiniSpec(MARGIN_DP, w, w * 9f / 16f, 0f, false, true, TITLE_MAX_LINES)
        }
        val roomForIcons = screenWidthDp - 2 * MARGIN_DP - GAP_DP - VIDEO_WIDTH_DP
        val videoW = if (roomForIcons >= ICON_WIDTH_DP) VIDEO_WIDTH_DP
        else (screenWidthDp - 2 * MARGIN_DP - GAP_DP - ICON_WIDTH_DP).coerceAtLeast(MIN_VIDEO_WIDTH_DP)
        val column = (screenWidthDp - 2 * MARGIN_DP - GAP_DP - videoW).coerceAtLeast(0f)
        val showText = screenWidthDp >= TEXT_MIN_SCREEN_DP && column >= MIN_TEXT_COLUMN_DP
        return MiniSpec(MARGIN_DP, videoW, videoW * 9f / 16f, column, showText, false, TITLE_MAX_LINES)
    }
}
