package com.localify.app.data.scanner

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.localify.app.data.local.entity.Video
import com.localify.app.domain.scanner.SourceFlags
import com.localify.app.domain.video.InfoRow
import com.localify.app.domain.video.InfoSection
import com.localify.app.domain.video.PlayabilityResult
import com.localify.app.domain.video.VideoFolderGrouper
import com.localify.app.domain.video.VideoFormat
import com.localify.app.domain.video.VideoInfoFormat
import com.localify.app.domain.video.VideoPlayability
import com.localify.app.domain.video.VideoDisplayDimensions
import com.localify.app.domain.video.VideoScale
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/** Hasil pembacaan informasi: bagian-bagian untuk ditampilkan, dan penilaian pemutaran (null bila trek tidak terbaca). */
class VideoInfoResult(val sections: List<InfoSection>, val playability: PlayabilityResult?)

/**
 * Membaca informasi LENGKAP sebuah video (ala menu Informasi MX Player): berkas, wadah, tiap trek video/audio/teks,
 * metadata, dan dukungan dekoder perangkat. Hanya membaca (MediaExtractor, MediaMetadataRetriever, daftar dekoder);
 * tidak memutar dan tidak mengubah berkas. Bekerja untuk semua video, termasuk yang formatnya tidak didukung.
 */
class VideoInfoReader @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun read(video: Video): VideoInfoResult = withContext(Dispatchers.IO) {
        val uri = Uri.parse(video.uri)
        val sections = ArrayList<InfoSection>()
        val dateFmt = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID"))

        // Berkas
        val (queriedName, queriedSize) = queryNameAndSize(uri)
        val size = if (video.sizeBytes > 0) video.sizeBytes else queriedSize
        sections += InfoSection("Berkas", buildList {
            add(InfoRow("Nama", queriedName ?: video.title))
            add(InfoRow("Lokasi", locationOf(video)))
            add(InfoRow("Ukuran", VideoInfoFormat.fileSize(size)))
            if (video.lastModified > 0) add(InfoRow("Terakhir diubah", dateFmt.format(Date(video.lastModified))))
            add(InfoRow("Ditambahkan ke library", dateFmt.format(Date(video.dateAdded))))
            add(InfoRow("Sumber", sourceOf(video.sourceFlags)))
            add(InfoRow("Status", if (video.isMissing) "Tidak tersedia saat pindai terakhir" else if (video.isExcluded) "Dikecualikan aturan folder" else "Tersedia"))
            add(InfoRow("URI", video.uri))
        })

        val videoMimes = ArrayList<String>()
        val audioMimes = ArrayList<String>()
        val videoSections = ArrayList<InfoSection>()
        val audioSections = ArrayList<InfoSection>()
        val textSections = ArrayList<InfoSection>()
        var trackCount = 0
        var readError: String? = null
        var videoSizeForCheck: Pair<Int, Int>? = null

        // Metadata kontainer lewat MediaMetadataRetriever.
        val meta = readRetriever(uri)

        // Trek lewat MediaExtractor.
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, uri, null)
            trackCount = ex.trackCount
            var vn = 0; var an = 0; var tn = 0
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                when {
                    mime.startsWith("video/") -> {
                        vn++; videoMimes += mime
                        val w = f.int(MediaFormat.KEY_WIDTH) ?: 0
                        val h = f.int(MediaFormat.KEY_HEIGHT) ?: 0
                        if (videoSizeForCheck == null) videoSizeForCheck = w to h
                        videoSections += videoTrackSection(vn, mime, f, meta)
                    }
                    mime.startsWith("audio/") -> { an++; audioMimes += mime; audioSections += audioTrackSection(an, mime, f) }
                    else -> { tn++; textSections += InfoSection("Teks/subtitle $tn", buildList {
                        add(InfoRow("Format", mime))
                        f.str(MediaFormat.KEY_LANGUAGE)?.takeIf { it != "und" }?.let { add(InfoRow("Bahasa", it)) }
                    }) }
                }
            }
        } catch (e: Exception) {
            readError = e.message ?: e.javaClass.simpleName
        } finally {
            try { ex.release() } catch (_: Exception) { }
        }

        // Wadah
        val containerMime = meta.mime ?: video.mimeType
        sections += InfoSection("Wadah (container)", buildList {
            add(InfoRow("Jenis", VideoFormat.label(containerMime).ifEmpty { "tidak diketahui" } + (containerMime?.let { " ($it)" } ?: "")))
            add(InfoRow("Durasi", VideoInfoFormat.duration(if (meta.durationMs > 0) meta.durationMs else video.durationMs)))
            add(InfoRow("Bitrate total", VideoInfoFormat.bitrate(meta.bitrate)))
            add(InfoRow("Jumlah trek", if (readError == null) "$trackCount (video ${videoMimes.size}, audio ${audioMimes.size})" else "tidak terbaca"))
            readError?.let { add(InfoRow("Galat pembacaan trek", it)) }
        })
        sections += videoSections
        sections += audioSections
        sections += textSections
        meta.tags.takeIf { it.isNotEmpty() }?.let { sections += InfoSection("Metadata", it) }

        // Dukungan perangkat
        val decoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder }
        fun decodersFor(mime: String) = decoders.filter { info -> info.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
        val verdict = if (readError == null) VideoPlayability.evaluate(
            videoMimes, audioMimes, { decodersFor(it).isNotEmpty() }, { decodersFor(it).isNotEmpty() }
        ) else null
        sections += InfoSection("Dukungan perangkat ini", buildList {
            if (verdict != null) {
                add(InfoRow("Dapat diputar", if (verdict.playable) "Ya" else "Tidak"))
                verdict.reason?.let { add(InfoRow("Catatan", it)) }
            } else {
                add(InfoRow("Dapat diputar", "Tidak diketahui (trek tidak terbaca)"))
            }
            for (m in videoMimes.distinct()) {
                add(InfoRow("Dekoder video ${VideoPlayability.codecName(m)}", describeDecoders(decodersFor(m))))
                val sz = videoSizeForCheck
                if (sz != null && sz.first > 0 && sz.second > 0) {
                    val ok = decodersFor(m).any { sizeSupported(it, m, sz.first, sz.second) }
                    add(InfoRow("Ukuran ${sz.first}x${sz.second} didukung dekoder", if (ok) "Ya" else "Tidak"))
                }
            }
            for (m in audioMimes.distinct()) add(InfoRow("Dekoder audio ${VideoPlayability.codecName(m)}", describeDecoders(decodersFor(m))))
            add(InfoRow("Catatan", "Penilaian ini perkiraan dari daftar dekoder; hasil akhir tetap bergantung profil dan level."))
        })
        VideoInfoResult(sections, verdict)
    }

    // ---- Trek ----

    private fun videoTrackSection(n: Int, mime: String, f: MediaFormat, meta: RetrieverMeta): InfoSection {
        val w = f.int(MediaFormat.KEY_WIDTH) ?: 0
        val h = f.int(MediaFormat.KEY_HEIGHT) ?: 0
        val rotation = f.int(MediaFormat.KEY_ROTATION) ?: meta.rotation
        val par = VideoTrackReader.parOf(f)
        val (dw, dh) = VideoScale.displaySize(w, h, VideoDisplayDimensions.parOf(par?.first, par?.second), rotation)
        val profile = f.int(MediaFormat.KEY_PROFILE) ?: 0
        val level = f.int(MediaFormat.KEY_LEVEL) ?: 0
        val fps = f.float(MediaFormat.KEY_FRAME_RATE)
        val (rate, approx) = when {
            fps != null && fps > 0f -> fps to false
            meta.captureFps > 0f -> meta.captureFps to false
            meta.frameCount > 0 && meta.durationMs > 0 -> (meta.frameCount * 1000f / meta.durationMs) to true
            else -> 0f to false
        }
        val transfer = f.int(MediaFormat.KEY_COLOR_TRANSFER) ?: 0
        return InfoSection("Video $n", buildList {
            add(InfoRow("Codec", VideoPlayability.codecName(mime) + " ($mime)"))
            VideoInfoFormat.profileLevel(mime, profile, level).takeIf { it.isNotEmpty() }?.let { add(InfoRow("Profil", it)) }
            add(InfoRow("Resolusi tersimpan", "${w}x$h"))
            if (par != null && par.first != par.second) add(InfoRow("Rasio piksel (PAR)", "${par.first}:${par.second}"))
            if (rotation != 0 || (par != null && par.first != par.second)) add(InfoRow("Resolusi tampil", "${Math.round(dw)}x${Math.round(dh)}"))
            add(InfoRow("Rasio layar", VideoInfoFormat.aspectRatio(dw, dh)))
            add(InfoRow("Rotasi", VideoInfoFormat.rotation(rotation)))
            add(InfoRow("Frame rate", VideoInfoFormat.frameRate(rate, approx)))
            f.long(MediaFormat.KEY_BIT_RATE)?.let { add(InfoRow("Bitrate", VideoInfoFormat.bitrate(it))) }
            VideoInfoFormat.colorStandard(f.int(MediaFormat.KEY_COLOR_STANDARD) ?: 0).takeIf { it.isNotEmpty() }?.let { add(InfoRow("Standar warna", it)) }
            VideoInfoFormat.colorTransfer(transfer).takeIf { it.isNotEmpty() }?.let { add(InfoRow("Fungsi transfer", it)) }
            VideoInfoFormat.colorRange(f.int(MediaFormat.KEY_COLOR_RANGE) ?: 0).takeIf { it.isNotEmpty() }?.let { add(InfoRow("Rentang warna", it)) }
            add(InfoRow("HDR", if (VideoInfoFormat.isHdr(mime, transfer)) "Ya" else "Tidak terdeteksi"))
            f.long(MediaFormat.KEY_DURATION)?.let { add(InfoRow("Durasi trek", VideoInfoFormat.duration(it / 1000))) }
        })
    }

    private fun audioTrackSection(n: Int, mime: String, f: MediaFormat): InfoSection = InfoSection("Audio $n", buildList {
        add(InfoRow("Codec", VideoPlayability.codecName(mime) + " ($mime)"))
        if (mime == "audio/mp4a-latm") f.int(MediaFormat.KEY_AAC_PROFILE)?.let { add(InfoRow("Profil AAC", aacProfile(it))) }
        add(InfoRow("Kanal", VideoInfoFormat.channels(f.int(MediaFormat.KEY_CHANNEL_COUNT) ?: 0)))
        add(InfoRow("Sample rate", VideoInfoFormat.sampleRate(f.int(MediaFormat.KEY_SAMPLE_RATE) ?: 0)))
        f.long(MediaFormat.KEY_BIT_RATE)?.let { add(InfoRow("Bitrate", VideoInfoFormat.bitrate(it))) }
        f.str(MediaFormat.KEY_LANGUAGE)?.takeIf { it != "und" }?.let { add(InfoRow("Bahasa", it)) }
        f.long(MediaFormat.KEY_DURATION)?.let { add(InfoRow("Durasi trek", VideoInfoFormat.duration(it / 1000))) }
    })

    private fun aacProfile(p: Int): String = when (p) { 2 -> "LC"; 5 -> "HE-AAC"; 29 -> "HE-AAC v2"; 39 -> "ELD"; 1 -> "Main"; else -> "kode $p" }

    // ---- Retriever ----

    private class RetrieverMeta(
        val mime: String?, val durationMs: Long, val bitrate: Long, val captureFps: Float, val frameCount: Long,
        val rotation: Int, val tags: List<InfoRow>
    )

    private fun readRetriever(uri: Uri): RetrieverMeta {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            fun s(k: Int) = r.extractMetadata(k)?.trim()?.takeIf { it.isNotEmpty() }
            val tags = buildList {
                s(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { add(InfoRow("Judul", it)) }
                s(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { add(InfoRow("Artis", it)) }
                s(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { add(InfoRow("Album", it)) }
                s(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.let { add(InfoRow("Artis album", it)) }
                s(MediaMetadataRetriever.METADATA_KEY_GENRE)?.let { add(InfoRow("Genre", it)) }
                s(MediaMetadataRetriever.METADATA_KEY_AUTHOR)?.let { add(InfoRow("Pembuat", it)) }
                s(MediaMetadataRetriever.METADATA_KEY_WRITER)?.let { add(InfoRow("Penulis", it)) }
                s(MediaMetadataRetriever.METADATA_KEY_YEAR)?.let { add(InfoRow("Tahun", it)) }
                s(MediaMetadataRetriever.METADATA_KEY_DATE)?.let { add(InfoRow("Tanggal", it)) }
                s(MediaMetadataRetriever.METADATA_KEY_LOCATION)?.let { add(InfoRow("Lokasi rekam (GPS)", it)) }
            }
            RetrieverMeta(
                mime = s(MediaMetadataRetriever.METADATA_KEY_MIMETYPE),
                durationMs = s(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
                bitrate = s(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L,
                captureFps = s(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull() ?: 0f,
                frameCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) s(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toLongOrNull() ?: 0L else 0L,
                rotation = s(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0,
                tags = tags
            )
        } catch (e: Exception) {
            RetrieverMeta(null, 0L, 0L, 0f, 0L, 0, emptyList())
        } finally {
            try { r.release() } catch (_: Exception) { }
        }
    }

    // ---- Berkas ----

    private fun queryNameAndSize(uri: Uri): Pair<String?, Long> = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) to (if (c.isNull(1)) 0L else c.getLong(1)) else null to 0L
        } ?: (null to 0L)
    } catch (e: Exception) {
        null to 0L
    }

    private fun locationOf(v: Video): String {
        val vol = v.volumeName
        val path = v.relativePath
        if (vol == null || path == null) return "tidak diketahui"
        val pretty = VideoFolderGrouper.prettyPath(path).ifEmpty { "(akar penyimpanan)" }
        return VideoFolderGrouper.volumeLabel(vol) + " / " + pretty
    }

    private fun sourceOf(flags: Int): String = listOfNotNull(
        if (SourceFlags.has(flags, SourceFlags.SAF)) "Folder pilihan (SAF)" else null,
        if (SourceFlags.has(flags, SourceFlags.MEDIASTORE)) "MediaStore" else null
    ).joinToString(" + ").ifEmpty { "tidak diketahui" }

    // ---- Dekoder ----

    private fun isHardware(info: MediaCodecInfo): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.isHardwareAccelerated
        else !(info.name.startsWith("OMX.google.") || info.name.startsWith("c2.android."))

    private fun describeDecoders(list: List<MediaCodecInfo>): String =
        if (list.isEmpty()) "tidak ada dekoder di perangkat ini"
        else list.take(4).joinToString(" · ") { it.name + " (" + (if (isHardware(it)) "HW" else "SW") + ")" } +
            (if (list.size > 4) " · +${list.size - 4} lainnya" else "")

    private fun sizeSupported(info: MediaCodecInfo, mime: String, w: Int, h: Int): Boolean = try {
        info.getCapabilitiesForType(mime).videoCapabilities?.isSizeSupported(w, h) ?: true
    } catch (e: Exception) {
        true
    }
}

// Pembaca MediaFormat yang aman terhadap tipe/kunci yang tidak ada.
private fun MediaFormat.int(key: String): Int? = if (containsKey(key)) try { getInteger(key) } catch (e: Exception) { null } else null
private fun MediaFormat.long(key: String): Long? = if (containsKey(key)) try { getLong(key) } catch (e: Exception) { int(key)?.toLong() } else null
private fun MediaFormat.float(key: String): Float? = if (containsKey(key)) try { getFloat(key) } catch (e: Exception) { int(key)?.toFloat() } else null
private fun MediaFormat.str(key: String): String? = if (containsKey(key)) try { getString(key) } catch (e: Exception) { null } else null
