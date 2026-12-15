package com.localify.app.playback

import android.os.Handler
import android.os.SystemClock
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import com.localify.app.domain.playback.PlayPauseFade

/**
 * Pembungkus pemutar untuk MediaSession: play() menaikkan volume halus dari 0, pause() menurunkan volume halus
 * dulu baru benar-benar jeda. Berlaku untuk semua kontrol yang lewat sesi (aplikasi, notifikasi, layar kunci,
 * headset, widget, timer tidur). Jeda yang dipaksa sistem (fokus audio hilang, headset dicabut) tidak lewat sini
 * dan tidak di-fade. Durasi 0 = perilaku asli tanpa efek. Hanya dipakai di main thread.
 *
 * Selama fade-out, pemutar sebenarnya masih memutar. Agar ikon putar/jeda berganti seketika, pembungkus ini
 * melapor "dijeda" (playWhenReady dan isPlaying = false) begitu pause() ditekan dan memberi tahu pendengar; bila
 * play() ditekan lagi di tengah fade-out, fade dibatalkan dan keadaan dilaporkan kembali "memutar".
 */
class FadingPlayer(
    player: Player,
    private val mixer: VolumeMixer,
    /** Dipanggil tepat sebelum seek dijalankan (posisi tujuan dalam ms); dipakai memilih ketepatan seek per kasus. */
    private val beforeSeek: (Long) -> Unit = {},
    /** Durasi fade-in lagu PERTAMA sesi playback baru (0 = tanpa efek, mis. video); lihat [play]. */
    private val initialFadeMs: () -> Long = { 0L },
    private val fadeMs: () -> Long
) : ForwardingPlayer(player) {

    /** Video Enhancement: bila dipasang, permukaan video dari UI melewati router (jalur langsung atau GL); kosong = perilaku asli. */
    var surfaceRouter: com.localify.app.playback.enhance.EnhanceSurfaceRouter? = null

    override fun setVideoSurface(surface: android.view.Surface?) { val r = surfaceRouter; if (r != null) r.setSurface(surface) else super.setVideoSurface(surface) }

    override fun clearVideoSurface() { val r = surfaceRouter; if (r != null) r.clear { super.clearVideoSurface() } else super.clearVideoSurface() }

    override fun clearVideoSurface(surface: android.view.Surface?) { val r = surfaceRouter; if (r != null) r.clear { super.clearVideoSurface(surface) } else super.clearVideoSurface(surface) }

    override fun seekTo(positionMs: Long) { beforeSeek(positionMs); super.seekTo(positionMs) }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) { if (mediaItemIndex == currentMediaItemIndex) beforeSeek(positionMs); super.seekTo(mediaItemIndex, positionMs) }

    private val handler = Handler(player.applicationLooper)
    private var step: Runnable? = null
    private var fadingOut = false
    private val listeners = ArrayList<Player.Listener>()

    /**
     * Fade-in lagu pertama sesi playback baru: sesi baru = belum pernah ada play() sejak layanan dibuat atau sejak stop(). Pause/Resume, pindah lagu, dan
     * lagu lain di tengah sesi tidak terpengaruh. Volume ditahan di 0 sampai suara benar-benar mulai ([Player.isPlaying]) lalu naik lewat transport mixer
     * yang sama dengan fade putar/jeda, jadi tidak ada lonjakan walau pemuatan lagu lambat (ramp tidak habis sebelum suara keluar).
     */
    private var sessionStarted = false
    private var pendingInitial = false
    private var initialDurationMs = 0L
    private val initialRamp = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying && pendingInitial) beginInitialRamp()
        }
    }

    init { player.addListener(initialRamp) }

    private fun startInitialFade(ms: Long) {
        cancel()
        mixer.setTransport(0f)
        initialDurationMs = ms
        pendingInitial = true
        super.play()
        if (wrappedPlayer.isPlaying) beginInitialRamp()
    }

    private fun beginInitialRamp() {
        pendingInitial = false
        animate(0f, 1f, initialDurationMs) { }
    }

    override fun addListener(listener: Player.Listener) {
        listeners.add(listener)
        super.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        listeners.remove(listener)
        super.removeListener(listener)
    }

    override fun getPlayWhenReady(): Boolean = if (fadingOut) false else super.getPlayWhenReady()

    override fun isPlaying(): Boolean = if (fadingOut) false else super.isPlaying()

    override fun play() {
        val firstOfSession = !sessionStarted && !wrappedPlayer.playWhenReady
        sessionStarted = true
        if (firstOfSession) {
            val initialMs = initialFadeMs()
            if (initialMs > 0L) { startInitialFade(initialMs); return }
        }
        val ms = fadeMs()
        val wasFadingOut = fadingOut
        if (ms <= 0L) {
            cancel()
            mixer.setTransport(1f)
            super.play()
            if (wasFadingOut) notifyPlaying(true)
            return
        }
        // Sudah memutar penuh dan tidak sedang fade: tidak perlu efek.
        if (wrappedPlayer.playWhenReady && !wasFadingOut && step == null && mixer.transport >= 1f) {
            super.play()
            return
        }
        val from = if (wrappedPlayer.playWhenReady) mixer.transport else 0f
        cancel()
        mixer.setTransport(from)
        super.play()
        if (wasFadingOut) notifyPlaying(true)   // fade-out dibatalkan: ikon kembali ke "memutar"
        animate(from, 1f, ms) { }
    }

    override fun pause() {
        pendingInitial = false
        val ms = fadeMs()
        if (ms <= 0L || !wrappedPlayer.playWhenReady) {
            cancel()
            mixer.setTransport(1f)
            super.pause()
            return
        }
        if (fadingOut) return
        fadingOut = true
        notifyPlaying(false)   // ikon langsung berganti ke "jeda" walau suara masih memudar
        animate(mixer.transport, 0f, ms) {
            fadingOut = false
            super.pause()
            mixer.setTransport(1f)   // volume dipulihkan saat sudah hening dan jeda; play() berikutnya mulai dari 0
        }
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (playWhenReady) play() else pause()
    }

    override fun stop() {
        val wasFadingOut = fadingOut
        sessionStarted = false
        cancel()
        mixer.setTransport(1f)
        super.stop()
        if (wasFadingOut) notifyPlaying(false)
    }

    override fun release() {
        cancel()
        wrappedPlayer.removeListener(initialRamp)
        super.release()
    }

    /** Memberi tahu pendengar bahwa keadaan putar berubah di tingkat pembungkus (pemutar asli belum berubah). */
    private fun notifyPlaying(playing: Boolean) {
        val snapshot = ArrayList(listeners)
        for (l in snapshot) {
            l.onPlayWhenReadyChanged(playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            l.onIsPlayingChanged(playing)
        }
    }

    private fun cancel() {
        step?.let { handler.removeCallbacks(it) }
        step = null
        fadingOut = false
        pendingInitial = false
    }

    /** Menggerakkan faktor transport dari [from] ke [to]; durasi sebanding dengan jarak yang ditempuh. */
    private fun animate(from: Float, to: Float, fullMs: Long, onEnd: () -> Unit) {
        step?.let { handler.removeCallbacks(it) }
        val distance = kotlin.math.abs(to - from)
        val duration = (fullMs * distance).toLong()
        if (duration <= 0L) {
            mixer.setTransport(to)
            step = null
            onEnd()
            return
        }
        val start = SystemClock.uptimeMillis()
        val runnable = object : Runnable {
            override fun run() {
                val elapsed = SystemClock.uptimeMillis() - start
                if (elapsed >= duration) {
                    mixer.setTransport(to)
                    step = null
                    onEnd()
                    return
                }
                // Naik: from + (1 - from) * p^2 (fade-in). Turun: from * (1 - p)^2 (fade-out). Kurva kuadrat: lihat PlayPauseFade.
                val value = if (to >= from) from + (to - from) * PlayPauseFade.fadeIn(elapsed, duration)
                else from * PlayPauseFade.fadeOut(elapsed, duration)
                mixer.setTransport(value)
                handler.postDelayed(this, FRAME_MS)
            }
        }
        step = runnable
        handler.post(runnable)
    }

    private companion object {
        const val FRAME_MS = 16L
    }
}
