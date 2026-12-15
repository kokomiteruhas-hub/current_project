package com.localify.app.domain.video

/**
 * Konteks sumber sesi pemutaran video: dicatat EKSPLISIT saat pemutaran dimulai oleh layar sumbernya (bukan ditebak dari antrean atau folder aktif) dan TIDAK berubah
 * ketika pengguna memilih video dari overlay rekomendasi. Hanya dipakai overlay rekomendasi; tidak memengaruhi antrean pemutar.
 */
sealed interface VideoPlaySource {
    /** Tidak diketahui (mis. notifikasi, Media Feed, pemulihan proses): overlay hanya menampilkan tab dasar. */
    data object None : VideoPlaySource

    /** Dimulai dari Home. Tidak punya tab sumber sendiri. */
    data object Home : VideoPlaySource

    /**
     * Folder yang sedang dilihat pengguna ([volume] dan [path] sudah dibakukan oleh [VideoTree.locationOf]; path kosong atau diakhiri "/").
     * [recursive] true bila diputar lewat "Putar semua"/"Acak" (cakupan antrean termasuk subfolder); false bila satu video dipilih (hanya isi folder itu).
     */
    data class Folder(val volume: String, val path: String, val name: String, val recursive: Boolean) : VideoPlaySource

    /** Playlist video sumber; nama diambil dari playlist saat overlay dibuka (ikut berganti nama, dan tab hilang bila playlist dihapus). */
    data class Playlist(val id: Long) : VideoPlaySource
}
