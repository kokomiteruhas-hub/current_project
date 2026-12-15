package com.localify.app.domain.model

/** Lagu pada level domain. Tidak bergantung pada Room maupun Android. */
data class Track(
    val id: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val uri: String,
    val durationMs: Long,
    val isMissing: Boolean,
    val artworkPath: String? = null,
    val albumId: Long? = null,
    val artistId: Long? = null,
    val dateAdded: Long = 0L,
    /** Folder musik (Your Library > Folders) tempat lagu berada; null bila tidak berasal dari folder pilihan. */
    val folderId: Long? = null,
    /** Untuk urutan/filter Your Library (ukuran berkas, tahun tag, waktu ubah, tipe MIME); bawaan kosong agar kode lama tidak berubah. */
    val sizeBytes: Long = 0L,
    val year: Int? = null,
    val lastModified: Long = 0L,
    val mimeType: String? = null,
    /** Lokasi berkas (volume dan folder relatif) untuk penelusuran folder tab Media; null bila penyedia tidak memberinya. */
    val volumeName: String? = null,
    val relativePath: String? = null
)

/** Statistik putar sebuah lagu dari riwayat (jumlah putar dan waktu terakhir), untuk urutan Your Library. */
data class SongPlayStat(val plays: Int, val lastPlayedAt: Long)
