package com.localify.app.widget.shortcuts

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.RemoteViews
import com.localify.app.MainActivity
import com.localify.app.R
import com.localify.app.data.shortcut.ShortcutWidgetPrefs
import com.localify.app.domain.shortcut.ShortcutLinks
import com.localify.app.domain.shortcut.ShortcutWidgetList

/** Menyusun dan memperbarui Widget "Localify Shortcuts" (grid folder dan playlist). Tanpa kontrol pemutaran. */
object ShortcutsWidget {
    /** Segarkan semua widget terpasang: latar/scrim dan isi grid. Aman dipanggil dari thread mana pun; tidak melakukan apa pun bila tidak ada widget. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = mgr.getAppWidgetIds(ComponentName(app, ShortcutsWidgetProvider::class.java))
        if (ids.isEmpty()) return
        for (id in ids) mgr.updateAppWidget(id, build(app, id))
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.sc_grid)
    }

    /** Blur wallpaper widget: kecilkan bertahap lalu besarkan kembali dengan filter bilinear (tanpa RenderScript/izin); 0% mengembalikan gambar asli. */
    private fun blur(src: Bitmap, percent: Int): Bitmap {
        val target = ShortcutWidgetList.blurTargetPx(percent, src.width)
        if (target >= src.width) return src
        var cur = src
        while (cur.width / 2 >= target) cur = Bitmap.createScaledBitmap(cur, cur.width / 2, cur.height / 2, true)
        if (cur.width > target) cur = Bitmap.createScaledBitmap(cur, target, target, true)
        while (cur.width * 2 <= src.width) cur = Bitmap.createScaledBitmap(cur, cur.width * 2, cur.height * 2, true)
        return Bitmap.createScaledBitmap(cur, src.width, src.height, true)
    }

    fun build(context: Context, widgetId: Int): RemoteViews {
        ShortcutWidgetPrefs.init(context)
        val v = RemoteViews(context.packageName, R.layout.widget_shortcuts)
        // Latar: wallpaper widget sendiri bila dipilih, selain itu latar bawaan Localify.
        val bg = ShortcutWidgetPrefs.bgFile(context).takeIf { it.exists() }?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }) }.getOrNull() }
        val opacity = ShortcutWidgetPrefs.bgOpacity.value
        val bgBlurred = bg?.let { blur(it, ShortcutWidgetPrefs.bgBlur.value) }
        // Opasitas latar hanya mengatur tiga lapisan latar (dasar, wallpaper, scrim); tile dan teks berada di atasnya dan tidak ikut berubah.
        v.setInt(R.id.sc_base, "setImageAlpha", ShortcutWidgetList.layerAlpha255(opacity))
        if (bg != null) { v.setImageViewBitmap(R.id.sc_bg, bgBlurred); v.setInt(R.id.sc_bg, "setImageAlpha", ShortcutWidgetList.layerAlpha255(opacity)); v.setViewVisibility(R.id.sc_bg, android.view.View.VISIBLE) } else v.setViewVisibility(R.id.sc_bg, android.view.View.GONE)
        // Scrim: lapisan gelap di atas latar, di bawah grid (tidak menerima sentuhan).
        if (ShortcutWidgetPrefs.scrimOn.value) {
            v.setViewVisibility(R.id.sc_scrim, android.view.View.VISIBLE)
            v.setInt(R.id.sc_scrim, "setImageAlpha", ShortcutWidgetList.scrimAlpha255(ShortcutWidgetPrefs.scrimPercent.value, opacity))
        } else v.setViewVisibility(R.id.sc_scrim, android.view.View.GONE)
        // Grid bergulir (RemoteViewsService); URI data unik per widget agar adaptor tidak dipakai bersama.
        val svc = Intent(context, ShortcutsWidgetService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        svc.data = Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME))
        v.setRemoteAdapter(R.id.sc_grid, svc)
        v.setEmptyView(R.id.sc_grid, R.id.sc_empty)
        // Templat ketukan item: membuka Localify ke tujuan (extra item digabung); tidak memutar apa pun. MUTABLE wajib agar extra item dapat digabung.
        val template = Intent(context, MainActivity::class.java).setAction(ShortcutLinks.ACTION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        v.setPendingIntentTemplate(R.id.sc_grid, PendingIntent.getActivity(context, 7001, template, flags))
        // Ketuk judul membuka Localify.
        v.setOnClickPendingIntent(R.id.sc_title, PendingIntent.getActivity(context, 7002, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        return v
    }
}
