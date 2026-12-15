package com.localify.app.feature.home

import android.content.Context
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.localify.app.domain.repository.VideoItem
import com.localify.app.domain.video.VideoScale
import com.localify.app.domain.video.VideoScaleMode
import com.localify.app.feature.video.VideoLibraryViewModel
import com.localify.app.feature.video.VideoThumbnail
import com.localify.app.feature.video.VideoUi
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Satu ExoPlayer pratinjau yang DIPAKAI BERSAMA semua slide video di header (dibuat malas sekali, dilepas saat header hilang).
 * Dulu tiap slide membuat dan membuang pemutar sendiri; membangun pemutar + dekoder berulang-ulang (tiap geser otomatis) adalah
 * pemborosan CPU terbesar. Bisu, tanpa fokus audio, dan buffer sangat kecil (berkas lokal, klip 5 detik).
 */
class PreviewPlayerHolder(private val appContext: Context) {
    private var player: ExoPlayer? = null

    fun get(): ExoPlayer = player ?: ExoPlayer.Builder(appContext)
        .setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, false)
        .setHandleAudioBecomingNoisy(false)
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(500, 2_500, 250, 500).build())
        .build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setSeekParameters(SeekParameters.CLOSEST_SYNC)
            videoScalingMode = C.VIDEO_SCALING_MODE_DEFAULT
        }.also { player = it }

    fun release() {
        player?.release()
        player = null
    }
}

/**
 * Pratinjau video asli di slide header: klip 5 detik dari adegan ACAK, bisu, diputar berulang. Hanya selagi slide ini di depan,
 * aplikasi tampil, dan video utama tidak sedang memutar (agar tidak ada dua dekoder video sekaligus). Thumbnail tetap tampil di bawah
 * sampai bingkai pertama siap, lalu pudar ke video.
 */
@Composable
fun VideoPreviewLoop(
    video: VideoItem,
    active: Boolean,
    videoViewModel: VideoLibraryViewModel,
    holder: PreviewPlayerHolder,
    modifier: Modifier
) {
    VideoThumbnail(video, videoViewModel, modifier)
    if (!active) return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val mainPlaying by VideoUi.videoPlaying.collectAsState()
    // Header Home tetap tersusun di belakang Sedang Diputar/layar penuh: tanpa ini setiap seek (video utama berhenti sesaat) atau jeda di sana
    // menyiapkan klip pratinjau tak terlihat (dekoder video + audio baru) yang bersaing dengan seek pemutar utama.
    val nowPlayingOpen by VideoUi.nowPlayingOpen.collectAsState()
    val fullscreen by VideoUi.fullscreen.collectAsState()
    var uri by remember(video.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(video.id) { uri = videoViewModel.videoUri(video.id) }
    // Pemutar baru dipakai setelah slide tenang sebentar: geseran cepat tidak memicu pemutaran yang langsung dibuang.
    var settled by remember(video.id) { mutableStateOf(false) }
    LaunchedEffect(video.id) { delay(SETTLE_MS); settled = true }
    val u = uri ?: return
    if (!settled || !lifecycleState.isAtLeast(Lifecycle.State.STARTED) || mainPlaying || nowPlayingOpen || fullscreen) return
    PreviewPlayer(holder, u, video.durationMs, modifier)
}

private const val CLIP_MS = 5_000L
private const val SETTLE_MS = 700L

@Composable
private fun PreviewPlayer(holder: PreviewPlayerHolder, uri: String, durationMs: Long, modifier: Modifier) {
    val player = remember(holder) { holder.get() }
    var videoW by remember(uri) { mutableIntStateOf(0) }
    var videoH by remember(uri) { mutableIntStateOf(0) }
    var rotation by remember(uri) { mutableIntStateOf(0) }
    var ratio by remember(uri) { mutableFloatStateOf(1f) }
    var ready by remember(uri) { mutableStateOf(false) }
    DisposableEffect(player, uri) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(size: VideoSize) {
                videoW = size.width; videoH = size.height; rotation = size.unappliedRotationDegrees; ratio = size.pixelWidthHeightRatio
            }
            override fun onRenderedFirstFrame() { ready = true }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            // Hentikan bila masih memutar klip INI (slide berikutnya mungkin sudah memasang klipnya sendiri); dekoder dilepas, pemutar tetap.
            if (player.currentMediaItem?.localConfiguration?.uri?.toString() == uri) {
                player.stop()
                player.clearMediaItems()
            }
        }
    }
    LaunchedEffect(player, uri) {
        // Adegan acak: mulai di antara 10% dan 85% durasi, tetapi pastikan klip 5 detik muat.
        val total = durationMs.takeIf { it > 0 } ?: 0L
        val start = if (total > CLIP_MS * 2) {
            val lo = total / 10
            val hi = (total * 85 / 100).coerceAtMost(total - CLIP_MS)
            if (hi > lo) Random.nextLong(lo, hi) else lo
        } else 0L
        val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(start).setEndPositionMs(start + CLIP_MS).build()
        player.setMediaItem(MediaItem.Builder().setUri(uri).setClippingConfiguration(clip).build())
        player.prepare()
        player.playWhenReady = true
        // Cadangan bila peristiwa bingkai pertama terlewat (pemutar dipakai ulang).
        delay(1_500)
        ready = true
    }
    val fade by animateFloatAsState(if (ready) 1f else 0f, tween(350), label = "previewFade")
    // TextureView meregang mengisi tampilannya, jadi ukuran dan posisinya dipasang manual agar video menutup kotak (potong, tanpa distorsi),
    // sama seperti pemutar utama.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.clipToBounds().alpha(fade)) {
        val cw = constraints.maxWidth.toFloat()
        val ch = constraints.maxHeight.toFloat()
        val (dw, dh) = VideoScale.displaySize(videoW, videoH, ratio, rotation)
        val r = VideoScale.layout(cw, ch, dw, dh, VideoScaleMode.CROP)
        AndroidView(
            factory = { ctx -> TextureView(ctx).also { player.setVideoTextureView(it) } },
            onRelease = { player.clearVideoTextureView(it) },
            modifier = Modifier.layout { measurable, c ->
                val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(r.width.roundToInt().coerceAtLeast(1), r.height.roundToInt().coerceAtLeast(1)))
                layout(c.maxWidth, c.maxHeight) { p.place(r.offsetX.roundToInt(), r.offsetY.roundToInt()) }
            }
        )
    }
}
