# LOCALIFY — Referensi Teknis Video Player (MX Player, VLC, mpv, Media3)

Dokumen studi. Dibuat 2026-11-19 di cabang `mx-player-adaptation`. Tidak ada source, konfigurasi, dependency, atau perilaku aplikasi yang diubah untuk membuatnya. Pasangan dokumen: `LOCALIFY_VIDEO_OPTIMIZATION_ROADMAP.md` (daftar peluang dan prioritas) dan `LOCALIFY_ACTIVE_TASK_HANDOVER.md` (status tugas aktif).

Penanda keandalan yang dipakai di seluruh dokumen:
- **[DOK]** fakta dari dokumentasi resmi.
- **[SRC]** fakta dari membaca source code (Media3 1.4.1 lokal, atau source/ringkasan yang disebut).
- **[UKUR]** hasil pengukuran di perangkat Localify (Infinix X6815D, Android 13, MediaTek MT6877).
- **[SEKUNDER]** dari ringkasan pihak ketiga, milis, atau hasil pencarian; belum diperiksa ke sumber primer.
- **[HIPOTESIS]** dugaan penulis yang belum dibuktikan.
- **[TAK TERVERIFIKASI]** sumber tidak dapat dibuka atau datanya tidak ada.

---

## 1. Sumber, versi, dan keterbatasan riset

| Sumber | Versi / tanggal | Cara diperiksa | Status |
|---|---|---|---|
| Media3 yang dipakai Localify | `androidx.media3:media3-exoplayer:1.4.1`, `media3-session:1.4.1` (`app/build.gradle.kts` baris 116–117) | Source 1.4.1 diekstrak lokal dan dibaca langsung | [SRC] |
| Media3 source tag `1.4.1` dan branch `release` | GitHub raw, dibuka 2026-11-19 | `FragmentedMp4Extractor.java`, `SampleQueue.java` | [SRC] (sebagian halaman terpotong) |
| Media3 release notes | developer.android.com/jetpack/androidx/releases/media3, dibuka 2026-11-19 | Halaman 314 ribu karakter; tiga potongan pertama dibaca (1.12.0 sampai sekitar 1.0.0), bagian akhir (sekitar 300 ribu ke atas) tidak | [DOK], tidak lengkap |
| Dokumen API Media3 (`SeekParameters`, `FragmentedMp4Extractor`) | developer.android.com | Dibaca | [DOK] |
| Blog "Media3 1.8.0 what's new" | android-developers.googleblog.com/2025/08 | Dibaca | [DOK] |
| Dokumen Android `MediaCodec` | developer.android.com/reference/android/media/MediaCodec | Dibaca (terpotong sebelum `KEY_LOW_LATENCY`, `KEY_OPERATING_RATE`) | [DOK], sebagian |
| mpv manual | mpv.io/manual/stable | Dibaca 100 ribu karakter pertama dari 647 ribu | [DOK], sebagian |
| VLC (seek mode, mode akselerasi Android) | milis vlc-devel 2015–2018, komentar source vlc-android | Hasil pencarian | [SEKUNDER] |
| MX Player | Halaman fitur resmi lama (sites.google.com/site/mxvpen/features), berbanner "outdated" | Dibaca | [DOK] terbatas; internal MX **tidak tersedia** |
| Artikel "Taking ExoPlayer Further: Reddit's performance techniques" | proandroiddev.com | HTTP 403, tidak dapat dibuka | [TAK TERVERIFIKASI] |
| ISO/IEC 14496-12 | PDF yang dirujuk gagal (sertifikat situs tidak cocok; peringatan sengaja tidak dilewati) | Hanya ringkasan sekunder (bug Mozilla, dokumentasi crate mp4-edit) | [SEKUNDER] |

Catatan versi: **semua fitur Media3 yang disebut di bawah dengan nomor versi di atas 1.4.1 TIDAK tersedia di Localify saat ini.** Menggunakannya butuh upgrade Media3, yang membutuhkan persetujuan eksplisit (aturan proyek).

---

## 2. Konteks Localify yang relevan (temuan sendiri, bukan riset eksternal)

Arsitektur: satu `ExoPlayer` di `MusicService`, `FadingPlayer` (pembungkus untuk MediaSession), sink audio `DefaultAudioSink` dengan prosesor Localify, buffer AudioTrack dihitung untuk kecepatan 1x, dua mode dekoder (HW bawaan, SW), peta seek tambahan untuk fMP4 (`MfraSeekingExtractor`).

Temuan terukur yang menjadi dasar studi ini (rincian di memori proyek dan `CHANGELOG.md`):
1. **[UKUR] Seek maju dalam buffer pada fMP4+sidx dengan edit list dua entri** memaksa dekode pra-gulung (`skip+148`): HW 424 ms, SW 1227 ms. Penyebab: waktu `sidx` memakai garis waktu presentasi setelah edit list, sedangkan PTS sampel mentah (edit list dua entri tidak didukung `FragmentedMp4Extractor` 1.4.1 [SRC]). Koreksi eksperimen pada `SeekMap` menurunkannya ke 66 ms (HW) dan 65 ms (SW), `skip 0`.
2. **[UKUR] Pembuatan ulang AudioTrack tiap seek** hanya 1–22 ms; audio mulai bergerak sekitar 90 ms (speaker) / 210 ms (Bluetooth) setelah `play()`. `DefaultAudioSink` final, jadi AudioTrack tidak bisa dipertahankan tanpa menulis sink sendiri [SRC].
3. **[UKUR] Buffer AudioTrack 8x** (akibat `setEnableAudioTrackPlaybackParams(true)`) menunda audio sekitar 200 ms setelah seek; diperbaiki dengan buffer 1x.
4. **[UKUR] Seek presisi (`EXACT`)** memaksa dekode dari keyframe sebelumnya; sekarang playing → `CLOSEST_SYNC`, dijeda mengikuti pengaturan, A-B selalu `EXACT` (`SeekPolicy`).

---

## 3. AndroidX Media3 / ExoPlayer

### 3.1 Mekanisme seek (berlaku di 1.4.1) [SRC]
Urutan: perintah seek → `ExoPlayerImplInternal.seekToInternal` → `MediaPeriod.getAdjustedSeekPositionUs` (`ProgressiveMediaPeriod`: `seekMap.getSeekPoints(t)` lalu `SeekParameters.resolveSeekPositionUs`) → `seekToPeriodPosition` → `ProgressiveMediaPeriod.seekToUs`.
- **Jalur dalam buffer:** bila loading berjalan atau selesai, coba `SampleQueue.seekTo(posisi, false)` untuk tiap antrean A/V. `seekTo` memanggil `rewind()` lalu `findSampleBefore(..., keyframe=true)`, yaitu **keyframe terakhir dengan PTS ≤ posisi**. Gagal bila posisi lebih kecil dari sampel tertua yang disimpan, atau lebih besar dari sampel terbesar di buffer.
- **Jalur muat ulang:** `pendingResetPositionUs`, loader dibatalkan dan dimulai dari `seekMap.getSeekPoints(posisi).first.position` (offset byte), antrean di-reset.
- Renderer: `MediaCodecAudioRenderer.onPositionReset` memanggil `audioSink.flush()`; `MediaCodecVideoRenderer` membuang frame sebelum posisi (dihitung `skippedOutputBufferCount`).
- ExoPlayer baru `READY` setelah semua renderer aktif siap (video harus menampilkan frame pertama) [UKUR: log menunjukkan `READY` bersamaan dengan frame pertama dan `sink.play()`].

### 3.2 `SeekParameters` [DOK]
`EXACT`, `CLOSEST_SYNC`, `PREVIOUS_SYNC`, `NEXT_SYNC`. Seek ke sync point biasanya lebih cepat tetapi kurang akurat. Jendela toleransi `[x − toleranceBefore, x + toleranceAfter]`: bila ada sync point di dalamnya dipilih yang terdekat dengan x; bila tidak, seek ke `x − toleranceBefore`, dan "pemain mungkin perlu seek ke sync point lebih awal dan membuang media sampai posisi tercapai". Catatan [SRC]: `SeekParameters.DEFAULT` sama dengan `EXACT`.
Relevansi: `PREVIOUS_SYNC` dan `NEXT_SYNC` tidak menyelesaikan masalah waktu `sidx` yang tidak sejajar PTS (keduanya tetap lewat `SeekMap`).

### 3.3 Tersedia di 1.4.1 (diperiksa di source lokal) [SRC]
- `DefaultRenderersFactory`: `forceEnableMediaCodecAsynchronousQueueing` / `forceDisableMediaCodecAsynchronousQueueing`, `setEnableDecoderFallback`, `setMediaCodecSelector`, `setAllowedVideoJoiningTimeMs`, `setEnableAudioTrackPlaybackParams`, `setEnableAudioFloatOutput`.
- `DefaultLoadControl` 1.4.1: min/max buffer 50 000 ms, `bufferForPlayback` 2500 ms, `bufferForPlaybackAfterRebuffer` 5000 ms, `backBuffer` 0, `prioritizeTimeOverSizeThresholds` false.
- `ExoPlayer.Builder`: `setSeekParameters`, `setLoadControl`, `setSeekBackIncrementMs`, `setSeekForwardIncrementMs`, `setVideoChangeFrameRateStrategy`.
- `DefaultAudioSink.Builder`: `setAudioTrackBufferSizeProvider` (dipakai Localify), `setEnableAudioTrackPlaybackParams`, `setAudioProcessors`. Tidak ada penyedia output/AudioTrack yang dapat disuntik.
- `FragmentedMp4Extractor`: `FLAG_WORKAROUND_IGNORE_EDIT_LISTS`, `FLAG_WORKAROUND_IGNORE_TFDT_BOX`, dan lain-lain; **tidak ada** `FLAG_READ_MFRA_FOR_SEEK_MAP` maupun `FLAG_MERGE_FRAGMENTED_SIDX`; hanya satu edit list yang didukung.
- Tidak ada di 1.4.1 (diperiksa dengan pencarian di source lokal): `setScrubbingModeEnabled`, renderer prewarming, `LateThresholdToDropDecoderInput`, `MaxEarlyUs`, dependensi sampel dalam GOP.

### 3.4 Perubahan setelah 1.4.1 yang relevan (BUTUH UPGRADE) [DOK, dari release notes]
| Versi | Perubahan | Relevansi untuk Localify |
|---|---|---|
| 1.5.0 | `MediaCodecVideoRenderer` menghindari mendekode sampel yang tidak dirender dan bukan referensi; preload playlist | Mengurangi biaya dekode pra-gulung |
| 1.6.0 | Prewarming `MediaCodecVideoRenderer` (eksperimental); `experimentalSetLateThresholdToDropDecoderInputUs` (membuang input dekoder yang terlambat dan tidak jadi referensi); AV1 sample dependencies untuk mempercepat seek; default `bufferForPlayback` 1000 ms dan `afterRebuffer` 2000 ms | Prewarming terutama untuk transisi item (belum terbukti membantu seek); drop input membantu SW |
| 1.8.0 | `ExoPlayer.setScrubbingModeEnabled(boolean)` (toleransi seek pecahan, operating rate dinaikkan, dynamic scheduling dan `BUFFER_FLAG_DECODE_ONLY` aktif); `experimentalSetEnableMediaCodecBufferDecodeOnlyFlag`; `FLAG_MERGE_FRAGMENTED_SIDX`; dukungan scrubbing di `PlayerControlView`; interaksi MediaCodec lebih efisien; perbaikan A/V sync setelah pause di Bluetooth | Paling relevan untuk menggeser bilah waktu |
| 1.9.0 | "Peningkatan performa seek untuk video yang memenuhi syarat"; melewati reset keyframe untuk seek maju dalam GOP yang sama saat scrubbing; `AudioOutputProvider` dapat disuntik ke `DefaultAudioSink.Builder`; `DefaultLoadControl` setter untuk pemutaran lokal | Seek maju; `AudioOutputProvider` membuka kemungkinan mengatur AudioTrack (tidak terverifikasi) |
| 1.10.0 – 1.11.x | Dynamic scheduling di `MediaCodecVideoRenderer`, ambang jadwal dini `setMaxEarlyUsThreshold`, perbaikan flush/reset kodek, perbaikan stutter | Frame pacing |
| 1.11.0 | Seek fMP4 lewat `mfra` bila tidak ada `sidx` (`FLAG_READ_MFRA_FOR_SEEK_MAP`, aktif bawaan di `DefaultExtractorsFactory`) | Setara fungsi `MfraSeekingExtractor` kita (durasi dan penanganan edit list tidak terverifikasi) |
| 1.12.0-alpha01 | Dependensi sampel dalam GOP (H.264/H.265) kini aktif bawaan | Mengurangi pra-gulung; versi awal flag tidak terverifikasi |

Catatan penting: **tidak ada entri di halaman release notes yang menyebut perbaikan edit list lebih dari satu entri di fMP4**, dan source branch `release` masih menolak edit list selain satu entri (`editListDurations.length != 1`) [SRC]. Jadi masalah `sidx`/edit list di Localify kemungkinan tetap ada setelah upgrade (tidak diuji).

### 3.5 Teknik lain Media3 yang relevan
- **Preloading** (`PreloadMediaSource`, `DefaultPreloadManager`, 1.3–1.9): mengurangi latensi mulai antar item, bukan seek dalam item [DOK]. Konsep prewarming dari artikel Reddit [TAK TERVERIFIKASI, hanya ringkasan pencarian].
- **Dekoder**: `MediaCodecSelector` kustom (dipakai Localify untuk HW/SW), fallback dekoder (`setEnableDecoderFallback`).

---

## 4. mpv [DOK, bagian manual yang terbaca]
- **`--hr-seek`** (`no | absolute | default | yes | always`): kapan seek presisi (non-keyframe) dipakai. Seek absolut (mis. bab) presisi; seek relatif tombol panah tidak. Seek presisi berarti mendekode dari keyframe sebelumnya sampai target.
- **`--hr-seek-framedrop`** (bawaan `yes`): dekoder boleh melewati frame sebelum target untuk mempercepat seek presisi; dapat melewati frame target bila filter mengubah timestamp.
- **`--hr-seek-demuxer-offset`**: mengurangi N detik dari target yang dikirim ke demuxer, untuk demuxer yang mendarat setelah posisi yang diminta; biayanya seek presisi lebih lambat.
- Perintah `seek` punya mode `keyframes` (cepat) dan `exact` (lambat) [DOK/SEKUNDER].
- Tidak terverifikasi karena halaman terpotong: `--demuxer-readahead-secs`, `--cache`, `--demuxer-max-bytes`/`--demuxer-max-back-bytes` (hanya muncul sebagai contoh profil dalam teks yang terbaca), `--hwdec` (copy vs direct), `--vd-lavc-fast`, `--vd-lavc-skiploopfilter`.
- Relevansi: pola yang sama dengan `SeekPolicy` Localify (cepat saat memutar, presisi bila diminta eksplisit) dan konsep "buang frame sebelum target" setara dengan `skippedOutputBufferCount` di ExoPlayer. `--hr-seek-demuxer-offset` mirip koreksi `SeekMap` kita, yaitu kompensasi untuk indeks yang tidak sejajar PTS (analogi, bukan implementasi yang sama).

## 5. VLC [SEKUNDER]
- **Mode seek**: libvlc mendapat parameter mode seek `precise`/`fast` (patch 2018, milis vlc-devel); opsi `input-fast-seek` muncul di preferensi Qt; status terkini di VLC 3.x/4.x tidak terverifikasi. Konsepnya setara `CLOSEST_SYNC` vs `EXACT`.
- **Akselerasi di VLC Android**: mode Automatic (bawaan), Disabled (software), Decoding acceleration (MediaCodec/OMX), Full acceleration (MediaCodec dengan render langsung); label berasal dari komentar source pada satu commit, issue VideoLAN menyiratkan opsi berubah kemudian. Relevansi: model "otomatis / HW / SW" sama dengan dua mode Localify; "Full acceleration" setara dekode ke Surface (yang sudah dilakukan ExoPlayer).
- Tidak terverifikasi: cara VLC membuat thumbnail saat scrubbing, strategi buffering, penanganan frame drop.

## 6. MX Player [DOK terbatas; internal tidak diketahui]
Halaman resmi lama menyebut: mode HW, HW+, SW yang bisa diganti saat memutar; deinterlace hanya SW; kecepatan lewat dua jari atau menu (di HW butuh Android 6+); "previews while seeking"; A-B repeat; pemintasan baterai lebih baik di dekoder akselerasi perangkat keras. Tidak ada keterangan tentang buffering, algoritma seek, atau cara pratinjau dibuat. **Jangan menyimpulkan implementasi internal MX; HW+ adalah kerangka milik MX yang tidak tersedia.**

## 7. Android `MediaCodec` [DOK]
- `flush()` (dekoder, di keadaan Executing): kembali ke sub-keadaan Flushed, buffer output langsung dicabut; mode asinkron butuh `start()` setelah flush. Input setelah diskontinuitas harus dimulai dari keyframe. Dengan adaptive playback ke Surface flush tidak wajib tetapi input tetap harus keyframe.
- `BUFFER_FLAG_DECODE_ONLY` (API 34): buffer didekode untuk memperbarui keadaan dekoder tanpa output; untuk frame referensi sebelum target seek atau trick play.
- Drop frame ke Surface bukan View: sejak API 29 frame berlebih dibuang secara bawaan (`KEY_ALLOW_FRAME_DROP` bisa dimatikan).
- `releaseOutputBuffer(index, renderTimestampNs)` mengatur waktu render. Tidak terverifikasi (halaman terpotong): `KEY_LOW_LATENCY`, `KEY_OPERATING_RATE`, `KEY_PRIORITY`.

---

## 8. Perbandingan

| Aspek | Media3 1.4.1 (Localify) | Media3 ≥1.8 | mpv | VLC | MX (publik) |
|---|---|---|---|---|---|
| Seek cepat | `CLOSEST_SYNC` | + scrubbing mode | `keyframes` / hr-seek no | mode `fast` | tidak diketahui |
| Seek presisi | `EXACT` (dekode dari keyframe sebelumnya) | sama, dengan `DECODE_ONLY` | `exact` + framedrop | mode `precise` | tidak diketahui |
| Buang frame sebelum target | dekoder membuang (`skip`) | + DECODE_ONLY (hemat output) | `hr-seek-framedrop` | tidak diketahui | tidak diketahui |
| Indeks seek fMP4 | `sidx` saja (+ `mfra` lewat ekstensi kita) | + `mfra` (1.11), merge sidx (1.8) | demuxer + `hr-seek-demuxer-offset` | demuxer | tidak diketahui |
| Dekoder HW/SW | `MediaCodecSelector` kustom (dua mode) | sama | `--hwdec` (tidak terverifikasi detail) | Automatic/Disabled/Decoding/Full | HW/HW+/SW |
| Thumbnail saat geser | tidak ada di Media3; Localify memakai `MediaMetadataRetriever` (sempat dioptimasi, dikembalikan) | tidak ada (hanya scrubbing playback) | tidak terverifikasi | tidak terverifikasi | "previews while seeking" |
| Pratinjau/preload | tidak ada di 1.4.1 | preload, prewarming (1.6) | tidak terverifikasi | tidak terverifikasi | tidak diketahui |

## 9. Kesimpulan teknis untuk Localify
1. Kelas masalah seek yang ditemukan di Localify (indeks seek tidak sejajar PTS) dikenal lintas pemutar: mpv menyediakan `hr-seek-demuxer-offset` untuk kompensasi sejenis; Media3 tidak menanganinya untuk edit list dua entri [SRC].
2. Strategi "cepat saat memutar, presisi saat diminta" adalah pola umum (mpv, VLC, `SeekParameters`) dan sudah diterapkan di Localify.
3. Peningkatan terbesar yang dijanjikan upstream untuk scrubbing (mode scrubbing, melewati reset keyframe dalam GOP, DECODE_ONLY) ada di Media3 ≥1.8/1.9 dan memerlukan upgrade yang belum disetujui.
4. Biaya audio sesudah seek (pembuatan ulang AudioTrack, latensi keluaran) tidak dapat diperkecil di 1.4.1 tanpa sink buatan sendiri; `AudioOutputProvider` (1.9.0) adalah jalur yang patut dievaluasi saat upgrade [HIPOTESIS].

## 10. Yang tidak dapat diverifikasi dalam studi ini
- Implementasi internal MX Player (proprietary), termasuk HW+ dan algoritma pratinjau.
- Artikel Reddit (403); isi teknik prewarming/preloading dari sumber itu.
- Spesifikasi ISO/IEC 14496-12 primer (PDF tidak dapat dibuka dengan aman); arti `earliest_presentation_time` pada `sidx` hanya terverifikasi dari pengukuran berkas DLBunny.
- Bagian akhir release notes Media3 (versi lama) dan entri antara 1.4.1 dan 1.5.0, serta versi awal `FLAG_READ_WITHIN_GOP_SAMPLE_DEPENDENCIES`.
- Opsi mpv/VLC yang halamannya terpotong atau hanya ada di sumber sekunder.
- Dampak upgrade Media3 terhadap kode kustom Localify (`buildAudioSink`, `DefaultAudioSink.Builder`, `FadingPlayer`, ekstraktor kustom).

## 11. Daftar URL sumber
- https://developer.android.com/reference/androidx/media3/exoplayer/SeekParameters
- https://developer.android.com/reference/androidx/media3/extractor/mp4/FragmentedMp4Extractor
- https://developer.android.com/jetpack/androidx/releases/media3
- https://android-developers.googleblog.com/2025/08/media3-180-whats-new.html
- https://raw.githubusercontent.com/androidx/media/1.4.1/libraries/extractor/src/main/java/androidx/media3/extractor/mp4/FragmentedMp4Extractor.java
- https://raw.githubusercontent.com/androidx/media/release/libraries/extractor/src/main/java/androidx/media3/extractor/mp4/FragmentedMp4Extractor.java
- https://raw.githubusercontent.com/androidx/media/1.4.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/source/SampleQueue.java
- https://developer.android.com/reference/android/media/MediaCodec
- https://mpv.io/manual/stable/
- https://www.sites.google.com/site/mxvpen/features
- https://mailman.videolan.org/pipermail/vlc-devel/2018-June/119485.html (seek mode libvlc, sekunder)
- https://mailman.videolan.org/pipermail/vlc-devel/2015-October/104855.html (opsi input-fast-seek, sekunder)
- https://bugzilla.mozilla.org/show_bug.cgi?id=2056945 (ringkasan sekunder semantik `elst`)
