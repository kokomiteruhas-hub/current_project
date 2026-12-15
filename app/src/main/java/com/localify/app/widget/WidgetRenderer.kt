package com.localify.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.KeyEvent
import android.widget.RemoteViews
import com.localify.app.MainActivity
import com.localify.app.R
import com.localify.app.playback.MediaKeys
import com.localify.app.playback.MusicService

object WidgetRenderer {
    /** Memperbarui semua widget; tiap widget memakai tata letak sesuai ukurannya sendiri. */
    fun update(context: Context, snapshot: WidgetSnapshot, artwork: Bitmap?) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, LocalifyWidgetProvider::class.java))
        for (id in ids) updateOne(context, manager, id, snapshot, artwork)
    }

    fun updateOne(context: Context, manager: AppWidgetManager, id: Int, snapshot: WidgetSnapshot, artwork: Bitmap?) {
        manager.updateAppWidget(id, build(context, snapshot, artwork, sizeOf(manager, id)))
    }

    private fun sizeOf(manager: AppWidgetManager, id: Int): WidgetSize {
        val options = manager.getAppWidgetOptions(id)
        return widgetSizeFor(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        )
    }

    fun build(context: Context, snapshot: WidgetSnapshot, artwork: Bitmap?, size: WidgetSize): RemoteViews {
        val layout = when (size) {
            WidgetSize.Compact -> R.layout.widget_player_compact
            WidgetSize.Standard -> R.layout.widget_player
            WidgetSize.Large -> R.layout.widget_player_large
        }
        val views = RemoteViews(context.packageName, layout)
        if (snapshot.hasTrack) {
            views.setTextViewText(R.id.widget_title, snapshot.title)
            views.setTextViewText(
                R.id.widget_artist,
                snapshot.artist.ifBlank { context.getString(R.string.widget_unknown_artist) }
            )
        } else {
            views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_idle_title))
            views.setTextViewText(R.id.widget_artist, context.getString(R.string.widget_idle_subtitle))
        }
        if (artwork != null) {
            views.setImageViewBitmap(R.id.widget_artwork, artwork)
        } else {
            views.setImageViewResource(R.id.widget_artwork, R.drawable.ic_widget_music_note)
        }
        views.setImageViewResource(
            R.id.widget_play_pause,
            if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )
        // Play/Pause: event tombol media ke MediaSession yang sama dengan notifikasi/headset/Bluetooth.
        // Previous/Next: aksi langsung ke MusicService (menunggu pemulihan antrean; lihat handleWidgetSkip).
        views.setOnClickPendingIntent(R.id.widget_prev, serviceAction(context, MusicService.ACTION_WIDGET_PREVIOUS, 1))
        views.setOnClickPendingIntent(R.id.widget_play_pause, mediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 2))
        views.setOnClickPendingIntent(R.id.widget_next, serviceAction(context, MusicService.ACTION_WIDGET_NEXT, 3))
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
        return views
    }

    private fun serviceAction(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            context, requestCode, Intent(context, MusicService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun mediaKey(context: Context, keyCode: Int, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode, MediaKeys.intent(context, keyCode),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
