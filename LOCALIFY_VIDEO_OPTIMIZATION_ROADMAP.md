# LOCALIFY — Roadmap Optimasi Video Player

Dokumen perencanaan. Dibuat 2026-11-19 dari studi di `LOCALIFY_VIDEO_PLAYER_TECHNICAL_REFERENCE.md` (baca dokumen itu untuk sumber dan penanda keandalan [DOK]/[SRC]/[UKUR]/[SEKUNDER]/[HIPOTESIS]). **Tidak ada item di sini yang disetujui atau dikerjakan; semuanya menunggu persetujuan pemilik proyek.** Tidak ada perubahan source dalam pembuatan dokumen ini.

Prioritas: **P0** terbukti terukur di perangkat dan risiko rendah; **P1** manfaat jelas tetapi perlu bukti tambahan atau uji lintas berkas; **P2** peluang jangka menengah atau manfaat belum terbukti.

Batas yang berlaku untuk semua item (aturan proyek): satu ExoPlayer, `MusicService`, `MediaSession`, kontinuitas Music ↔ Video, pipeline audio/Equalizer/DSP/AudioTrack buffer 1x, dua mode dekoder (HW bawaan, SW), tanpa INTERNET atau permission baru, tanpa upgrade Media3 atau dependency baru tanpa persetujuan.

Metode pengukuran baku (sama dengan yang dipakai sesi ini): HP Infinix X6815D, DLBunny HEVC (fMP4+sidx), YTDown 9x_gE (MP4 biasa), Ai♡Scream (fMP4+mfra); ketuk dua kali ±10 dtk (kotak "Sedang diputar"), lompat lewat bilah waktu, seek berulang, A-B; metrik: waktu seek→frame pertama (`setVideoFrameMetadataListener`), `skippedOutputBufferCount`/`queuedInputBufferCount`, waktu `READY`, jank (`dumpsys gfxinfo`); metrik audio dicatat terpisah (frame pertama ≠ suara terdengar). Instrumen sementara harus dicabut sesudah uji dan diverifikasi dengan `git grep`.

---

## A. Bisa dilakukan sekarang (Media3 1.4.1, tanpa dependency baru)

### A1 (P0) — Jadikan koreksi `SeekMap` edit-list permanen
- **Apa:** `ShiftedSeekMap` + `MfraIndex.editShiftUs` + `MfraSeekingExtractor.shiftedForEditList`; kode sudah ada di worktree (eksperimen, belum commit).
- **Manfaat [UKUR]:** seek maju dalam buffer DLBunny HW 424 → 66 ms (`skip` 148 → 0), SW 1227 → 65 ms; mundur dan kontrol tidak berubah.
- **Risiko:** berkas lain dengan edit list dua entri, `media_rate` ≠ 1 (belum diparse), peta `mfra` dengan edit list dua entri (tidak dikoreksi), asumsi waktu `ChunkIndex`. Overhead: satu pembacaan `moov` per berkas fMP4+sidx.
- **Kompleksitas:** rendah (sudah ada, ± 90 baris + tes).
- **Pengujian sebelum permanen:** tambah berkas dengan edit list dua entri (bila ada), H.264 fMP4+sidx beraudio dengan satu dan dua entri, uji subjektif A/V sync, ukur CPU/baterai, tinjau ulang batas delta 0–500 ms.
- **Prasyarat:** persetujuan pemilik.

### A2 (P0) — Kebijakan seek per kasus (`SeekPolicy`, `SkipMath`, `SeekHints`)
- **Apa:** saat memutar selalu `CLOSEST_SYNC`; dijeda mengikuti "Seek presisi"; titik A pada A-B selalu `EXACT`; ketuk dua kali memakai posisi langsung dan menumpuk dalam 700 ms. Sudah ada di worktree (belum commit).
- **Manfaat [UKUR]:** lompat jauh/bilah 104–260 ms; ketuk dua kali tidak lagi menghitung dari state basi.
- **Risiko:** `CLOSEST_SYNC` dapat mendarat sampai setengah GOP dari target (akurasi turun saat memutar); dijelaskan di teks pengaturan.
- **Pengujian:** sudah diukur; perlu uji ulang pada kombinasi baru dengan A1.

### A3 (P1) — Cadangan indeks seek untuk fMP4 tanpa `sidx` dan tanpa `mfra`
- **Apa:** saat ini berkas seperti itu tidak seekable (`canSeek` false, pesan di UI). Pilihan: memindai kotak `moof` (membangun indeks sendiri) atau memakai `MediaExtractor` hanya untuk indeks.
- **Manfaat:** membuat kelas berkas tersebut bisa di-seek.
- **Risiko:** pemindaian berkas besar (I/O dan waktu buka), durasi tidak diketahui.
- **Kompleksitas:** sedang. **Pengujian:** salinan Ai♡Scream tanpa `mfra` (sudah dibuat sebelumnya untuk uji `canSeek`).

### A4 (P1) — Antrean MediaCodec sinkron (`forceDisableMediaCodecAsynchronousQueueing`)
- **Apa:** satu baris di `DefaultRenderersFactory` [SRC: tersedia di 1.4.1].
- **Manfaat [UKUR, awal]:** sekitar 170 ms lebih cepat pada seek maju HW (sebelum A1) dengan Bluetooth.
- **Risiko:** pengaruh ke SW dan pemutaran normal (throughput, frame drop) **belum terukur**; perubahan engine global.
- **Pengujian:** A/B HW dan SW dengan A1 aktif (manfaatnya mungkin hilang setelah A1), `dumpsys gfxinfo`, hitung `DROP`.
- **Catatan:** evaluasi ulang setelah A1; mungkin tidak diperlukan.

### A5 (P1) — Penyatuan dan pembatasan seek beruntun
- **Apa:** menggabungkan seek yang datang berurutan sangat cepat (hanya yang terbaru yang dieksekusi) pada jalur bilah waktu dan ketuk dua kali.
- **Manfaat [HIPOTESIS]:** mengurangi flush dekoder beruntun.
- **Risiko:** perilaku A-B; keterlambatan seek terakhir. **Pengujian:** seek berulang cepat dengan penghitung dekoder; ukur sebelum memutuskan.

### A6 (P2) — Pratinjau saat menggeser bilah waktu
- **Keadaan [UKUR]:** optimasi throttle/dedup/cache per keyframe hanya mengurangi pembuatan dekoder sekitar 15–17% (n=1) dan dikembalikan atas permintaan pengguna; delay seek utama ternyata bukan dari pratinjau.
- **Opsi:** menyimpan frame per keyframe, memakai ulang `MediaMetadataRetriever`, atau pratinjau dari frame yang sudah didekode pemutar utama.
- **Risiko:** setiap `getScaledFrameAtTime` membuat dekoder di proses mediaserver [UKUR]; pemutar kedua dilarang aturan proyek.
- **Prioritas rendah** sampai ada bukti pratinjau mengganggu playback utama.
- **SELESAI 2026-12-09 [UKUR]:** diganti `SeekPreviewEngine` (satu ExoPlayer bisu khusus pratinjau, bukan pemutar playback kedua: tanpa audio, hanya aktif saat geser ketika pemutar utama dijeda). Dekoder 1 per video (bukan 1 per bingkai), bingkai 38-66 ms saat bergerak. Rincian di CHANGELOG.

### A7 (P2) — Penyetelan `LoadControl` untuk berkas lokal
- **Keadaan:** `READY` setelah seek sudah sekitar 95–120 ms sesudah A1 [UKUR], jadi buffer awal bukan hambatan.
- **Peluang:** `setBackBuffer`, batas buffer maksimum untuk menghemat RAM pada 4K. **Manfaat:** RAM; belum diukur. **Risiko:** seek mundur dalam buffer berubah jalur (muat ulang vs dalam buffer).

### A8 (P2) — Pemantauan frame drop pada SW
- **Keadaan:** `drop+0` pada semua seek terukur; keluhan frame drop SW belum tertangkap pengukuran.
- **Peluang:** log frame drop saat pemutaran normal SW (bukan hanya seek) pada 720p dan 1080p HEVC/H.264; hasilnya menentukan perlu tidaknya U4.
- **Kompleksitas:** rendah (instrumen sementara). **Output:** keputusan, bukan perubahan.

---

## B. Membutuhkan upgrade Media3 atau perubahan arsitektur (tidak boleh tanpa persetujuan)

### U1 (P1) — Mode scrubbing (Media3 ≥ 1.8.0)
- **Apa:** `ExoPlayer.setScrubbingModeEnabled(true)` saat jari menggeser bilah waktu [DOK].
- **Manfaat yang dijanjikan:** performa seek beruntun; di 1.9.0 melewati reset keyframe untuk seek maju dalam GOP yang sama saat scrubbing [DOK].
- **Risiko:** upgrade 1.4.1 → ≥1.8 menyentuh `DefaultAudioSink.Builder`, `buildAudioSink`, `FadingPlayer`/`ForwardingPlayer`, ekstraktor kustom; semua perubahan API di antaranya belum dikaji (entri release notes sebelum 1.9 dan antara 1.4.1–1.5.0 tidak terbaca).
- **Pengujian:** upgrade di cabang terpisah, jalankan seluruh tes JVM, uji Music/Video/Equalizer/Visualizer/A-B/kecepatan, ulangi matriks ukur.
- **Kompleksitas:** tinggi.

### U2 (P1) — Pengurangan dekode pra-gulung bawaan (≥1.5.0, ≥1.6.0, ≥1.12.0)
- **Apa:** menghindari dekode sampel tidak dirender dan bukan referensi (1.5.0), drop input terlambat (`experimentalSetLateThresholdToDropDecoderInputUs`, 1.6.0), dependensi sampel dalam GOP bawaan (1.12.0-alpha01).
- **Manfaat:** seek presisi dan SW lebih ringan. **Risiko/kompleksitas:** seperti U1; manfaat tidak diukur di Localify.

### U3 (P2) — `mfra` dan `sidx` bawaan Media3 (≥1.8.0 / ≥1.11.0)
- **Apa:** `FLAG_MERGE_FRAGMENTED_SIDX` (1.8.0), `FLAG_READ_MFRA_FOR_SEEK_MAP` bawaan (1.11.0).
- **Dampak pada Localify:** dapat menggantikan sebagian `MfraSeekingExtractor`; durasi tepat dan penanganan edit list kita belum tentu tercakup (tidak terverifikasi). **Catatan:** masalah edit list dua entri kemungkinan tetap ada [SRC].

### U4 (P2) — Prewarming renderer (≥1.6.0, eksperimental)
- **Apa:** renderer video sekunder untuk menghangatkan dekoder. **Manfaat:** transisi item; **belum terbukti membantu seek** [DOK]. Beberapa perbaikan bug terkait seek/prewarming di 1.6.0–1.11.1. **Risiko:** dua instans dekoder, RAM/baterai.

### U5 (P2) — Penyedia output audio (≥1.9.0: `AudioOutputProvider`)
- **Apa:** jalur kemungkinan untuk mengatur pembuatan AudioTrack lewat injeksi, bukan menulis sink sendiri. **Manfaat:** potensi menghemat pembuatan ulang track (hanya 1–22 ms terukur) dan menyesuaikan perilaku seek audio; **manfaat kecil menurut bukti**. [HIPOTESIS]. Perlu evaluasi API sebelum menghitung kelayakan.

### U6 (P2) — Pratinjau dengan dekoder khusus
- **Apa:** menjaga satu instans `MediaCodec` untuk pratinjau, tanpa membuat dekoder baru per frame. **Risiko:** melanggar semangat satu-pemutar, beban RAM, kompleksitas tinggi. Tidak direkomendasikan sebelum A6 terbukti bermasalah.

---

## C. Urutan yang disarankan
1. Persetujuan dan commit A2, lalu A1 (keduanya sudah diukur).
2. Evaluasi A4 dan A5 setelah A1 (kemungkinan tidak diperlukan).
3. Pengukuran A8 untuk memutuskan perlunya U2 bagi SW.
4. A3 bila ada kebutuhan berkas fMP4 tanpa indeks.
5. Keputusan terpisah tentang upgrade Media3 (U1–U5) berbasis daftar kompatibilitas yang belum disusun.

## D. Hal yang belum diketahui
- Perilaku nyata U1–U5 pada perangkat ini (tidak pernah dicoba).
- Apakah masalah edit list dua entri tetap ada di versi terbaru dalam praktik (hanya dibaca di source).
- CPU/RAM/baterai semua opsi (belum diukur).
- Variasi berkas: H.264 fMP4+sidx dengan dua entri, HEVC MP4 biasa, GOP pendek (tidak tersedia).
