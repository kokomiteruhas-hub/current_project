package com.localify.app.core.shortcut

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.localify.app.MainActivity
import com.localify.app.R
import com.localify.app.domain.shortcut.ShortcutLinks
import com.localify.app.domain.shortcut.ShortcutTarget
import kotlinx.coroutines.flow.MutableStateFlow

/** Tujuan shortcut yang menunggu diproses UI (diisi MainActivity dari intent, dikonsumsi LocalifyApp); satu tujuan terakhir, tidak menumpuk. */
object ShortcutNav {
    val pending = MutableStateFlow<ShortcutTarget?>(null)
}

/** Pembantu tujuan shortcut: intent pembuka (juga untuk shortcut individual lama yang sudah ada di Home Screen) dan penambahan ke Widget Shortcut. */
object HomeShortcuts {
    fun intentFor(context: Context, target: ShortcutTarget): Intent =
        Intent(context, MainActivity::class.java).setAction(ShortcutLinks.ACTION)
            .putExtra(ShortcutLinks.EXTRA_KIND, ShortcutLinks.kindOf(target))
            .apply {
                when (target) {
                    is ShortcutTarget.Folder -> putExtra(ShortcutLinks.EXTRA_ID, target.id.toString())
                    is ShortcutTarget.Playlist -> putExtra(ShortcutLinks.EXTRA_ID, target.id.toString())
                    is ShortcutTarget.VideoPlaylist -> putExtra(ShortcutLinks.EXTRA_ID, target.id.toString())
                    is ShortcutTarget.MediaFolder -> { putExtra(ShortcutLinks.EXTRA_VOLUME, target.volume); putExtra(ShortcutLinks.EXTRA_PATH, target.path) }
                }
            }
            // Activity yang sudah berjalan menerima intent lewat onNewIntent (tidak membuat instance kedua).
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Bundel extra untuk Widget Shortcut: digabung ke intent templat (aksi + bendera) sehingga satu PendingIntent melayani semua item. */
    fun fillInFor(target: ShortcutTarget): Intent = Intent().also { i ->
        i.putExtra(ShortcutLinks.EXTRA_KIND, ShortcutLinks.kindOf(target))
        when (target) {
            is ShortcutTarget.Folder -> i.putExtra(ShortcutLinks.EXTRA_ID, target.id.toString())
            is ShortcutTarget.Playlist -> i.putExtra(ShortcutLinks.EXTRA_ID, target.id.toString())
            is ShortcutTarget.VideoPlaylist -> i.putExtra(ShortcutLinks.EXTRA_ID, target.id.toString())
            is ShortcutTarget.MediaFolder -> { i.putExtra(ShortcutLinks.EXTRA_VOLUME, target.volume); i.putExtra(ShortcutLinks.EXTRA_PATH, target.path) }
        }
    }

    /** Ikon bawaan jenis tujuan (folder atau playlist) sebagai bitmap persegi [px]. */
    fun defaultIcon(context: Context, folder: Boolean, px: Int): Bitmap {
        val d = ContextCompat.getDrawable(context, if (folder) R.drawable.ic_shortcut_folder else R.drawable.ic_shortcut_playlist)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        d?.let { it.setBounds(0, 0, px, px); it.draw(Canvas(bmp)) }
        return bmp
    }

    /** Gambar dari berkas, dipotong persegi dan dikecilkan ke [px]; null bila tidak terbaca. */
    fun squareBitmap(path: String, px: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(path, it) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2
        val src = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@runCatching null
        val side = minOf(src.width, src.height)
        Bitmap.createScaledBitmap(Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side), px, px, true)
    }.getOrNull()

    /**
     * Menambah/menghapus [target] pada Widget Shortcut (satu-satunya jalan membuat shortcut baru; Pinned Shortcuts individual tidak lagi dibuat).
     * Item tersimpan walau widget belum dipasang; pengguna diberi petunjuk bila belum ada widget di Home Screen.
     */
    fun toggleInWidget(context: Context, target: ShortcutTarget) {
        val app = context.applicationContext
        com.localify.app.data.shortcut.ShortcutWidgetPrefs.init(app)
        if (com.localify.app.data.shortcut.ShortcutWidgetPrefs.contains(target)) {
            com.localify.app.data.shortcut.ShortcutWidgetPrefs.remove(app, target)
            Toast.makeText(app, "Dihapus dari Widget Shortcut.", Toast.LENGTH_SHORT).show()
            return
        }
        com.localify.app.data.shortcut.ShortcutWidgetPrefs.add(app, target)
        val hasWidget = android.appwidget.AppWidgetManager.getInstance(app).getAppWidgetIds(android.content.ComponentName(app, com.localify.app.widget.shortcuts.ShortcutsWidgetProvider::class.java)).isNotEmpty()
        Toast.makeText(app, if (hasWidget) "Ditambahkan ke Widget Shortcut." else "Ditambahkan. Pasang widget \"Localify Shortcuts\" di Home Screen untuk melihatnya.", Toast.LENGTH_LONG).show()
    }
}
