package com.localify.app.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.domain.audio.ReplayGain
import com.localify.app.domain.audio.ReplayGainSettings
import com.localify.app.domain.video.VideoMediaIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Smart Volume: membaca tag ReplayGain lagu yang sedang diputar (ID3 TXXX atau komentar Vorbis/FLAC dari metadata format audio
 * ExoPlayer) dan menerapkannya sebagai faktor di [VolumeMixer]. Video tidak diubah; lagu tanpa tag dianggap 0 dB. Hanya di main thread.
 */
class ReplayGainController(
    private val player: Player,
    private val mixer: VolumeMixer,
    private val settingsDao: SettingsDao,
    private val scope: CoroutineScope
) {
    private var settings = ReplayGainSettings()
    private var trackDb: Float? = null
    private var albumDb: Float? = null

    fun start() {
        player.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { readTags(tracks); apply() }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { trackDb = null; albumDb = null; apply() }
        })
        scope.launch {
            combine(settingsDao.observe(SettingKeys.REPLAYGAIN_MODE), settingsDao.observe(SettingKeys.REPLAYGAIN_HEADROOM)) { m, h -> ReplayGainSettings.fromStored(m, h) }
                .collect { settings = it; apply() }
        }
    }

    private fun apply() {
        val isVideo = VideoMediaIds.isVideo(player.currentMediaItem?.mediaId)
        mixer.setGain(if (isVideo) 1f else ReplayGain.factor(settings, trackDb, albumDb))
    }

    private fun readTags(tracks: Tracks) {
        trackDb = null; albumDb = null
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO || !group.isSelected) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i)) continue
                val md = group.getTrackFormat(i).metadata ?: continue
                for (e in 0 until md.length()) collect(md[e])
            }
        }
    }

    private fun collect(entry: Metadata.Entry) {
        val key: String?
        val value: String?
        when (entry) {
            is TextInformationFrame -> { key = if (entry.id == "TXXX") entry.description else null; value = entry.values.firstOrNull() }
            is VorbisComment -> { key = entry.key; value = entry.value }
            else -> return
        }
        when (key?.uppercase()) {
            "REPLAYGAIN_TRACK_GAIN" -> trackDb = ReplayGain.parseDb(value)
            "REPLAYGAIN_ALBUM_GAIN" -> albumDb = ReplayGain.parseDb(value)
        }
    }
}
