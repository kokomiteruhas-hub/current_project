package com.localify.app.feature.video

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import com.localify.app.domain.playback.VideoFirstFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Transisi geser tegak antar Shorts. Satu pemutar dan satu TextureView: kotak video digeser mengikuti jari ([drag]); saat dilepas melewati
 * ambang jarak atau kecepatan, video lama meluncur keluar searah geseran, item berikutnya/sebelumnya dimuat selagi di luar layar, lalu
 * halaman tetangga yang ikut bergerak bersama jari ([ShortsPeek]) sudah berada di tempatnya dan video langsung menggantikannya. Bila tidak melewati ambang, kembali ke tempat (pegas). Geseran bertumpuk diabaikan selama [busy].
 * Hanya menulis [VideoUi.shortsSlide] (dibaca di fase gambar), jadi tidak ada recomposition per frame.
 */
internal class ShortsSlide(private val scope: CoroutineScope) {
    private val anim = Animatable(0f)
    @Volatile var busy = false
        private set

    /**
     * Penanda geseran tegak terakhir. Ujung geseran bisa terbaca sebagai ketukan oleh detektor gestur di bawah (posisinya dibaca di dalam layer yang ikut bergeser),
     * yang akan memutar/menjeda video atau memunculkan HUD; ketukan dalam [SWIPE_TAP_GUARD_MS] sesudah geseran diabaikan.
     */
    @Volatile private var lastSwipeAt = 0L
    fun noteSwipe() { lastSwipeAt = android.os.SystemClock.elapsedRealtime() }
    fun recentSwipe(): Boolean = busy || android.os.SystemClock.elapsedRealtime() - lastSwipeAt < SWIPE_TAP_GUARD_MS

    private fun publish() { VideoUi.shortsSlide.floatValue = anim.value }

    /**
     * Mengikuti jari; di ujung antrean (tidak ada tujuan) geseran diredam supaya terasa tertahan. Ditulis SINKRON ke [VideoUi.shortsSlide] (tanpa coroutine/Animatable
     * per event sentuh) agar halaman tidak tertinggal di belakang jari; [release] menyelaraskan Animatable dari nilai terakhir ini.
     */
    fun drag(dy: Float, hasTarget: Boolean) {
        if (busy) return
        VideoUi.shortsSlide.floatValue = if (hasTarget || dy == 0f) dy else dy * RESIST
    }

    /**
     * Dilepas: [dy] total geser (px, negatif = ke atas = berikutnya), [velocity] px/dtk, [height] tinggi kotak.
     * [advance] memindah item; [currentId] id item aktif (untuk menunggu pergantian). Mengembalikan true bila transisi dijalankan.
     */
    fun release(dy: Float, velocity: Float, height: Float, hasTarget: Boolean, advance: () -> Unit, currentId: () -> String?, positionNow: () -> Long = { 0L }, force: Boolean = false): Boolean {
        if (busy) return false
        val goesUp = dy < 0f
        val passed = hasTarget && (force || passes(dy, velocity, true, height))
        busy = true
        scope.launch {
            try {
                anim.snapTo(VideoUi.shortsSlide.floatValue) // lanjut dari posisi terakhir jari
                if (!passed) {
                    anim.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium), initialVelocity = velocity) { publish() }
                    return@launch
                }
                val out = if (goesUp) -height else height
                val before = currentId()
                // Pegas dengan kecepatan awal = kecepatan lepas jari: gerak berlanjut mulus dari jari (bukan mulai dari nol), seperti YouTube Shorts.
                val v0 = if ((velocity < 0f) == goesUp) velocity else 0f
                anim.animateTo(out, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = OUT_STIFFNESS), initialVelocity = v0) { publish() }
                val frameSeq = VideoFirstFrame.seq.value
                advance()
                // Tunggu HANYA sampai item baru terpasang (cepat). Persiapan frame pertama berlangsung di latar ([coverUntilReady]) sambil halaman baru sudah bisa digeser lagi.
                var waited = 0
                while (currentId() == before && waited < MAX_WAIT_MS) { delay(16); waited += 16 }
                if (currentId() == before) {
                    // Gagal pindah: kembalikan halaman lama (bukan menukar ke video lama yang tampak "loncat").
                    anim.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)) { publish() }
                    return@launch
                }
                val newId = currentId()
                VideoUi.shortsCoverId.value = newId // frame pertama menutupi video baru sampai frame sungguhan siap
                anim.snapTo(0f); publish()
                busy = false // bisa langsung digeser lagi; tidak menunggu persiapan frame
                coverUntilReady(newId, frameSeq, positionNow)
            } finally {
                anim.snapTo(0f); publish(); busy = false
            }
        }
        return true
    }

    /** Menunggu item [id] benar-benar tampil (penanda frame pertama pemutar ATAU posisi putar bergerak), lalu melepas penutup bila masih untuk item itu. */
    private fun coverUntilReady(id: String?, frameSeq: Long, positionNow: () -> Long) {
        scope.launch {
            val p0 = positionNow()
            var f = 0
            while (VideoFirstFrame.seq.value == frameSeq && abs(positionNow() - p0) < READY_POS_MS && f < FIRST_FRAME_MAX_MS) { delay(8); f += 8 }
            delay(16)
            if (VideoUi.shortsCoverId.value == id) VideoUi.shortsCoverId.value = null
        }
    }

    /** Layar penuh ditutup / mode berakhir di tengah transisi: kembalikan ke diam. */
    fun reset() { scope.launch { anim.snapTo(0f); publish() } }

    companion object {
        /** Auto-Next: saatnya memulai geser keluar bila sisa putar <= [AUTO_LEAD_MS] (selesai tepat saat video habis), ada tujuan, sedang diputar, tidak diulang satu item, dan item ini belum memicunya. */
        fun autoAdvanceDue(remainingMs: Long, durationMs: Long, hasNext: Boolean, isPlaying: Boolean, repeatOne: Boolean, alreadyFired: Boolean): Boolean =
            !alreadyFired && hasNext && isPlaying && !repeatOne && durationMs > AUTO_MIN_DURATION_MS && remainingMs in 0..AUTO_LEAD_MS
        /** Jeda sebelum pemeriksaan berikutnya: 400 ms saat jeda; selain itu sisa sampai ambang pemicu, dibatasi 20 ms..1000 ms. */
        fun autoPollDelayMs(remainingMs: Long, playing: Boolean): Long =
            if (!playing) 400L else (remainingMs - AUTO_LEAD_MS).coerceIn(20L, 1_000L)

        const val AUTO_LEAD_MS = 170L // = OUT_MS: geser keluar selesai tepat saat video habis
        const val AUTO_MIN_DURATION_MS = 1_000L
        /** Ambang lepas: jarak cukup jauh, atau lemparan cepat searah geseran setelah bergerak minimal [TOUCH_MIN]. Tanpa tujuan tidak pernah lolos. */
        fun passes(dy: Float, velocity: Float, hasTarget: Boolean, height: Float): Boolean =
            hasTarget && (abs(dy) >= PASS_FRACTION * height || abs(velocity) > VELOCITY_MIN && (velocity < 0f) == (dy < 0f) && abs(dy) > TOUCH_MIN)
        const val RESIST = 0.25f
        /** Pindah bila digeser >= 45% tinggi layar (next maupun prev); lemparan cepat searah tetap lolos. */
        const val PASS_FRACTION = 0.45f
        const val TOUCH_MIN = 24f
        const val VELOCITY_MIN = 900f
        const val OUT_MS = 170
        const val IN_MS = 230
        const val OUT_STIFFNESS = 700f
        const val SWIPE_TAP_GUARD_MS = 600L
        const val FIRST_FRAME_MAX_MS = 450
        const val READY_POS_MS = 60L
        const val MAX_WAIT_MS = 2500
    }
}
