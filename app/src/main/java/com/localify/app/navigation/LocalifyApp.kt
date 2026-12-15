package com.localify.app.navigation

import androidx.lifecycle.withResumed
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import kotlinx.coroutines.launch
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.layout.onSizeChanged
import com.localify.app.core.window.ImmersiveBackButton
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.localify.app.feature.detail.AlbumDetailScreen
import com.localify.app.feature.detail.ArtistDetailScreen
import com.localify.app.feature.detail.FolderDetailScreen
import com.localify.app.feature.detail.GenreDetailScreen
import com.localify.app.feature.detail.PlaylistDetailScreen
import com.localify.app.feature.detail.SmartPlaylistDetailScreen
import com.localify.app.feature.equalizer.EqualizerScreen
import com.localify.app.feature.stats.StatisticsScreen
import com.localify.app.feature.home.HomeScreen
import com.localify.app.feature.library.LibraryScreen
import com.localify.app.feature.player.MiniPlayer
import com.localify.app.feature.video.VideoPip
import com.localify.app.feature.video.VideoPlayerHost
import com.localify.app.feature.video.VideoPlayerViewModel
import com.localify.app.feature.video.VideoUi
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.localify.app.feature.player.NowPlayingScreen
import com.localify.app.feature.search.SearchScreen
import com.localify.app.feature.settings.SettingsScreen

enum class TopLevelDestination(val route: String, val label: String, val icon: ImageVector) {
    Home(Routes.HOME, "Home", Icons.Default.Home),
    Search(Routes.SEARCH, "Search", Icons.Default.Search),
    Library(Routes.LIBRARY, "Your Library", Icons.Default.LibraryMusic),
    Settings(Routes.SETTINGS, "Settings", Icons.Default.Settings)
}

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun LocalifyApp() {
    val navController = rememberNavController()
    // Saklar immersive per halaman diteruskan ke pengelola bar sistem (milik MainActivity).
    val immersive by hiltViewModel<com.localify.app.feature.settings.ImmersiveViewModel>().settings.collectAsState()
    // Media Feed (Tahap F): saklar aktif dan tata letak mini player diikuti seluruh aplikasi.
    val feedSettings by hiltViewModel<com.localify.app.feature.settings.MediaFeedSettingsViewModel>().settings.collectAsState()
    LaunchedEffect(feedSettings.miniLayout) { VideoUi.feedLayout.value = feedSettings.miniLayout }
    LaunchedEffect(feedSettings.enabled) { if (!feedSettings.enabled) VideoUi.feedProgress.floatValue = 0f }
    val mainActivity = androidx.compose.ui.platform.LocalContext.current.let { c -> generateSequence(c) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<com.localify.app.MainActivity>().firstOrNull() }
    LaunchedEffect(immersive, mainActivity) { mainActivity?.systemBars?.updateSettings(immersive) }
    val navigator = remember(navController) { AppNavigator(navController) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val context = LocalContext.current
    val videoVm: VideoPlayerViewModel = hiltViewModel()
    val playback by videoVm.state.collectAsState()
    val inPip by VideoPip.inPip.collectAsState()
    // Lapisan dasar imersif untuk SELURUH aplikasi: halaman tanpa pendaftaran sendiri (detail Album/Artis/Playlist/Genre/Folder, Equalizer, rute baru) ikut saklar Home/Library/Pengaturan.
    // Halaman yang mendaftar sendiri tetap menang karena prioritasnya lebih tinggi (urutan ImmersivePage). Jendela PiP tidak menyembunyikan bar.
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.OTHER, active = !inPip)

    // Tab induk tetap tersorot saat berada di halaman detail (album/artis/playlist/...).
    var selectedTab by rememberSaveable { mutableStateOf(Routes.HOME) }
    // Tab induk diturunkan dari back stack (bukan hanya dari rute aktif): detail yang dibuka dari mana pun (termasuk shortcut) menyorot tab induk sebenarnya.
    val navStack by navController.currentBackStack.collectAsState()
    LaunchedEffect(navStack, currentRoute) {
        com.localify.app.domain.ui.NavTabs.activeTab(navStack.map { it.destination.route }, TopLevelDestination.entries.map { it.route })?.let { selectedTab = it }
    }
    var nowPlayingOpen by rememberSaveable { mutableStateOf(false) }
    // Shortcut Home Screen: hanya membuka halaman folder/playlist tujuan (tidak memutar). Tujuan yang sudah dihapus: pesan singkat, tetap di halaman sekarang.
    val shortcutPending by com.localify.app.core.shortcut.ShortcutNav.pending.collectAsState()
    val shortcutRoute = hiltViewModel<com.localify.app.feature.common.ShortcutRouteViewModel>()
    val shortcutContext = androidx.compose.ui.platform.LocalContext.current
    val shortcutLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    // Perpindahan tab: satu fungsi untuk bilah bawah DAN shortcut (tidak ada navigasi kedua).
    fun openTab(route: String) = navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    // Shortcut = langkah manual yang dipercepat: setel tab/lokasi Library (LibraryPrefs, sumber kebenaran UI), pindah tab seperti bilah bawah, lalu buka detail dengan navigator yang sama.
    // popBackStack ke akar tab membuang halaman detail lama yang dipulihkan tab itu, sehingga tujuan tidak menumpuk/duplikat.
    fun goFromShortcut(t: com.localify.app.domain.shortcut.ShortcutTarget) {
        com.localify.app.feature.library.LibraryPrefs.init(shortcutContext) // mulai dingin: tanpa ini nilai yang disetel di bawah tertimpa pemuatan preferensi saat Library pertama dibuat
        fun showTab(route: String) { openTab(route); navController.popBackStack(route, false) }
        fun showLibrary(tab: com.localify.app.domain.library.LibraryTabId) { com.localify.app.feature.library.LibraryPrefs.setLastTab(tab); showTab(Routes.LIBRARY) }
        when (t) {
            is com.localify.app.domain.shortcut.ShortcutTarget.Folder -> {
                com.localify.app.feature.library.LibraryPrefs.setLocation(com.localify.app.domain.library.LibraryTabId.FOLDERS, com.localify.app.feature.library.FolderLoc.ROOT) // tab Folders memulihkan folder terakhir sekali per proses
                showLibrary(com.localify.app.domain.library.LibraryTabId.FOLDERS); navigator.openFolder(t.id)
            }
            is com.localify.app.domain.shortcut.ShortcutTarget.Playlist -> { showLibrary(com.localify.app.domain.library.LibraryTabId.PLAYLISTS); navigator.openPlaylist(t.id) }
            is com.localify.app.domain.shortcut.ShortcutTarget.VideoPlaylist -> { showTab(Routes.HOME); navigator.openVideoPlaylist(t.id) } // kartu playlist video hanya ada di Home
            is com.localify.app.domain.shortcut.ShortcutTarget.MediaFolder -> {
                com.localify.app.feature.library.LibraryPrefs.setMediaMode(com.localify.app.feature.library.MediaMode.FOLDERS)
                com.localify.app.feature.library.LibraryPrefs.setLocation(com.localify.app.domain.library.LibraryTabId.MEDIA, com.localify.app.feature.library.FolderLoc(t.volume, t.path))
                showLibrary(com.localify.app.domain.library.LibraryTabId.MEDIA)
            }
        }
    }
    LaunchedEffect(shortcutPending) {
        val t = shortcutPending ?: return@LaunchedEffect
        // Navigasi hanya saat Activity RESUMED: intent yang tiba saat aplikasi masih kembali dari latar belakang dapat meninggalkan NavHost pada transisi yang macet (halaman lama tetap tampil).
        shortcutLifecycle.withResumed { }
        com.localify.app.core.shortcut.ShortcutNav.pending.value = null
        if (!shortcutRoute.exists(t)) {
            android.widget.Toast.makeText(shortcutContext, "Folder atau playlist ini sudah tidak tersedia.", android.widget.Toast.LENGTH_LONG).show(); return@LaunchedEffect
        }
        nowPlayingOpen = false // layar Sedang Diputar yang terbuka tidak boleh menutupi tujuan (sama seperti navigasi ke halaman lain)
        goFromShortcut(t)
    }
    // Media Feed Home: menu bawah menyusut dan memudar MENGIKUTI progres geser halaman (dibaca di fase layout, HomeFeedNavBarSlot); baru dilepas saat Feed terbuka penuh.
    val homeFeedFullyOpen by remember { androidx.compose.runtime.derivedStateOf { com.localify.app.feature.feed.HomeFeedUi.progress.floatValue >= 0.999f } }
    // Jendela mini video di Media Feed Home: tepat di atas bar Sedang Diputar (bukan melayang di tengah konten); berganti di separuh geser, perpindahan dianimasikan oleh rect pemutar.
    val homeFeedHalf by remember { androidx.compose.runtime.derivedStateOf { com.localify.app.feature.feed.HomeFeedUi.progress.floatValue > 0.5f } }
    val homeFeedOnHome = currentRoute == Routes.HOME && feedSettings.enabled
    val homeFeedHidesNav = homeFeedFullyOpen && homeFeedOnHome
    // Mengetuk video membuka layar Sedang Diputar (video tampil di kotak sampul).
    val openRequest by VideoUi.openNowPlaying.collectAsState()
    LaunchedEffect(openRequest) { if (openRequest) { nowPlayingOpen = true; VideoUi.openNowPlaying.value = false } }
    // Equalizer dibuka dari layar penuh video: tutup Sedang Diputar agar terlihat (video lanjut di jendela mini).
    LaunchedEffect(currentRoute) { if (currentRoute == Routes.EQUALIZER) nowPlayingOpen = false }
    // Warisan lanskap hanya berlaku selama Sedang Diputar terbuka dan bukan PiP; satu titik pelepasan untuk semua jalur penutupan (rute, PiP, dll.).
    val inheritLandscape by VideoUi.inheritLandscape.collectAsState()
    LaunchedEffect(nowPlayingOpen, inPip) { VideoUi.nowPlayingOpen.value = nowPlayingOpen && !inPip }
    // Minimize disengaja: progres 0 -> 1 (animasi dari nilai saat ini, jadi gestur header dilanjutkan tanpa lompatan), baru Sedang Diputar ditutup. Satu penutup untuk panah, Back, dan gestur.
    val minScope = androidx.compose.runtime.rememberCoroutineScope()
    val minimizing = remember { booleanArrayOf(false) }
    val minimizeNow: () -> Unit = {
        if (!minimizing[0]) {
            minimizing[0] = true
            minScope.launch {
                // Durasi sebanding dengan jarak yang tersisa: gestur yang sudah jauh selesai cepat, tombol/Back menempuh seluruh jarak.
                val from = VideoUi.minimizeProgress.floatValue
                val v0 = VideoUi.minimizeReleaseVelocity.also { VideoUi.minimizeReleaseVelocity = 0f }
                // Dari gestur (progres sudah > 0): pegas kritis membawa kecepatan lepas jari, jadi geseran singkat tidak berhenti dulu lalu melaju (patah). Tombol/Back: tween seperti semula.
                if (from > 0.001f) {
                    try { androidx.compose.animation.core.animate(from, 1f, initialVelocity = v0, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 380f)) { v, _ -> VideoUi.minimizeProgress.floatValue = v.coerceIn(0f, 1f) } }
                    finally { VideoUi.minimizeProgress.floatValue = 1f; nowPlayingOpen = false; minimizing[0] = false }
                    return@launch
                }
                try { androidx.compose.animation.core.animate(from, 1f, animationSpec = androidx.compose.animation.core.tween(if (playback.isVideo) (110 + 190 * (1f - from)).toInt() else (180 + 260 * (1f - from)).toInt(), easing = androidx.compose.animation.core.FastOutSlowInEasing)) { v, _ -> VideoUi.minimizeProgress.floatValue = v } }
                finally { nowPlayingOpen = false; minimizing[0] = false }
            }
        }
    }
    // Setelah lapisan selesai keluar, progres dikembalikan ke 0 (tidak mengganggu pembukaan berikutnya yang memulai dari 1).
    LaunchedEffect(nowPlayingOpen, inPip) { if (!(nowPlayingOpen && !inPip)) { kotlinx.coroutines.delay(450); VideoUi.minimizeProgress.floatValue = 0f } }
    LaunchedEffect(inheritLandscape, nowPlayingOpen, inPip) { if (inheritLandscape && (!nowPlayingOpen || inPip)) VideoUi.inheritLandscape.value = false }

    // Android 13+: izin notifikasi dibutuhkan agar kontrol media tampil di notification shade.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("localify_ui", Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !prefs.getBoolean("notificationPermissionAsked", false) &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            prefs.edit().putBoolean("notificationPermissionAsked", true).apply() // jangan menanyakan di setiap pembukaan
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Rekomendasi header diperbarui bila aplikasi kembali setelah cukup lama di latar (ambang dari Pengaturan; diamati lewat siklus hidup activity).
    val activity = remember(context) { context.findActivityOrNull() }
    androidx.compose.runtime.DisposableEffect(activity) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> com.localify.app.domain.home.FeaturedRefresh.onAppStopped(android.os.SystemClock.elapsedRealtime())
                androidx.lifecycle.Lifecycle.Event.ON_START -> com.localify.app.domain.home.FeaturedRefresh.onAppStarted(android.os.SystemClock.elapsedRealtime())
                else -> Unit
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    com.localify.app.core.window.UiPrefs.init(context)
    val windowAlpha by com.localify.app.core.window.UiPrefs.windowAlphaCustom.collectAsState()
    // Wallpaper yang berlaku untuk route aktif (halaman > global > tema); dihitung sekali dan dipakai layer latar, ListItem transparan, dan bar bawah.
    val studioDraft by com.localify.app.feature.theme.StudioDraftPreview.override.collectAsState()
    // Di rute Theme Studio, latar root mengikuti DRAF Studio (renderer dan scrim yang sama); rute lain tetap konfigurasi tersimpan.
    val savedWallpaper = com.localify.app.feature.theme.rememberResolvedWallpapers().forPage(pageKeyOf(currentRoute))
    val wallpaperNow = if (currentRoute == Routes.THEME_STUDIO && studioDraft != null) studioDraft!!.layer else savedWallpaper
    // Live preview penuh (Studio): di rute Theme Studio seluruh aplikasi (latar, bar, teks, kontrol) memakai skema warna DRAF; satu pemanggilan MaterialTheme tetap (state tidak reset); di luar Studio sama dengan skema aktif.
    val studioSchemeState by com.localify.app.feature.theme.StudioDraftPreview.scheme.collectAsState()
    val studioScheme = if (currentRoute == Routes.THEME_STUDIO) studioSchemeState else null
    CompositionLocalProvider(LocalAppNavigator provides navigator, com.localify.app.core.window.LocalWindowAlpha provides windowAlpha, com.localify.app.core.design.LocalWallpaperActive provides (wallpaperNow != null)) { com.localify.app.feature.files.ProvideFileActions { MaterialTheme(colorScheme = studioScheme ?: MaterialTheme.colorScheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        Box(Modifier.fillMaxSize()) {
            // Wallpaper latar global (10.1d): di BELAKANG Scaffold; bila ada, Scaffold transparan sehingga halaman memperlihatkannya. Bar bawah dan mini player tetap opak.
            // Layer mengikuti ROUTE AKTIF (target navigasi, bukan halaman sebelumnya): halaman > global > tema; tanpa backdrop kedua.
            val wallpaper = wallpaperNow
            if (wallpaper != null) com.localify.app.feature.theme.WallpaperBackdrop(wallpaper, Modifier.fillMaxSize())
            Scaffold(
                containerColor = if (wallpaper != null) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground, // container transparan membuat contentColor otomatis tak terdefinisi (teks hitam); tetapkan eksplisit
                bottomBar = {
                    // Di jendela PiP hanya video yang tampil (tanpa mini player dan menu bawah).
                    if (!inPip) Column(if (currentRoute == Routes.THEME_STUDIO) Modifier.navigationBarsPadding().onSizeChanged { VideoUi.studioBottomBarPx.intValue = it.height } else Modifier) { // Studio menyembunyikan NavigationBar (yang biasanya menangani inset bawah) saat edge-to-edge
                        // Saat video aktif, mini player membuka pemutar video; selain itu Now Playing musik.
                        // Tinggi bar Sedang Diputar diukur (stabil, tidak berubah selama geser halaman) untuk jendela mini video Media Feed Home: tepat di atas bar ini.
                        Box(Modifier.onSizeChanged { VideoUi.miniPlayerHeightPx.intValue = it.height }) { MiniPlayer(onExpand = { nowPlayingOpen = true }) }
                        // Media Feed Home: menu bawah menyusut + memudar mengikuti geser halaman (HomeFeedNavBarSlot menjaga ruang inset bilah navigasi sistem); mini player (akses Sedang Diputar) tetap.
                        // Theme Studio (10.1d-2C): layar penuh dengan tombol Kembali dan bilah Terapkan sendiri; menu bawah disembunyikan agar area pengaturan lega (dan draf tidak terbuang tak sengaja oleh pindah tab). Mini player tetap tampil.
                        if (currentRoute != Routes.THEME_STUDIO) com.localify.app.feature.feed.HomeFeedNavBarSlot(active = homeFeedOnHome) { if (!homeFeedHidesNav) NavigationBar(containerColor = if (wallpaper != null) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f) else androidx.compose.material3.NavigationBarDefaults.containerColor) {
                            TopLevelDestination.entries.forEach { item ->
                                NavigationBarItem(
                                    selected = selectedTab == item.route,
                                    onClick = {
                                        // Tab hanya membuka tujuannya (bukan tombol Kembali): naik tingkat memakai tombol Kembali sistem/aplikasi.
                                        openTab(item.route)
                                    },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label) }
                                )
                            }
                        } }
                    }
                }
            ) { padding ->
                // Di jendela PiP (mis. 192x108 dp) hanya video yang tampil: menyusun daftar (ListItem) di lebar sekecil itu membuat lebar negatif dan crash.
                // Back stack tetap dipegang navController, jadi kembali dari PiP mengembalikan halaman yang sama.
                // Immersive di Library video: tombol Kembali sistem tersembunyi, jadi tombol Kembali sendiri di pojok kanan bawah (ruangnya disisihkan agar tidak menimpa daftar).
                val fullscreenNow by VideoUi.fullscreen.collectAsState()
                val libBack = com.localify.app.core.window.rememberImmersiveHidden() && !nowPlayingOpen && !inPip && !fullscreenNow && currentRoute != Routes.HOME && currentRoute != Routes.THEME_STUDIO // Studio punya panah Kembali sendiri; tombol overlay akan menutupi tombol Terapkan
                Box(Modifier.fillMaxSize()) {
                if (inPip) Box(Modifier.padding(padding)) else androidx.compose.animation.SharedTransitionLayout(Modifier.fillMaxSize()) { androidx.compose.runtime.CompositionLocalProvider(com.localify.app.feature.playlist.LocalPlaylistSharedScope provides this) { NavHost(
                    navController = navController,
                    startDestination = Routes.HOME,
                    // tombol Kembali immersive menimpa isi (overlay): daftar Library menyisakan ruang akhir sendiri lewat contentPadding; halaman detail/Equalizer disisakan di sini.
                    modifier = Modifier.padding(padding).then(if (libBack && currentRoute in setOf(Routes.ALBUM, Routes.ARTIST, Routes.PLAYLIST, Routes.GENRE, Routes.FOLDER, Routes.SMART, Routes.EQUALIZER)) Modifier.padding(bottom = com.localify.app.core.window.ImmersiveBackSpace) else Modifier)
                ) {
                    composable(Routes.HOME,
                        exitTransition = { if (targetState.destination.route == Routes.VPLAYLIST) androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(220)) else null },
                        popEnterTransition = { if (initialState.destination.route == Routes.VPLAYLIST) androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) else null }
                    ) { androidx.compose.runtime.CompositionLocalProvider(com.localify.app.feature.playlist.LocalPlaylistVisibilityScope provides this) { com.localify.app.feature.feed.HomeFeedContainer(feedSettings.enabled) { HomeScreen() } } }
                    composable(Routes.VPLAYLIST, listOf(navArgument("vplaylistId") { type = NavType.LongType }),
                        enterTransition = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) },
                        popExitTransition = { androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(220)) }
                    ) { e -> androidx.compose.runtime.CompositionLocalProvider(com.localify.app.feature.playlist.LocalPlaylistVisibilityScope provides this) { com.localify.app.feature.playlist.VideoPlaylistDetailScreen(e.arguments?.getLong("vplaylistId") ?: 0L) } }
                    composable(Routes.SEARCH) { SearchScreen() }
                    composable(Routes.LIBRARY) { LibraryScreen() }
                    composable(Routes.SETTINGS) { SettingsScreen() }
                    composable(Routes.ALBUM, listOf(navArgument("albumId") { type = NavType.LongType })) { AlbumDetailScreen() }
                    composable(Routes.ARTIST, listOf(navArgument("artistId") { type = NavType.LongType })) { ArtistDetailScreen() }
                    composable(Routes.PLAYLIST, listOf(navArgument("playlistId") { type = NavType.LongType })) { PlaylistDetailScreen() }
                    composable(Routes.GENRE, listOf(navArgument("genre") { type = NavType.StringType })) { GenreDetailScreen() }
                    composable(Routes.FOLDER, listOf(navArgument("folderId") { type = NavType.LongType })) { FolderDetailScreen() }
                    composable(Routes.SMART, listOf(navArgument("type") { type = NavType.StringType })) { SmartPlaylistDetailScreen() }
                    composable(Routes.EQUALIZER) { EqualizerScreen() }
                    composable(Routes.STATISTICS) { StatisticsScreen() }
                    composable(Routes.TRASH) { com.localify.app.feature.files.TrashScreen() }
                    composable(Routes.TAG_EDITOR, listOf(navArgument("songId") { type = NavType.StringType })) { com.localify.app.feature.tags.TagEditorScreen() }
                    composable(Routes.HISTORY) { com.localify.app.feature.history.HistoryScreen() }
                    composable(Routes.BACKUP_RESTORE) { com.localify.app.feature.settings.BackupRestoreScreen() }
                    composable(Routes.STORAGE_USAGE) { com.localify.app.feature.settings.StorageUsageScreen() }
                    composable(Routes.DIAGNOSTICS) { com.localify.app.feature.settings.DiagnosticsScreen() }
                    composable(Routes.THEME_STUDIO) { com.localify.app.feature.theme.ThemeStudioScreen(onClose = { navController.popBackStack() }) }
                }
                }}
                if (libBack) Box(Modifier.fillMaxSize().padding(padding)) {
                    val miniAvoid by VideoUi.miniWindowBounds.collectAsState()
                    ImmersiveBackButton(avoid = miniAvoid) { if (!LibraryBackBridge.tryUp()) navController.popBackStack() }
                }
                }
            }

            // Transisi mini player -> Now Playing: geser naik + fade; tombol Back/Tutup menurunkannya.
            AnimatedVisibility(
                visible = nowPlayingOpen && !inPip,
                // Masuk DAN keluar digerakkan progres minimize (lihat di bawah): satu-satunya animasi pada lapisan ini. Keluar tanpa transisi sendiri: minimize sudah selesai di progres 1 sebelum lapisan dilepas,
                // dan lapisan yang dilepas seketika berarti pembukaan berikutnya SELALU menyusun ulang isinya (progres mulai dari 1). Transisi keluar bawaan sebelumnya membuat lapisan bertahan; bila dibuka kembali
                // saat masih keluar, efek pembuka tidak berjalan lagi dan progres terkunci di 1 (lapisan tak terlihat dan menolak gestur) sampai aplikasi dimulai ulang.
                enter = androidx.compose.animation.EnterTransition.None,
                exit = androidx.compose.animation.ExitTransition.None
            ) {
                // Media Feed (Tahap B): hanya di layar Sedang Diputar potret dan bukan layar penuh video. Pemutar normal memudar menurut progres
                // transformasi (alpha saja, jadi batas kotak sampul yang dilaporkan tidak bergeser); lapisan feed digambar di atasnya.
                val feed = com.localify.app.feature.feed.rememberMediaFeedController()
                val portrait = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
                val fullNow by VideoUi.fullscreen.collectAsState()
                val feedAvailable = portrait && feedSettings.enabled
                // Menutup Now Playing mengembalikan feed ke tertutup; masuk/keluar layar penuh (mis. Shorts) mempertahankan posisi feed.
                androidx.compose.runtime.DisposableEffect(Unit) { onDispose { VideoUi.feedProgress.floatValue = 0f } }
                val openish by com.localify.app.feature.feed.rememberFeedOpenish()
                val navBottom = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.foundation.layout.WindowInsets.Companion.navigationBars.getBottom(this).toDp() }
                val peek = 22.dp + navBottom // hanya garis handle di atas bilah navigasi (di bawah baris ikon), bukan panel tinggi
                androidx.compose.runtime.SideEffect { VideoUi.feedHandleDp.floatValue = if (feedAvailable) peek.value else 0f }
                // Latar opak di belakang layar Sedang Diputar yang memudar: Home di belakangnya tidak boleh tembus saat feed ditarik (prototipe: latar tetap gelap).
                // Progres minimize (0 penuh .. 1 mini): dibuka dari 1 -> 0 (kebalikan minimize); gestur header / tombol menggerakkannya 0 -> 1. Dibaca hanya di fase gambar.
                androidx.compose.runtime.remember { VideoUi.minimizeProgress.floatValue = 1f; true }
                LaunchedEffect(Unit) {
                    try { androidx.compose.animation.core.animate(VideoUi.minimizeProgress.floatValue, 0f, animationSpec = androidx.compose.animation.core.tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { v, _ -> VideoUi.minimizeProgress.floatValue = v } }
                    finally { if (nowPlayingOpen) VideoUi.minimizeProgress.floatValue = 0f }
                }
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val q = VideoUi.minimizeProgress.floatValue
                        if (q > 0f) {
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) // mengecil menuju mini player di dasar layar
                            if (playback.isVideo) {
                                val s = 1f - 0.8f * q; scaleX = s; scaleY = s
                                alpha = (1f - q / 0.3f).coerceIn(0f, 1f) // isi NP hilang cepat; video terus mengecil ke PiP sendiri
                                shape = androidx.compose.foundation.shape.RoundedCornerShape((20f * q).dp); clip = true
                            } else {
                                // Musik: ukuran tetap, ikut turun bersama jari dan makin memudar semakin ke bawah.
                                translationY = size.height * 0.45f * q
                                alpha = (1f - (q - 0.65f) / 0.35f).coerceIn(0f, 1f) // mulai memudar setelah 65 % geseran
                            }
                        }
                    }.background(MaterialTheme.colorScheme.background)
                ) {
                    Box(
                        Modifier.fillMaxSize()
                            // Transformasi komponen (prototipe) dilakukan per blok di NowPlayingScreen (feedFadeOut/feedMoveTo); lapisan ini tidak digeser, diskalakan, atau dipudarkan.
                    ) { NowPlayingScreen(onCollapse = minimizeNow) }
                    if (feedAvailable) {
                        // Pemutar normal yang sudah memudar tidak boleh menerima sentuhan selama feed terbuka.
                        if (openish) Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } })
                        com.localify.app.feature.feed.MediaFeedLayer(feed, peekHeight = peek)
                    }
                }
            }

            // Pemutar video terpadu (Phase 9.3): layar penuh, jendela mini, atau PiP. Hanya tampil bila item video aktif.
            // Theme Studio menyembunyikan menu navigasi: jendela mini turun tepat di atas mini player (inset terukur), bergerak halus lewat animasi rect pemutar.
            val studioBar = VideoUi.studioBottomBarPx.intValue
            // Saat Feed Home terbuka menu bawah hilang: bar Sedang Diputar duduk tepat di atas inset bilah navigasi sistem.
            val miniGap = VideoUi.miniPlayerHeightPx.intValue.let { h -> if (h > 0) h + androidx.compose.foundation.layout.WindowInsets.navigationBars.getBottom(androidx.compose.ui.platform.LocalDensity.current) else 0 }
            VideoPlayerHost(bottomInset = if (currentRoute == Routes.THEME_STUDIO && studioBar > 0) with(androidx.compose.ui.platform.LocalDensity.current) { studioBar.toDp() }
                else if (homeFeedHalf && homeFeedOnHome && miniGap > 0) with(androidx.compose.ui.platform.LocalDensity.current) { miniGap.toDp() } else 150.dp)
            // Transisi kartu rekomendasi Media Feed (di atas pemutar agar terlihat saat tujuannya layar penuh).
            com.localify.app.feature.feed.FeedFlyOverlay()
            com.localify.app.feature.video.ShortsRevealDriver()
            com.localify.app.feature.video.ShortsFlyOverlay()
        }
    } } }
}

private tailrec fun Context.findActivityOrNull(): androidx.activity.ComponentActivity? = when (this) {
    is androidx.activity.ComponentActivity -> this
    is android.content.ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

/** Jarak geser naik layar Sedang Diputar saat feed dibuka (dp); prototipe: judul -36, info lagu/kontrol -60. */
private const val NP_SHIFT_DP = 60f
