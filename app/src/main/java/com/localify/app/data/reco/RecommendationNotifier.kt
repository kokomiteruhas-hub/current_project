package com.localify.app.data.reco

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.localify.app.MainActivity
import com.localify.app.R
import com.localify.app.domain.reco.RecoKind
import com.localify.app.domain.reco.RecommendationIntent

/**
 * Notifikasi rekomendasi acak: channel IMPORTANCE_LOW (senyap, tanpa heads-up), SATU id tetap (rekomendasi baru menggantikan yang lama, tidak menumpuk), gambar lokal bila
 * ada (artwork lagu/thumbnail video) dengan fallback teks. Ketukan membuka MainActivity dengan identitas media dan nonce (diproses sekali di MainActivity).
 */
object RecommendationNotifier {
    const val CHANNEL_ID = "reco_media"
    const val NOTIFICATION_ID = 7201
    private const val MAX_IMAGE_PX = 512

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(CHANNEL_ID, "Rekomendasi media", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Rekomendasi lagu atau video lokal secara acak (senyap)"
            channel.setSound(null, null)
            channel.enableVibration(false)
            channel.setShowBadge(false)
            manager.createNotificationChannel(channel)
        }
    }

    /** Izin (Android 13+), pemblokiran notifikasi aplikasi, dan pemblokiran channel diperiksa sebelum mengirim. */
    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL_ID)
        return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** true = pemanggilan notifikasi tidak menghasilkan error dan notifikasi/channel tidak diblokir. Sistem tidak menjamin notifikasi benar-benar tampil. */
    @SuppressLint("MissingPermission")
    fun send(context: Context, kind: RecoKind, mediaId: String, title: String, text: String, image: Bitmap?, nonce: String): Boolean {
        ensureChannel(context)
        if (!canNotify(context)) return false
        return try {
            val open = Intent(context, MainActivity::class.java)
                .setAction(RecommendationIntent.ACTION)
                .putExtra(RecommendationIntent.EXTRA_KIND, kind.id)
                .putExtra(RecommendationIntent.EXTRA_ID, mediaId)
                .putExtra(RecommendationIntent.EXTRA_NONCE, nonce)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pending = PendingIntent.getActivity(context, NOTIFICATION_ID, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_localify)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(pending)
            if (image != null) builder.setLargeIcon(image).setStyle(NotificationCompat.BigPictureStyle().bigPicture(image).bigLargeIcon(null as Bitmap?))
            else builder.setStyle(NotificationCompat.BigTextStyle().bigText(text))
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Memuat gambar lokal diperkecil (maksimal sisi 512 px); null bila tidak ada, rusak, atau gagal (notifikasi lanjut tanpa gambar). */
    fun loadImage(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= MAX_IMAGE_PX && bounds.outHeight / (sample * 2) >= MAX_IMAGE_PX) sample *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (e: Throwable) {
            null
        }
    }
}
