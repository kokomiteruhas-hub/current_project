package com.localify.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/** Widget layar utama. Status terbaru didorong oleh [WidgetPublisher] dari MusicService. */
class LocalifyWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val snapshot = WidgetStateStore.load(context)
        val artwork = decodeSampledBitmap(snapshot.artworkPath, WIDGET_ARTWORK_MAX_PX)
        for (id in appWidgetIds) WidgetRenderer.updateOne(context, appWidgetManager, id, snapshot, artwork)
    }

    /** Dipanggil saat pengguna mengubah ukuran widget: pilih ulang tata letak (ringkas/standar/besar). */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val snapshot = WidgetStateStore.load(context)
        val artwork = decodeSampledBitmap(snapshot.artworkPath, WIDGET_ARTWORK_MAX_PX)
        WidgetRenderer.updateOne(context, appWidgetManager, appWidgetId, snapshot, artwork)
    }
}
