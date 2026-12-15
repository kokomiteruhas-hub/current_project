package com.localify.app.data.reco

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.localify.app.domain.home.FeaturedFolderRules
import com.localify.app.domain.reco.ForegroundGate
import com.localify.app.domain.reco.RecoKind
import com.localify.app.domain.reco.RecommendationChooser
import com.localify.app.domain.reco.RecommendationCodec
import com.localify.app.domain.reco.RecommendationPicker
import com.localify.app.domain.reco.RecommendationQuota
import com.localify.app.domain.repository.LibraryRepository
import com.localify.app.domain.repository.SettingsRepository
import com.localify.app.domain.repository.VideoRepository
import com.localify.app.domain.scanner.Availability
import com.localify.app.domain.scanner.AvailabilityClassifier
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Pemeriksaan berkala rekomendasi (satu-satunya Worker fitur ini; dijadwalkan unik oleh [RecommendationScheduler]). Satu siklus: pengaturan aktif? aplikasi sedang terlihat? (tahan,
 * kuota tidak disentuh) -> notifikasi boleh? -> kuota harian -> pilih media (picker lagu dan video terpisah, riwayat dipulihkan dari penyimpanan, kandidat
 * diperiksa ada dan dapat dibuka) -> cadangkan kuota -> kirim -> kembalikan kuota bila gagal. Selalu mengembalikan success (tidak ada retry): worker yang berjalan ulang tidak
 * dapat mengirim ganda; kegagalan hanya berarti menunggu siklus berikutnya.
 */
class RecommendationWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun store(): RecommendationStore
        fun videos(): VideoRepository
        fun library(): LibraryRepository
        fun settings(): SettingsRepository
    }

    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.IO) { run() }
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.success()
    } finally {
        // Rantai acak: apa pun hasil siklus ini (tahan karena terlihat/jam sunyi/kuota penuh/gagal), jadwalkan pemeriksaan berikutnya selama fitur masih aktif.
        runCatching {
            val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
            if (deps.store().settings().isActive(Build.VERSION.SDK_INT)) RecommendationScheduler.scheduleNext(applicationContext, RecommendationScheduler.nameOf(inputData))
        }
    }

    private suspend fun run() {
        val ctx = applicationContext
        val deps = EntryPointAccessors.fromApplication(ctx, Deps::class.java)
        val store = deps.store()
        val settings = store.settings()
        if (!settings.isActive(Build.VERSION.SDK_INT)) return
        // Jam sunyi 00.00-05.00 (waktu lokal): tidak mengirim apa pun dan tidak menyentuh kuota.
        if (com.localify.app.domain.reco.RecommendationTiming.isQuiet(System.currentTimeMillis())) return
        // Localify sedang terbuka di layar: tahan siklus ini tanpa menyentuh kuota (PiP dianggap bukan foreground).
        if (ForegroundGate.isForeground()) return
        RecommendationNotifier.ensureChannel(ctx)
        if (!RecommendationNotifier.canNotify(ctx)) return

        val history = store.loadHistory()
        val today = LocalDate.now().toString()
        val now = System.currentTimeMillis()
        if (!RecommendationQuota.allowed(history.quota, today)) return

        val blocked = deps.settings().observeFeaturedBlockedFolders().first()
        val videoIds = settings.videoCandidates(
            if (!settings.videos) emptyList() else deps.videos().feedIndex().filter { FeaturedFolderRules.isVideoAllowed(blocked, it.volumeName, it.relativePath) }.map { it.id }
        )
        val songIds = settings.songCandidates(
            if (!settings.songs) emptyList() else deps.library().feedMusicIndex().filter { FeaturedFolderRules.isSongAllowed(blocked, it.folderId) }.map { it.id }
        )
        val songPicker = RecommendationPicker().also { it.restoreUsed(history.usedSongs) }
        val videoPicker = RecommendationPicker().also { it.restoreUsed(history.usedVideos) }
        val chooser = RecommendationChooser(songPicker, videoPicker)
        val choice = chooser.choose(songIds, videoIds, history.quota.lastKind) { kind, id -> isAvailable(deps, kind, id) }
        // Riwayat anti-ulang disimpan walau tidak ada pilihan (kandidat tak valid ikut tercatat terpakai); jenis yang dimatikan tidak berubah.
        if (!songIds.isNullOrEmpty()) store.saveUsed(RecoKind.SONG, songPicker.usedSnapshot())
        if (!videoIds.isNullOrEmpty()) store.saveUsed(RecoKind.VIDEO, videoPicker.usedSnapshot())
        choice ?: return

        val payload = buildPayload(deps, choice) ?: return
        // Pengguna bisa membuka aplikasi selama pemilihan: periksa lagi tepat sebelum mengirim.
        if (ForegroundGate.isForeground()) return
        val reserved = RecommendationQuota.reserve(history.quota, today, now, choice.kind)
        store.saveQuota(reserved) // dicadangkan sebelum kirim: proses mati di antara tidak bisa melampaui batas
        val sent = RecommendationNotifier.send(ctx, choice.kind, choice.id, payload.title, payload.text, payload.image, nonce = now.toString())
        if (!sent) store.saveQuota(RecommendationQuota.rollback(history.quota))
    }

    private class Payload(val title: String, val text: String, val image: android.graphics.Bitmap?)

    private suspend fun buildPayload(deps: Deps, choice: RecommendationChooser.Choice): Payload? = when (choice.kind) {
        RecoKind.SONG -> deps.library().tracksByIds(listOf(choice.id)).firstOrNull()?.let { t ->
            val (title, text) = RecommendationCodec.songText(t.title, t.artist)
            Payload(title, text, RecommendationNotifier.loadImage(t.artworkPath))
        }
        RecoKind.VIDEO -> deps.videos().videoItems(listOf(choice.id)).firstOrNull()?.let { v ->
            val (title, text) = RecommendationCodec.videoText(v.title, v.durationMs)
            Payload(title, text, RecommendationNotifier.loadImage(deps.videos().thumbnailPath(choice.id)))
        }
    }

    /** Ada di database, tidak hilang, dan berkasnya benar-benar dapat dibuka. Hanya "benar-benar ada" yang lolos; izin dicabut atau galat sementara = dilewati (tanpa menandai apa pun). */
    private suspend fun isAvailable(deps: Deps, kind: RecoKind, id: String): Boolean {
        val uri = when (kind) {
            RecoKind.SONG -> deps.library().tracksByIds(listOf(id)).firstOrNull()?.takeIf { !it.isMissing }?.uri
            RecoKind.VIDEO -> deps.videos().videoItems(listOf(id)).firstOrNull()?.takeIf { !it.isMissing && it.playable }
                ?.let { deps.videos().videoPlayItems(listOf(id))[id]?.uri }
        }
        if (uri.isNullOrBlank()) return false
        var error: Throwable? = null
        try {
            applicationContext.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.close() ?: return false
        } catch (t: Throwable) {
            error = t
        }
        return AvailabilityClassifier.classify(error) == Availability.PRESENT
    }
}
