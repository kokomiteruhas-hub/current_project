package com.localify.app.navigation

import android.net.Uri
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavController
import com.localify.app.domain.model.SmartPlaylist

object Routes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val ALBUM = "album/{albumId}"
    const val ARTIST = "artist/{artistId}"
    const val PLAYLIST = "playlist/{playlistId}"
    const val GENRE = "genre/{genre}"
    const val FOLDER = "folder/{folderId}"
    const val SMART = "smart/{type}"
    const val EQUALIZER = "equalizer"
    const val STATISTICS = "statistics"
    const val TRASH = "trash"
    const val VPLAYLIST = "vplaylist/{vplaylistId}"
    const val THEME_STUDIO = "theme_studio"
    const val BACKUP_RESTORE = "backup_restore"
    const val STORAGE_USAGE = "storage_usage"
    const val DIAGNOSTICS = "diagnostics"
    const val TAG_EDITOR = "tag_editor/{songId}"
    const val HISTORY = "history"
}

/** Navigasi ke halaman detail. Dipakai lewat [LocalAppNavigator] oleh komponen bersama. */
class AppNavigator(private val navController: NavController) {
    fun back() { navController.popBackStack() }
    fun openAlbum(id: Long) = open("album/$id")
    fun openArtist(id: Long) = open("artist/$id")
    fun openPlaylist(id: Long) = open("playlist/$id")
    fun openGenre(name: String) = open("genre/${Uri.encode(name)}")
    fun openFolder(id: Long) = open("folder/$id")
    fun openSmartPlaylist(type: SmartPlaylist) = open("smart/${type.name}")
    fun openEqualizer() = open("equalizer")
    fun openStatistics() = open("statistics")
    fun openTrash() = open("trash")
    fun openThemeStudio() = open(Routes.THEME_STUDIO)
    fun openBackupRestore() = open(Routes.BACKUP_RESTORE)
    fun openStorageUsage() = open(Routes.STORAGE_USAGE)
    fun openDiagnostics() = open(Routes.DIAGNOSTICS)
    fun openHistory() = open(Routes.HISTORY)
    fun openTagEditor(songId: String) = open("tag_editor/${Uri.encode(songId)}")
    fun openVideoPlaylist(id: Long) = open("vplaylist/$id")

    private fun open(route: String) = navController.navigate(route) { launchSingleTop = true }
}

val LocalAppNavigator = staticCompositionLocalOf<AppNavigator> {
    error("AppNavigator belum disediakan")
}
