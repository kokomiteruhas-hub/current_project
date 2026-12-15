package com.localify.app.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Listener pada ExoPlayer di MusicService: menyimpan snapshot dan memperbarui widget setiap
 * lagu/status putar berubah, sehingga widget selalu mengikuti playback sebenarnya.
 */
class WidgetPublisher(
    private val context: Context,
    private val player: Player,
    private val scope: CoroutineScope
) : Player.Listener {
    private var cachedPath: String? = null
    private var cachedBitmap: Bitmap? = null

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.containsAny(
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_MEDIA_METADATA_CHANGED,
                Player.EVENT_TIMELINE_CHANGED,
                Player.EVENT_PLAYBACK_STATE_CHANGED
            )
        ) publish()
    }

    fun publish() {
        val item = player.currentMediaItem
        val snapshot = if (item == null) {
            WidgetSnapshot()
        } else {
            WidgetSnapshot(
                hasTrack = true,
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
                artworkPath = item.mediaMetadata.artworkUri?.path,
                isPlaying = player.isPlaying
            )
        }
        WidgetStateStore.save(context, snapshot)
        scope.launch {
            val bitmap = withContext(Dispatchers.Default) { artworkFor(snapshot.artworkPath) }
            WidgetRenderer.update(context, snapshot, bitmap)
        }
    }

    /** Dipanggil saat service dihentikan: widget menampilkan status jeda (sinkron, tanpa coroutine). */
    fun onServiceStopped() {
        val stopped = WidgetStateStore.load(context).copy(isPlaying = false)
        WidgetStateStore.save(context, stopped)
        WidgetRenderer.update(context, stopped, artworkFor(stopped.artworkPath))
    }

    @Synchronized
    private fun artworkFor(path: String?): Bitmap? {
        if (path == null) return null
        if (path == cachedPath) return cachedBitmap
        val bitmap = decodeSampledBitmap(path, WIDGET_ARTWORK_MAX_PX)
        cachedPath = path
        cachedBitmap = bitmap
        return bitmap
    }
}
