package com.localify.app.widget.shortcuts

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.localify.app.R
import com.localify.app.core.shortcut.HomeShortcuts
import com.localify.app.data.shortcut.ShortcutWidgetData
import com.localify.app.data.shortcut.ShortcutWidgetPrefs
import com.localify.app.data.shortcut.WidgetItem
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ShortcutWidgetEntryPoint { fun data(): ShortcutWidgetData }

class ShortcutsWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val context: Context) : RemoteViewsFactory {
        private var items: List<WidgetItem> = emptyList()
        private val data by lazy { EntryPointAccessors.fromApplication(context, ShortcutWidgetEntryPoint::class.java).data() }

        override fun onCreate() {}

        /** Dipanggil di thread binder (boleh memblokir): nama/artwork terkini dari database; sumber yang sudah dihapus dikeluarkan dari daftar. */
        override fun onDataSetChanged() {
            ShortcutWidgetPrefs.init(context)
            val r = runCatching { runBlocking { data.resolve(ShortcutWidgetPrefs.items.value) } }.getOrNull() ?: return
            items = r.items
            if (r.missing.isNotEmpty()) ShortcutWidgetPrefs.removeAll(context, r.missing)
        }

        override fun onDestroy() { items = emptyList() }
        override fun getCount() = items.size
        override fun getViewAt(position: Int): RemoteViews? {
            val it = items.getOrNull(position) ?: return null
            val v = RemoteViews(context.packageName, R.layout.widget_shortcuts_item)
            v.setTextViewText(R.id.sci_label, it.label)
            val art = it.artworkPath?.let { p -> HomeShortcuts.squareBitmap(p, ART_PX) }
            v.setImageViewBitmap(R.id.sci_icon, art ?: HomeShortcuts.defaultIcon(context, it.isFolder, ART_PX))
            // Artwork: sudut membulat; ikon folder/playlist bawaan hanya glyph tanpa latar (tidak ada kotak solid di sekeliling).
            v.setInt(R.id.sci_icon, "setBackgroundResource", if (art != null) R.drawable.widget_shortcuts_icon_bg else 0)
            v.setOnClickFillInIntent(R.id.sci_root, HomeShortcuts.fillInFor(it.target))
            return v
        }
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = items.getOrNull(position)?.target?.hashCode()?.toLong() ?: position.toLong()
        override fun hasStableIds() = true
    }

    private companion object { const val ART_PX = 144 }
}
