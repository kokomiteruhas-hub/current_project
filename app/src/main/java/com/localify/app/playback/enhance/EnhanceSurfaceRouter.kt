package com.localify.app.playback.enhance

import android.os.Handler
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import com.localify.app.domain.video.EnhanceConfig

/** Tanda aplikasi tampil (MainActivity onStart/onStop); dibaca router untuk melepas pipeline GL saat aplikasi di latar. */
object EnhanceVisibility {
    @Volatile var visible = true
    @Volatile var listener: (() -> Unit)? = null
    fun set(v: Boolean, main: Handler) { visible = v; main.post { listener?.invoke() } }
}

/**
 * Video Enhancement: memilih jalur permukaan video milik SATU pemutar. Jalur langsung (bawaan, sama seperti sebelumnya): permukaan dari UI diteruskan apa
 * adanya ke pemutar. Jalur GL: pemutar menulis ke Surface masukan [EnhanceGlPipeline], yang menggambar ke permukaan dari UI. Beralih keduanya hanya mengganti
 * keluaran video pemutar yang sama (tanpa pemutar atau dekoder kedua; ExoPlayer memblokir sampai keluaran lama tidak dipakai lagi). Hanya di thread aplikasi pemutar.
 *
 * Jalur GL hanya hidup selama SEMUA syarat terpenuhi (lihat [eligible]): dipilih pengguna, ada permukaan tampilan yang valid, item punya trek video, aplikasi tampil,
 * dan pemutaran tidak dijeda lebih lama dari [IDLE_TIMEOUT_MS]. Selain itu pipeline (thread, EGL, tekstur) dilepas penuh dan jalur langsung dipakai; saat syarat
 * kembali terpenuhi pipeline dibangun lagi. Gagal di jalur GL (inisialisasi, shader, EGL, swap) selalu kembali ke jalur langsung.
 */
class EnhanceSurfaceRouter(private val player: Player, private val main: Handler) {
    private var display: Surface? = null
    private var config = EnhanceConfig()
    private var hdr = false
    private var pipeline: EnhanceGlPipeline? = null
    private var hasVideo = false
    private var idleExpired = false
    private val idleRunnable = Runnable { idleExpired = true; evaluate() }
    // Trek video sesaat kosong saat transisi antar item: dianggap "tanpa video" hanya bila bertahan lebih dari NO_VIDEO_GRACE_MS (tanpa bangun-lepas pipeline tiap ganti video).
    private val noVideoRunnable = Runnable { hasVideo = false; evaluate() }


    private val listener = object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) {
            main.removeCallbacks(noVideoRunnable)
            if (tracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) { hasVideo = true; hdr = isHdr(tracks); evaluate() } else main.postDelayed(noVideoRunnable, NO_VIDEO_GRACE_MS)
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            main.removeCallbacks(idleRunnable)
            if (isPlaying) idleExpired = false
            else if (config.isActive) main.postDelayed(idleRunnable, IDLE_TIMEOUT_MS)
            evaluate()
        }
    }

    init {
        hasVideo = player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)
        hdr = isHdr(player.currentTracks)
        player.addListener(listener)
        EnhanceVisibility.listener = { evaluate() }
    }

    /** HDR (PQ/HLG) dan Dolby Vision tidak diproses: shader ini mengasumsikan SDR. Jalur langsung dipakai. */
    private fun isHdr(tracks: Tracks): Boolean = tracks.groups.any { g ->
        g.type == C.TRACK_TYPE_VIDEO && (0 until g.length).any { i ->
            g.isTrackSelected(i) && g.getTrackFormat(i).let { f ->
                EnhanceHdr.isHdr(f.colorInfo?.colorTransfer, f.sampleMimeType)
            }
        }
    }

    private fun eligible(): Boolean = config.isActive && display?.isValid == true && hasVideo && !hdr && EnhanceVisibility.visible && !idleExpired

    /** Dipanggil menggantikan setVideoSurface(surface) dari UI. */
    fun setSurface(s: Surface?) {
        display = s
        if (s == null) { if (pipeline != null) stopToDirect(clear = true) else player.clearVideoSurface(); return }
        val p = pipeline
        if (p != null) {
            if (!p.attachDisplay(s)) fallback() // permukaan baru tak bisa dipakai: kembali ke jalur langsung
            return
        }
        if (eligible() && startGl(s)) return
        player.setVideoSurface(s)
    }

    /** Dipanggil menggantikan clearVideoSurface(...) dari UI; [direct] meneruskan panggilan asli bila jalur GL tidak aktif. */
    fun clear(direct: () -> Unit) {
        display = null
        if (pipeline != null) stopToDirect(clear = true) else direct()
    }

    /** Konfigurasi baru dari pengguna: parameter langsung diteruskan ke pipeline yang berjalan (tanpa memulai ulang apa pun); pipeline dibangun atau dilepas sesuai [EnhanceConfig.isActive]. */
    fun setConfig(c: EnhanceConfig) {
        val was = config.isActive
        config = c
        if (c.isActive != was) {
            main.removeCallbacks(idleRunnable)
            idleExpired = false
            if (c.isActive && !player.isPlaying) main.postDelayed(idleRunnable, IDLE_TIMEOUT_MS)
        }
        pipeline?.setParams(c.params())
        evaluate()
    }

    /** Menutup jalur GL (dipakai saat layanan berhenti); permukaan tampilan dikembalikan ke pemutar. */
    fun shutdown() {
        config = EnhanceConfig()
        main.removeCallbacks(idleRunnable)
        player.removeListener(listener)
        main.removeCallbacks(noVideoRunnable)
        EnhanceVisibility.listener = null
        stopToDirect(clear = false)
    }

    private fun evaluate() {
        val d = display
        if (eligible()) {
            if (pipeline == null && d != null && !startGl(d)) { config = config.copy(master = false); player.setVideoSurface(d) }
        } else if (pipeline != null) {
            stopToDirect(clear = false)
        }
    }

    /** true bila jalur GL kini berjalan (diteruskan ke pemutar); false bila perlu jalur langsung oleh pemanggil. */
    private fun startGl(d: Surface): Boolean {
        var ref: EnhanceGlPipeline? = null
        val p = EnhanceGlPipeline { _ -> main.post { if (pipeline != null && pipeline === ref) fallback() } }
        ref = p
        val input = p.prepare(config.params())
        if (input == null) { p.release(); return false }
        player.setVideoSurface(input) // memblokir sampai dekoder berpindah: permukaan tampilan kini bebas dari produser lama
        if (!p.attachDisplay(d)) {
            player.setVideoSurface(d)
            p.release()
            config = config.copy(master = false) // tidak dicoba terus-menerus
            return true
        }
        pipeline = p
        return true
    }

    private fun stopToDirect(clear: Boolean) {
        val p = pipeline ?: return
        pipeline = null
        p.detachDisplay() // lepaskan Surface tampilan lebih dulu agar pemutar bisa tersambung kembali
        val d = display
        if (!clear && d != null && d.isValid) player.setVideoSurface(d) else player.clearVideoSurface()
        p.release() // setelah pemutar berpindah; tidak ada lagi yang menulis ke Surface masukan
    }

    private companion object {
        /** Lama dijeda sebelum pipeline GL dilepas (dibangun lagi saat pemutaran dilanjutkan). */
        const val IDLE_TIMEOUT_MS = 30_000L
        const val NO_VIDEO_GRACE_MS = 1500L
    }

    private fun fallback() {
        config = config.copy(master = false) // gagal: tidak dicoba lagi sampai konfigurasi diubah pengguna
        main.removeCallbacks(idleRunnable)
        stopToDirect(clear = false)
    }
}
