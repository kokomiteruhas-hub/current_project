package com.localify.app.data.ai

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.localify.app.R
import com.localify.app.domain.ai.BlockReason

object LyricsNotifications {
    const val CHANNEL_ID = "lyrics_ai"
    const val ONGOING_ID = 7101
    const val RESULT_ID = 7102

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(CHANNEL_ID, "Lirik AI", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Progres pembuatan lirik dengan AI"
            manager.createNotificationChannel(channel)
        }
    }

    fun progress(context: Context, percent: Int, cancel: PendingIntent): Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_localify)
            .setContentTitle("Membuat lirik AI")
            .setContentText("Memproses lagu: " + percent.coerceIn(0, 100) + "%")
            .setProgress(100, percent.coerceIn(0, 100), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(context))
            .addAction(0, "Batal", cancel)
            .build()

    fun result(context: Context, text: String): Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_localify)
            .setContentTitle("Lirik AI")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()

    @SuppressLint("MissingPermission")
    fun notifyResult(context: Context, text: String) {
        ensureChannel(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        manager.notify(RESULT_ID, result(context, text))
    }

    fun reasonText(reason: BlockReason?): String = when (reason) {
        BlockReason.NOT_CHARGING -> "menunggu pengisi daya"
        BlockReason.POWER_SAVE -> "mode hemat daya aktif"
        BlockReason.LOW_BATTERY -> "baterai rendah"
        BlockReason.TOO_HOT -> "perangkat terlalu panas"
        BlockReason.NOT_ENOUGH_SPACE -> "ruang penyimpanan kurang"
        null -> "mesin AI sedang sibuk"
    }

    private fun openApp(context: Context): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
