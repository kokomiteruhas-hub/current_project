package com.localify.app.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.localify.app.domain.video.ExternalAudio

/**
 * Pembungkus [DefaultMediaSourceFactory]. Item biasa (musik dan video tanpa audio eksternal) diserahkan sepenuhnya ke pabrik bawaan, jadi tidak berubah.
 * Hanya item yang membawa [ExternalAudio.EXTRA_URI] di RequestMetadata.extras digabung dengan berkas audio itu lewat [MergingMediaSource]; berkas
 * audio menjadi grup trek audio tambahan di ExoPlayer yang sama (satu pemutar, sink audio yang sama sehingga Equalizer dan Visualizer berlaku).
 */
class ExternalAudioMediaSourceFactory(
    context: Context,
    private val delegate: DefaultMediaSourceFactory = DefaultMediaSourceFactory(context)
) : MediaSource.Factory {
    private val dataSourceFactory = DefaultDataSource.Factory(context)
    // Khusus item video: sama dengan bawaan, tetapi MP4 terfragmentasi tanpa sidx bisa di-seek lewat mfra (jatuh ke perilaku bawaan bila tak ada indeks).
    private val videoDelegate: DefaultMediaSourceFactory = DefaultMediaSourceFactory(context, MfraExtractorsFactory(context))

    override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory {
        delegate.setDrmSessionManagerProvider(drmSessionManagerProvider)
        videoDelegate.setDrmSessionManagerProvider(drmSessionManagerProvider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
        delegate.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        videoDelegate.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }

    override fun getSupportedTypes(): IntArray = delegate.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val isVideo = com.localify.app.domain.video.VideoMediaIds.isVideo(mediaItem.mediaId)
        val base = (if (isVideo) videoDelegate else delegate).createMediaSource(mediaItem)
        val audioUri = externalUriOf(mediaItem) ?: return base
        val audio = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(MediaItem.fromUri(Uri.parse(audioUri)))
        return MergingMediaSource(base, audio)
    }

    companion object {
        /** URI audio eksternal di [mediaItem], atau null bila tidak ada. */
        fun externalUriOf(mediaItem: MediaItem): String? =
            mediaItem.requestMetadata.extras?.getString(ExternalAudio.EXTRA_URI)?.takeIf { it.isNotBlank() }
    }
}
