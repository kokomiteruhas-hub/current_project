package com.localify.app.domain.video

/**
 * Pembaca murni indeks seek MP4 terfragmentasi tanpa 'sidx': kotak 'mfra' di akhir berkas (tfra per trek + mfro) dan 'moov' (skala waktu per trek).
 * Tidak memakai Android/Media3 agar bisa diuji di JVM. Semua fungsi mengembalikan null bila data tidak valid (pemanggil lalu memakai perilaku bawaan).
 */
object MfraIndex {
    class Entry(val timeUs: Long, val moofOffset: Long)

    /** Skala waktu dan durasi (dalam skala itu) satu trek dari moov. */
    class TrackInfo(val trackId: Int, val isVideo: Boolean, val timescale: Long, val durationTicks: Long, val defaultSampleDuration: Long = 0L)

    class Index(val entries: List<Entry>, val durationUs: Long, val track: TrackInfo)

    private const val MAX_ENTRIES = 1_000_000

    /** Ukuran kotak mfra dari 16 byte terakhir berkas (kotak 'mfro'), atau null. */
    fun mfraSizeFromTail(last16: ByteArray): Long? {
        if (last16.size < 16) return null
        val t = last16.size - 16
        if (u32(last16, t) != 16L || u32(last16, t + 4) != fourcc("mfro")) return null
        val size = u32(last16, t + 12)
        return size.takeIf { it in 24..Int.MAX_VALUE.toLong() }
    }

    /** Parse isi kotak mfra penuh (termasuk header 8 byte) menjadi indeks untuk trek video. */
    fun parseMfra(mfra: ByteArray, tracks: List<TrackInfo>): Index? = runCatching {
        if (mfra.size < 16 || u32(mfra, 4) != fourcc("mfra")) return null
        val byId = tracks.associateBy { it.trackId }
        val chosen = tracks.firstOrNull { it.isVideo } ?: tracks.firstOrNull() ?: return null
        var p = 8
        var best: List<Entry>? = null
        while (p + 8 <= mfra.size) {
            val size = u32(mfra, p).toInt()
            if (size < 8 || p + size > mfra.size) break
            if (u32(mfra, p + 4) == fourcc("tfra")) {
                val id = u32(mfra, p + 12).toInt()
                val info = byId[id]
                if (info != null && info.trackId == chosen.trackId && info.timescale > 0) best = parseTfra(mfra, p, size, info.timescale)
            }
            p += size
        }
        val entries = best?.takeIf { it.isNotEmpty() } ?: return null
        val sorted = entries.sortedBy { it.timeUs }
        Index(sorted, durationUs(sorted, chosen), chosen)
    }.getOrNull()

    private fun parseTfra(b: ByteArray, off: Int, size: Int, timescale: Long): List<Entry>? {
        val version = b[off + 8].toInt()
        val lens = u32(b, off + 16)
        val trafLen = (((lens shr 4) and 3) + 1).toInt()
        val trunLen = (((lens shr 2) and 3) + 1).toInt()
        val sampLen = ((lens and 3) + 1).toInt()
        val n = u32(b, off + 20)
        if (n > MAX_ENTRIES) return null
        val timeLen = if (version == 1) 8 else 4
        val entryLen = timeLen * 2 + trafLen + trunLen + sampLen
        if (24L + n * entryLen > size) return null
        val out = ArrayList<Entry>(n.toInt())
        var p = off + 24
        repeat(n.toInt()) {
            val t = if (version == 1) u64(b, p) else u32(b, p)
            val moof = if (version == 1) u64(b, p + 8) else u32(b, p + 4)
            if (t < 0 || moof < 0) return null
            out += Entry(t * 1_000_000L / timescale, moof)
            p += entryLen
        }
        return out
    }

    /**
     * Akhir trek [track] (tfdt + jumlah durasi sampel di trun) pada satu kotak moof penuh (termasuk header), dalam skala waktu trek; null bila tak terbaca.
     * Dipakai pada fragmen TERAKHIR untuk durasi tepat saat moov tidak menyimpan durasi.
     */
    fun fragmentEndTicks(moof: ByteArray, track: TrackInfo): Long? = runCatching {
        if (moof.size < 16 || u32(moof, 4) != fourcc("moof")) return null
        var best: Long? = null
        forEachChild(moof, 8, moof.size) { type, start, end ->
            if (type != fourcc("traf")) return@forEachChild
            var tid = -1; var dflt = track.defaultSampleDuration; var base = 0L; var sum = 0L
            forEachChild(moof, start + 8, end) { t2, s2, e2 ->
                when (t2) {
                    fourcc("tfhd") -> {
                        val fl = u32(moof, s2 + 8) and 0xFFFFFFL; tid = u32(moof, s2 + 12).toInt(); var o = s2 + 16
                        if (fl and 1L != 0L) o += 8
                        if (fl and 2L != 0L) o += 4
                        if (fl and 8L != 0L) dflt = u32(moof, o)
                    }
                    fourcc("tfdt") -> base = if (moof[s2 + 8].toInt() == 1) u64(moof, s2 + 12) else u32(moof, s2 + 12)
                    fourcc("trun") -> {
                        val fl = u32(moof, s2 + 8) and 0xFFFFFFL; val n = u32(moof, s2 + 12).toInt(); var o = s2 + 16
                        if (fl and 1L != 0L) o += 4
                        if (fl and 4L != 0L) o += 4
                        var each = 0
                        for (bit in longArrayOf(0x100L, 0x200L, 0x400L, 0x800L)) if (fl and bit != 0L) each += 4
                        if (n < 0 || (fl and 0x100L != 0L && o.toLong() + n.toLong() * each > e2)) return null
                        for (i in 0 until n) sum += if (fl and 0x100L != 0L) u32(moof, o + i * each) else dflt
                    }
                }
            }
            if (tid == track.trackId) best = base + sum
        }
        best
    }.getOrNull()

    /** Indeks dengan durasi diperbaiki dari fragmen terakhir bila hasilnya lebih panjang dari perkiraan (tidak pernah memperpendek durasi dari moov). */
    fun refineDuration(index: Index, lastMoof: ByteArray?): Index {
        val ticks = lastMoof?.let { fragmentEndTicks(it, index.track) } ?: return index
        if (index.track.timescale <= 0L) return index
        val exact = ticks * 1_000_000L / index.track.timescale
        return if (index.track.durationTicks <= 0L && exact > 0L) Index(index.entries, exact, index.track) else index
    }

    /** Durasi trek bila moov mengetahuinya; bila nol (umum pada fMP4), perkiraan: waktu entri terakhir + selang rata-rata antar entri. */
    private fun durationUs(sorted: List<Entry>, info: TrackInfo): Long {
        if (info.durationTicks > 0) return info.durationTicks * 1_000_000L / info.timescale
        val last = sorted.last().timeUs
        val avg = if (sorted.size > 1) (last - sorted.first().timeUs) / (sorted.size - 1) else 0L
        return last + avg
    }

    /** Daftar trek (id, jenis, skala waktu, durasi) dari isi kotak 'moov' penuh (termasuk header). */
    fun parseMoov(moov: ByteArray): List<TrackInfo>? = runCatching {
        if (moov.size < 16 || u32(moov, 4) != fourcc("moov")) return null
        val out = ArrayList<TrackInfo>()
        val trexDefaults = HashMap<Int, Long>()
        forEachChild(moov, 8, moov.size) { type, start, end ->
            if (type == fourcc("mvex")) forEachChild(moov, start + 8, end) { t2, s2, _ ->
                if (t2 == fourcc("trex") && s2 + 24 <= moov.size) trexDefaults[u32(moov, s2 + 12).toInt()] = u32(moov, s2 + 20)
            }
        }
        forEachChild(moov, 8, moov.size) { type, start, end ->
            if (type == fourcc("trak")) parseTrak(moov, start, end)?.let { out += TrackInfo(it.trackId, it.isVideo, it.timescale, it.durationTicks, trexDefaults[it.trackId] ?: 0L) }
        }
        out.takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun parseTrak(b: ByteArray, start: Int, end: Int): TrackInfo? {
        var id = -1; var ts = 0L; var dur = 0L; var video = false
        forEachChild(b, start + 8, end) { type, s, e ->
            when (type) {
                fourcc("tkhd") -> id = u32(b, s + if (b[s + 8].toInt() == 1) 28 else 20).toInt()
                fourcc("mdia") -> forEachChild(b, s + 8, e) { t2, s2, _ ->
                    when (t2) {
                        fourcc("mdhd") -> {
                            val v1 = b[s2 + 8].toInt() == 1
                            ts = u32(b, s2 + if (v1) 28 else 20)
                            dur = if (v1) u64(b, s2 + 32) else u32(b, s2 + 24)
                        }
                        fourcc("hdlr") -> video = u32(b, s2 + 16) == fourcc("vide")
                    }
                }
            }
        }
        return if (id >= 0 && ts > 0) TrackInfo(id, video, ts, dur) else null
    }

    private inline fun forEachChild(b: ByteArray, from: Int, to: Int, block: (type: Long, start: Int, end: Int) -> Unit) {
        var p = from
        while (p + 8 <= to) {
            val size = u32(b, p).toInt()
            if (size < 8 || p + size > to) break
            block(u32(b, p + 4), p, p + size)
            p += size
        }
    }

    /**
     * EKSPERIMEN: pergeseran waktu antara garis waktu presentasi `sidx` dan PTS sampel mentah, dari `elst` trek video, untuk pola yang TIDAK didukung
     * Media3 1.4.1 (`FragmentedMp4Extractor.isEdtsListDurationForEntireMediaTimeline` hanya menerima SATU edit): tepat dua entri, pertama edit kosong
     * (`media_time` = -1), kedua edit dengan `media_time` >= 0. PTS mentah = presentasi + (media_time - durasi edit kosong). Mengembalikan mikrodetik,
     * atau 0 bila pola tidak dikenal, tidak valid, atau di luar 0..[MAX_EDIT_SHIFT_US] (perilaku asli dipertahankan).
     */
    fun editShiftUs(moov: ByteArray): Long = runCatching {
        if (moov.size < 16 || u32(moov, 4) != fourcc("moov")) return 0L
        var movieTs = 0L
        forEachChild(moov, 8, moov.size) { type, s, _ -> if (type == fourcc("mvhd")) movieTs = u32(moov, s + if (moov[s + 8].toInt() == 1) 28 else 20) }
        if (movieTs <= 0L) return 0L
        var result = 0L; var found = false
        forEachChild(moov, 8, moov.size) { type, start, end ->
            if (type != fourcc("trak") || found) return@forEachChild
            var isVideo = false; var mediaTs = 0L; var emptyDur = -1L; var mediaTime = -1L; var entries = -1
            forEachChild(moov, start + 8, end) { t2, s2, e2 ->
                when (t2) {
                    fourcc("edts") -> forEachChild(moov, s2 + 8, e2) { t3, s3, _ ->
                        if (t3 == fourcc("elst")) {
                            val v1 = moov[s3 + 8].toInt() == 1
                            val n = u32(moov, s3 + 12).toInt(); entries = n
                            val step = if (v1) 20 else 12
                            if (n == 2 && s3 + 16 + 2 * step <= moov.size) {
                                val d0 = if (v1) u64(moov, s3 + 16) else u32(moov, s3 + 16)
                                val m0 = if (v1) u64(moov, s3 + 24) else s32(moov, s3 + 20)
                                val m1 = if (v1) u64(moov, s3 + 16 + step + 8) else s32(moov, s3 + 16 + step + 4)
                                // media_rate harus 1,0 (0x00010000) pada kedua entri; laju lain membuat hubungan waktu tidak lagi sederhana: tanpa koreksi.
                                val rate0 = u32(moov, s3 + 16 + if (v1) 16 else 8)
                                val rate1 = u32(moov, s3 + 16 + step + if (v1) 16 else 8)
                                if (m0 == -1L && m1 >= 0L && rate0 == MEDIA_RATE_ONE && rate1 == MEDIA_RATE_ONE) { emptyDur = d0; mediaTime = m1 }
                            }
                        }
                    }
                    fourcc("mdia") -> forEachChild(moov, s2 + 8, e2) { t3, s3, _ ->
                        when (t3) {
                            fourcc("mdhd") -> mediaTs = u32(moov, s3 + if (moov[s3 + 8].toInt() == 1) 28 else 20)
                            fourcc("hdlr") -> isVideo = u32(moov, s3 + 16) == fourcc("vide")
                        }
                    }
                }
            }
            if (isVideo) {
                found = true
                if (entries == 2 && emptyDur in 0..MAX_EDIT_TICKS && mediaTime in 0..MAX_EDIT_TICKS && mediaTs > 0L) { // batas ticks mencegah overflow pada perkalian 1_000_000
                    val delta = mediaTime * 1_000_000L / mediaTs - emptyDur * 1_000_000L / movieTs
                    if (delta in 1..MAX_EDIT_SHIFT_US) result = delta
                }
            }
        }
        result
    }.getOrDefault(0L)

    const val MAX_EDIT_SHIFT_US = 500_000L
    /** Batas ticks edit list (ticks * 1_000_000 tidak overflow Long); nilai lebih besar jelas tidak wajar. */
    private const val MAX_EDIT_TICKS = 9_000_000_000_000L
    private const val MEDIA_RATE_ONE = 0x00010000L

    fun fourcc(s: String): Long = ((s[0].code.toLong() shl 24) or (s[1].code.toLong() shl 16) or (s[2].code.toLong() shl 8) or s[3].code.toLong())
    private fun u32(b: ByteArray, o: Int): Long =
        ((b[o].toLong() and 0xff) shl 24) or ((b[o + 1].toLong() and 0xff) shl 16) or ((b[o + 2].toLong() and 0xff) shl 8) or (b[o + 3].toLong() and 0xff)
    private fun s32(b: ByteArray, o: Int): Long = u32(b, o).let { if (it >= 0x80000000L) it - 0x100000000L else it }
    private fun u64(b: ByteArray, o: Int): Long = (u32(b, o) shl 32) or u32(b, o + 4)
}
