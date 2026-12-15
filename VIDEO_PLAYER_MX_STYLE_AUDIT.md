# VIDEO_PLAYER_MX_STYLE_AUDIT — Audit dan roadmap adaptasi MX Player + Global Immersive Fullscreen

Status dokumen: AUDIT DAN PERENCANAAN. Tidak ada source, konfigurasi, atau file lain yang diubah untuk membuatnya. Tidak ada roadmap atau fase yang dianggap disetujui. Semua klaim tentang Localify berasal dari pembacaan source di worktree ini; klaim yang belum saya verifikasi di source ditandai **[belum diverifikasi]**. Tidak ada pengujian perangkat baru untuk dokumen ini.

---

## 0. Baseline source

| Item | Nilai |
|---|---|
| Versi | `versionName 0.10.0`, `versionCode 13` (`app/build.gradle.kts`) |
| Cabang | `player-continuity-audit` (turunan `phase9`) |
| Commit | `8709c00` (fix PiP). Rantai: `28824da` orientasi, `bad92a6`, `3c542a8` transisi, `497ac06` audit P1-P3, `8709c00` crash PiP |
| Worktree | bersih (hanya `app/.cxx` tidak dilacak); dokumen ini berstatus belum dilacak |
| Belum digabung | `phase9` / `current_project` belum menerima cabang ini; tidak ada push |
| SDK | `minSdk 26`, `targetSdk 35` (edge-to-edge dipaksa sistem di Android 15) |
| Permission | sengaja TANPA `INTERNET` (manifest) |

Status fitur terbaru (dari CHANGELOG, TEST_PLAN, HANDOVER dan log perangkat):
- **Teruji di HP:** aturan orientasi dasar, pewarisan lanskap, transisi Music→Video halus (dinyatakan "mulus" oleh pengguna), PiP tanpa crash dan tanpa perubahan orientasi (log kedua, 2 kali masuk dan kembali).
- **Diimplementasi, belum diuji perangkat:** perbaikan audit P1-P3 bagian Tutup video, jendela mini tanpa penundaan, pemblokir sentuhan transisi, Activity dibuat ulang saat Fullscreen aktif (`TEST_PLAN.md` G9-G12), layar besar/lipat.
- **PENDING lama (bukan lingkup dokumen ini):** uji dengar dan loopback Equalizer; uji manual Visualizer E1-E13; pengukuran performa mode hemat.
- **PiP di Phase 9.3 tercatat "belum teruji" sebelum sesi ini**; crash `ListItem` ditemukan dan diperbaiki lewat log perangkat.

---

## 1. Inventarisasi fitur MX Player

Sumber: halaman fitur resmi MX Player (situs fitur lama), catatan rilis APKMirror, dan ringkasan pihak ketiga. Sebagian sumber lama; versi baru dapat berbeda. Fitur dibedakan: **[V]** terverifikasi di sumber, **[L]** hanya dari sumber lama/pihak ketiga, **[?]** tidak terkonfirmasi.

**A. Gesture dan kontrol**
- Geser tegak kiri = kecerahan, kanan = volume **[V]**; geser mendatar = seek **[V]**; ketuk dua kali = putar/jeda **[V]**; cubit = zoom dan geser **[V]**.
- Kecepatan: geser dua jari naik/turun, atau menu Play > Speed **[V]**.
- Boost volume sampai 200% **[V]**.
- Penyesuaian gesture: kecepatan seek dan gesture mana yang aktif **[L]**.
- Kunci layar (lock) **[V]** dan Kids Lock (blok panggilan/aplikasi, buka dengan menyentuh empat sudut) **[V]**. Kunci layar dengan ketuk panjang untuk memilih target kunci **[V]**.

**B. Subtitle**
- Format: SSA/ASS (gaya penuh), SRT, MicroDVD, VobSub (.sub/.idx), SubViewer2, MPL2, TMPlayer, Teletext, PJS, WebVTT, SAMI; DVD/DVB; PGS eksternal (.sup) sejak 1.9.22 **[V]**.
- Banyak subtitle sekaligus dan pencarian subtitle online **[V]**.
- Gestur subtitle: geser untuk pindah antar-baris, seret untuk memindahkan posisi, cubit untuk ukuran teks **[V]**.
- Delay/sinkron, ukuran, warna, font, posisi **[V]**.

**C. Tampilan**: Fit/Stretch/Crop/100%/zoom, rasio aspek, rotasi layar, fullscreen, deinterlace (SW saja) **[V]**.

**D. Engine**: HW, HW+, SW dan bisa ganti saat memutar **[V]**; HW+ adalah kerangka milik MX (mulai 1.9.20) **[V]**; audio multi-track dan ganti saat jalan **[V]**; kecepatan di HW memerlukan Android 6+ **[V]**; codec tambahan lewat paket codec terpisah **[L]**.

**E. Lanjutan**: resume per video **[V]**, A-B repeat **[V]**, putar latar (ketuk panjang tombol putar) **[V]**, PiP **[L]** (halaman lama tidak menyebut; rilis baru menyediakan), playlist/shuffle/loop **[V]**, preview seek **[V]**, kelola file/pencarian/penyaring folder/tema **[V]**, joystick/mouse/keyboard **[V]**.

Catatan penting: MX Player adalah produk dengan engine dan decoder milik sendiri (HW+, SW, paket codec). Localify memakai satu `ExoPlayer` (Media3) di `MusicService`; pembandingan harus menghormati batas itu.

---

## 2. Audit source Localify terbaru (video dan sekitarnya)

Berkas utama (`app/src/main/java/com/localify/app/feature/video/` dan terkait):

| Komponen | Berkas | Fungsi |
|---|---|---|
| Host pemutar | `VideoPlayerHost.kt` (312 baris) | satu `TextureView`, tiga rect (kotak sampul, layar penuh, jendela mini) + PiP; satu-satunya penerap orientasi; transisi (`pendingFull`, `settled`, pemblokir sentuhan) |
| State bersama | `VideoPlayerViewModel.kt` (`object VideoUi`) | `fullscreen`, `inlineBounds`, `orientationMode`, `inheritLandscape`, `nowPlayingOpen`, `hudVisible`, `videoPlaying`, `openNowPlaying` |
| Layar penuh | `VideoFullscreenControls.kt` | header (judul, baterai, jam, HW/SW perkiraan), baris alat, seek, kontrol bawah, semua dialog |
| Gesture | `VideoGestures.kt` | `Modifier.videoGestures(...)`, umpan balik, `ScaleButton`, `outsideVideo` |
| Seek bar | `VideoSeekBar.kt` | grafik "sering diulang", pratinjau adegan |
| Subtitle | `SubtitleUi.kt`, `SubtitleViewModel.kt`, `domain/video/SubtitleCues.kt` | dialog, impor `.srt/.vtt`, trek tertanam, offset, gaya global |
| Skala | `VideoScaleDialog.kt`, `domain/video/VideoScale.kt` | Pas, Rentangkan, Potong, 100%, Kostum + rasio; zoom 25-500% |
| Bookmark | `BookmarkUi.kt`, `BookmarkViewModel.kt`, `ChapterReader.kt` | bookmark dan bab |
| Library | `VideoBrowser.kt`, `VideoLibraryContent.kt`, `VideoLibraryViewModel.kt`, `VideoEntries.kt` | tampilan large/medium/small/list/details, urutan, folder |
| Aturan | `domain/video/VideoPlaybackRules.kt` (`VideoResume`), `VideoSeekSettings.kt`, `VideoPlayability.kt` | resume, lompatan ketuk dua kali (5/10/15/30), seek presisi, peringatan codec |
| Orientasi | `domain/playback/OrientationPolicy.kt`, `PlayerViewTransition.kt` | aturan murni + tes JVM |
| Activity | `MainActivity.kt` | PiP, `setVideoImmersive`, `setVideoOrientation`, kecerahan jendela |
| Engine | `playback/MusicService.kt` | satu `ExoPlayer` + `DefaultRenderersFactory` kustom (sink audio dengan bass digital, surround virtual, tap spektrum) |

Fakta penting:
- **Satu ExoPlayer** untuk musik dan video; video memakai `TextureView` yang dipasang ke player yang sama. Tidak ada instance kedua kecuali pratinjau Home (`VideoPreviewLoop`, ditunda saat video utama memutar).
- **Decoder:** `DefaultRenderersFactory` bawaan Media3; tidak ada ekstensi FFmpeg. Label "HW/SW" di header hanya perkiraan dari `MediaCodecList` (bukan pilihan pengguna). Tidak ada saklar HW/SW.
- **Subtitle:** impor hanya `.srt` dan `.vtt` (parser sendiri); trek teks tertanam dibaca lewat `textTracks` Media3; subtitle dari lirik lagu; offset hanya untuk impor dan lirik; gaya (ukuran, warna, latar, jarak bawah) global.
- **Audio:** pilihan trek audio (aktif bila lebih dari satu), mode "audio saja" (tombol headphone).
- **Kecepatan:** 6 pilihan `0.5, 0.75, 1, 1.25, 1.5, 2`. Persistensi kecepatan **[belum diverifikasi]**.
- **Resume:** `VideoResume.startPosition` dipakai saat membangun antrean (`LocalVideoRepository`).
- **A-B repeat:** tidak ada (hanya Ulangi satu/semua).
- **PiP:** ada (`armVideoPip`, masuk otomatis Android 12+, manual lewat tombol), diperbaiki crash pada sesi ini.
- **Manajemen file di Library** (hapus, ganti nama, bagikan): tidak ditemukan di berkas Library **[belum diverifikasi penuh]**.

### 2.1 Inventarisasi gesture Localify (sistem eksisting)

Semua ada di `Modifier.videoGestures`, dipakai di `FullscreenControls` (layar penuh) dan `InlineLayer` (kotak di Sedang Diputar). Tidak ada halaman pengaturan gesture; satu-satunya yang bisa diatur: lompatan ketuk dua kali (5/10/15/30 detik) dan seek presisi.

| Gesture | Area | Perilaku | Parameter |
|---|---|---|---|
| Ketuk | seluruh lapisan | tampil/sembunyi kontrol (layar penuh) | HUD hilang otomatis 3,5 dtk |
| Ketuk dua kali | sepertiga kiri / tengah / sepertiga kanan | mundur / putar-jeda / maju | lompatan dari `skipSeconds` |
| Geser tegak | separuh kiri | kecerahan jendela | `dy / tinggi`, 0,01-1 |
| Geser tegak | separuh kanan | volume `STREAM_MUSIC` | `dy / tinggi * maxVol * 1.2` |
| Geser mendatar | seluruh area (bila `allowSeek`) | seek relatif | 90 detik per lebar layar; terapkan saat angkat jari |
| Cubit dua jari | seluruh area (bila `allowZoom`) | zoom 25-500% dan geser | `VideoScale.MIN_ZOOM/MAX_ZOOM` |
| Geser satu jari saat zoom > 1 | seluruh area | geser gambar | menggantikan gesture lain |
| Geser tegak di area hitam | di luar gambar video | ganti mode layar (turun = keluar layar penuh di fullscreen, naik = layar penuh di kotak) | jarak 48 dp |
| Kunci layar | tombol kiri-bawah | semua gesture mati kecuali ketuk | tombol buka kunci |
| Tombol skala | ketuk / tahan | mode berikutnya / dialog | |
| Seek bar | bilah waktu | geser dengan pratinjau adegan dan grafik ulang | |

Perbandingan ke MX: **sudah ada** (kecerahan, volume, seek, ketuk dua kali, cubit, kunci); **bisa ditingkatkan** (sensitivitas seek, aktif/nonaktif per gesture, ambang slop); **belum ada** (kecepatan dua jari, boost volume >100%, gestur subtitle, penyesuaian gesture, Kids Lock).

Risiko konflik gesture yang teramati dari kode: cubit dua jari mengunci gesture ke mode zoom sampai jari terakhir diangkat (`gesture = 4`); geser dua jari untuk kecepatan akan bertabrakan dengan cubit; zona hitam sudah memakai geser tegak.

---

## 3. Perbandingan MX Player vs Localify dan rekomendasi

Klasifikasi: **A** sudah ada, **B** bisa ditingkatkan dengan sistem Localify, **C** perlu penyesuaian arsitektur, **D** perlu engine/komponen baru, **E** tidak cocok/ditunda.

| # | Fitur MX | Localify sekarang | Kelas | Rekomendasi | Berkas terdampak | Risiko regresi |
|---|---|---|---|---|---|---|
| 1 | Geser kecerahan/volume | ada | A | Pertahankan. Opsional: pengaturan sensitivitas | `VideoGestures.kt` | rendah |
| 2 | Seek geser mendatar | ada, 90 dtk/lebar | B | Pengaturan sensitivitas; pertahankan bawaan | `VideoGestures.kt`, `SettingKeys` | rendah |
| 3 | Ketuk dua kali | ada, 5/10/15/30 | A | Pertahankan | | |
| 4 | Cubit zoom/pan | ada | A | Pertahankan | | |
| 5 | Kunci layar | ada | A | Pertahankan; opsional kunci bertahan antar sesi (tidak disarankan) | | |
| 6 | Penyesuaian gesture (aktif/nonaktif) | tidak ada | B | Tambah satu bagian pengaturan "Gesture video"; kunci baru, bawaan = perilaku sekarang | `VideoGestures.kt`, `SettingsScreen.kt`, `SettingKeys.kt`, repo | sedang (kompatibilitas penyimpanan) |
| 7 | Kecepatan dua jari | tidak ada | C | Hanya bila konflik cubit bisa diatasi; alternatif: slider kecepatan di baris alat | `VideoGestures.kt` | sedang-tinggi |
| 8 | Boost volume 200% | tidak ada | E (ditunda) | `LoudnessEnhancer` menyentuh audio processing/Equalizer yang dilindungi; ajukan terpisah | `playback/*` | tinggi |
| 9 | Kecepatan kontinu 0,25-4x | 6 preset | B | Tambah preset (0,25; 3; 4) dan langkah halus; periksa `PlaybackController.setSpeed` | `VideoFullscreenControls.kt` | rendah (audio pitch, pastikan sink) |
| 10 | Format subtitle | SRT, VTT impor; tertanam via Media3 | B/C | Tambah SSA/ASS dasar (teks tanpa gaya penuh) di `SubtitleCues`; MicroDVD/SAMI opsional | `SubtitleCues.kt`, `SubtitleViewModel.kt` | sedang |
| 11 | VobSub/PGS/DVD | tidak ada | D/E | Tunda; butuh render gambar dan engine | | tinggi |
| 12 | Delay subtitle | ada (±0,1/0,5) untuk impor dan lirik | B | Perluas ke trek tertanam; langkah halus | `SubtitleViewModel.kt` | sedang |
| 13 | Gaya subtitle | ukuran, warna, latar, jarak bawah | B | Tambah font keluarga; posisi tegak sudah ada | `SubtitleUi.kt` | rendah |
| 14 | Gestur subtitle | tidak ada | B/C | Ukuran lewat gesture; pindah baris memakai daftar cue; sehubungan konflik cubit | `VideoGestures.kt` | sedang |
| 15 | Multi-subtitle | tidak ada | C | Tunda | | sedang |
| 16 | Cari subtitle online | tidak ada | E | Memerlukan `INTERNET`; tidak diizinkan | | |
| 17 | Fit/Stretch/Crop/100%/Kostum, rasio | ada | A | Pertahankan | | |
| 18 | Rotasi layar | ada (Otomatis/Lanskap/Potret, awal Potret) | A | Pertahankan | | |
| 19 | Fullscreen vs kotak | ada | A | Pertahankan | | |
| 20 | Immersive Fullscreen | hanya layar penuh video, rusak saat menu/dialog | C | Fondasi global (bagian 5) | `MainActivity.kt`, banyak dialog | tinggi (lintas halaman) |
| 21 | Pilih decoder HW/HW+/SW | tidak ada; label perkiraan saja | D/E | HW+ milik MX, tidak dapat ditiru. Opsi: saklar "paksa software" lewat `MediaCodecSelector` di renderers factory (menyentuh engine) | `MusicService.kt` | tinggi |
| 22 | Codec tambahan (AC3/DTS/MKV) | bergantung MediaCodec Android; ada peringatan `VideoPlayability` | D | Ekstensi decoder FFmpeg = build native, lisensi, ukuran; ajukan terpisah | build, `MusicService.kt` | tinggi |
| 23 | Multi-audio | ada | A | Pertahankan; opsional ingat bahasa pilihan | `VideoFullscreenControls.kt` | rendah |
| 24 | Resume | ada | A | Pertahankan | | |
| 25 | Bookmark/Bab | ada | A | Pertahankan | | |
| 26 | A-B repeat | tidak ada | B/C | Tambah dua penanda dan loop; perlu pemantau posisi di lapisan pemutar tanpa mengubah antrean | `VideoPlayerViewModel.kt`, `VideoFullscreenControls.kt`, `VideoSeekBar.kt` | sedang |
| 27 | PiP | ada | A | Pertahankan; selesaikan uji perangkat | `MainActivity.kt`, `VideoPlayerHost.kt` | sedang |
| 28 | Putar latar | audio-saja via satu pemutar | A | Pertahankan | | |
| 29 | Playlist/riwayat | antrean campur, riwayat | A | Pertahankan | | |
| 30 | Library video, filter folder | ada | A | Pertahankan | `VideoBrowser.kt` | |
| 31 | Kelola file (hapus/ganti nama) | **[belum diverifikasi]** | C | Butuh izin tulis Scoped Storage; tunda | | sedang |
| 32 | Kids Lock | tidak ada | E | Tidak relevan untuk pemutar offline pribadi | | |
| 33 | Streaming jaringan | tidak ada | E | Tanpa `INTERNET` | | |
| 34 | Pintasan keyboard/joystick | tidak ada | E | Rendah manfaat | | |
| 35 | Tambah file audio eksternal ke video (audio track eksternal) | tidak ada | C/D | Pilih berkas audio lokal lewat pemilih dokumen (tanpa permission baru) lalu gabungkan dengan video sebagai trek audio tambahan. Perlu `MergingMediaSource` di jalur media; berdampak ke pipeline pemutaran dan penyimpanan pilihan per video, jadi dirancang dan diajukan terpisah sebelum dikerjakan. | `VideoPlayerViewModel.kt`, `PlaybackController`, `MusicService.kt` (jalur media), `VideoFullscreenControls.kt`, penyimpanan pilihan per video | sedang-tinggi (menyentuh pipeline playback) |

Ketergantungan teknis utama: pengaturan baru memakai tabel `app_settings` yang sudah ada (tidak perlu migrasi DB); pengaruh ke ExoPlayer hanya pada #9, #21, #22.

---

## 4. Audit immersive: masalah menu tiga titik

Fakta di source:
- Satu-satunya pengelola system bar: `MainActivity.setVideoImmersive(on)` — `WindowInsetsControllerCompat.hide(systemBars)` dengan `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, dipanggil dari `DisposableEffect` di `FullscreenControls` (hide saat masuk, show saat keluar). Tidak ada `enableEdgeToEdge()` eksplisit (edge-to-edge bergantung `targetSdk 35`). Tidak ada `windowSoftInputMode`.
- Seluruh jendela sekunder dibuat tanpa informasi immersive: `DropdownMenu` (menu ⋮, kecepatan, trek audio), `AlertDialog` (Subtitle, Bookmark, Skala, Info, picker lagu), `Dialog` (Visualizer sheet, Equalizer dialog). Tiap itu adalah jendela terpisah (Popup/Dialog) yang menerima fokus.

Dugaan penyebab (perlu dikonfirmasi lewat log `WindowManager`/`InsetsPolicy` saat menu dibuka, **belum direproduksi di log**): visibilitas system bar dikendalikan per jendela yang berfokus. Ketika popup atau dialog mengambil fokus, jendela itu tidak membawa status "bar tersembunyi", sehingga navigation bar tampil; setelah ditutup, `hide` pada jendela utama tidak selalu dipanggil ulang, jadi bar bisa tertinggal terlihat. Ini sesuai gejala yang Anda laporkan (menu ⋮ memunculkan navigation bar).

Dampak juga pada halaman lain: Music, Lirik, dan Library tidak punya mode immersive sama sekali (permintaan global).

---

## 5. Rancangan Global Immersive Fullscreen (usulan, belum disetujui)

**Prinsip:** satu pengelola terpusat, sadar siklus hidup, dengan kebijakan per halaman. State terpisah dari orientasi, fullscreen/kotak, dan Visualizer.

**Komponen usulan**
1. `SystemBarsController` (satu instance milik `MainActivity`, diberikan lewat `CompositionLocal`): memegang kebijakan efektif = `target(page, userSetting)` dan menerapkannya ke jendela Activity; menerima permintaan terstruktur (stack berprioritas), bukan panggilan `hide/show` dari tiap halaman.
2. `ImmersivePolicy` (murni, dites JVM): `AUTO`/`ALWAYS`/`NEVER` per jenis halaman. Bawaan usulan:
   - Video Fullscreen: immersive (perilaku sekarang).
   - Music Now Playing dan Lirik/Karaoke: tidak immersive secara bawaan, ada saklar opsional.
   - Library video dan halaman lain: tidak immersive.
3. Pemulihan: penerapan ulang saat `onWindowFocusChanged(true)`, saat dialog/popup ditutup, dan saat Activity dibuat ulang.
4. Jendela sekunder: pembungkus `ImmersiveDialog`/`ImmersivePopup` yang menerapkan kebijakan yang sama ke `DialogWindowProvider.window`; untuk `DropdownMenu` di layar penuh video, alternatif: menu lapisan Compose di dalam komposisi yang sama (tanpa jendela baru), karena Popup tidak mudah membawa flag immersive.
5. System bar sementara: tetap `SHOW_TRANSIENT_BARS_BY_SWIPE`; konten memakai `WindowInsets` agar aman saat bar muncul. Jangan menyembunyikan paksa navigation bar di luar kebijakan (menjaga navigasi gestur dan 3 tombol).
6. State: `immersive` tidak digabung dengan `orientationMode`, `fullscreen`, atau pengaturan Visualizer. Disimpan dengan kunci sendiri; tidak diatur ulang oleh rotasi atau perpindahan halaman.

Kompatibilitas yang harus dipertahankan: edge-to-edge, `WindowInsets`, cutout, safe area, tema gelap, dialog, bottom sheet, keyboard, permission dialog, navigasi gestur dan 3 tombol; tidak ada permission baru.

Pengujian: masuk/keluar immersive di tiap halaman; menu ⋮, popup, dialog, bottom sheet, keyboard; Music↔Video; Potret↔Lanskap; Fullscreen↔Kotak; Activity dibuat ulang; cutout; navigasi gestur dan 3 tombol. Semua uji perangkat; JVM hanya untuk `ImmersivePolicy`.

Rollback: pengelola baru berdiri sendiri; panggilan lama `setVideoImmersive` dipertahankan di balik pengelola sampai verifikasi selesai, sehingga membatalkan cukup mengembalikan satu commit.

---

## 6. Arsitektur Video Player (usulan evolusi, bukan penggantian)

- Pertahankan `VideoPlayerHost` sebagai satu-satunya penyusun video dan penerap orientasi, `VideoUi` sebagai pemilik state, `OrientationPolicy`/`PlayerViewTransition` sebagai aturan murni.
- Tambahan yang memenuhi prinsip "kembangkan, jangan ganti": (a) `VideoGesturePrefs` (data class kecil: sensitivitas seek, gesture aktif/nonaktif) dibaca `videoGestures`; (b) `SystemBarsController` (bagian 5); (c) `AbRepeat` (state dua penanda + aturan murni).
- Tidak ada pemutar tambahan, tidak ada perubahan antrean, `MusicService`, `MediaSession`, atau pipeline audio.

---

## 7. Kesinambungan Music ↔ Video

Keadaan sekarang sudah menerapkan sebagian prinsip Anda, tetapi dengan pewarisan lanskap (bukan ingatan orientasi per pemutar):
- Fullscreen tidak pernah ke Music; Video→Video tetap fullscreen; Music→Video membuka fullscreen hanya bila Music mewarisi lanskap.
- Orientasi: Potret default; Fullscreen mengatur sendiri, awal selalu Potret; pewarisan lanskap Video→Music lewat Next/Prev, auto-next, atau antrean; dilepas oleh Kembali.

Prinsip baru dalam permintaan ("Music mengingat orientasi terakhir; Video mengingat orientasi dan mode tampilan terakhir; Music→Video memulihkan state Video") **berbeda** dari aturan yang sudah disepakati dan diuji ("awal fullscreen selalu Potret", "Music Potret tidak mengikuti sensor"). Ini keputusan desain, bukan implementasi: lihat bagian 11 (K1).

Audit perilaku (sudah diaudit pada sesi ini): Next/Prev manual, auto-next, antrean, Activity dibuat ulang, rotasi, fullscreen/kotak. Hasil terakhir lihat `TEST_PLAN.md` G1-G14.

---

## 8. Dampak pada sistem yang dilindungi

| Sistem | Dampak dari usulan | Catatan |
|---|---|---|
| ExoPlayer/pipeline | #9 (kecepatan), #21/#22 hanya bila disetujui terpisah | usulan lain tidak menyentuh |
| MusicService/MediaSession | tidak tersentuh | |
| Equalizer / DSP | tidak tersentuh; boost volume (#8) ditunda justru karena menyentuh | terpisah |
| Visualizer | tidak tersentuh; `windowInsets` Visualizer sudah dipakai di layar penuh, immersive baru harus menjaga nilainya | uji ulang tata letak |
| Lirik/Karaoke | tidak tersentuh | |
| Database/penyimpanan | hanya kunci baru di `app_settings`; tanpa mengubah kunci lama | tanpa migrasi |
| Permission | tidak ada tambahan | `INTERNET` tetap tidak ada |

---

## 9. Analisis risiko dan rollback

| Kelompok | Risiko utama | Mitigasi | Rollback |
|---|---|---|---|
| Immersive global | jendela sekunder memunculkan bar; regresi tata letak (insets) di Music/Lirik/Library | kebijakan per halaman berbasis `ImmersivePolicy` (tes JVM) + uji perangkat per halaman | satu commit; kembalikan `setVideoImmersive` lama |
| Gesture (pengaturan, sensitivitas) | perubahan perilaku bawaan | nilai bawaan = perilaku sekarang; kunci baru, kunci lama tidak disentuh | hapus kunci baru (tidak ada migrasi) |
| Subtitle (ASS dasar, delay tertanam) | parser baru salah menampilkan | fungsi murni dengan tes; format baru terpisah dari SRT/VTT | commit terpisah |
| A-B repeat | loop mengganggu antrean/auto-next | pemantau posisi hanya aktif bila A-B diset; tidak menyentuh antrean | hapus komponen |
| Kecepatan | pitch dan sink audio | uji dengan sink yang ada; tidak menyentuh bass/surround | commit terpisah |
| Decoder/codec | build native, ukuran APK, lisensi | diajukan terpisah dengan persetujuan | tidak dikerjakan sekarang |

Aturan umum: cabang kerja terpisah dari `player-continuity-audit` (checkpoint commit sebelum tiap kelompok), tidak ada reset/clean/checkout destruktif, rollback hanya membatalkan commit tugas terkait, lalu verifikasi ulang build dan 754 tes JVM baseline.

---

## 10. Roadmap bertahap (usulan; tidak ada fase yang disetujui)

Usulan urutan yang lebih aman dari yang disebut (alasan: immersive paling lintas halaman dan paling berisiko; subtitle/gesture lokal dan terisolasi):

0. **Penyelesaian uji perangkat (disetujui, mulai di sini)** G9-G12 dan layar besar, serta gabungkan cabang audit (prasyarat, bukan fitur).
1. **Fondasi Immersive global** (`SystemBarsController`, `ImmersivePolicy`, perbaikan menu/dialog) — prioritas Anda.
2. **Penyempurnaan kontrol Video Player** yang kecil dan aman: preset kecepatan tambahan, tampilan kontrol saat immersive.
3. **Gesture:** pengaturan "Gesture video" (aktif/nonaktif, sensitivitas) di atas `videoGestures`; kecepatan dua jari hanya bila konflik cubit terpecahkan.
4. **Subtitle:** delay untuk trek tertanam, SSA/ASS dasar, font; gestur subtitle.
5. **Tampilan/orientasi:** K1 diputuskan mempertahankan aturan sekarang, jadi tahap ini hanya mencakup penyempurnaan tampilan (skala, kontrol) tanpa mengubah aturan orientasi.
6. **Lanjutan layak:** A-B repeat; opsional kelola file dengan izin.
7. **Integrasi dan penyempurnaan**; keputusan engine (decoder/codec) hanya lewat pengajuan terpisah.

Tiap tahap: JVM untuk logika murni, uji perangkat untuk hal visual, laporan 5 poin, tanpa commit sebelum persetujuan.

---

## 11. Keputusan yang membutuhkan persetujuan Anda

Status keputusan (dijawab lewat kuesioner): K1 aturan orientasi sekarang dipertahankan; K2 immersive untuk Video Fullscreen, Music Now Playing, Lirik dan Karaoke, Library video (bawaan nonaktif untuk selain video, dengan saklar); K3 terapkan flag immersive ke popup dan dialog; K4 slider kecepatan (tanpa gesture dua jari); K5 SSA/ASS dasar masuk lingkup; K6 decoder dan codec diajukan terpisah nanti; K7 boost volume dihapus dari roadmap; K8 gabung ke phase9 dulu; roadmap disetujui mulai tahap 0. Tambahan baru dari pengguna: K9 audio eksternal pada video (baris 35), dirancang terpisah.

- **K1. Kesinambungan orientasi: DIPUTUSKAN (pengguna) — aturan sekarang dipertahankan.** Awal fullscreen selalu Potret; pewarisan lanskap Video→Music tetap; prinsip "tiap pemutar mengingat orientasinya sendiri" TIDAK dipakai. Tahap 5 (orientasi) tidak perlu mengubah perilaku orientasi.
- **K2. Cakupan immersive:** halaman mana yang boleh immersive (Music, Lirik, Karaoke, Library video) dan apakah bawaannya nonaktif dengan saklar.
- **K3. Menu di layar penuh video:** ganti `DropdownMenu` dengan menu lapisan Compose (tanpa jendela baru), atau pertahankan popup dan terapkan flag immersive?
- **K4. Gesture:** apakah kecepatan dua jari dikerjakan (risiko konflik cubit), atau cukup slider kecepatan.
- **K5. Subtitle:** SSA/ASS dasar masuk lingkup atau cukup SRT/VTT plus tertanam.
- **K6. Engine:** pilihan decoder (paksa software) dan ekstensi codec tidak dikerjakan sekarang; setuju diajukan terpisah.
- **K7. Boost volume:** ditunda karena menyentuh audio processing; setuju dihapus dari roadmap.
- **K8. Cabang kerja:** gabungkan `player-continuity-audit` ke `phase9` dulu atau cabang baru langsung dari cabang ini.

---

## Sumber riset (MX Player)
- Halaman fitur: https://www.sites.google.com/site/mxvpen/features
- Catatan rilis: https://www.apkmirror.com/apk/amazon-india/mx-player/mx-player-1-9-22-release dan https://www.apkmirror.com/apk/amazon-mobile-llc/mx-player/mx-player-1-10-14-release/
- Ringkasan fitur: https://www.techspot.com/downloads/6678-mx-player-for-android.html
Sebagian sumber berusia lama; versi terbaru MX Player dapat berbeda.
