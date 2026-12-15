package com.localify.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/** Ringkasan status pemutaran untuk widget. Disimpan agar widget tetap benar saat service mati. */
data class WidgetSnapshot(
    val hasTrack: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val artworkPath: String? = null,
    val isPlaying: Boolean = false
)

object WidgetStateStore {
    private const val PREFS = "localify_widget"

    fun save(context: Context, snapshot: WidgetSnapshot) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("hasTrack", snapshot.hasTrack)
            .putString("title", snapshot.title)
            .putString("artist", snapshot.artist)
            .putString("artworkPath", snapshot.artworkPath)
            .putBoolean("isPlaying", snapshot.isPlaying)
            .apply()
    }

    fun load(context: Context): WidgetSnapshot {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return WidgetSnapshot(
            hasTrack = p.getBoolean("hasTrack", false),
            title = p.getString("title", "").orEmpty(),
            artist = p.getString("artist", "").orEmpty(),
            artworkPath = p.getString("artworkPath", null),
            isPlaying = p.getBoolean("isPlaying", false)
        )
    }
}

const val WIDGET_ARTWORK_MAX_PX = 256

enum class WidgetSize { Compact, Standard, Large }

/**
 * Memilih tata letak dari ukuran widget (dp, OPTION_APPWIDGET_MIN_*). Ukuran 0/tidak diketahui -> Standard.
 * Lebar < 180dp (~2 sel) = Compact; tinggi >= 110dp (~2 baris) = Large.
 */
fun widgetSizeFor(minWidthDp: Int, minHeightDp: Int): WidgetSize = when {
    minWidthDp in 1..179 -> WidgetSize.Compact
    minHeightDp >= 110 -> WidgetSize.Large
    else -> WidgetSize.Standard
}

/** Faktor subsampling (pangkat 2) agar sisi terpendek hasil tidak kurang dari [maxPx]. */
fun calculateSampleSize(width: Int, height: Int, maxPx: Int): Int {
    var sample = 1
    var w = width
    var h = height
    while (w / 2 >= maxPx && h / 2 >= maxPx) {
        w /= 2
        h /= 2
        sample *= 2
    }
    return sample
}

/** Decode artwork kecil untuk RemoteViews (batas ukuran memori widget). */
fun decodeSampledBitmap(path: String?, maxPx: Int): Bitmap? {
    if (path == null) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, maxPx)
            }
            BitmapFactory.decodeFile(path, options)
        }
    } catch (e: Exception) {
        null
    }
}
