package com.localify.app.feature.reco

import com.localify.app.domain.reco.RecoKind
import com.localify.app.domain.reco.RecommendationIntent
import com.localify.app.domain.repository.LibraryRepository
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.repository.VideoRepository
import com.localify.app.feature.video.VideoUi
import javax.inject.Inject

enum class OpenResult { OPENED, UNAVAILABLE }

/**
 * Memutar media dari ketukan notifikasi rekomendasi lewat jalur playback yang sudah ada: lagu = `playTracks` (antrean satu lagu), video = `playVideos` (antrean satu video).
 * Keduanya mengganti antrean aktif dengan antrean satu jenis media; `playMixed` tidak dipakai. Ketersediaan diperiksa lebih dulu (media bisa dihapus sejak notifikasi dikirim).
 * `connect()` + antrean aksi `withController` di PlayerManager menjamin pemutaran menunggu controller siap (proses mati sekalipun); layar Sedang Diputar dibuka untuk keduanya.
 */
class RecommendationOpener @Inject constructor(
    private val videos: VideoRepository,
    private val library: LibraryRepository,
    private val playback: PlaybackController
) {
    suspend fun open(request: RecommendationIntent.Request): OpenResult {
        playback.connect()
        return when (request.kind) {
            RecoKind.SONG -> {
                val track = library.tracksByIds(listOf(request.id)).firstOrNull()?.takeIf { !it.isMissing } ?: return OpenResult.UNAVAILABLE
                playback.playTracks(listOf(track), 0)
                VideoUi.openNowPlaying.value = true
                OpenResult.OPENED
            }
            RecoKind.VIDEO -> {
                if (!videos.checkPlayability(request.id).playable) return OpenResult.UNAVAILABLE
                val (items, index) = videos.playItems(listOf(request.id), request.id) ?: return OpenResult.UNAVAILABLE
                VideoUi.playSource.value = com.localify.app.domain.video.VideoPlaySource.None
                playback.playVideos(items, index)
                VideoUi.openNowPlaying.value = true
                OpenResult.OPENED
            }
        }
    }
}
