package com.localify.app.core.design

import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/**
 * true selama latar halaman memakai wallpaper (10.1e): blok permukaan yang menutupi latar dibuat transparan agar wallpaper terlihat di balik daftar,
 * dan bar bawah/mini player menjadi semi-transparan (pola daftar di atas wallpaper). Disediakan [com.localify.app.navigation.LocalifyApp] di sekitar Scaffold.
 */
val LocalWallpaperActive = compositionLocalOf { false }

/**
 * ListItem Localify: SAMA dengan Material3 [androidx.compose.material3.ListItem] (parameter dan perilaku), hanya wadahnya transparan saat [LocalWallpaperActive]
 * sehingga baris daftar tidak lagi menjadi blok gelap/terang yang menutupi wallpaper. Tanpa wallpaper tampilan tidak berubah. Dipakai lewat impor menggantikan versi M3.
 */
@Composable
fun ListItem(
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    overlineContent: (@Composable () -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    colors: ListItemColors = if (LocalWallpaperActive.current) ListItemDefaults.colors(containerColor = Color.Transparent) else ListItemDefaults.colors(),
    tonalElevation: Dp = ListItemDefaults.Elevation,
    shadowElevation: Dp = ListItemDefaults.Elevation
) = androidx.compose.material3.ListItem(headlineContent, modifier, overlineContent, supportingContent, leadingContent, trailingContent, colors, tonalElevation, shadowElevation)
