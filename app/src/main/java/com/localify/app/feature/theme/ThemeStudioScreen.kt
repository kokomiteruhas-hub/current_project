package com.localify.app.feature.theme

import com.localify.app.core.window.imeAvoid
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.material3.Slider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.LocalifyColorSchemes
import com.localify.app.core.design.LocalifyShapes
import com.localify.app.core.design.LocalifyTypography
import com.localify.app.core.design.Spacing
import com.localify.app.domain.theme.BuiltInPresets
import com.localify.app.domain.theme.ThemeJson
import com.localify.app.domain.theme.ThemeMode
import com.localify.app.domain.theme.ThemePreset
import com.localify.app.domain.theme.ThemeResolver
import com.localify.app.domain.theme.ThemeStudioLogic
import com.localify.app.domain.theme.ThemeStudioLogic.Field

private val DYNAMIC_AVAILABLE = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Theme Studio (10.1b): editor tema berbasis draf dengan pratinjau langsung (MaterialTheme lokal dari Theme Engine yang sama). Tema aktif aplikasi tidak
 * berubah sebelum Apply; keluar dengan perubahan yang belum diterapkan meminta konfirmasi.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun ThemeStudioScreen(onClose: () -> Unit, vm: ThemeStudioViewModel = hiltViewModel()) {
    val draft by vm.draft.collectAsStateWithLifecycle()
    val dirty by vm.dirty.collectAsStateWithLifecycle()
    val applying by vm.applying.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    com.localify.app.core.window.TransparentStatusBarEffect()
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.THEME_STUDIO)
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val leave = { if (dirty) confirmLeave = true else onClose() }
    BackHandler(onBack = leave)

    var previewOpen by rememberSaveable { mutableStateOf(true) }
    val wallpapersNow by vm.wallpapers.collectAsStateWithLifecycle()
    // Tab halaman yang sedang diedit/dipratinjau (null = Global); juga menentukan latar seluruh Studio dan sasaran gestur.
    var previewPageName by rememberSaveable { mutableStateOf<String?>(null) }
    val previewPage = com.localify.app.domain.theme.PageKey.entries.firstOrNull { it.name == previewPageName }
    // Latar seluruh Studio mengikuti DRAF (layer halaman terpilih / Global dari ResolvedWallpapers yang sama dengan kartu pratinjau); dilepas saat Studio keluar -> latar kembali ke konfigurasi tersimpan.
    val draftBackdrop = remember(draft, wallpapersNow, previewPage) { com.localify.app.domain.theme.ResolvedWallpapers.of(draft, wallpapersNow).forPage(previewPage) }
    androidx.compose.runtime.LaunchedEffect(draftBackdrop) { StudioDraftPreview.override.value = StudioDraftPreview.Holder(draftBackdrop) }
    // Skema warna DRAF (hanya bergantung pada mode/Dynamic/aksen/palet, bukan wallpaper) untuk seluruh Studio.
    val schemeDark = LocalifyColorSchemes.isDark(draft, isSystemInDarkTheme())
    val schemeCtx = LocalContext.current
    val draftScheme = remember(draft.mode, draft.dynamic, draft.accent, draft.colors, schemeDark) { LocalifyColorSchemes.build(schemeCtx, draft, schemeDark) }
    androidx.compose.runtime.LaunchedEffect(draftScheme) { StudioDraftPreview.scheme.value = draftScheme }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { StudioDraftPreview.override.value = null; StudioDraftPreview.scheme.value = null } }
    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    // Ruang kerja (10.1d-2C): yang menempel hanya header 44 dp + pratinjau kompak (dapat diciutkan); bilah Batal/Terapkan hanya muncul saat ada perubahan; menu bawah
    // aplikasi disembunyikan di Studio. Landscape: pratinjau di kiri, daftar pengaturan memenuhi tinggi layar di kanan.
    // Bagian lipat (10.1d-2C revisi): hanya "Preset" terbuka saat awal; bagian lain tinggal satu baris judul + ringkasan sampai dibuka (banyak boleh terbuka sekaligus).
    var openSections by rememberSaveable { mutableStateOf("preset") }
    fun isOpen(k: String) = openSections.split(',').contains(k)
    fun toggle(k: String) { openSections = openSections.split(',').filter { it.isNotEmpty() }.let { if (k in it) it - k else it + k }.joinToString(",") }
    var pageMenu by remember { mutableStateOf(false) }
    val previewBlock: @Composable (Modifier) -> Unit = { m ->
        val gestureMeta = ThemeStudioLogic.specOf(draft, previewPage)?.wallpaperId?.let { wid -> wallpapersNow.firstOrNull { it.id == wid } } // halaman yang masih mengikuti Global: tanpa gestur (edit lewat tab Global)
        Box(m) {
            ThemePreview(draft, com.localify.app.domain.theme.ResolvedWallpapers.of(draft, wallpapersNow).forPage(previewPage), Modifier.fillMaxWidth(), onGesture = if (gestureMeta == null) null else { pan, zoom, cw, ch -> vm.edit { ThemeStudioLogic.applyGesture(it, pan.x, pan.y, zoom, cw, ch, gestureMeta.width, gestureMeta.height, previewPage) } })
            // Pilih halaman yang dipratinjau (menggantikan baris chip yang memakan satu bagian penuh).
            Box(Modifier.align(Alignment.TopEnd).padding(14.dp)) {
                androidx.compose.material3.AssistChip(onClick = { pageMenu = true }, label = { Text(previewPage?.let(::pageLabel) ?: "Global", maxLines = 1) },
                    trailingIcon = { Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp)) })
                androidx.compose.material3.DropdownMenu(expanded = pageMenu, onDismissRequest = { pageMenu = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Global") }, onClick = { pageMenu = false; previewPageName = null })
                    com.localify.app.domain.theme.PageKey.entries.forEach { k -> androidx.compose.material3.DropdownMenuItem(text = { Text(pageLabel(k)) }, onClick = { pageMenu = false; previewPageName = k.name }) }
                }
            }
        }
    }
    val settingsList: @Composable (Modifier) -> Unit = { m ->
        // Jendela video mini (kanan bawah) tidak boleh menutupi kontrol: bagian bawah daftar dipotong sampai tepi atas jendela mini (bila tumpang tindih), sisa tinggi minimal terjaga.
        val miniWindow by com.localify.app.feature.video.VideoUi.miniWindowBounds.collectAsStateWithLifecycle()
        var listBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        val listDensity = androidx.compose.ui.platform.LocalDensity.current
        val cutPx = miniWindow?.let { mw -> listBounds?.let { o -> ThemeStudioLogic.miniCut(o.top, o.bottom, mw.top, with(listDensity) { 12.dp.toPx() }, with(listDensity) { 96.dp.toPx() }) } } ?: 0f
        Box(m.onGloballyPositioned { listBounds = it.boundsInRoot() }) {
        LazyColumn(Modifier.fillMaxSize().padding(bottom = with(listDensity) { cutPx.toDp() }), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = Spacing.sm)) {
            item { CollapsibleHeader("Preset", draft.name, isOpen("preset")) { toggle("preset") } }
            if (isOpen("preset")) {
                item {
                    val presets = config.allPresets().filter { DYNAMIC_AVAILABLE || !it.dynamic }
                    // Membungkus (FlowRow): preset "Kustom" dan buatan sendiri langsung terlihat tanpa geser horizontal.
                    FlowRow(Modifier.padding(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        presets.forEach { p -> key(p.id) {
                            FilterChip(selected = draft.id == p.id && ThemeStudioLogic.sameLook(draft, p), onClick = { vm.select(p) }, label = { Text(p.name, maxLines = 1) })
                        } }
                    }
                }
                item { PresetManager(vm, draft, config) }
            }
            item { CollapsibleHeader("Mode dan warna", modeLabel(draft.mode) + if (draft.dynamic) " · dinamis" else "", isOpen("theme")) { toggle("theme") } }
            if (isOpen("theme")) {
                item {
                    Row(Modifier.padding(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM).forEach { mode ->
                            FilterChip(selected = draft.mode == mode, onClick = { vm.edit { ThemeStudioLogic.setMode(it, mode) } }, label = { Text(modeLabel(mode)) })
                        }
                    }
                }
                if (DYNAMIC_AVAILABLE) item {
                    ListItem(
                        headlineContent = { Text("Dynamic Color") },
                        supportingContent = { Text("Warna dari wallpaper sistem (Android 12+). Warna kustom di bawah dimatikan saat aktif.") },
                        trailingContent = { Switch(draft.dynamic, { on -> vm.edit { ThemeStudioLogic.setDynamic(it, on) } }) }
                    )
                }
                item { ColorsEditor(draft, vm) }
            }
            item { CollapsibleHeader("Galeri wallpaper", "${wallpapersNow.size}/${com.localify.app.domain.theme.WallpaperLogic.MAX_WALLPAPERS}" + (wallpapersNow.firstOrNull { it.id == draft.global.wallpaperId }?.let { " · dipilih: ${it.name}" } ?: ""), isOpen("gallery")) { toggle("gallery") } }
            if (isOpen("gallery")) item { WallpaperGallery(vm, draft.global.wallpaperId) }
            item { CollapsibleHeader("Atur wallpaper", (if (ThemeStudioLogic.isAdjusted(draft.global)) "Global diubah" else "Global default") + draft.pages.count { it.value.wallpaperId != null }.let { if (it == 0) " · semua halaman ikut Global" else " · $it halaman khusus" }, isOpen("edit")) { toggle("edit") } }
            if (isOpen("edit")) {
                item { WallpaperTargetTabs(draft, previewPage) { previewPageName = it?.name } }
                item { if (previewPage == null) WallpaperEditor(vm, draft, wallpapersNow.any { it.id == draft.global.wallpaperId }, null) else PagePanel(vm, draft, previewPage) }
            }
            item { Box(Modifier.padding(Spacing.sm)) {} }
        }
        }
    }

    Column(Modifier.fillMaxSize().imeAvoid()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = leave, modifier = Modifier.size(44.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
            Text("Theme Studio", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (dirty) Text("Belum diterapkan", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 4.dp))
            IconButton(onClick = { previewOpen = !previewOpen }, modifier = Modifier.size(44.dp)) {
                Icon(if (previewOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = if (previewOpen) "Ciutkan pratinjau" else "Tampilkan pratinjau")
            }
        }
        if (landscape) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                if (previewOpen) previewBlock(Modifier.weight(0.42f).padding(start = Spacing.md, end = 4.dp))
                settingsList(Modifier.weight(if (previewOpen) 0.58f else 1f).fillMaxSize())
            }
        } else {
            if (previewOpen) previewBlock(Modifier.fillMaxWidth().padding(horizontal = Spacing.md))
            settingsList(Modifier.weight(1f).fillMaxWidth())
        }
        // Batal / Terapkan hanya saat ada perubahan (tanpa perubahan, Kembali di header cukup dan seluruh tinggi layar untuk pengaturan).
        // Jendela video mini (mengambang di kanan bawah) tidak boleh menutup tombol: bilah dilaporkan sebagai area "jangan tutupi" ke penempatan mini video yang sudah ada
        // (keepClear/MiniPlacement, pola yang sama dengan section Playlist Video di Home), jadi mini video yang menyesuaikan diri; bilah tetap selebar layar (tombol utuh).
        androidx.compose.animation.AnimatedVisibility(visible = dirty) {
            val clear = com.localify.app.feature.video.VideoUi.keepClear
            androidx.compose.runtime.DisposableEffect(Unit) { onDispose { clear.value = clear.value - "studio-bar" } }
            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth().onGloballyPositioned { c -> val r = c.boundsInRoot(); if (clear.value["studio-bar"] != r) clear.value = clear.value + ("studio-bar" to r) }
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { vm.discard() } /* Batal = buang draf saja; tetap di Studio (keluar lewat Kembali) */, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) { Text("Batal", maxLines = 1, softWrap = false) }
                    Button(onClick = { vm.apply() }, enabled = dirty && !applying, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) { Text("Terapkan", maxLines = 1, softWrap = false) }
                }
            }
        }
    }
    if (confirmLeave) com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text("Buang perubahan?") },
        text = { Text("Perubahan tema belum diterapkan. Jika keluar sekarang, perubahan dibuang dan tema aplikasi tidak berubah.") },
        confirmButton = { TextButton(onClick = { confirmLeave = false; vm.discard(); onClose() }) { Text("Buang") } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Tetap di sini") } }
    )
}

/** Kelola preset (10.1f): simpan draf sebagai preset baru; untuk preset buatan sendiri yang terpilih: ganti nama, duplikat, hapus (dengan konfirmasi). Preset bawaan hanya bisa diduplikat. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun PresetManager(vm: ThemeStudioViewModel, draft: ThemePreset, config: com.localify.app.domain.theme.ThemeConfig) {
    val message by vm.presetMessage.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<String?>(null) } // "save" | "rename" | "delete"
    val own = config.userPresets.firstOrNull { it.id == draft.id }
    val target = own ?: config.allPresets().firstOrNull { it.id == draft.id }
    Column(Modifier.padding(horizontal = Spacing.sm)) {
        // Satu baris yang membungkus (10.1d-2C) dengan padding tombol ciut; fungsi sama: simpan, ganti nama, duplikat, hapus, kembali ke default.
        val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            TextButton(onClick = { vm.clearPresetMessage(); dialog = "save" }, contentPadding = pad) { Text("Simpan baru") }
            if (own != null) TextButton(onClick = { vm.clearPresetMessage(); dialog = "rename" }, contentPadding = pad) { Text("Ganti nama") }
            if (target != null) TextButton(onClick = { vm.clearPresetMessage(); vm.duplicatePreset(target.id) }, contentPadding = pad) { Text("Duplikat") }
            if (own != null) TextButton(onClick = { vm.clearPresetMessage(); dialog = "delete" }, contentPadding = pad) { Text("Hapus") }
            TextButton(onClick = { vm.select(BuiltInPresets.DEFAULT) }, contentPadding = pad) { Text("Kembalikan Localify Default") }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 2.dp)) }
    }
    when (dialog) {
        "save", "rename" -> {
            val renaming = dialog == "rename" && own != null
            var text by rememberSaveable(dialog) { mutableStateOf(if (renaming) own!!.name else "") }
            val err = if (text.isEmpty()) null else vm.nameError(text, if (renaming) own!!.id else null)
            com.localify.app.core.window.ImmersiveAlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(if (renaming) "Ganti nama preset" else "Simpan sebagai preset") },
                text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("Nama preset") }, isError = err != null, supportingText = { if (err != null) Text(err) }) },
                confirmButton = {
                    TextButton(enabled = text.isNotBlank() && err == null, onClick = { dialog = null; if (renaming) vm.renamePreset(own!!.id, text) else vm.saveAsNew(text) }) { Text(if (renaming) "Ganti" else "Simpan") }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Batal") } }
            )
        }
        "delete" -> if (own != null) com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Hapus preset?") },
            text = { Text("\"${own.name}\" dihapus. Bila sedang dipakai, tema kembali ke Localify Default. Wallpaper tidak ikut terhapus.") },
            confirmButton = { TextButton(onClick = { dialog = null; vm.deletePreset(own.id) }) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Batal") } }
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = Spacing.md, end = Spacing.md, top = Spacing.md, bottom = 4.dp))
}

@Composable
private fun ColorsEditor(draft: ThemePreset, vm: ThemeStudioViewModel) {
    val dark = LocalifyColorSchemes.isDark(draft, isSystemInDarkTheme())
    val r = ThemeResolver.resolve(draft, dark)
    val off = draft.dynamic
    if (off) Text("Dynamic Color aktif: warna diambil dari sistem.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Spacing.md))
    ColorRow("Warna aksen", r.primary, custom = draft.accent != com.localify.app.domain.theme.ThemeDefaults.GREEN, palette = ThemeStudioLogic.ACCENT_PALETTE, enabled = !off,
        onPick = { c -> vm.edit { ThemeStudioLogic.setAccent(it, c) } }, onAuto = { vm.edit { ThemeStudioLogic.setAccent(it, com.localify.app.domain.theme.ThemeDefaults.GREEN) } })
    listOf(
        Triple("Warna latar", Field.BACKGROUND, r.background), Triple("Warna permukaan", Field.SURFACE, r.surface),
        Triple("Permukaan tinggi", Field.SURFACE_HIGH, r.surfaceVariant), Triple("Teks sekunder", Field.TEXT_SECONDARY, r.onSurfaceVariant)
    ).forEach { (label, field, shown) ->
        ColorRow(label, shown, custom = ThemeStudioLogic.valueOf(draft.colors, field) != null, palette = ThemeStudioLogic.NEUTRAL_PALETTE + ThemeStudioLogic.ACCENT_PALETTE.take(4), enabled = !off,
            onPick = { c -> vm.edit { ThemeStudioLogic.setColor(it, field, c) } }, onAuto = { vm.edit { ThemeStudioLogic.setColor(it, field, null) } })
    }
}

/** Baris warna: judul + contoh warna; ketuk untuk membuka palet siap pakai dan masukan hex (#RRGGBB). "Otomatis" = turunan dari mode/aksen. */
@Composable
private fun ColorRow(label: String, shown: Int, custom: Boolean, palette: List<Pair<String, Int>>, enabled: Boolean, onPick: (Int) -> Unit, onAuto: () -> Unit) {
    var open by rememberSaveable(label) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { open = !open }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Swatch(shown, false, Modifier.size(28.dp))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                Text(if (custom) ThemeJson.colorToHex(shown) else "Otomatis", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (open && enabled) {
            palette.chunked(6).forEach { rowItems ->
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowItems.forEach { (name, c) -> Swatch(c, selected = c == shown && custom, Modifier.size(38.dp).clickable { onPick(c) }, name) }
                }
            }
            HexField(shown, onPick)
            TextButton(onClick = onAuto) { Text(if (label == "Warna aksen") "Kembali ke hijau Localify" else "Otomatis") }
        }
    }
}

@Composable
private fun HexField(current: Int, onPick: (Int) -> Unit) {
    var text by rememberSaveable(current) { mutableStateOf(ThemeJson.colorToHex(current)) }
    val parsed = ThemeJson.parseColor(text)
    OutlinedTextField(
        value = text, onValueChange = { text = it; ThemeJson.parseColor(it)?.let(onPick) }, singleLine = true, label = { Text("Warna kustom (#RRGGBB)") },
        isError = parsed == null, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}

@Composable
private fun Swatch(argb: Int, selected: Boolean, modifier: Modifier, description: String? = null) {
    val outline = MaterialTheme.colorScheme.outline
    Box(
        modifier.clip(CircleShape).background(Color(argb)).border(BorderStroke(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else outline), CircleShape)
    )
}

/**
 * Pratinjau langsung: MaterialTheme LOKAL yang dibangun oleh `LocalifyColorSchemes` (Theme Engine 10.1a) dari draf. Tidak menyentuh bar sistem
 * maupun tema aktif aplikasi.
 */
@Composable
private fun ThemePreview(
    draft: ThemePreset, wallpaper: com.localify.app.domain.theme.WallpaperLayer?, modifier: Modifier,
    onGesture: ((pan: androidx.compose.ui.geometry.Offset, zoom: Float, w: Float, h: Float) -> Unit)? = null
) {
    val dark = LocalifyColorSchemes.isDark(draft, isSystemInDarkTheme())
    val gestureNow = androidx.compose.runtime.rememberUpdatedState(onGesture)
    var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val context = LocalContext.current
    val scheme = remember(draft, dark) { LocalifyColorSchemes.build(context, draft, dark) }
    MaterialTheme(colorScheme = scheme, typography = LocalifyTypography, shapes = LocalifyShapes) {
        Surface(modifier.clip(RoundedCornerShape(16.dp)), color = MaterialTheme.colorScheme.background, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            // Gestur langsung (10.1d-2B): cubit = zoom, geser = posisi; hanya saat pratinjau Global dengan wallpaper terpilih. Tombol/Chip tidak mengonsumsi seretan.
            Box(
                Modifier.onSizeChanged { boxSize = it }.then(
                    if (onGesture == null) Modifier else Modifier.pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ -> gestureNow.value?.invoke(pan, zoom, boxSize.width.toFloat(), boxSize.height.toFloat()) }
                    }
                )
            ) {
            if (wallpaper != null) WallpaperBackdrop(wallpaper, Modifier.matchParentSize())
            // Pratinjau kompak (10.1d-2C): kartu lagu + satu baris kontrol; tanpa NavigationBar tiruan dan tanpa judul terpisah.
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text("Judul lagu", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                        Text("Artis · Album", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {}, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)) { Text("Tombol") }
                    OutlinedButton(onClick = {}, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)) { Text("Garis") }
                    FilterChip(selected = true, onClick = {}, label = { Text("Chip") })
                    Switch(true, {})
                }
            }
            }
        }
    }
}

/**
 * Gallery wallpaper (10.1c): tambah lewat System Photo Picker (utama) atau pemilih berkas SAF (alternatif), keduanya tanpa izin penyimpanan luas; gambar disalin
 * ter-resize ke penyimpanan internal. Ketuk thumbnail = pilih/lepas untuk tema; menu = info atau hapus (dengan konfirmasi bila masih dipakai).
 * Penggambaran wallpaper sebagai latar aplikasi bukan bagian 10.1c (menyusul di 10.1d).
 */
@Composable
private fun WallpaperGallery(vm: ThemeStudioViewModel, selectedId: String?) {
    val list by vm.wallpapers.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val photoPicker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.importWallpaper(uri) }
    val filePicker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importWallpaper(uri) }
    var infoId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val full = list.size >= com.localify.app.domain.theme.WallpaperLogic.MAX_WALLPAPERS
    Row(Modifier.padding(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { vm.clearMessage(); photoPicker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !full) { Text("Tambah foto") }
        OutlinedButton(onClick = { vm.clearMessage(); filePicker.launch(arrayOf("image/*")) }, enabled = !full) { Text("Pilih berkas") }
    }
    Text(
        message ?: if (full) "Sudah 10 wallpaper. Hapus salah satu untuk menambah." else "Gambar disalin ke penyimpanan aplikasi (maks 2048 px); berkas aslimu tidak diubah. Wallpaper yang dipilih terlihat di pratinjau dan menjadi latar seluruh halaman setelah Terapkan.",
        style = MaterialTheme.typography.bodySmall, color = if (message != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Spacing.md, vertical = 6.dp)
    )
    if (list.isEmpty()) Text("Belum ada wallpaper.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = Spacing.md))
    else LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.id }) { w ->
            val ctx = LocalContext.current
            val file = remember(w.id) { com.localify.app.data.theme.WallpaperStore.thumbFile(ctx, w.id) }
            var menu by remember { mutableStateOf(false) }
            Column(Modifier.width(110.dp)) {
                Box(
                    Modifier.size(110.dp, 150.dp).clip(RoundedCornerShape(12.dp))
                        .border(BorderStroke(if (w.id == selectedId) 3.dp else 1.dp, if (w.id == selectedId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(12.dp))
                        .clickable { vm.selectWallpaper(if (w.id == selectedId) null else w.id) }
                ) {
                    coil.compose.AsyncImage(
                        model = coil.request.ImageRequest.Builder(ctx).data(file).size(300).crossfade(false).build(), contentDescription = w.name,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    )
                    Box(Modifier.align(Alignment.TopEnd).padding(2.dp)) {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(32.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape)) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Menu wallpaper", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Info") }, onClick = { menu = false; infoId = w.id })
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Hapus") }, onClick = { menu = false; deleteId = w.id })
                        }
                    }
                    if (w.id == selectedId) Text("Dipilih", Modifier.align(Alignment.BottomStart).padding(6.dp).background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
                Text(w.name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    infoId?.let { id -> list.firstOrNull { it.id == id }?.let { w ->
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = { infoId = null }, confirmButton = { TextButton(onClick = { infoId = null }) { Text("Tutup") } },
            title = { Text(w.name) },
            text = {
                val used = vm.usagesOf(w.id)
                Column {
                    Text("${w.width} × ${w.height} px · ${"%.0f".format(w.bytes / 1024.0)} KB (termasuk thumbnail)")
                    Text("Ditambahkan: ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(w.addedAt))}")
                    Text(if (used.isEmpty()) "Belum dipakai tema mana pun." else "Dipakai oleh: ${used.joinToString(", ")}")
                }
            }
        )
    } }
    deleteId?.let { id -> list.firstOrNull { it.id == id }?.let { w ->
        val used = vm.usagesOf(w.id)
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = { deleteId = null },
            confirmButton = { TextButton(onClick = { deleteId = null; vm.deleteWallpaper(w.id) }) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Batal") } },
            title = { Text("Hapus wallpaper?") },
            text = { Text(if (used.isEmpty()) "\"${w.name}\" dihapus dari aplikasi. Berkas aslimu tidak terpengaruh." else "\"${w.name}\" masih dipakai oleh: ${used.joinToString(", ")}. Jika dihapus, pemakaian itu dilepas (tema tetap berlaku tanpa wallpaper). Berkas aslimu tidak terpengaruh.") }
        )
    } }
}

private fun pageLabel(k: com.localify.app.domain.theme.PageKey) = when (k) {
    com.localify.app.domain.theme.PageKey.HOME -> "Home"; com.localify.app.domain.theme.PageKey.SEARCH -> "Search"; com.localify.app.domain.theme.PageKey.LIBRARY -> "Library"
    com.localify.app.domain.theme.PageKey.SETTINGS -> "Pengaturan"; com.localify.app.domain.theme.PageKey.DETAIL -> "Detail"; com.localify.app.domain.theme.PageKey.FEED -> "Media Feed"; com.localify.app.domain.theme.PageKey.NOW_PLAYING -> "Sedang Diputar"
}

/**
 * Tab horizontal Global + halaman (semua `PageKey`: Home, Search, Library, Pengaturan, Detail, Media Feed, Sedang Diputar), dapat digeser. Berpindah tab hanya mengganti SASARAN
 * (panel, pratinjau, latar Studio, gestur); tidak mengubah konfigurasi. Equalizer, Statistik, Sampah, dan Studio tidak punya tab: selalu mengikuti Global.
 */
@Composable
private fun WallpaperTargetTabs(draft: ThemePreset, selected: com.localify.app.domain.theme.PageKey?, onSelect: (com.localify.app.domain.theme.PageKey?) -> Unit) {
    val pages = com.localify.app.domain.theme.PageKey.entries
    val index = if (selected == null) 0 else pages.indexOf(selected) + 1
    androidx.compose.material3.ScrollableTabRow(selectedTabIndex = index, edgePadding = Spacing.md, containerColor = Color.Transparent, divider = {}) {
        androidx.compose.material3.Tab(selected = selected == null, onClick = { onSelect(null) }, text = { Text("Global", maxLines = 1) })
        pages.forEach { k ->
            // titik penanda: halaman punya konfigurasi khusus
            androidx.compose.material3.Tab(selected = selected == k, onClick = { onSelect(k) }, text = { Text(pageLabel(k) + if (ThemeStudioLogic.hasOverride(draft, k)) " •" else "", maxLines = 1) })
        }
    }
}

/**
 * Panel satu halaman: "Ikuti Global" (tanpa override; entri halaman dihapus) atau "Khusus halaman" (override mandiri: salinan Global sebagai titik awal, wallpaper sendiri dan seluruh
 * parameter sendiri). Mengubah halaman tidak memengaruhi Global atau halaman lain; mengubah Global tidak menimpa override.
 */
@Composable
private fun PagePanel(vm: ThemeStudioViewModel, draft: ThemePreset, page: com.localify.app.domain.theme.PageKey) {
    val list by vm.wallpapers.collectAsStateWithLifecycle()
    val has = ThemeStudioLogic.hasOverride(draft, page)
    var pickMode by rememberSaveable(page) { mutableStateOf(false) }
    Row(Modifier.padding(horizontal = Spacing.md, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !has, onClick = { pickMode = false; vm.edit { ThemeStudioLogic.followGlobal(it, page) } }, label = { Text("Ikuti Global") })
        FilterChip(selected = has, onClick = { if (!has) { vm.edit { ThemeStudioLogic.enablePageOverride(it, page) }; pickMode = true } }, label = { Text("Khusus halaman") })
    }
    if (!has && !pickMode) {
        Text("${pageLabel(page)} memakai pengaturan Global. Pilih \"Khusus halaman\" untuk wallpaper dan efek sendiri.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Spacing.md, vertical = 4.dp))
        return
    }
    if (list.isEmpty()) {
        Text("Belum ada wallpaper. Tambahkan dulu di Galeri wallpaper.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Spacing.md, vertical = 4.dp))
    } else {
        val ctx = LocalContext.current
        val current = draft.pages[page]?.wallpaperId
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.md, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { w ->
                Box(
                    Modifier.size(64.dp, 88.dp).clip(RoundedCornerShape(10.dp))
                        .border(BorderStroke(if (w.id == current) 3.dp else 1.dp, if (w.id == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(10.dp))
                        .clickable { vm.setPageWallpaper(page, w.id) }
                ) {
                    coil.compose.AsyncImage(
                        model = coil.request.ImageRequest.Builder(ctx).data(com.localify.app.data.theme.WallpaperStore.thumbFile(ctx, w.id)).size(200).crossfade(false).build(), contentDescription = w.name,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
    if (has) WallpaperEditor(vm, draft, true, page)
}

/**
 * Editor wallpaper global (10.1d-2B): slider dan pilihan mode untuk BackgroundSpec global DRAF. Pratinjau di atas mengikuti langsung (renderer yang sama dengan aplikasi);
 * perubahan baru berlaku di aplikasi setelah Terapkan, dan Batal membuangnya. Cubit/geser langsung pada pratinjau mengubah zoom dan posisi yang sama. Per halaman tetap
 * hanya memilih wallpaper (tanpa editor).
 */
@Composable
private fun WallpaperEditor(vm: ThemeStudioViewModel, draft: ThemePreset, hasWallpaper: Boolean, page: com.localify.app.domain.theme.PageKey? = null) {
    if (!hasWallpaper) {
        Text("Pilih wallpaper dulu di atas, lalu atur zoom, posisi, blur, dan warnanya di sini. Cubit dan geser pada pratinjau juga mengatur zoom dan posisi.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Spacing.md, vertical = 4.dp))
        return
    }
    val g = (ThemeStudioLogic.specOf(draft, page) ?: return).clamped() // sasaran: Global atau override halaman (mandiri)
    // Dua kelompok (10.1d-2C revisi): "Posisi" (mode, zoom, posisi X/Y) dan "Efek" (blur, opacity, saturasi, kecerahan); hanya satu kelompok tampil, Reset selalu terjangkau.
    var group by rememberSaveable { mutableStateOf("pos") }
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = group == "pos", onClick = { group = "pos" }, label = { Text("Posisi") })
        FilterChip(selected = group == "fx", onClick = { group = "fx" }, label = { Text("Efek") })
        Box(Modifier.weight(1f))
        TextButton(onClick = { vm.edit { ThemeStudioLogic.resetAdjust(it, page) } }, enabled = ThemeStudioLogic.isAdjusted(g)) { Text("Reset") }
    }
    if (group == "pos") {
        Row(Modifier.padding(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.localify.app.domain.theme.WallpaperFit.entries.forEach { f ->
                FilterChip(selected = g.fit == f, onClick = { vm.edit { ThemeStudioLogic.setFit(it, f, page) } }, label = { Text(if (f == com.localify.app.domain.theme.WallpaperFit.FILL) "Isi layar" else "Pas (utuh)") })
            }
        }
        EditorSlider("Zoom", "%.1f×".format(g.zoom), g.zoom, 1f..4f) { v -> vm.edit { ThemeStudioLogic.setZoom(it, v, page) } }
        EditorSlider("Posisi X", "${(g.offsetX * 100).toInt()}%", g.offsetX, -1f..1f) { v -> vm.edit { ThemeStudioLogic.setOffsetX(it, v, page) } }
        EditorSlider("Posisi Y", "${(g.offsetY * 100).toInt()}%", g.offsetY, -1f..1f) { v -> vm.edit { ThemeStudioLogic.setOffsetY(it, v, page) } }
    } else {
        EditorSlider("Blur", "${g.blur}", g.blur.toFloat(), 0f..25f, steps = 24) { v -> vm.edit { ThemeStudioLogic.setBlur(it, v.toInt(), page) } }
        EditorSlider("Opacity", "${g.opacity}%", g.opacity.toFloat(), 0f..100f) { v -> vm.edit { ThemeStudioLogic.setOpacity(it, v.toInt(), page) } }
        EditorSlider("Saturasi", "${g.saturation}%", g.saturation.toFloat(), 0f..200f) { v -> vm.edit { ThemeStudioLogic.setSaturation(it, v.toInt(), page) } }
        EditorSlider("Kecerahan", (if (g.brightness > 0) "+" else "") + "${g.brightness}", g.brightness.toFloat(), -50f..50f) { v -> vm.edit { ThemeStudioLogic.setBrightness(it, v.toInt(), page) } }
    }
}

/** Satu baris (10.1d-2C): label | slider | nilai; setengah tinggi dari susunan label-di-atas-slider. */
@Composable
private fun EditorSlider(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.width(86.dp))
        Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range, steps = steps, modifier = Modifier.weight(1f).height(36.dp))
        Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, modifier = Modifier.width(48.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

private fun modeLabel(m: ThemeMode) = when (m) { ThemeMode.DARK -> "Gelap"; ThemeMode.LIGHT -> "Terang"; ThemeMode.SYSTEM -> "Ikuti sistem" }

/** Judul bagian lipat (48 dp): judul + ringkasan keadaan saat ini + panah; seluruh baris dapat diketuk. */
@Composable
private fun CollapsibleHeader(title: String, summary: String, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = Spacing.md, vertical = 10.dp).semantics { stateDescription = if (expanded) "Terbuka" else "Tertutup" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            if (!expanded && summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = Spacing.md), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}
