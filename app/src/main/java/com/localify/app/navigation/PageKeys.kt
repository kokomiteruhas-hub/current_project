package com.localify.app.navigation

import com.localify.app.domain.theme.PageKey

/**
 * Identitas halaman untuk latar per halaman (10.1e), dari konstanta [Routes] (stabil; bukan urutan atau posisi navigasi). Semua halaman detail memakai satu kunci.
 * null = halaman yang mengikuti latar global (Equalizer, Statistik, Trash, Theme Studio, dan route lain/baru).
 */
fun pageKeyOf(route: String?): PageKey? = when (route) {
    Routes.HOME -> PageKey.HOME
    Routes.SEARCH -> PageKey.SEARCH
    Routes.LIBRARY -> PageKey.LIBRARY
    Routes.SETTINGS -> PageKey.SETTINGS
    Routes.ALBUM, Routes.ARTIST, Routes.PLAYLIST, Routes.GENRE, Routes.FOLDER, Routes.SMART, Routes.VPLAYLIST -> PageKey.DETAIL
    else -> null
}
