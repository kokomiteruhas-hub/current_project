package com.localify.app.domain.ui

/** Jenis halaman yang menentukan apakah bar sistem disembunyikan. Urutan deklarasi = prioritas (tertinggi dulu). */
enum class ImmersivePage { VIDEO_FULLSCREEN, LYRICS, MUSIC_NOW_PLAYING, VIDEO_LIBRARY, HOME, SETTINGS, SEARCH, THEME_STUDIO, OTHER }

/**
 * Saklar pengguna per halaman. Layar penuh video tidak punya saklar: selalu immersive. Sedang Diputar (musik) bawaan HIDUP;
 * Home, Library (semua tab), dan Pengaturan bawaan mati.
 */
data class ImmersiveSettings(
    val music: Boolean = true,
    val lyrics: Boolean = false,
    val library: Boolean = false,
    val home: Boolean = false,
    val settings: Boolean = false,
    /** Semua halaman mode imersif: true (bawaan) = status bar tampil transparan (hanya bar navigasi disembunyikan); false = status bar ikut disembunyikan penuh. Video layar penuh selalu sembunyi total; halaman non-imersif tidak terpengaruh. */
    val statusBarImmersive: Boolean = true
)

/** Kebijakan murni: apakah [page] ingin bar sistem disembunyikan. Tidak terkait orientasi, fullscreen/kotak, atau Visualizer. */
object ImmersivePolicy {
    fun wantsHidden(page: ImmersivePage, settings: ImmersiveSettings): Boolean = when (page) {
        ImmersivePage.VIDEO_FULLSCREEN -> true
        ImmersivePage.LYRICS -> settings.lyrics
        ImmersivePage.MUSIC_NOW_PLAYING -> settings.music
        ImmersivePage.VIDEO_LIBRARY -> settings.library
        ImmersivePage.HOME -> settings.home
        ImmersivePage.SETTINGS -> settings.settings
        ImmersivePage.SEARCH, ImmersivePage.THEME_STUDIO -> true // selalu immersive (tanpa saklar pengguna): hanya bar navigasi disembunyikan, status bar tampil transparan
        ImmersivePage.OTHER -> settings.home || settings.library || settings.settings // halaman tanpa saklar sendiri (detail Album/Artis/Playlist/Genre/Folder, Equalizer, dst.) ikut bila salah satu saklar Home/Library/Pengaturan hidup
    }
}

/**
 * Keadaan bar sistem: [SHOWN] semua tampil; [NAV_HIDDEN] hanya bar navigasi disembunyikan, status bar tetap tampil TRANSPARAN di atas latar edge-to-edge (halaman immersive biasa);
 * [HIDDEN_ALL] status bar dan bar navigasi disembunyikan (layar penuh video).
 */
enum class BarsMode { SHOWN, NAV_HIDDEN, HIDDEN_ALL }
