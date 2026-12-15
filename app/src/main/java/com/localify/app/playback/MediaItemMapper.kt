package com.localify.app.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.localify.app.domain.model.Track
import java.io.File

fun Track.toMediaItem(): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setDurationMs(durationMs)
        .setArtworkUri(artworkPath?.let { Uri.fromFile(File(it)) })
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .build()
    return MediaItem.Builder().setMediaId(id).setUri(uri).setMediaMetadata(metadata).build()
}

fun MediaItem.toTrack(): Track = Track(
    id = mediaId,
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString(),
    album = mediaMetadata.albumTitle?.toString(),
    uri = localConfiguration?.uri?.toString().orEmpty(),
    durationMs = mediaMetadata.durationMs ?: 0L,
    isMissing = false,
    artworkPath = mediaMetadata.artworkUri?.path
)

/** Item video untuk pemutar. mediaId berawalan "video:" supaya tidak tercampur dengan lagu (riwayat, antrean tersimpan). */
fun com.localify.app.domain.model.VideoPlayItem.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(com.localify.app.domain.video.VideoMediaIds.mediaIdOf(id))
        .setUri(uri)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setIsPlayable(true).setIsBrowsable(false).build())
        .setRequestMetadata(
            androidx.media3.common.MediaItem.RequestMetadata.Builder().setMediaUri(android.net.Uri.parse(uri)).setExtras(externalAudio?.let { e ->
                android.os.Bundle().apply {
                    putString(com.localify.app.domain.video.ExternalAudio.EXTRA_URI, e.uri)
                    putString(com.localify.app.domain.video.ExternalAudio.EXTRA_NAME, e.name)
                }
            }).build()
        )
        .build()
