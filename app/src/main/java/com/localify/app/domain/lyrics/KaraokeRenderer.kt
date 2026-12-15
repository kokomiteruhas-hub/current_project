package com.localify.app.domain.lyrics

import com.localify.app.domain.model.WordTiming

/**
 * Gaya renderer Karaoke yang dipakai bersama Music Lyrics dan Video Subtitle (satu pengaturan global `karaoke_renderer`).
 * JUMP = kata langsung berwarna saat dimulai (perilaku lama, bawaan). SMOOTH = warna terisi progresif selama kata berlangsung.
 */
enum class KaraokeRenderer(val stored: String) {
    JUMP("jump"), SMOOTH("smooth");

    companion object { fun fromStored(v: String?): KaraokeRenderer = entries.firstOrNull { it.stored == v } ?: JUMP }
}

/** Keadaan sorotan satu baris: kata [active] sudah dimulai (-1 = belum), dan [fraction] 0..1 adalah isian kata aktif. Kata sebelum [active] penuh, sesudahnya redup. */
data class KaraokeState(val active: Int, val fraction: Float)

/** Hitungan murni (tanpa UI) untuk sorotan Karaoke. Memakai ulang [LyricsKaraoke.activeWordIndex]; teks dan waktu kata tidak diubah. */
object KaraokeFill {
    /** Batas durasi perkiraan akhir kata (jeda panjang antar kata dianggap tidak aman untuk diisi pelan-pelan). */
    const val MAX_ESTIMATE_MS = 5_000L

    /**
     * @param positionMs posisi efektif (sudah dikurangi offset).
     * JUMP selalu fraksi 1. SMOOTH: fraksi = (posisi - mulai) / (akhir - mulai); akhir dibatasi oleh mulai kata berikutnya supaya penuh tepat saat kata berikutnya
     * dimulai. Tanpa akhir yang sah (null, <= mulai) kata itu memakai perilaku JUMP.
     */
    fun state(words: List<WordTiming>, positionMs: Long, renderer: KaraokeRenderer): KaraokeState {
        val active = LyricsKaraoke.activeWordIndex(words, positionMs)
        if (active < 0) return KaraokeState(-1, 0f)
        if (renderer == KaraokeRenderer.JUMP) return KaraokeState(active, 1f)
        val w = words[active]
        val next = words.getOrNull(active + 1)?.startMs?.takeIf { it > w.startMs }
        val real = w.endMs
        // endMs asli (valid) diprioritaskan; kosong -> perkiraan visual = mulai kata berikutnya (hanya untuk menggambar, tidak disimpan).
        // endMs tidak valid, kata terakhir tanpa endMs, mulai berikutnya tidak berurutan, atau jeda > MAX_ESTIMATE_MS -> JUMP.
        val end = when {
            real != null -> if (real > w.startMs) (if (next != null) minOf(real, next) else real) else return KaraokeState(active, 1f)
            next != null && next - w.startMs <= MAX_ESTIMATE_MS -> next
            else -> return KaraokeState(active, 1f)
        }
        val f = (positionMs - w.startMs).toFloat() / (end - w.startMs).toFloat()
        return KaraokeState(active, f.coerceIn(0f, 1f))
    }
}
