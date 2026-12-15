package com.localify.app.feature.video

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.localify.app.domain.video.PreviewSeekCoalescer

/**
 * Mesin pratinjau bilah waktu: SATU ExoPlayer bisu khusus pratinjau (pola sama dengan [com.localify.app.feature.home.PreviewPlayerHolder]),
 * dengan dekoder video yang tetap hidup selama gestur geser. Menggantikan pengambilan bingkai per permintaan lewat MediaMetadataRetriever yang
 * terukur membuat dekoder baru untuk SETIAP bingkai (200-800 ms per bingkai di HP uji).
 *
 *  - Hanya trek video: audio dan teks dimatikan, jadi tidak ada dekoder audio, AudioTrack, atau fokus audio. Pemutar utama tidak tersentuh.
 *  - Seek digabung oleh [PreviewSeekCoalescer]: satu seek berjalan, hanya tujuan terbaru yang menunggu.
 *  - Bingkai digambar ke [TextureView] di gelembung pratinjau (diskalakan GPU), tanpa salinan Bitmap.
 *  - Dibangun saat gestur pertama dimulai dan dipakai ulang oleh gestur berikutnya. Dekoder dilepas ([Player.stop]) setelah
 *    [IDLE_STOP_MS] tanpa gestur (atau langsung bila seek pratinjau masih berjalan saat jari dilepas, agar tidak bersaing dengan seek
 *    pemutar utama); instance dilepas setelah [IDLE_RELEASE_MS] atau saat layar/video berganti ([release]).
 *  - Gagal (format tak didukung, dekoder tidak bisa dibuat): [failed] = true dan pemanggil kembali ke [VideoFrameLoader].
 *
 * Semua metode dipanggil dari thread utama; callback pemutar juga di thread utama (looper aplikasi), jadi tidak ada balapan antarthread.
 */
@OptIn(UnstableApi::class)
@Stable
class SeekPreviewEngine(private val appContext: Context, internal val uri: String) {
    private var player: ExoPlayer? = null
    private val coalescer = PreviewSeekCoalescer()
    private val handler = Handler(Looper.getMainLooper())
    private var released = false
    private var view: TextureView? = null
    private var last: PreviewSeekCoalescer.Seek? = null
    /** Nomor seek terakhir yang dikirim; pesan "seek diproses" dari seek lama diabaikan. */
    private var seq = 0
    /** Layar video tampil: pemutar disiapkan di muka ([prewarm]) dan dekoder tidak dilepas setelah gestur. */
    private var warm = false
    private var inGesture = false

    /** Pemutar pratinjau gagal untuk video ini; pratinjau memakai cara lama. */
    var failed by mutableStateOf(false)
        private set

    /** Bingkai sudah tampil di permukaan saat ini (sebelum itu permukaan disembunyikan agar tidak tampil hitam). */
    var frameReady by mutableStateOf(false)
        private set

    private val timeout = Runnable { onSeekDone() }
    private val idleRelease = Runnable { releasePlayer() }
    /** Dekoder dilepas bila tidak ada gestur baru dalam [IDLE_STOP_MS]; instance pemutar dilepas setelah [IDLE_RELEASE_MS]. */
    private val idleStop = Runnable { player?.stop() }
    /** Setelah dekoder dihentikan saat jari dilepas (seek tepat masih berjalan), siapkan lagi sesudah seek pemutar utama selesai. */
    private val rewarm = Runnable { if (warm && !inGesture) player?.let { if (it.playbackState == Player.STATE_IDLE) it.prepare() } }

    private val listener = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            // Hanya bingkai hasil seek pratinjau yang ditampilkan (bukan bingkai posisi awal saat pemutar baru disiapkan).
            if (coalescer.busy) frameReady = true
            onSeekDone()
        }

        override fun onPlayerError(error: PlaybackException) {
            android.util.Log.w(TAG, "pratinjau seek gagal, kembali ke pengambilan bingkai: ${error.errorCodeName}")
            failed = true
            releasePlayer()
        }
    }

    /**
     * Layar video tampil: siapkan pemutar (dijeda, tanpa seek) supaya gestur pertama tidak menunggu pembuatan pemutar dan dekoder.
     * Dekoder yang menganggur tidak mendekode apa pun; dilepas oleh [cool] (aplikasi ke latar) atau saat layar ditutup.
     */
    fun prewarm() {
        if (released || failed) return
        warm = true
        handler.removeCallbacks(idleRelease)
        handler.removeCallbacks(idleStop)
        val p = player ?: build() ?: return
        if (p.playbackState == Player.STATE_IDLE && !inGesture) p.prepare()
    }

    /** Layar video tidak tampil (mis. aplikasi ke latar): lepas dekoder; instance tetap untuk [prewarm] berikutnya. */
    fun cool() {
        warm = false
        handler.removeCallbacks(rewarm)
        if (!inGesture) player?.stop()
    }

    /** Gestur geser dimulai: siapkan pemutar (dijeda) bila belum. */
    fun begin() {
        if (released || failed) return
        inGesture = true
        handler.removeCallbacks(idleRelease)
        handler.removeCallbacks(idleStop)
        handler.removeCallbacks(rewarm)
        val p = player ?: build() ?: return
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
        last?.let { request(it.positionMs, it.exact) }
    }

    /** Tujuan pratinjau baru; [exact] = bingkai tepat (jari diam), selain itu keyframe terdekat (jari bergerak). */
    fun request(positionMs: Long, exact: Boolean) {
        if (released || failed) return
        last = PreviewSeekCoalescer.Seek(positionMs, exact)
        val p = player ?: return
        coalescer.request(clamp(p, positionMs), exact)?.let { issue(p, it) }
    }

    /**
     * Gestur selesai: buang tujuan tertunda. Bila seek pratinjau TEPAT (dekode dari keyframe, bisa ratusan ms) masih berjalan, pemutar
     * langsung dihentikan supaya dekodenya tidak bersaing dengan seek pemutar utama saat jari dilepas (lalu disiapkan lagi sesudah
     * [REWARM_DELAY_MS] bila layar masih tampil). Seek keyframe (puluhan ms) dibiarkan selesai agar dekoder tetap hangat. Tanpa
     * [prewarm], dekoder dilepas setelah [IDLE_STOP_MS] tanpa gestur dan instance setelah [IDLE_RELEASE_MS].
     */
    fun end() {
        inGesture = false
        handler.removeCallbacks(timeout)
        val busyExact = coalescer.busyExact
        coalescer.reset()
        last = null
        frameReady = false
        seq++
        if (busyExact) player?.stop()
        if (released || player == null) return
        if (warm) {
            if (busyExact) handler.postDelayed(rewarm, REWARM_DELAY_MS)
        } else {
            handler.removeCallbacks(idleStop)
            handler.removeCallbacks(idleRelease)
            handler.postDelayed(idleStop, IDLE_STOP_MS)
            handler.postDelayed(idleRelease, IDLE_RELEASE_MS)
        }
    }

    fun attach(v: TextureView) {
        view = v
        frameReady = false
        // Permukaan baru belum berisi bingkai: kirim ulang tujuan terakhir walau posisinya sama.
        coalescer.invalidateShown()
        player?.let { p ->
            p.setVideoTextureView(v)
            last?.let { request(it.positionMs, it.exact) }
        }
    }

    fun detach(v: TextureView) {
        player?.clearVideoTextureView(v)
        if (view === v) view = null
        frameReady = false
    }

    /** Layar atau video berganti: lepas semuanya; panggilan sesudahnya diabaikan. */
    fun release() {
        released = true
        handler.removeCallbacksAndMessages(null)
        releasePlayer()
        view = null
    }

    private fun issue(p: ExoPlayer, s: PreviewSeekCoalescer.Seek) {
        p.setSeekParameters(if (s.exact) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC)
        p.seekTo(s.positionMs)
        watch(p, s.positionMs)
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, SEEK_TIMEOUT_MS)
    }

    /**
     * ExoPlayer 1.4.1 mengabaikan seek tanpa callback apa pun bila posisi hasil penyesuaian sama dengan posisi sekarang (mis. keyframe
     * terdekat yang sama; `ExoPlayerImplInternal.seekToInternal`, "Seek will be performed to the current position. Do nothing."). Pesan
     * pemutar diproses di thread pemutar SESUDAH seek itu, lalu dikirim ke thread utama setelah pembaruan status seek: bila status masih
     * READY, seek tadi tidak dijalankan dan bingkai yang tampil sudah benar, jadi antrean langsung lanjut tanpa menunggu batas waktu.
     */
    private fun watch(p: ExoPlayer, positionMs: Long) {
        val id = ++seq
        runCatching {
            p.createMessage { _, _ ->
                if (id != seq || player !== p || !coalescer.busy || p.playbackState != Player.STATE_READY) return@createMessage
                if (frameReady || view == null) onSeekDone()
                else {
                    // Permukaan baru belum pernah menerima bingkai: paksa satu dekode di posisi yang sama (seek tepat 1 ms bergeser).
                    p.setSeekParameters(SeekParameters.EXACT)
                    p.seekTo((p.currentPosition + 1).coerceAtMost(clamp(p, positionMs + 1)))
                    watch(p, positionMs)
                }
            }.setLooper(Looper.getMainLooper()).send()
        }
    }

    private fun onSeekDone() {
        handler.removeCallbacks(timeout)
        val p = player ?: return
        coalescer.completed()?.let { issue(p, it) }
    }

    private fun clamp(p: ExoPlayer, positionMs: Long): Long {
        val d = p.duration
        return if (d != C.TIME_UNSET && d > END_GUARD_MS) positionMs.coerceIn(0L, d - END_GUARD_MS) else positionMs.coerceAtLeast(0L)
    }

    private fun build(): ExoPlayer? = runCatching {
        ExoPlayer.Builder(appContext, DefaultRenderersFactory(appContext).setEnableDecoderFallback(true))
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(false)
            // Berkas lokal; seek tepat tetap membaca dari keyframe sebelumnya, batas ini hanya mengatur bacaan sesudah posisi tujuan.
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(500, 1_000, 250, 250).build())
            .build().apply {
                volume = 0f
                playWhenReady = false
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                addListener(listener)
                setMediaItem(MediaItem.fromUri(uri))
                view?.let { setVideoTextureView(it) }
            }
    }.onFailure {
        android.util.Log.w(TAG, "pemutar pratinjau tidak bisa dibuat", it)
        failed = true
    }.getOrNull()?.also { player = it }

    private fun releasePlayer() {
        seq++
        handler.removeCallbacks(rewarm)
        handler.removeCallbacks(idleStop)
        handler.removeCallbacks(timeout)
        handler.removeCallbacks(idleRelease)
        coalescer.reset()
        frameReady = false
        player?.let { p ->
            p.removeListener(listener)
            runCatching { p.release() }
        }
        player = null
    }

    private companion object {
        const val TAG = "SeekPreviewEngine"
        /** Seek yang tidak menghasilkan bingkai (mis. posisi sama persis) dianggap selesai setelah batas ini agar antrean tidak macet. */
        const val SEEK_TIMEOUT_MS = 1_500L
        const val IDLE_STOP_MS = 5_000L
        const val REWARM_DELAY_MS = 1_500L
        const val IDLE_RELEASE_MS = 20_000L
        /** Seek tepat di ujung berkas berakhir di ENDED tanpa bingkai: tujuan dijaga sedikit sebelum akhir. */
        const val END_GUARD_MS = 250L
    }
}

/**
 * Satu [SeekPreviewEngine] per video yang dipakai bersama semua bilah waktu: bilah layar penuh dibuat ulang setiap HUD muncul, dan kotak
 * Sedang Diputar memakai video yang sama. Tanpa ini setiap kemunculan HUD membuang pemutar pratinjau dan gestur berikutnya mulai dari nol.
 * Mesin video yang tidak lagi dipakai dilepas segera bila video lain sedang dipakai, selain itu setelah [GRACE_MS].
 */
@OptIn(UnstableApi::class)
internal object SeekPreviewEngines {
    private class Entry(val engine: SeekPreviewEngine) {
        var refs = 0
        val releaseLater = Runnable { dispose(this) }
    }

    private const val GRACE_MS = 20_000L
    private val handler = Handler(Looper.getMainLooper())
    private val entries = HashMap<String, Entry>()

    fun acquire(appContext: Context, uri: String): SeekPreviewEngine {
        val e = entries.getOrPut(uri) { Entry(SeekPreviewEngine(appContext, uri)) }
        handler.removeCallbacks(e.releaseLater)
        e.refs++
        // Video lain yang sudah tidak dipakai tidak perlu menahan dekoder selama masa tenggang.
        entries.values.filter { it !== e && it.refs <= 0 }.forEach { dispose(it) }
        return e.engine
    }

    fun release(engine: SeekPreviewEngine) {
        val e = entries[engine.uri]?.takeIf { it.engine === engine } ?: return
        e.refs--
        if (e.refs > 0) return
        if (entries.values.any { it.refs > 0 }) dispose(e) else handler.postDelayed(e.releaseLater, GRACE_MS)
    }

    private fun dispose(e: Entry) {
        handler.removeCallbacks(e.releaseLater)
        if (entries[e.engine.uri] === e) entries.remove(e.engine.uri)
        e.engine.release()
    }
}
