package com.localify.app.data.subtitle

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.localify.app.R

/** Notifikasi AI Subtitle (kanal sendiri; kanal dan notifikasi Lirik AI tidak diubah). */
object SubtitleNotifications {
    const val CHANNEL_ID = "subtitle_ai"
    const val ONGOING_ID = 7201
    const val RESULT_ID = 7202

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(CHANNEL_ID, "Subtitle AI", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Progres pembuatan subtitle video dengan AI"
            manager.createNotificationChannel(channel)
        }
    }

    fun progress(context: Context, title: String, percent: Int, cancel: PendingIntent): Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_localify)
            .setContentTitle("Membuat subtitle AI")
            .setContentText(title + ": " + percent.coerceIn(0, 100) + "%")
            .setProgress(100, percent.coerceIn(0, 100), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(context))
            .addAction(0, "Batal", cancel)
            .build()

    @SuppressLint("MissingPermission")
    fun notifyResult(context: Context, text: String) {
        ensureChannel(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        manager.notify(
            RESULT_ID,
            NotificationCompat.Builder(context, CHANNEL_ID).setSmallIcon(R.drawable.ic_stat_localify).setContentTitle("Subtitle AI")
                .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(openApp(context)).build()
        )
    }

    private fun openApp(context: Context): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
