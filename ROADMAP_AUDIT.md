# ROADMAP AUDIT — PHASE 8 SAMPAI FASE TERAKHIR

Tanggal: 2026-11-14. Baseline source: **v0.8.1 (tidak diubah)**. Status: laporan audit asli (riwayat). **Status keputusan terkini: `DECISIONS.md`.**
Tidak mengulang: `LYRICS_AUDIT.md`, `SCANNER_DESIGN.md`, `PHASE8_AI_LYRICS_DESIGN.md` (hanya temuan baru). **[U]** = tidak terverifikasi/belum terukur. **[K]** = terverifikasi dari source v0.8.1.

Keputusan yang sudah disetujui dan TIDAK diubah di sini: urutan Phase 8 → 9.0 → 9 → 10; D1–D6 scanner; 3 butir + 8 ketentuan lirik; Phase 1–7 tidak dibangun ulang.

---

## 1. Fakta source yang menentukan Phase 8–10 [K]

| # | Fakta | Dampak |
|---|---|---|
| F1 | Satu `ExoPlayer` di `MusicService` (`AudioAttributes` CONTENT_TYPE_MUSIC, handleAudioFocus, `setHandleAudioBecomingNoisy`); UI memakai satu `MediaController` lewat `PlayerManager` | Video harus memakai player yang sama (sesuai spek) — tidak ada player kedua |
| F2 | `queue_items.songId` ber-FK ke `songs` (CASCADE); `Track`, `MediaItemMapper`, `QueuePersister`, `PlaybackState` hanya mengenal lagu | Video tidak bisa masuk antrean tanpa perubahan model; **mengubah FK `queue_items` bukan migrasi aditif** (SQLite harus membuat ulang tabel) |
| F3 | `songs.id = sha1(uri)`; `exportSchema=true` tetapi **belum ada** `app/schemas/1.json` di repo **[temuan historis audit v0.8.1; 2026-11-15: berkas ada di salinan kerja dan dikonfirmasi pengguna sebagai schema v1 — `DECISIONS.md` §2F-5]** | ID bergantung URI (spesifik SAF/perangkat); uji migrasi belum mungkin |
| F4 | SAF izin persisten hanya `FLAG_GRANT_READ_URI_PERMISSION` (`LocalScanRepository:64`) | Tag Editor (tulis file) butuh izin baca-tulis → folder harus diberi izin ulang |
| F5 | Manifest: tanpa izin media/INTERNET; **`allowBackup="true"` tanpa aturan ekstraksi**; Activity tanpa `supportsPictureInPicture`/`configChanges`/orientasi | PiP butuh perubahan manifest; auto-backup Google dapat menyalin database (lirik, kelak vault/tema) — **[U]** isi persis & kuota |
| F6 | Tema hanya `darkColorScheme` (`LocalifyTheme`); warna hampir seluruhnya lewat `MaterialTheme.colorScheme` (31 pemakaian), konstanta langsung hanya sedikit | Theme Studio **layak** tanpa refactor besar; Light/Custom butuh `ColorScheme` dinamis |
| F7 | Tidak ada: ReplayGain/normalisasi, Visualizer/AudioProcessor, PiP, video, biometrik, backup, penyunting tag, WorkManager, `media3-ui` | Semua fitur ini baru; "Audio Normalization jika didukung" (spek Phase 5 H) **belum diimplementasi** → dipetakan ke Phase 10 E |
| F8 | Sudah ada: Smart Shuffle, Local Radio, Genre, crossfade (`FadeController` khusus musik), equalizer (menempel pada `audioSessionId`), sleep timer, widget, BT auto-play | Dipertahankan (§8) |
| F9 | `LocalifyDatabaseTest` memakai Room in-memory; belum ada `MigrationTestHelper` | Wajib sebelum migrasi v2 |
| F10 | `syncLyrics` memanggil DAO langsung | Satu-satunya titik perubahan Phase 5 yang dibutuhkan Phase 8 (sudah dipetakan) |

---

## 2. Audit Phase 8 (validasi desain) — temuan BARU

| ID | Temuan | Rekomendasi |
|---|---|---|
| P8-1 **[DISETUJUI = D-R15.1]** | `lyrics_jobs` berkunci `songId`; Phase 9F (subtitle AI) butuh job untuk **video** dengan mesin/ModelManager/antrean yang sama. Dua tabel job = duplikasi | Ganti usulan menjadi **`ai_jobs`** (`kind` LYRICS/SUBTITLE, `mediaType`, `mediaId`, status, progres, galat…) **sebelum** migrasi v2, agar tidak perlu migrasi kedua. FK ke `songs` tidak dipakai (id polimorfik) → pembersihan job yatim dilakukan di repository |
| P8-2 | Foreground service untuk job panjang di targetSdk 35: tipe `dataSync` dibatasi waktu (±6 jam/24 jam, **[U]** angka tepat); tipe `mediaProcessing` baru di API 35 (tidak ada di minSdk 26–34) **[U]** | Verifikasi tipe FGS yang tepat di Spike; rancang job **dapat dilanjutkan** (potongan per jendela disimpan) agar pemutusan OS tidak mengulang dari awal. Transkripsi video 2 jam jauh lebih lama dari lagu |
| P8-3 **[DISETUJUI = D-R15.2]** | Tabel aturan penimpaan §6.3 belum mencakup **Restore backup** sebagai penulis lirik | Tambahkan baris "Restore" (Phase 10H): tidak menimpa USER_EDITED tanpa konfirmasi; mengisi hanya bila belum ada |
| P8-4 | Pemetaan lirik lama → `FILE` aman, tetapi `backupLrcText` dapat membengkak (satu salinan per penimpaan) | Batasi satu cadangan terakhir per lagu (sudah satu kolom) — pertahankan; tidak ada riwayat |
| P8-5 **[DISETUJUI = D-R15.3]** | `ModelManager` akan menyimpan model besar di `filesDir`; **auto-backup Google dapat ikut menyalinnya** | Letakkan model di `noBackupFilesDir`/`cache`-tak-hapus atau keluarkan lewat aturan backup (lihat K3) |
| P8-6 | Keselarasan 16 KB, biaya RAM tier small di ponsel menengah, kualitas timing DTW, Bahasa Indonesia = **[U]** | Hanya bisa dijawab oleh Spike 8.0 di perangkat Anda; **gerbang keputusan** sebelum 8.4 |
| P8-7 | Spike 8.0 bergantung pada Anda (lagu uji + perangkat) — tidak bisa dijalankan di lingkungan saya **[lagu pribadi tidak lagi diwajibkan untuk Spike, K1/K2 2026-11-15; perangkat tetap dibutuhkan]** | Masukkan sebagai prasyarat jelas; jika perangkat Anda lemah (<4 GB RAM) tier Standar tidak ditawarkan |

Kesimpulan Phase 8: desain valid dan sejalan 8 ketentuan; **amandemen P8-1 (ai_jobs), P8-3, P8-5 kini DISETUJUI (D-R15.1–15.3) dan masuk desain.** Tidak ada konflik dengan keputusan yang sudah disetujui.

---

## 3. Audit Phase 9.0 + Phase 9 (Scanner, Video Library, Video Player)

### 3.1 Scanner (tambahan atas SCANNER_DESIGN)
| ID | Temuan | Rekomendasi |
|---|---|---|
| S-1 | Izin: Android 13+ `READ_MEDIA_AUDIO`/`READ_MEDIA_VIDEO`; ≤12 `READ_EXTERNAL_STORAGE` (`maxSdkVersion=32`). **Android 14+**: pengguna bisa memberi akses video **sebagian** (`READ_MEDIA_VISUAL_USER_SELECTED`) → daftar video tidak lengkap | UI wajib mendeteksi akses parsial, menjelaskan, menawarkan "beri akses penuh" atau SAF per folder |
| S-2 | Kebijakan Google Play untuk izin media foto/video (jika didistribusikan via Play) **[U]** — perlu pembenaran "fungsi inti" | D-R1 = **B (sideload APK)** → tidak berlaku bila tidak lewat Play (`DECISIONS.md`) |
| S-3 | `RELATIVE_PATH` hanya API 29+; API 26–28 pakai kolom `DATA` (path) — kunci kanonik `volume|relativePath|name` harus dibangun dua cara | Uji di API 26–28 atau nyatakan tidak diuji; **[U]** perangkat uji |
| S-4 | MediaStore tidak mengindeks folder ber-`.nomedia` (konsisten D4) tetapi bisa terlambat/lalai mengindeks file baru | Rescan manual + ContentObserver (sesuai spek), dokumentasikan keterlambatan |
| S-5 | Thumbnail video: `ContentResolver.loadThumbnail` API 29+; API 26–28 `MediaMetadataRetriever` (lebih lambat, berat memori) | Cache thumbnail ukuran kecil di disk; muat malas; batasi paralelisme |
| S-6 | "Periksa codec sebenarnya": ekstensi ≠ jaminan. Tersedia `MediaExtractor` (format track) + `MediaCodecList` (dukungan decoder) — **[U]** cakupan sempurna (mis. HDR/Dolby/DTS audio MKV) | Simpan status `playable`/`unsupportedReason`; laporkan jelas (sesuai spek G) |
| S-7 | Migrasi v3 mengubah arti ID (kunci kanonik) | Aturan merge sudah ada; tambahkan uji "ID lama dipertahankan" dengan `1.json` |

### 3.2 Video Library & Player — konflik arsitektur (tidak dicakup audit sebelumnya)
| ID | Temuan | Rekomendasi |
|---|---|---|
| V-1 | **Antrean (F2)**: video tak bisa memakai `queue_items`; Track/QueuePersister/PlaybackState lagu-sentris | Keputusan **D-R3**: antrean **homogen** (musik ATAU video; memulai tipe lain mengganti antrean) + antrean musik terakhir disimpan terpisah. **Diperbarui:** antrean video **tidak dipulihkan** setelah aplikasi ditutup (D-R22); posisi putar per video = kolom `videos.lastPositionMs` (D-R17), tanpa tabel `video_progress`. Menghindari rebuild FK dan regresi musik. Antrean campuran = ditolak (biaya migrasi + UX ambigu) kecuali Anda minta |
| V-2 | **Satu Surface hanya bisa melekat ke satu view**; transisi mini player → Now Playing → fullscreen → PiP memindahkan surface; risiko kedip hitam/putus render, terutama dengan animasi Compose + `SurfaceView` (tidak ikut transformasi/klip) | Satu `VideoSurfaceHost` persisten di level scaffold yang dianimasikan batasnya; evaluasi `TextureView` bila klip/animasi bermasalah. **Spike 9.2 wajib** sebelum UI final. Ini risiko teknis tertinggi Phase 9 |
| V-3 | Video di mini player lewat `MediaController` (proses UI) sementara player di service: `setVideoSurface` via controller bergantung pada `COMMAND_SET_VIDEO_SURFACE` — didukung, tetapi latensi/semantik pada pelepasan surface saat Activity ke background **[U]** | Uji: background → audio lanjut (spek "Audio Only"), kembali → video melanjutkan tanpa reset |
| V-4 | `media3-ui` tidak ada; subtitle butuh `SubtitleView`/render cue sendiri (CueGroup) | Pilih: tambah `media3-ui` (dependensi + ukuran) **atau** render cue di Compose sendiri (kendali gaya penuh: ukuran/warna/posisi/latar, sesuai spek). Rekomendasi: render sendiri, hindari PlayerView |
| V-5 | PiP: perlu `supportsPictureInPicture`, `configChanges` (screenSize|smallestScreenSize|screenLayout|orientation), masuk PiP otomatis (`setAutoEnterEnabled` API 31+; di bawahnya `onUserLeaveHint`), UI PiP hanya video, `RemoteAction` sinkron dengan state. Activity tunggal → PiP membawa seluruh task | Rancang `MainActivity` agar rotasi tidak merecreate saat fullscreen; uji matriks versi |
| V-6 | `FadeController` (crossfade) dan `AudioAttributes` CONTENT_TYPE_MUSIC khusus musik; video idealnya MOVIE & tanpa crossfade | Nonaktifkan fade saat item video; keputusan atribut audio dinamis **[U]** perilaku fokus audio |
| V-7 | Widget, notifikasi, lock screen, BT auto-play, auto-pause, statistik, Smart Shuffle, Radio, Home — semua lagu-sentris | Spek tidak menyebut video di sini → **D-R4** (cakupan video: tidak masuk Search/Home/Statistik/Playlist/Widget pada iterasi awal; notifikasi & lock screen ya) |
| V-8 | Equalizer menempel `audioSessionId` → otomatis berlaku untuk video | Dipertahankan; uji regresi |
| V-9 | Orientasi/fullscreen/gesture sistem: gesture brightness/volume di tepi layar bertabrakan dengan gesture back Android 10+ | Gunakan `systemGestureExclusion` terbatas; zona gesture dapat diatur (spek Phase 10D) |
| V-10 | Subtitle tertanam (MKV/MP4) tergantung dukungan ekstraktor Media3 per format (SRT/ASS/PGS). ASS/SSA/PGS gambar **[U]** tidak sepenuhnya didukung | Dokumentasikan format yang didukung setelah diuji; spek hanya SRT/VTT eksternal wajib |
| V-11 | Subtitle AI (9F) = transkripsi **ucapan** (lebih akurat daripada nyanyian) memakai ModelManager/job Phase 8; video panjang → jam pemrosesan, baterai/suhu | Pakai pemrosesan terpotong + dapat dilanjutkan (P8-2); estimasi waktu ditampilkan; model dapat berbeda dari lirik |
| V-12 | Terjemahan subtitle offline: model & lisensi **belum dievaluasi** (beberapa model terjemahan populer non-komersial **[U]**); Whisper bisa menerjemahkan ke Inggris saja (varian turbo tidak) | **Di luar lingkup awal**; spek menyebutnya opsional → butuh evaluasi tersendiri bila diminta |
| V-13 | Skema video belum ada: `videos` (uri, kunci kanonik, durasi, resolusi, codec, ukuran, `playable`, `isExcluded`…, **`lastPositionMs` = posisi putar terakhir**; **tidak ada tabel `video_progress`** — D-R17) dan `subtitles` (data subtitle; **preferensi/offset per video terpisah**, D-R21; proyeksi). **Status tersembunyi bukan kolom `videos.isHidden`** (D-R18; tabel data pengguna terpisah, identitas kanonik); `lastPositionMs` dilindungi dari penimpaan scanner (`SCANNER_DESIGN.md` §7.1) | `videos` = migrasi v4 (aditif). `subtitles` = proyeksi (nomor ditetapkan saat implementasi). Daftar kolom `videos` final ditetapkan saat 9.1 dirancang; daftar dasar: `SCANNER_DESIGN.md` §7 |

---

## 4. Audit Phase 10 sampai akhir — spesifikasi, dependensi, risiko

| Fitur | Kesiapan spek | Kebutuhan teknis & temuan | Risiko / keputusan |
|---|---|---|---|
| **A. Visualizer** | Cukup (gaya, intensitas) | `android.media.audiofx.Visualizer` **memerlukan `RECORD_AUDIO`** — izin sensitif yang tidak sesuai citra app offline-murni. Alternatif: `TeeAudioProcessor`/`AudioProcessor` Media3 di jalur ExoPlayer (FFT in-process, tanpa izin) | **D-R7**: setujui jalur AudioProcessor (tanpa RECORD_AUDIO). Berpengaruh pada pembuatan ExoPlayer di `MusicService` (titik inti — wajib uji regresi). CPU/baterai: batasi FPS & mati saat layar mati |
| **B. Bookmark & Chapters** | Cukup | Tabel `video_bookmarks` (proyeksi; nomor Room ditetapkan saat implementasi — semula ditulis "v5", bertabrakan dengan subtitle); chapter dari container **[U]** (MP4/MKV chapter via ExoPlayer metadata belum terverifikasi); musik bookmark tidak diminta | Depends 9.1 |
| **C. Precision Seek** | Sebagian | `setSeekParameters(EXACT)` untuk akurasi; interval dapat diatur (DataStore/app_settings). **Frame stepping** tidak didukung langsung Media3 **[U]** | Janji "frame seeking jika didukung" → mungkin hanya pencarian EXACT, bukan langkah per-frame |
| **D. Gesture** | Cukup | Brightness lewat `WindowManager.LayoutParams` (tidak mengubah sistem), volume lewat `AudioManager`; konflik gesture sistem (V-9) | Setelan sensitivitas |
| **E. Smart Volume** | Kurang | ExoPlayer tidak menerapkan ReplayGain otomatis **[U: verifikasi 1.4.1]**; tag ReplayGain harus dibaca (extractor sendiri), diterapkan lewat `setVolume` (hanya meredam) atau `LoudnessEnhancer`/AudioProcessor (bisa menaikkan, risiko clipping). "Normalisasi antar lagu tanpa tag" butuh analisis loudness (CPU, tabel hasil) | **D-R8**: cakupan — hanya ReplayGain bertag (sederhana) atau + analisis loudness sendiri (kerja besar, tabel baru). Tergantung `audioSessionId` — interaksi dengan Equalizer/Crossfade perlu diuji |
| **F. Tag Editor** | **Paling lemah & berisiko** | (1) Tulis lewat SAF butuh izin **baca-tulis** (F4) → pengguna harus memberi ulang akses folder; MediaStore Android 11+ butuh `createWriteRequest` per file. (2) Pustaka tulis-tag: opsi umum (jaudiotagger, TagLib-JNI) berlisensi **LGPL [U]** atau berat; belum dievaluasi. (3) Menulis ulang file lewat SAF = salin penuh, butuh ruang & cadangan; risiko korupsi file asli pengguna. (4) Ubah `lastModified` → scanner mendeteksi perubahan (harus tidak memicu duplikasi) | **D-R9**: apakah dikerjakan; format awal (MP3 ID3v2 + FLAC + M4A?), strategi aman (tulis ke berkas sementara + verifikasi + ganti), konfirmasi sebelum tulis. Rekomendasi: **fase paling akhir, bisa dibatalkan**, atau mode "override di database saja" (tanpa menyentuh file) sebagai alternatif aman. **Diputuskan (D-R9 a, D-R18, D-R19):** override disimpan di tabel pengguna terpisah (bukan kolom `songs` yang bisa tertimpa scanner), memakai identitas kanonik, dan ikut Backup/Restore |
| **G. Private Vault** | Cukup (hide ≠ encrypt) | Status tersembunyi disimpan di **tabel data pengguna terpisah** dengan identitas kanonik (**D-R18**; bukan kolom `isHidden` pada `songs`/`videos`; terpisah dari `isExcluded` Folder Rules). Disembunyikan dari: Library, Search, Home, rekomendasi, statistik, riwayat, widget, notifikasi, antrean tersimpan, backup. PIN/biometrik: `androidx.biometric` (dependensi baru) + PIN di-hash (PBKDF2/Argon, `Keystore`) **[U]** pilihan penyimpanan aman (EncryptedSharedPreferences sudah deprecated). **allowBackup=true** dapat membocorkan konfigurasi → lihat K3 | **D-R10**: konfirmasi semantik "sembunyikan saja"; apakah media tersembunyi muncul di MediaStore app lain (ya — Localify tidak mengubah file); `FLAG_SECURE` pada layar vault? |
| **H. Backup/Restore** | Cukup tapi **bergantung ID** | **ID lagu = sha1(URI SAF)** → tidak stabil antar perangkat/izin ulang/instal ulang (F3). Backup **harus memakai kunci kanonik** (Phase 9.0), bukan `songs.id`; restore mencocokkan ke library hasil scan; item tak ditemukan **tetap disimpan sebagai pending dan tidak dibuang (D-R20, D-R26–D-R28: ikut Backup berikutnya, layar kelola/coba ulang/buang, tidak dihapus otomatis; bentuk teknis konkret belum ditetapkan; tanpa FK ke media belum tersedia). Pencocokan memakai fallback F4 tanpa hash isi (D-R23); `canonicalKey` = lokasi, bukan bukti isi identik; bukti moderat/ambigu wajib konfirmasi (D-R24). Preferensi subtitle per video ikut Backup (D-R31). Pending Vault mengikuti aturan Backup Vault (D-R33): dikecualikan dari Backup default; metadata Vault tidak boleh bocor lewat Pending Restore. Saat relink dikonfirmasi, `videos.lastPositionMs` dipindah ke media baru tanpa menimpa posisi lebih mutakhir (D-R34)**. **Override tag ikut Backup/Restore (D-R19)**; Restore tidak menimpa `USER_EDITED` tanpa persetujuan eksplisit. Perlu format ber-versi (JSON/zip + `schemaVersion`), validasi, anti-duplikat, konfirmasi sebelum timpa | Tergantung 9.0 + stabilnya semua tabel → **setelah** Vault & Tema. Menyertakan: playlist, favorit, riwayat, statistik, lirik+timing, subtitle, bookmark, setelan, **Folder Rules, tema (JSON)**; gambar wallpaper tidak termasuk default (**D-R11**), PIN vault tidak (atau di-hash?) |
| **I. Customization Studio + Wallpaper/Tema** | Spek panjang & jelas | Photo Picker ada di `activity-compose` 1.9.3 (fallback otomatis di bawah API 33 oleh AndroidX). Akses URI Photo Picker **tidak dijamin persisten [U]** → perlu **satu salinan ter-resize** di penyimpanan privat (bertabrakan dengan frasa "jangan menggandakan file" — dibenarkan secara teknis: bukan salinan media, hanya aset skala-layar). Blur: `RenderEffect`/`Modifier.blur` hanya API 31+; di bawahnya perlu pra-render bitmap buram. Saturasi/kontras/brightness lewat `ColorMatrix`. Light/Custom theme: `ColorScheme` dinamis + kontras teks otomatis | **D-R11**: setujui satu salinan ter-resize per wallpaper. Fondasi "agar tidak merombak UI" sudah sebagian (F6); butuh `ThemeState` + `CompositionLocal`; wallpaper per halaman = lapisan latar di scaffold. Pertahankan keterbacaan (overlay otomatis). **Penyimpanan tema/pengaturan Studio: DataStore (D-R16); tanpa tabel atau migrasi Room khusus tema** |
| **J. Universal Scanner (audit ulang)** | Dicakup 9.0 | Lihat §3 | — |

Pekerjaan yang **belum punya spek memadai** (butuh keputusan sebelum fase masing-masing): Tag Editor (F), Smart Volume tanpa tag (E), terjemahan subtitle (V-12), chapter (B), frame stepping (C), cakupan video di Search/Home/Statistik/Playlist/Widget (V-7), media tersembunyi di seluruh permukaan (G), isi backup yang tepat (H), bahasa antarmuka (**[U]** apakah UI hanya Indonesia/Inggris/dua-duanya), aksesibilitas (TalkBack, ukuran teks) tidak disebut di spek, strategi pembaruan jika model AI/format backup berubah.

---

## 5. Konflik & ketergantungan lintas fase

**Konflik arsitektur/data**
- K1 Antrean homogen vs FK `queue_items` (V-1). **[Diselesaikan: D-R3 = A+]**
- K2 ID berbasis URI vs backup/video/Vault → semua fitur baru wajib memakai **kunci kanonik** sejak lahir (`videos` memakai kunci kanonik; tidak membuat sha1(uri) kedua).
- K3 `allowBackup="true"` tanpa aturan vs Vault/AI model/backup sendiri → perlu patch manifest + `dataExtractionRules`/`fullBackupContent` (atau `allowBackup=false`) **sebelum** Phase 10G; ini perubahan konfigurasi kecil tetapi berefek ke pengguna lama (pemulihan Google dari perangkat lama) → keputusan **D-R6**.
- K4 `lyrics_jobs` vs `ai_jobs` (P8-1). **[Diselesaikan: D-R15.1]**
- K5 Rentetan migrasi: **v2 (Phase 8) → v3 (9.0) → v4 (Library Video; posisi putar = kolom `lastPositionMs`, D-R17)** = tetap. Setelah v4 berupa **proyeksi, belum disetujui**: perubahan schema yang punya bukti di dokumen = `subtitles` (9.4), `video_bookmarks` (10.2), tabel data pengguna terpisah untuk Vault dan override tag (D-R18; 10.5/10.7), penyimpanan Pending Restore (D-R20, 10.6; bentuk terbuka); tema memakai DataStore (D-R16, tanpa Room); Smart Volume (D-R8: hanya ReplayGain bertag) tanpa bukti perubahan schema. Nomor final ditetapkan saat tiap migrasi dibuat. Setiap versi butuh `Migration` + uji; **saran:** satu migrasi per subfase yang menyentuh skema, maksimal digabung dalam fase yang sama; tidak ada `fallbackToDestructiveMigration` (aturan MASTER_SPEC). Prasyarat tunggal: `1.json`.
- K6 `MusicService`/ExoPlayer builder adalah titik sentuh bersama: Visualizer (AudioProcessor), Smart Volume, atribut audio video, surface video → **jangan dikerjakan paralel**; satu fase mengubah builder pada satu waktu, selalu dengan regresi BT/MediaSession/widget/notifikasi.
- K7 Frase spek "Phase 6 Enhancement baseline" dan Phase 7 aturan pelestarian: tidak ada konflik.

**Graf dependensi (→ = harus selesai lebih dulu)**
```
1.json ─► 8.1 (v2)
8.1 ─► 8.2 (editor/karaoke) ; 8.1 ─► 8.3 (model manager) ─► 8.4 (mesin AI) ◄─ 8.0 Spike (gerbang)
8.* ─► 9.0 (scanner, v3; kunci kanonik) ─► 9.1 (video library, v4; `lastPositionMs` di `videos`)
9.1 ─► 9.2 Spike surface/PiP ─► 9.3 player (mini/fullscreen/PiP/audio-only) ─► 9.4 subtitle eksternal (schema proyeksi: `subtitles`)
8.3+8.4 + 9.4 ─► 9.5 AI subtitle
9.1 ─► 10-B bookmark/chapter ;  9.3 ─► 10-D gesture, 10-C seek
K3 (aturan backup manifest) ─► 10-G Vault ─► 10-H Backup (butuh 9.0 + semua tabel stabil)
Theme Studio (10-I) independen dari 9, tetapi menyentuh semua layar → sebelum polesan akhir
10-A Visualizer & 10-E Smart Volume: sentuh builder ExoPlayer → serial, sesudah 9.3 stabil
10-F Tag Editor: terakhir, opsional
```

---

## 6. Rekomendasi roadmap final (urutan & subphase)

Prinsip: satu perubahan inti pada satu waktu; migrasi skema kecil dan berurutan; spike untuk risiko tertinggi sebelum UI; checkpoint (tag/komit) sebelum tiap perubahan skema/playback; ZIP patch+full per fase selesai.

| Fase | Subphase | Isi | Skema | Gerbang |
|---|---|---|---|---|
| **8** | 8.0 Spike | Uji model/mesin di perangkat (lagu Anda; **ID, EN, JP, KR dievaluasi terpisah**) **[Diamandemen terbatas 2026-11-15, K1/K2: benchmark Spike teknis dengan audio uji yang layak; dataset pribadi tidak diwajibkan; pengujian akhir dengan lagu pengguna (JP/KR prioritas) setelah aplikasi siap diuji — `DECISIONS.md` §2F-1]** | – (cabang) | Hasil spike → putuskan runtime/tier/16 KB **[Protokol benchmark P-19 DISETUJUI: `DECISIONS.md` §2H-D / `PHASE8_AI_LYRICS_DESIGN.md` §11A.]** |
| | 8.1 Data lirik | `origin`, kolom aditif, `ai_jobs`, parser/serializer kata, aturan tulis, `MigrationTestHelper` | **v2** | `1.json`; uji unit migrasi + aturan |
| | 8.2 Editor + karaoke | Editor manual, panel karaoke, ekspor LRC (berguna tanpa AI) | – | |
| | 8.3 ModelManager + setelan | impor model via SAF (D-P8-1 = A; tanpa unduh/INTERNET), hapus model (lirik aman) | – | D-P8-1 disetujui |
| | 8.4 Mesin + pipeline + job | transkripsi, jadwal, notifikasi | – | Spike lulus |
| | 8.5 QA | regresi playback/BT/widget, ZIP | – | |
| **9.0** | 9.0a Izin + kunci kanonik + MediaStore reader + merge ID | | **v3** | `1.json` |
| | 9.0b Folder Rules + `.nomedia` + pengecualian | | v3 | |
| | 9.0c Lirik `.lrc` (opsi A/B/C) + ContentObserver/rescan | | – | |
| | 9.0d UI status/Storage Management + uji skenario G | | – | uji perangkat berbagai API |
| **9** | 9.1 Library Video (data+UI, thumbnail, progres) | | **v4** | D-R4 **= B (revisi: Search global ikut video; wajib mengecualikan Vault/Folder Rules)** |
| | 9.2 Spike surface/PiP/mini player | prototipe terpisah | – | Gerbang V-2 |
| | 9.3 Player terpadu: antrean video homogen, fullscreen, PiP, Audio Only, kecepatan | | – (posisi putar = kolom `lastPositionMs` pada `videos`, v4; D-R17; antrean video **tidak dipulihkan**, D-R22) | D-R3, D-R22 |
| | 9.4 Subtitle eksternal+gaya+penundaan | | proyeksi: tabel `subtitles` (data subtitle; terpisah dari preferensi, D-R21/D-R30); preferensi/offset per video di Room berdasarkan identitas media, ikut Backup (D-R31); gaya global di DataStore (D-R30); relasi subtitle–video tanpa FK ke `videos` (D-R29); nama/kolom/nomor belum ditetapkan | D-R21, D-R29–D-R32 |
| | 9.5 AI subtitle + editor + ekspor SRT/VTT | | – | memakai 8.3/8.4 |
| | 9.6 QA | | | |
| **10** | 10.1 Theme Studio + Wallpaper | `ThemeState`, Photo Picker, penyesuaian gambar, per-halaman, manajemen tema | – (**DataStore**, D-R16; tanpa tabel/migrasi Room) | D-R11, D-R16 |
| | 10.2 Seek presisi + gesture + bookmark/chapter | | proyeksi: tabel `video_bookmarks` (nomor belum ditetapkan); mengacu identitas media, bukan FK `videos.id` (D-R29); setelan seek/gesture di DataStore/`app_settings` | D-R29 |
| | 10.3 Smart Volume (ReplayGain) | sentuh builder ExoPlayer | – (belum ada bukti perubahan schema; D-R8 hanya ReplayGain bertag) | D-R8 |
| | 10.4 Visualizer | AudioProcessor | – | D-R7 |
| | 10.5 Aturan backup manifest + Private Vault | status tersembunyi, PIN/biometrik | proyeksi: tabel data pengguna terpisah (D-R18) berkunci identitas media (D-R29); kandidat dipindah disembunyikan sementara + tampilan verifikasi/relink (D-R25); nama/kolom/nomor belum ditetapkan | D-R6, D-R10, D-R18, D-R23–D-R25, D-R29 |
| | 10.6 Backup & Restore | format ber-versi, kunci kanonik; override tag ikut (D-R19); item pending (D-R20) | proyeksi: penyimpanan Pending Restore (perilaku diputuskan: ikut Backup, layar pengelolaan, tanpa hapus otomatis, retry; bentuk teknis konkret belum ditetapkan, D-R26–D-R28; pending Vault dikecualikan dari Backup default, D-R33) | D-R12, D-R19, D-R20, D-R26–D-R28, D-R31, D-R33 (**D-R12 *semula* termasuk model AI; DIAMANDEMEN 2026-11-15: model AI TIDAK masuk Backup, `DECISIONS.md` §2G; P-6 dimootkan; P-25 disetujui 2026-11-15, `DECISIONS.md` §2I: metadata referensi model boleh disimpan di Backup, bukan file model; status "Model belum terpasang" setelah Restore tanpa model; sisa teknis P-26**) |
| | 10.7 Tag Editor (opsional) | override metadata di tabel pengguna terpisah (D-R9 a, D-R18); ikut Backup (D-R19) | proyeksi: tabel override (nama/kolom/nomor belum ditetapkan) | D-R9, D-R18, D-R19 |
| | 10.8 QA akhir + rilis | APK release + verifikasi | | Kriteria §9 MASTER (spek lanjutan) |
| **Pasca** | Patch protocol | v1.0.x/1.1.x per protokol | | |

**Penomoran Room (disinkronkan 2026-11-14):** hanya v1 (baseline v0.8.1), v2 (Phase 8), v3 (Phase 9.0), v4 (Library Video) yang ditetapkan. Entri "proyeksi" di atas **bukan keputusan**: urutan dan nomor migrasi setelah v4 (termasuk usulan v5–v8 dari audit 2026-11-14) belum disetujui dan ditetapkan saat perubahan schema benar-benar dibuat. Aturan tetap: aditif + uji migrasi.

---

## 7. Keputusan yang dibutuhkan dari Anda

> **STATUS TERKINI (dikoreksi 2026-11-14 22:44): D-R1..D-R15 seluruhnya DISETUJUI pengguna dengan nilai eksplisit; register akurat + konflik: `DECISIONS.md` (sumber kebenaran).** D-R1 = **B sideload APK**; D-R3 = A+; **D-R4 = B** (menggantikan A); D-R5 = A **sementara** (menunggu Spike 9.2); D-R6/7/8 = A; D-R9 = D; D-R10/11 = A; D-R12 = A + **model AI ikut Backup** (bentuk penyimpanan masih terbuka) *[diamandemen 2026-11-15: model AI TIDAK ikut Backup — `DECISIONS.md` §2G]*; D-R13/14 = A; D-R15.1–15.3 disetujui; D-R2 = Infinix X6815D, Android 13, RAM fisik 8 GB, microSD 128 GB, satu perangkat, pribadi, **minSdk 26**. Keputusan lanjutan D-R16–D-R22: `DECISIONS.md` §2A/§2B. Teks di bawah adalah daftar pertanyaan asli (riwayat); rekomendasi di dalamnya BUKAN status.

Baru (R): **D-R1** saluran distribusi (Play Store vs sideload/APK) — memengaruhi izin media, FGS, 16 KB, INTERNET · **D-R2** perangkat & versi Android yang Anda miliki untuk uji (minimal 1 perangkat modern API 34/35; adakah API 26–29? RAM berapa?) · **D-R3** antrean homogen (rekomendasi) vs campuran · **D-R4** cakupan video iterasi awal (rekomendasi: Library Video terpisah; tanpa Search/Home/Statistik/Playlist/Widget video; notifikasi+lock screen ya) · **D-R5** surface video: render subtitle sendiri (rekomendasi) vs `media3-ui` · **D-R6** `allowBackup`: nonaktifkan / aturan ekstraksi (rekomendasi: aturan eksplisit yang mengecualikan model & DB sensitif) · **D-R7** Visualizer lewat AudioProcessor tanpa `RECORD_AUDIO` · **D-R8** cakupan Smart Volume (ReplayGain saja vs + analisis loudness) · **D-R9** Tag Editor: dikerjakan? format? atau alternatif override-di-database · **D-R10** semantik Vault (hide saja, tidak mengenkripsi; PIN dalam backup?) · **D-R11** satu salinan wallpaper ter-resize di penyimpanan privat; wallpaper tidak ikut backup · **D-R12** isi backup (termasuk Folder Rules, tema; enkripsi backup?) · **D-R13** bahasa UI (Indonesia/Inggris/keduanya) & aksesibilitas · **D-R14** terjemahan subtitle: keluar lingkup awal? · **D-R15** setujui amandemen P8-1 (`ai_jobs`), P8-3, P8-5.
**Pembaruan 2026-11-14:** D-P8-1..6 **DISETUJUI** (A: impor SAF tanpa INTERNET; Spike 8.0 dengan 4 bahasa ID/EN/JP/KR; tier base+small; WorkManager+native bersyarat; lirik lama→FILE; `1.json` asli wajib). Rincian: `PHASE8_AI_LYRICS_DESIGN.md` §13. D-R1..D-R15 **disetujui** (register akurat: `DECISIONS.md`, dikoreksi 22:44). **Masih terbuka:** `1.json` asli (menunggu pengguna) dan butir teknis di `DECISIONS.md` §5. Persetujuan desain bukan persetujuan implementasi.

**Pembaruan Pra-Spike 2026-11-15:** keputusan K1–K6 dicatat di `DECISIONS.md` §2E (dataset pribadi ditunda; Spike 8.0 = benchmark teknis; perangkat X6815D/Dimensity 920/`arm64-v8a`; 16 KB statis + runtime terpisah; whisper.cpp utama, sherpa-onnx pembanding; WorkManager untuk `ai_jobs`; impor model via SAF + SHA-256). **K1/K2 mengamendemen D-P8-2 secara terbatas (`DECISIONS.md` §2F-1; bukan pembatalan Spike 8.0);** baris tabel §6 "8.0 Spike" diberi penanda amendemen dan teks aslinya dipertahankan. K5 = persetujuan desain/kandidat, bukan izin menambah dependency/konfigurasi (§2F-4). `1.json` dikonfirmasi sebagai schema v1 (§2F-5). K-AA/P-24 disetujui: model AI tidak masuk Android Auto Backup maupun Backup Localify; lirik/timestamp/metadata tetap dicadangkan (§2G). Urutan dan cakupan Phase 8 → 9.0 → 9 → 10 tidak berubah.

**Pembaruan P-19 2026-11-15 (`DECISIONS.md` §2H-D; `PHASE8_AI_LYRICS_DESIGN.md` §11A) — DISETUJUI (A1–A9):** protokol benchmark Spike 8.0 disetujui: audio uji sintetis + Common Voice/FLEURS (ucapan) + PJS (nyanyian JP); **CSD ditunda** sampai lisensi primer terverifikasi; rekaman pribadi tidak wajib (lagu pribadi = pengujian akhir, JP/KR prioritas); ≥3 ulangan per skenario, semua hasil dicatat; VmHWM, PSS, waktu per tahap, RTF, stabilitas; verifikasi bahasa L1+L2 wajib, L3 opsional tanpa ambang; unit timestamp dilaporkan tanpa klaim kualitas (estimasi karakter ≠ timestamp kata akurat); gerbang G1–G9 dan PASS/CONDITIONAL PASS/FAIL; **RAM/RTF BELUM DINILAI** sampai data awal ada dan batas disetujui pengguna; audio di luar APK/repo/ZIP dengan manifes sumber/lisensi/checksum. **Ucapan tidak membuktikan kemampuan transkripsi nyanyian; nyanyian ID tidak tercakup.** **P-25 (§2I) DISETUJUI:** Backup boleh menyimpan metadata referensi model (ID, versi, format, SHA-256), bukan file model; "Model belum terpasang" setelah Restore tanpa model; lirik/timestamp tetap bisa dibaca/diedit; impor ulang via SAF; K-AA dipertahankan. Detail teknis metadata = P-26 (terbuka). Gerbang 8.0 → 8.4 tidak berubah; Spike belum dimulai; tidak ada dependency/audio/model ditambahkan.

## 8. Fitur yang HARUS dipertahankan & larangan perubahan

Dipertahankan (regresi wajib tiap fase): satu ExoPlayer/MediaSession/MusicService; notifikasi, lock screen, headset, Bluetooth Auto-Play/Auto-Pause (0.8.1); widget; antrean & restorasi playback; crossfade/gapless; equalizer; sleep timer; kecepatan; Smart Shuffle/Local Radio/rekomendasi/statistik; lirik LRC (parser tanpa regresi); playlist/favorit/riwayat (tidak dihapus saat file hilang); pencarian; Library grid/list; tema gelap default & identitas Localify; pengurangan memori/baterai Phase 7; R8/penandatanganan rilis; **tanpa INTERNET kecuali disetujui**; ID lagu lama.
Larangan: tidak membangun ulang Phase 1–7; tidak `fallbackToDestructiveMigration`; tidak `REPLACE` pada songs/albums/artists/playlists/folders; tidak menyimpan media sebagai BLOB; tidak membuat player kedua; tidak menimpa `USER_EDITED` otomatis; tidak menghapus playlist/favorit/riwayat karena file hilang/dikecualikan; tidak `MANAGE_EXTERNAL_STORAGE`; tidak menulis ke file pengguna tanpa konfirmasi eksplisit; tidak mengubah/menghapus file asli tanpa persetujuan; tidak mengerjakan dua perubahan inti pada ExoPlayer builder bersamaan; tidak mengklaim fitur selesai tanpa uji nyata (AI lirik/subtitle/format/decoder).

## 9. Kebutuhan MASTER_SPEC yang belum tercakup roadmap
1. MASTER_SPEC belum memuat Phase 8–10, Universal Scanner, video, Theme Studio, Vault, Backup, protokol patch pasca-fase, dan kriteria penerimaan video/AI/tema → ditambahkan sebagai **ringkasan usulan** (bukan mengubah persyaratan lama).
2. "Audio Normalization jika didukung" (spek asli Phase 5 H) belum ada → dipetakan ke 10.3.
3. Phase 6 "Enhancement/Widget" sudah selesai; tidak ada gap.
4. Gap spek baru: lihat akhir §4 (daftar "belum punya spek memadai").
5. Kriteria selesai (§9 instruksi): "Visualizer, gesture, backup… diuji", "Data bertahan setelah restart" — butuh matriks uji per fitur (akan ditulis di `TEST_PLAN.md` per fase saat dimulai, bukan sekarang).

## 10. Risiko utama (peringkat)
1. Transisi surface video mini↔penuh↔PiP (V-2) · 2. Akurasi/RAM/suhu AI di ponsel nyata + keselarasan 16 KB (P8-6) · 3. Tag Editor merusak file pengguna (F) · 4. Kebocoran/ketidakstabilan ID untuk backup & Vault (K2, K3) · 5. Regresi playback karena builder ExoPlayer disentuh berulang (K6) · 6. Akses video parsial Android 14+ & perilaku API 26–29 (S-1, S-3) · 7. Pemrosesan AI video panjang & batas FGS (P8-2, V-11) · 8. Kebijakan Play untuk izin media (S-2) · 9. Terlalu banyak migrasi berantai tanpa `1.json` (K5) · 10. Scanner `@Upsert` menimpa data pengguna (`DECISIONS.md` R-2).

**Pembaruan P-21 2026-11-15 (`DECISIONS.md` §2J):** kandidat model Spike 8.0 disetujui sebagai kandidat (bukan final): Whisper base q5_1 (H1) dan small q5_1 (S1) via whisper.cpp; sherpa-onnx Whisper-ONNX = pembanding opsional; SenseVoice dikeluarkan; Dolphin-small ditunda; verifikasi byte/SHA-256/lisensi artefak/sumber unduhan saat Spike diizinkan. Tabel: `PHASE8_AI_LYRICS_DESIGN.md` §2.2A. Tidak ada model/audio diunduh; Spike 8.0 belum dimulai.
