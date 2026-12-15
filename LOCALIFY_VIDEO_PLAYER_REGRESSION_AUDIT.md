# LOCALIFY — Audit Regresi Optimasi Video Player

Dibuat 2026-11-19. Audit **hanya-baca**: tidak ada source, dependency, permission, atau branch yang diubah, tidak ada commit. Satu-satunya berkas yang ditulis adalah laporan ini dan pembaruan `LOCALIFY_ACTIVE_TASK_HANDOVER.md`.

## 1. Kondisi source dan commit yang diaudit
- Cabang `mx-player-adaptation`, HEAD `d2398f4`. `git status`: bersih (hanya `app/.cxx/` tak terlacak, artefak build).
- Commit optimasi Video Player (urut): `14812f2` (decoder HW/SW, `canSeek`, `CLOSEST_SYNC`), `b10a57c` (`MfraSeekingExtractor`), `b2b9c5e` (buffer AudioTrack 1x, pratinjau dikembalikan), `c22ba77` (koreksi SeekMap edit list + `SeekPolicy`/`SkipMath`/`SeekHints`).
- Commit sesudahnya yang menyentuh Video: `d2398f4` (geser seek langsung 5 dtk, pratinjau bilah, HUD adaptif, menu jendela, alpha window, perbaikan bilah dan visualizer). Commit non-video sebelumnya (`abf441a` Sampah, `87a0919` ganti nama, `4ef74c1` subtitle kedua) tidak menyentuh `playback/` inti selain yang tercantum.
- Diff `c22ba77..HEAD` pada jalur inti (`playback/`, `domain/video/` selain `HudItems.kt`): **tidak ada**. Perubahan hanya UI (`feature/video`, `core/window`), `VisualizerLayout.kt`, dan `navigation/LocalifyApp.kt`. Jadi `MusicService`, `FadingPlayer`, `MfraSeekingExtractor`, `MfraIndex`, `ShiftedSeekMap`, `SeekPolicy`, `ExternalAudioMediaSourceFactory`, `PlayerManager` identik dengan saat optimasi di-commit.
- Dependency: Media3 tetap 1.4.1 (`app/build.gradle.kts`). Manifest tanpa `INTERNET`; satu-satunya perubahan manifest sejak sebelum optimasi adalah `MANAGE_EXTERNAL_STORAGE` (permintaan pemilik untuk akses penyimpanan).

## 2 & 3. Daftar optimasi dan statusnya
| # | Optimasi | Lokasi | Status | Dasar |
|---|---|---|---|---|
| O1 | Dekoder HW default, SW opsional (daftar kodek disaring per mime, tanpa jatuh diam-diam ke HW; muat ulang renderer saat berganti) | `MusicService.buildVideoRenderers`, `VideoDecoderChoice`, `VideoDecoderPrefs`, `PlayerManager.reloadCurrentWithNewDecoders` | WORKING | kode terpasang; tes JVM; log HP menunjukkan hanya `c2.mtk.*` (HW) pada bufer log saat ini. SW tidak diuji ulang pada build terbaru |
| O2 | `canSeek` (tombol/gestur seek, A-B, ketuk dua kali dinonaktifkan untuk berkas tanpa indeks) | `SeekAvailability`, `PlayerManager.refresh`, UI | WORKING | kode + tes |
| O3 | `SeekPolicy`: memutar = `CLOSEST_SYNC`, titik A = `EXACT`, dijeda mengikuti pengaturan | `FadingPlayer.beforeSeek`, `MusicService`, `SeekPolicy` | WORKING | terpasang di jalur satu-satunya seek video (`FadingPlayer.seekTo`); 11 tes |
| O4 | Peta seek `mfra` + durasi tepat untuk fMP4 tanpa `sidx` | `MfraSeekingExtractor.mfraSeekMap`, `MfraIndex` | WORKING | log HP: "peta seek dari mfra: 91 titik, durasi 288066 ms" |
| O5 | Koreksi SeekMap edit list dua entri (`ShiftedSeekMap`) | `MfraSeekingExtractor.shiftedForEditList`, `MfraIndex.editShiftUs` | WORKING | log HP: "peta seek sidx digeser 87000 us" muncul 129 kali pada bufer log; tes JVM (8 + 7); audit akhir sebelumnya menutup overflow dan boundary awal |
| O6 | Buffer AudioTrack 1x (hilangkan delay suara ~200 ms) | `MusicService.buildAudioSink` | WORKING (kode) / NOT VERIFIED (ukur ulang) | terpasang dan tak berubah; tidak diukur ulang audit ini |
| O7 | Kecepatan lewat `PlaybackParams` AudioTrack | `setEnableAudioTrackPlaybackParams(true)` | WORKING (kode) / NOT VERIFIED (ukur ulang) | tak berubah |
| O8 | Ketuk dua kali memakai posisi langsung dan menumpuk dalam 700 ms | `SkipMath`, `VideoFullscreenControls` | WORKING | kode + tes |
| O9 | Optimasi pratinjau seek (throttle/cache per keyframe, `14812f2`) | `VideoFrameLoader`, `rememberPreviewFrame` | **DEGRADED** (sengaja) | dikembalikan atas permintaan pemilik di `b2b9c5e`; kini `OPTION_CLOSEST` + cache per detik: akurat tetapi lebih mahal (lihat P2-2) |
| O10 | Bilah menahan posisi tujuan setelah dilepas (baru) | `VideoSeekBar` | WORKING | diverifikasi pemilik di HP |
| O11 | Geser seek langsung 5 dtk (baru) | `VideoGestures` | WORKING, tanpa pembatasan (P2-1) | diverifikasi pemilik di HP |
| O12 | Satu ExoPlayer, `MusicService`, `MediaSession`, pipeline audio bersama | `MusicService` | WORKING | tak berubah sejak sebelum optimasi |

## 4. Pemeriksaan regresi sesudah commit optimasi
- **Jalur seek yang mungkin melewati koreksi/kebijakan:** seluruh seek video dari UI bermuara ke `PlayerManager.seekTo → MediaController → FadingPlayer.seekTo(positionMs)` yang memanggil `beforeSeek`. Jalur lain (`seekToNext`, `seekToDefaultPosition`, seek lintas item) memang tidak lewat `beforeSeek`, tetapi itu bukan seek dalam item. Tidak ditemukan jalur video yang melewati koreksi.
- **Koreksi SeekMap aktif:** satu-satunya pabrik sumber video (`ExternalAudioMediaSourceFactory.videoDelegate`) memakai `MfraExtractorsFactory`; item non-video memakai pabrik bawaan. Tidak berubah sejak `c22ba77`.
- **Perubahan UI yang memanggil seek lebih sering:** ya, satu: geser seek langsung (O11) memanggil `seekTo` tiap melewati kelipatan 5 dtk tanpa penyatuan (P2-1). Selain itu `VideoSeekBar` hanya seek saat jari dilepas.
- **Optimasi ada tetapi tak dipakai:** tidak ditemukan.
- **Decoder/buffer diinisialisasi ulang tak perlu:** `reloadCurrentWithNewDecoders` hanya dipanggil saat pengguna mengganti dekoder. Tidak ada perubahan UI yang memicu re-prepare.
- **Perbedaan HW vs SW:** logika seek identik (`SeekPolicy` tidak peduli dekoder); pembeda hanya daftar kodek. Pengujian SW pada build terbaru: NOT VERIFIED.
- **Perubahan HUD tidak menyentuh pemutar:** `FullscreenControls` tidak lagi `return` saat HUD tersembunyi (agar animasi keluar jalan), sehingga timer baterai (30 dtk) dan jam (15 dtk) tetap berjalan selagi HUD tersembunyi di layar penuh (P3). Tidak memengaruhi playback.

## 5. Hasil pengujian dan benchmark
- Tes JVM seluruh proyek: **884 lulus, 0 gagal** (termasuk `MfraIndexTest`, `MfraIndexEditShiftTest`, `ShiftedSeekMapTest`, `SeekPolicyTest`, `VideoDecoderChoiceTest`, `SeekAvailabilityTest`, `HudItemsTest`, `VisualizerRedesignTest`).
- Debug build berhasil. Source tidak berubah (`git status` bersih).
- Bukti dari HP (bufer logcat build yang sedang terpasang, hasil pemakaian pemilik; **bukan benchmark baru**): koreksi SeekMap dan peta mfra aktif; keputusan dekoder hanya `c2.mtk.avc/hevc` (HW); tidak ada `FATAL EXCEPTION`. Satu `ExoPlaybackException` pada sesi yang sama berasal dari item antrean usang (`FileNotFoundException: content://media/external/video/media/…`, berkas sudah tidak ada); `MusicService.onPlayerError` melompat ke berikutnya. Bukan regresi optimasi.
- **Tidak dilakukan:** benchmark latensi frame pertama, sinkron A/V, CPU/baterai/RAM, dan pengujian SW baru. Alasan: audit melarang perubahan source (instrumen sementara butuh mengubah source), dan tidak ada pemakaian pemutaran terkontrol. Angka latensi di `LOCALIFY_ACTIVE_TASK_HANDOVER.md` §5 adalah hasil sesi sebelumnya (HW 464 → 76 ms maju, skip 148 → 0) dan **belum diulang** pada HEAD ini.
- Catatan: pengujian JVM tidak mencakup kode yang bergantung Android (`FadingPlayer`, ekstraktor, UI); keandalan jalur itu bertumpu pada pemeriksaan kode dan pemakaian perangkat.

## 6. Temuan
**P0: tidak ditemukan.**
**P1: tidak ditemukan** regresi terbukti pada seek, dekoder, sinkron, atau lifecycle.

### P2
**P2-1 — Geser seek langsung tanpa penyatuan seek** (indikasi kuat dari kode, belum diukur).
- Lokasi: `VideoGestures.kt:308` (`liveSeek(...)` tiap kelipatan 5 dtk).
- Penyebab: setiap lompatan memanggil seek tersendiri (flush dekoder + AudioTrack). Geseran cepat pada video pendek melewati banyak kelipatan dalam hitungan ratus ms. Saat video dijeda dan "Seek presisi" hidup, tiap lompatan ≤ 30 dtk memakai `EXACT` (dekode dari keyframe).
- Dampak: potensi patah/jank dan beban dekoder saat menggeser cepat; manfaat `CLOSEST_SYNC` hilang pada kondisi dijeda.
- Terdampak: A-B (lompat lewat B memicu loop), audio (AudioTrack dibuat ulang tiap seek).
- Rekomendasi: gabungkan seek beruntun (hanya yang terbaru, mis. ≥ 120 ms antar-seek) dan paksa `CLOSEST_SYNC` untuk lompatan langsung selama menggeser.

**P2-2 — Pratinjau bilah memakai `OPTION_CLOSEST` dan mulai mengambil frame saat ketukan singkat** (indikasi kuat).
- Lokasi: `VideoFrameLoader.kt:34`, `VideoSeekBar.kt:118` (`rememberPreviewFrame(..., dragging != null, ...)`, bukan `previewReady`).
- Penyebab: tiap `getScaledFrameAtTime` membuat dekoder di proses mediaserver (terukur di sesi sebelumnya); `OPTION_CLOSEST` mendekode dari keyframe sehingga lebih mahal. Pengambilan dimulai pada sentuhan apa pun walau gelembung baru tampil setelah 180 ms, jadi ketukan singkat tetap membayar satu dekode. Bufer log HP memuat ratusan pembuatan dekoder (`c2.mtk.*`) gabungan playback, thumbnail pustaka, dan pratinjau; porsi pratinjau tidak dipisahkan.
- Dampak: beban CPU/dekoder saat menggeser bilah; potensi persaingan dengan dekoder playback pada perangkat berinstans dekoder HW terbatas; pratinjau bisa tertinggal pada 4K/HEVC.
- Rekomendasi: aktifkan pengambil hanya bila `previewReady`; ukur biaya per pengambilan; pertimbangkan frame per keyframe (A6 roadmap) bila terukur mengganggu.

**P2-3 — Subtitle bertabrakan dengan HUD baru** (terbukti: tangkapan layar pemilik).
- Lokasi: `VideoPlayerHost.kt:224` (`liftDp = ... 112`).
- Penyebab: konstanta 112 dp dihitung untuk HUD lama; blok bawah HUD baru (grafik + bilah + baris tombol 60 dp) lebih tinggi.
- Dampak: subtitle tertutup tombol prev/putar/next saat HUD tampil. Bukan optimasi pemutar, tetapi regresi pemakaian.
- Rekomendasi: ukur tinggi blok bawah HUD (sudah ada `hudBottomPx`) dan teruskan sebagai `liftDp`.

### P3
- **P3-1** `shiftedForEditList` membuka DataSource dan membaca `moov` tiap pembuatan periode (tiap pemutaran/prepare ulang, termasuk ganti dekoder) di thread pemuat; tanpa cache per URI. Biaya kecil untuk berkas lokal; indikasi kuat (log menunjukkan pemanggilan berulang dalam satu sesi).
- **P3-2** Komentar/dokumentasi kode masih menyebut "EKSPERIMEN" (`MfraSeekingExtractor.kt:53`, `ShiftedSeekMap.kt:8`, `MfraIndex.kt:169`) walau sudah di-commit permanen.
- **P3-3** `SeekHints` bersifat satu-kali: bila seek bertanda `AB_LOOP` tidak sampai ke `FadingPlayer.seekTo(positionMs)`, petunjuk bocor ke seek berikutnya (satu seek `EXACT` tak perlu). Dugaan; tidak ditemukan jalur yang memicunya.
- **P3-4** `seekStartPos = s.positionMs` (`VideoGestures.kt:301`) memakai state yang hanya berganti tiap 500 ms; acuan geser bisa tertinggal ≤ 500 ms, sementara ketuk dua kali sudah memakai posisi langsung. Indikasi kuat; dampak kecil.
- **P3-5** Timer baterai/jam tetap berjalan selagi HUD tersembunyi (lihat §4).
- **P3-6** `UiPrefs.init` membaca `SharedPreferences` di main thread pada komposisi pertama (file kecil); dan transparansi window (`windowContainer`) berlaku untuk **semua** `ImmersiveAlertDialog` di aplikasi, bukan hanya video; pada tema terang dengan alpha < 100% konten diputihkan.
- **P3-7** Berkas dokumen usang: `LOCALIFY_ACTIVE_TASK_HANDOVER.md` §1 (HEAD/"belum di-commit") dan `LOCALIFY_VIDEO_OPTIMIZATION_ROADMAP.md` A1/A2 ("belum commit") sudah tidak sesuai. Handover diperbarui pada audit ini; roadmap tidak diubah.
- **P3-8** (diamati, tidak terkait optimasi) item antrean usang memicu "Source error" lalu dilewati; sumbernya video yang sudah dihapus/diganti nama.

## 7. Risiko yang belum bisa diuji
- Latensi frame pertama, skip dekoder, sinkron A/V, drop frame pada HEAD terbaru (tidak diukur ulang).
- SW setelah pelindung `media_rate` dan perubahan UI terbaru.
- H.264 fMP4+sidx dua entri; mfra dengan dua entri (tidak ada sampel); berkas beraudio tertanam yang panjang.
- Lifecycle: rotasi, PiP, latar/depan, transisi Music ↔ Video setelah `d2398f4`; video panjang/4K; baterai/CPU/RAM.
- Perilaku nyata P2-1 dan P2-2 (hanya dari analisis kode).

## 8. Rekomendasi prioritas (menunggu persetujuan; tidak ada yang dikerjakan)
1. P2-3: sesuaikan lift subtitle dengan tinggi HUD (perbaikan kecil, risiko rendah).
2. P2-2: aktifkan pengambil pratinjau hanya bila `previewReady`, lalu ukur biaya `OPTION_CLOSEST`.
3. P2-1: penyatuan seek untuk geser seek langsung + paksa `CLOSEST_SYNC`; ukur dengan benchmark yang sama seperti sebelumnya.
4. Jalankan ulang matriks ukur baku (HW dan SW; DLBunny, YTDown, Ai♡Scream) pada HEAD ini untuk memastikan angka sebelumnya masih berlaku.
5. P3: cache `editShiftUs` per URI, rapikan komentar "EKSPERIMEN", perbarui roadmap.

## 9. Konfirmasi fondasi
**Fondasi Video Player masih stabil menurut bukti yang ada:** jalur inti (`MusicService`, `FadingPlayer`, ekstraktor, `SeekPolicy`, dekoder, audio sink) tidak berubah sejak commit optimasi; koreksi SeekMap dan peta mfra terbukti aktif di perangkat lewat log; 884 tes lulus dan debug build berhasil. Batasan: audit ini tidak mengulang pengukuran di perangkat, jadi klaim "tidak ada regresi performa" dibatasi pada pemeriksaan kode dan log, bukan benchmark.
