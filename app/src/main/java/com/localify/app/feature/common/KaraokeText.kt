package com.localify.app.feature.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.localify.app.domain.lyrics.KaraokeState
import com.localify.app.domain.model.WordTiming

/**
 * Penggambar Karaoke bersama (Music Lyrics dan Video Subtitle). Kata sebelum [KaraokeState.active] berwarna [on], sesudahnya [off].
 * Kata aktif dengan fraksi < 1 terisi dari kiri ke kanan: karakter di depan batas isian [on], satu karakter di batas dicampur, sisanya [off].
 * Fraksi 1 (JUMP) memberi hasil sama dengan pewarnaan per kata yang lama. Hanya warna yang diatur; teks tidak diubah.
 */
fun karaokeAnnotated(words: List<WordTiming>, state: KaraokeState, on: Color, off: Color): AnnotatedString = buildAnnotatedString {
    words.forEachIndexed { i, w ->
        if (i < state.active || (i == state.active && state.fraction >= 1f)) {
            withStyle(SpanStyle(color = on)) { append(w.text) }
        } else if (i != state.active) {
            withStyle(SpanStyle(color = off)) { append(w.text) }
        } else {
            val t = w.text
            val total = t.codePointCount(0, t.length)
            val pos = state.fraction.coerceIn(0f, 1f) * total
            val full = pos.toInt().coerceAtMost(total)
            val cut = t.offsetByCodePoints(0, full)
            if (cut > 0) withStyle(SpanStyle(color = on)) { append(t.substring(0, cut)) }
            if (full < total) {
                val edge = t.offsetByCodePoints(cut, 1)
                withStyle(SpanStyle(color = lerp(off, on, pos - full))) { append(t.substring(cut, edge)) }
                if (edge < t.length) withStyle(SpanStyle(color = off)) { append(t.substring(edge)) }
            }
        }
    }
}

/** Fraksi dibulatkan ke 1/64 agar baris tidak disusun ulang untuk perubahan yang tak terlihat. */
fun KaraokeState.quantized(): KaraokeState = copy(fraction = Math.round(fraction * 64f) / 64f)
