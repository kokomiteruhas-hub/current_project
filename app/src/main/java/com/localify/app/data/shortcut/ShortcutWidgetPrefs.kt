package com.localify.app.data.shortcut

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.localify.app.domain.shortcut.ShortcutTarget
import com.localify.app.domain.shortcut.ShortcutWidgetList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Penyimpanan Widget Shortcut (SharedPreferences lokal, terpisah dari Theme Studio dan Room): daftar tujuan berurutan, wallpaper widget sendiri (disalin ke penyimpanan
 * internal aplikasi sehingga tetap ada setelah restart), dan pengaturan scrim. Tersimpan walau widget belum dipasang di Home Screen.
 */
object ShortcutWidgetPrefs {
    private const val FILE = "shortcut_widget"
    private const val BG_FILE = "shortcut_widget_bg.jpg"
    private const val BG_PX = 512 // batas ukuran bitmap RemoteViews (transaksi ke launcher)
    private var prefs: android.content.SharedPreferences? = null
    private val _items = MutableStateFlow<List<ShortcutTarget>>(emptyList())
    private val _scrimOn = MutableStateFlow(true)
    private val _scrim = MutableStateFlow(ShortcutWidgetList.SCRIM_DEFAULT)
    private val _opacity = MutableStateFlow(ShortcutWidgetList.OPACITY_DEFAULT)
    private val _blur = MutableStateFlow(0)
    private val _bgVersion = MutableStateFlow(0L)
    val items: StateFlow<List<ShortcutTarget>> = _items
    val scrimOn: StateFlow<Boolean> = _scrimOn
    val scrimPercent: StateFlow<Int> = _scrim
    /** Opasitas lapisan latar widget (0 = transparan, 100 = penuh); tile tidak terpengaruh. */
    val bgOpacity: StateFlow<Int> = _opacity
    /** Blur wallpaper widget sendiri (0..100); tidak memengaruhi tile maupun wallpaper Home Screen. */
    val bgBlur: StateFlow<Int> = _blur
    /** Berubah tiap wallpaper diganti/dihapus (penanda untuk UI). */
    val bgVersion: StateFlow<Long> = _bgVersion

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        _items.value = ShortcutWidgetList.decode(p.getString("items", null))
        _scrimOn.value = p.getBoolean("scrim_on", true)
        _scrim.value = ShortcutWidgetList.clampScrim(p.getInt("scrim", ShortcutWidgetList.SCRIM_DEFAULT))
        _opacity.value = ShortcutWidgetList.clampOpacity(p.getInt("bg_opacity", ShortcutWidgetList.OPACITY_DEFAULT))
        _blur.value = ShortcutWidgetList.clampBlur(p.getInt("bg_blur", 0))
        _bgVersion.value = bgFile(context).takeIf { it.exists() }?.lastModified() ?: 0L
    }

    private fun save(context: Context, list: List<ShortcutTarget>) {
        _items.value = list
        prefs?.edit()?.putString("items", ShortcutWidgetList.encode(list))?.apply()
        com.localify.app.widget.shortcuts.ShortcutsWidget.refresh(context)
    }

    fun contains(t: ShortcutTarget) = t in _items.value

    /** True bila ditambahkan; false bila sudah ada (tidak digandakan). */
    @Synchronized
    fun add(context: Context, t: ShortcutTarget): Boolean {
        init(context)
        val (list, added) = ShortcutWidgetList.add(_items.value, t)
        if (added) save(context, list)
        return added
    }

    @Synchronized fun remove(context: Context, t: ShortcutTarget) { init(context); if (t in _items.value) save(context, ShortcutWidgetList.remove(_items.value, t)) }
    @Synchronized fun move(context: Context, t: ShortcutTarget, delta: Int) { init(context); val l = ShortcutWidgetList.move(_items.value, t, delta); if (l != _items.value) save(context, l) }
    @Synchronized fun removeAll(context: Context, gone: Collection<ShortcutTarget>) { init(context); if (gone.isNotEmpty()) save(context, _items.value.filterNot { it in gone }) }

    fun setScrimOn(context: Context, on: Boolean) { init(context); _scrimOn.value = on; prefs?.edit()?.putBoolean("scrim_on", on)?.apply(); com.localify.app.widget.shortcuts.ShortcutsWidget.refresh(context) }
    fun setScrimPercent(context: Context, percent: Int) {
        init(context); val v = ShortcutWidgetList.clampScrim(percent); _scrim.value = v; prefs?.edit()?.putInt("scrim", v)?.apply(); com.localify.app.widget.shortcuts.ShortcutsWidget.refresh(context)
    }

    fun setBgOpacity(context: Context, percent: Int) {
        init(context); val v = ShortcutWidgetList.clampOpacity(percent); _opacity.value = v; prefs?.edit()?.putInt("bg_opacity", v)?.apply(); com.localify.app.widget.shortcuts.ShortcutsWidget.refresh(context)
    }

    fun setBgBlur(context: Context, percent: Int) {
        init(context); val v = ShortcutWidgetList.clampBlur(percent); _blur.value = v; prefs?.edit()?.putInt("bg_blur", v)?.apply(); com.localify.app.widget.shortcuts.ShortcutsWidget.refresh(context)
    }

    fun bgFile(context: Context): File = File(context.applicationContext.filesDir, BG_FILE)

    /** Gambar pilihan pengguna: dibaca, dipotong persegi, dikecilkan, dan disimpan di penyimpanan internal. Mengembalikan false bila gambar tidak terbaca. */
    fun setBackground(context: Context, uri: Uri): Boolean {
        init(context)
        val bmp = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= BG_PX && bounds.outHeight / (sample * 2) >= BG_PX) sample *= 2
            val src = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return@runCatching null
            val side = minOf(src.width, src.height)
            Bitmap.createScaledBitmap(Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side), BG_PX, BG_PX, true)
        }.getOrNull() ?: return false
        val f = bgFile(context)
        val ok = runCatching { f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) } }.getOrDefault(false)
        if (ok) { _bgVersion.value = f.lastModified(); com.localify.app.widget.shortcuts.ShortcutsWidget.refresh(context) }
        return ok
    }

    fun clearBackground(context: Context) {
        init(context); bgFile(context).delete(); _bgVersion.value = 0L; com.localify.app.widget.shortcuts.ShortcutsWidget.refresh(context)
    }
}
