package com.localify.app.data.reco

import android.content.Context
import android.os.Build
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.localify.app.domain.reco.RecommendationSchedulePlan
import com.localify.app.domain.reco.RecommendationTiming
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Penjadwalan pemeriksaan rekomendasi: rantai pekerjaan WorkManager sekali-jalan dengan penundaan ACAK ([RecommendationTiming]: 45-180 menit, tidak pernah di jam sunyi 00.00-05.00).
 * Tiap pemeriksaan menjadwalkan yang berikutnya sendiri ([scheduleNext], dipanggil worker); dua nama unik bergantian supaya pekerjaan yang sedang berjalan tidak ikut terganti. [sync] hanya
 * memulai rantai bila belum ada (membuka aplikasi tidak menggeser jadwal). Tanpa exact alarm dan tanpa foreground service; menyalakan fitur tidak langsung mengirim notifikasi. Mati (atau
 * Android 12 ke bawah) = rantai dibatalkan. Doze, App Standby, dan penghemat baterai dapat menunda pemeriksaan.
 */
@Singleton
class RecommendationScheduler @Inject constructor(@ApplicationContext private val context: Context, private val store: RecommendationStore) {
    suspend fun sync() {
        val wm = WorkManager.getInstance(context)
        if (RecommendationSchedulePlan.desired(store.settings(), Build.VERSION.SDK_INT)) {
            val pending = NAMES.any { n -> wm.getWorkInfosForUniqueWork(n).get().any { !it.state.isFinished } }
            if (!pending) scheduleNext(context, UNIQUE_NAME)
        } else {
            NAMES.forEach { wm.cancelUniqueWork(it) }
            wm.cancelUniqueWork(LEGACY_PERIODIC_NAME)
        }
        // Jadwal periodik 60 menit versi lama (bila ada) diganti rantai acak.
        wm.cancelUniqueWork(LEGACY_PERIODIC_NAME)
    }

    companion object {
        const val UNIQUE_NAME = "reco_notification_check"
        private const val ALT_NAME = "reco_notification_check_b"
        private const val LEGACY_PERIODIC_NAME = "reco_notification_check"
        private val NAMES = listOf(UNIQUE_NAME, ALT_NAME)
        private const val KEY_NAME = "name"

        /** Menjadwalkan satu pemeriksaan berikutnya (penundaan acak, bukan jam sunyi) dengan nama unik yang BERBEDA dari [currentName]. */
        fun scheduleNext(context: Context, currentName: String) {
            val next = if (currentName == UNIQUE_NAME) ALT_NAME else UNIQUE_NAME
            val delay = RecommendationTiming.nextDelayMs(System.currentTimeMillis())
            val request = OneTimeWorkRequestBuilder<RecommendationWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_NAME to next))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(next, ExistingWorkPolicy.REPLACE, request)
        }

        fun nameOf(input: androidx.work.Data): String = input.getString(KEY_NAME) ?: UNIQUE_NAME
    }
}
