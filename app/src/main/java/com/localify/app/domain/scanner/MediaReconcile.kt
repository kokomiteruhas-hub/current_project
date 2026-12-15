package com.localify.app.domain.scanner

import com.localify.app.data.scanner.titleFromFileName

/** Lokasi/metadata baris di database yang relevan untuk rekonsiliasi (tanpa data pengguna). */
data class KnownLocation(
    val id: String, val volume: String?, val relativePath: String?, val canonicalKey: String?,
    val title: String, val sizeBytes: Long, val lastModified: Long
)

/** Perubahan yang harus ditulis ke baris [id]; [newKey] null = kunci tidak berubah. [title] null = judul tidak diubah. */
data class LocationChange(
    val id: String, val volume: String?, val relativePath: String?, val newKey: String?, val oldKey: String?,
    val title: String?, val sizeBytes: Long, val lastModified: Long, val contentChanged: Boolean
)

/**
 * Perbarui lokasi baris yang sudah dikenal bila entri MediaStore menunjukkan lokasi/nama/ukuran berbeda (file dipindah atau diganti nama di luar aplikasi).
 * Identitas (id, uri) dan data pengguna tidak disentuh. Judul hanya diganti bila belum pernah diubah pengguna (sama dengan judul turunan nama berkas lama).
 */
object LocationRefresh {
    fun diff(known: KnownLocation, item: DiscoveredMedia): LocationChange? {
        val newKey = item.canonicalKey
        val keyChanged = newKey != null && newKey != known.canonicalKey
        val vol = com.localify.app.domain.scanner.CanonicalKey.normalizeVolume(item.volume)
        val path = com.localify.app.domain.scanner.CanonicalKey.normalizePath(item.relativePath)
        val placeChanged = vol != null && path != null && (vol != known.volume || path != known.relativePath)
        val contentChanged = item.sizeBytes != known.sizeBytes || (item.modifiedMs != 0L && item.modifiedMs != known.lastModified)
        if (!keyChanged && !placeChanged && !contentChanged) return null
        val oldName = known.canonicalKey?.substringAfterLast('/')
        val pristine = oldName != null && known.title.equals(titleFromFileName(oldName), ignoreCase = true)
        val newTitle = if (keyChanged && pristine) titleFromFileName(item.displayName) else null
        return LocationChange(
            known.id, if (placeChanged) vol else known.volume, if (placeChanged) path else known.relativePath,
            if (keyChanged) newKey else null, known.canonicalKey, newTitle, item.sizeBytes,
            if (item.modifiedMs != 0L) item.modifiedMs else known.lastModified, contentChanged
        )
    }
}

/** Calon untuk pencocokan pemindahan: baris hilang atau berkas baru, dengan ukuran dan waktu ubah. */
data class MoveCandidate(val ref: String, val sizeBytes: Long, val lastModified: Long)

/**
 * Pasangkan baris hilang dengan berkas baru hanya bila (ukuran, waktu ubah) UNIK di kedua sisi dan bermakna (> 0); yang ambigu tidak digabung
 * (menghindari dua berkas berbeda tertukar). Mengembalikan pasangan (refHilang, refBaru).
 */
object MoveMatcher {
    fun match(missing: List<MoveCandidate>, fresh: List<MoveCandidate>): List<Pair<String, String>> {
        fun key(c: MoveCandidate) = c.sizeBytes to c.lastModified
        val m = missing.filter { it.sizeBytes > 0 && it.lastModified > 0 }.groupBy(::key)
        val f = fresh.filter { it.sizeBytes > 0 && it.lastModified > 0 }.groupBy(::key)
        return m.mapNotNull { (k, ms) -> val fs = f[k]; if (ms.size == 1 && fs != null && fs.size == 1) ms[0].ref to fs[0].ref else null }
    }
}

/** Hasil pemeriksaan keberadaan: hanya [MISSING] yang boleh menandai berkas hilang; izin dicabut dan galat sementara dibiarkan. */
enum class Availability { PRESENT, MISSING, DENIED, TRANSIENT }

object AvailabilityClassifier {
    /** Null = berhasil dibuka. */
    fun classify(error: Throwable?): Availability = when (error) {
        null -> Availability.PRESENT
        is java.io.FileNotFoundException -> Availability.MISSING
        is SecurityException -> Availability.DENIED
        else -> Availability.TRANSIENT
    }
}
