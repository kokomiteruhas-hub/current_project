package com.localify.app.domain.lyrics

import com.localify.app.domain.model.LyricsDocument

/**
 * Menulis dokumen lirik menjadi teks LRC diperluas (rancangan 6.1).
 * Waktu ditulis dengan ketelitian milidetik agar parse(serialize(parse(x))) == parse(x).
 */
object LrcSerializer {
    fun serialize(doc: LyricsDocument): String {
        val sb = StringBuilder()
        doc.header.forEach { (key, value) -> sb.append('[').append(key).append(':').append(value).append("]\n") }
        if (doc.isSynced) {
            val off = doc.offsetMs
            if (off != 0L) sb.append("[offset:").append(if (off > 0) "+" else "").append(off).append("]\n")
            for (line in doc.lines) {
                sb.append('[').append(stamp(line.timeMs + off)).append(']')
                val words = line.words
                if (!words.isNullOrEmpty()) {
                    words.forEach { w -> sb.append('<').append(stamp(w.startMs + off)).append('>').append(w.text) }
                    words.last().endMs?.let { sb.append('<').append(stamp(it + off)).append('>') }
                } else {
                    sb.append(line.text)
                }
                sb.append('\n')
            }
        } else {
            doc.lines.forEach { sb.append(it.text).append('\n') }
        }
        return sb.toString()
    }

    private fun stamp(ms: Long): String {
        val t = ms.coerceAtLeast(0L)
        val minutes = (t / 60_000L).toString().padStart(2, '0')
        val seconds = ((t / 1_000L) % 60L).toString().padStart(2, '0')
        val millis = (t % 1_000L).toString().padStart(3, '0')
        return "$minutes:$seconds.$millis"
    }
}
