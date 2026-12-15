package com.localify.app.core.shortcut

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.localify.app.data.shortcut.ShortcutWidgetPrefs
import com.localify.app.domain.shortcut.ShortcutTarget

/** Teks item menu ⋮ untuk Widget Shortcut: menambah, atau menghapus bila tujuan sudah ada di widget (tanpa menyentuh folder/playlist sumber). */
fun widgetMenuLabel(inWidget: Boolean) = if (inWidget) "Hapus dari Widget Shortcut" else "Tambahkan ke Widget Shortcut"

/** Daftar tujuan di widget sebagai state Compose: menu ikut berubah saat item ditambah/dihapus. */
@Composable
fun rememberWidgetItems(): List<ShortcutTarget> {
    val items by ShortcutWidgetPrefs.items.collectAsState()
    return items
}
