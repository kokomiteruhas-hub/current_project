# Audit Header Recommendation Home (Tahap A — hanya audit, tidak ada source yang diubah)

Tanggal: 2026-11-19. Sumber: pembacaan kode (`domain/home/*`, `feature/home/*`, `data/.../LocalDiscoveryRepository`, `SongDao`) + satu pengukuran perangkat (debug build). Setiap rule di bawah dikutip dari kode aktual, bukan asumsi.

> **STATUS (diperbarui setelah Tahap C, 2026-11-19):** dokumen ini mencatat kondisi **sebelum** implementasi. Tahap C sudah dikerjakan; rincian perubahan ada di `CHANGELOG.md` (bagian "Optimasi Header Home") dan `HANDOVER.md`. Peta temuan → hasil:
>
> | Temuan | Hasil |
> |---|---|
> | Bagian 0 ("10 rekomendasi") | Pemilik menjelaskan maksudnya: ingin menambah jumlah rekomendasi header menjadi hingga 10 dan dapat diatur → **jumlah slot 5–10 di Pengaturan (bawaan tetap 5)**, plus minimal video/lagu dapat diatur |
> | P1 Rekomendasi beku | DIPERBAIKI (`RecommendationSignature`) |
> | P2 lagu hilang di Recently/Most Played | DIPERBAIKI (query `isMissing = 0`) |
> | P3 hitungan tampil saat terpilih | DIPERBAIKI (dihitung saat terlihat, `FeaturedSession.markShown`) |
> | P4 refresh tiap minimize | DIPERBAIKI (ambang lama di latar, bawaan 30 menit, dapat diatur) |
> | P5 batas 8 pemeriksaan thumbnail | DIPERBAIKI (anggaran 48/pemanggilan, bertahap) |
> | P6, P7 | Tidak diubah (disengaja) |
> | O1 recomposition scroll, O3 sorting di main thread, O4 observasi seluruh tabel lagu | DIPERBAIKI |
> | O2 Ken Burns pada video, O5 startup preview, O7 strategi refresh rate layar, frame rate preview (bagian 5) | **TIDAK diubah**; pengaturan fps preview DITUNDA atas keputusan pemilik |
>
> Rule di bagian 1.5 (hitungan tampil saat terpilih) dan 1.6 (refresh tiap minimize) pada teks di bawah adalah perilaku LAMA. Aturan Featured lain (5 slot bawaan, minimal 3 video / 1 lagu / 1 video panjang, kelayakan, prioritas kesegaran, 3–5 kali + 3 hari) tetap berlaku seperti ditulis.

## 0. Hal pertama yang harus Anda konfirmasi: "10 rekomendasi" tidak ditemukan di kode
Di kode **Header Recommendation = 5 slot** (`FeaturedPicker.COUNT = 5`), bukan 10. Angka 10 yang ada di kode adalah `SECTION_LIMIT = 10` (jumlah item per baris/rail Home), bukan jumlah rekomendasi header.
Yang ada sebenarnya:
- **Header** (slide besar): 5 slot, lagu atau video, dipilih oleh `FeaturedPicker` (bagian 1).
- **12 baris/rail di bawahnya** di `HomeScreen` (bagian 2): Recently Played, Rekomendasi untuk kamu, Recently Added, Video Terbaru, Video Paling Sering Diputar, Video Baru Diputar, Most Played, Smart Playlists, Favorite Albums, Favorite Artists, Your Playlists, Genre.

Mohon tentukan mana yang Anda maksud "10 rekomendasi". Saya mendokumentasikan **keduanya** di bawah, agar tidak ada rule yang terlewat. Saya tidak mengarang 10 item.

## 1. Header Recommendation (5 slot) — rule aktual
### 1.1 Alur
1. `HomeScreen` mengumpulkan: semua lagu bersampul (`HomeViewModel.artworkTracks`, disaring di `Dispatchers.Default`), video yang lolos saringan thumbnail (`FeaturedVideoVetter.vet`), riwayat tampil (`FeaturedHistory`), pengaturan header, folder terblokir, dan `FeaturedRefresh.epoch`.
2. Bila header dimatikan → daftar kosong. Bila riwayat/video/lagu belum dimuat → kerangka berdenyut (skeleton).
3. Di `Dispatchers.Default`: saring folder terblokir → bentuk kolam `FeaturedCandidate` (Song + Video) → `FeaturedSession.resolve(...)` → petakan balik ke slide.
4. `FeaturedSession.resolve` mempertahankan pilihan lama bila masih memenuhi syarat; bila tidak, memanggil `FeaturedPicker.pickRespectingRest`.
5. Pilihan baru dicatat ke riwayat (`recordShown`), disimpan lewat `takePendingHistory` → `saveFeaturedHistory` (app_settings).

### 1.2 Kelayakan (`FeaturedPicker.eligible`)
- **Lagu:** `!isMissing` DAN `artworkPath` tidak null/kosong (wajib bersampul).
- **Video:** `!isMissing` DAN `playable`. Ditambah saringan thumbnail di `FeaturedVideoVetter` (di bawah).
- Kunci unik: lagu `"s:<id>"`, video `"v:<id>"`; duplikat dibuang (`distinctBy key`).

### 1.3 Jumlah dan komposisi (konstanta)
`COUNT = 5`, `MIN_VIDEOS = 3`, `MIN_SONGS = 1`, `LONG_VIDEO_MS = 5 menit`, `MIN_LONG_VIDEOS = 1`.
`pick`: ambil semua yang layak → (acak bila `shuffleFirst`) → `longPick` = 1 video **> 5 menit** → `videos` = longPick + video lain sampai total `max(3, longPick.size)` → `songs` = 1 lagu → `chosen = (videos + songs).take(5)` → sisa slot diisi dari sisa kolam (video atau lagu apa pun) → **urutan akhir diacak**.
Akibat: umumnya 3 video + 1 lagu + 1 item bebas (3–4 video, 1–2 lagu), bila tersedia cukup. Bila kurang, jumlah mengikuti yang ada.

### 1.4 Prioritas "kesegaran" dan masa istirahat (`pickRespectingRest`)
- Item **istirahat** (`restUntil > now`) dilewati.
- Sisanya diacak lalu **diurutkan menaik berdasar jumlah tampil** (`shows`): yang belum pernah/paling jarang tampil didahulukan; sesama setara tetap acak.
- Kekurangan (jumlah, minimal video panjang, video, lagu) **menang atas masa istirahat**: diisi dari item istirahat yang paling cepat selesai; bila antrean penuh, item yang tidak dibutuhkan ditukar (video menggeser lagu berlebih lebih dulu, lalu video pendek; lagu menggeser video pendek berlebih). Urutan prioritas kekurangan: video panjang → video → lagu → jumlah total. Loop dibatasi `count * 3` iterasi.
- Urutan akhir diacak.

### 1.5 Riwayat tampil (`FeaturedHistory`)
- Tiap item punya batas tampil **tetap per item** `limitFor(key, min, max) = min + |key.hashCode| % (max-min+1)` (bawaan 3–5).
- Setiap kali item terpilih = `shows + 1`; saat `shows >= batas` → istirahat `restMs` (bawaan **3 hari**) dan hitungan di-nol-kan. Catatan kosong yang sudah lewat dibuang. Disimpan sebagai teks `key|shows|restUntil;...`.
- Tampil dihitung **sekali per item per pilihan** (`counted`), walau dipilih ulang karena data terlambat.
- Catatan: kode `REST_MS` berkomentar "SEMENTARA: menunggu parameter dari pengguna"; kini bisa diatur di Settings (1/3/7/14/30 hari).

### 1.6 Kapan pilihan diacak ulang (refresh)
- Dipertahankan selama aplikasi terbuka (pindah tab/rotasi tidak mengacak).
- `FeaturedRefresh`: `ON_STOP` menandai pending; `ON_START` berikutnya → `invalidate()` + `epoch+1` → pilihan baru. Berarti **setiap kali aplikasi diminimize lalu dibuka lagi (sebentar pun)** header berganti.
- Dipilih ulang bila pilihan lama tidak lagi layak (item hilang, kurang video/lagu/panjang, atau kurang dari 5 padahal tersedia).
- Pemicu kalkulasi ulang (`produceState`): perubahan `artTracks`, `vetted`, `enabled`, `restDays`, `showMin/Max`, `history==null`, `epoch`, `blockedFolders`.

### 1.7 Saringan video (`FeaturedVideoVetter`)
- Hanya video `!isMissing && playable`. Thumbnail harus ada dan **tidak "kosong hitam"** (dekode `inSampleSize=8` → 16×16 → luma → `ThumbnailQuality.isBlank`).
- Kandidat: sampai 12 video **> 5 menit** acak + semua lainnya acak. Berhenti setelah `ENOUGH = 16` lolos.
- **Maksimal `MAX_CHECKS = 8` thumbnail baru per proses** (sisanya hanya dipakai bila verdict sudah ada); tunda awal `1,2 dtk`.
- Hasil di-cache selama proses selama **jumlah video sama** (`cachedForCount`).

### 1.8 Saringan folder
`FeaturedFolderRules`: folder diblokir menyembunyikan semua isinya + subfoldernya. Lagu: `"m|<idFolderMusik>"` (lagu tanpa folder selalu boleh). Video: `"v|<volume>|<path/>"`, diblokir bila folder itu atau induk mana pun diblokir. Diatur dari Your Library.

### 1.9 Hiasan (tidak memengaruhi pemilihan)
Label "harga" iseng ala Steam (`FeaturedPriceLabel.of(key)`), gerak gambar Ken Burns (Mati/Halus/Jelas), geser otomatis 3/4/5 dtk.

### 1.10 Kondisi header tidak tampil
Header dimatikan di Settings; atau kolam kosong setelah semua saringan (tidak ada lagu bersampul maupun video lolos). Saat Home benar-benar kosong → layar kosong terpisah.

### 1.11 Ketergantungan data
- Lagu: tabel `songs` (+ `albums.artworkPath`).
- Video: Video Library + thumbnail.
- **Tidak bergantung** pada History, Statistics, Favorites, Playlist (selain riwayat tampil header sendiri).

## 2. 12 baris di bawah header — rule aktual
Semua dibatasi `SECTION_LIMIT = 10` item (video: 15), kecuali dicatat. Tampil hanya bila tidak kosong.
| # | Baris | Sumber & rule | Urutan | Refresh |
|---|---|---|---|---|
| 1 | Recently Played | `songs` ⋈ `MAX(playedAt)` dari `play_history`; `isExcluded=0` (**tidak** menyaring `isMissing`) | terakhir diputar menurun | Flow Room (live) |
| 2 | Rekomendasi untuk kamu | 1) lagu **belum pernah diputar** milik **5 artis teratas** (jumlah putar, `play_history`); 2) bila kosong: lagu belum pernah diputar acak; 3) bila kosong: lagu acak. Semua `isMissing=0, isExcluded=0`, `ORDER BY RANDOM()` | acak | Dihitung sekali; dihitung ulang hanya bila `recentlyAdded.size` berubah (lihat temuan P1) |
| 3 | Recently Added | `songs` `isExcluded=0` | `dateAdded` menurun | live |
| 4 | Video Terbaru | video `!isMissing` | `dateAdded` menurun, 15 | tiap daftar video berubah |
| 5 | Video Paling Sering Diputar | `!isMissing && playCount>0` | `playCount` menurun, 15 | idem |
| 6 | Video Baru Diputar | `!isMissing && lastPlayedAt>0` | `lastPlayedAt` menurun, 15 | idem |
| 7 | Most Played | `songs` ⋈ `COUNT(*)` `play_history`; `isExcluded=0` (**tidak** menyaring `isMissing`) | jumlah putar menurun | live |
| 8 | Smart Playlists | semua entri `SmartPlaylist` (statis) | urutan enum | tetap |
| 9 | Favorite Albums | `catalog.observeFavoriteAlbums(10)` | dari repo | live |
| 10 | Favorite Artists | `catalog.observeFavoriteArtists(10)` | dari repo | live |
| 11 | Your Playlists | `observePlaylists()` (tanpa batas 10) | dari repo | live |
| 12 | Genre | `observeGenres()` (chip, tanpa batas 10) | dari repo | live |
Ketergantungan: History (1,2,7), Favorites (9,10), Playlist (11), Statistics hanya lewat `play_history`/`playCount`.

## 3. Rule berpotensi bertabrakan / tidak optimal (TIDAK diubah — perlu keputusan Anda)
- **P1 — "Rekomendasi untuk kamu" praktis beku.** Dihitung ulang hanya bila `recentlyAdded.size` berubah, padahal `recentlyAdded` dibatasi 10 sehingga ukurannya hampir selalu 10 → hasil acak dihitung **sekali per masa hidup ViewModel** dan tidak mengikuti riwayat putar baru/rekomendasi segar. Komentar kode menyebut maksud lain. Memperbaikinya **mengubah perilaku** → butuh persetujuan.
- **P2 — Recently Played dan Most Played menyertakan lagu `isMissing`** (hanya `isExcluded` disaring), tidak seperti baris lain. Bisa menampilkan lagu yang berkasnya tidak ada.
- **P3 — Hitungan "tampil" ≠ benar-benar dilihat.** Setiap pilihan baru langsung dihitung, walau pengguna tidak sempat melihat/menggeser slide; aplikasi minimize-buka cepat bisa menghabiskan jatah tampil lebih cepat dari niat (batas 3–5).
- **P4 — Refresh tiap minimize.** `onAppStarted` setelah `onAppStopped` selalu mengacak ulang, termasuk minimize beberapa detik (header "berubah sendiri").
- **P5 — Saringan thumbnail dibatasi 8 pengecekan baru per proses.** Dengan library video besar yang banyak thumbnail hitam/belum ada, kolam bisa kecil di pembukaan pertama (mis. < 3 video), lalu di-cache sampai jumlah video berubah → komposisi "min 3 video" bisa tidak terpenuhi.
- **P6 — Aturan minimum menimpa masa istirahat** (disengaja, tertulis di kode) → item yang seharusnya istirahat bisa tampil lagi pada library kecil.
- **P7 — Batas tampil `limitFor` memakai `hashCode`**: tetap per item (stabil), tetapi item tertentu selalu 3 dan lainnya selalu 5; sesuai komentar, bukan bug.
- Tidak ditemukan duplikasi rule antar baris; satu-satunya tumpang tindih konsep: Recently Added (rail 3) vs "Video Terbaru" memakai definisi serupa untuk jenis berbeda.

## 4. Audit performa Header
**Pengukuran perangkat (debug build, Home dengan header + preview video, 20 dtk, layar 120/90/60 Hz tersedia):**
- CPU proses app: **29,2 %** dari satu inti (bandingkan: tab Library diam 0,2 %; lagu diputar layar mati 11,5 %). Header + preview adalah beban terbesar Home.
- Frame: 493 dirender, janky 14 (2,84 %), p95 11 ms, p99 89 ms; 5 baris log pembuatan dekoder `c2.*` dalam 400 baris log terakhir.
- PSS 288 MB.
- Catatan: debug build, jadi angka mutlak lebih buruk dari release; **belum diukur di release** dan belum dibedakan komponen per komponen.

**Temuan dari kode (kandidat optimasi tanpa mengubah hasil rekomendasi):**
- **O1** `FeaturedScaffold` membaca `collapse` (state) di komposisi → setiap frame scroll melakukan recomposition seluruh header (pager, teks, label harga, ikon) dan `slides.joinToString` untuk `headerKey`. Bisa ditunda ke fase layout/graphicsLayer (lambda) sehingga tidak ada recomposition per frame.
- **O2** Tiga Ken Burns fase dan preview berjalan bersamaan; Ken Burns diperbarui ~30 fps lewat `withFrameNanos`+`delay(22)`, dan `graphicsLayer` ikut diterapkan pada **TextureView video** (skala+rotasi tiap frame memaksa komposit ulang tekstur). Preview video + zoom/goyang menggandakan beban GPU.
- **O3** `HomeScreen` menghitung di thread utama: `recentVideos`, `mostPlayedVideos`, `recentlyPlayedVideos` (3 sort seluruh daftar video) dan `videoKey` (sum hash seluruh id) setiap `allVideos` berubah — dan `allVideos` ikut berubah pada update kecil (hitungan putar, `updateThumbnailPath`). Bisa dipindah ke `Dispatchers.Default` / `derivedStateOf` / dibuat sekali di ViewModel.
- **O4** `artworkTracks` mengamati **seluruh** tabel lagu (`observeTracks`) lalu menyaring; tiap emisi menyalin/menyaring ribuan `Track` dan membandingkan (`distinctUntilChanged`) O(n). Cukup query khusus (id, artworkPath, folderId, isMissing).
- **O5** Slide video berikutnya: `delay(700)` penyelesaian + `videoUri` + `prepare` baru tiap pergantian slide; satu player dipakai bersama (bagus), tetapi tiap slide membuat/merelease dekoder lewat `stop()/clearMediaItems()` → startup ~1+ dtk dan dekoder dibangun ulang. Klip 5 dtk acak dengan `ClippingConfiguration` memaksa seek ke tengah file (lambat untuk file dengan keyframe jarang).
- **O6** Preview aktif bila `page == currentPage && !compact`; berhenti saat menyempit, saat app tidak STARTED, dan saat pemutar video utama memutar. **Tidak** berhenti saat layar scroll jauh/halaman Home tidak terlihat selain lewat compact. Musik utama tidak dipertimbangkan (tidak perlu: preview bisu tanpa fokus audio).
- **O7** `ExoPlayer` preview memakai `DefaultRenderersFactory` bawaan dan `videoChangeFrameRateStrategy` bawaan (`ONLY_IF_SEAMLESS`) → bisa memicu **perubahan refresh rate layar** mengikuti fps klip (API 30+).
- **O8** `FeaturedVideoVetter` mendekode thumbnail di IO (benar), tetapi `vm.thumbnail()` bisa membuat thumbnail baru (CPU) 8 kali saat pembukaan pertama.
- **O9** Lifecycle: `PreviewPlayerHolder` dibuat per `FeaturedHeader` dan dilepas di `onDispose` — benar; tidak ditemukan kebocoran jelas. Perlu pengujian memori di perangkat (LeakCanary tidak ada).
- **O10** Skeleton + `Crossfade(headerKey)` memuat ulang header penuh tiap pilihan berganti (disengaja untuk transisi halus).

## 5. Evaluasi frame rate preview
Fakta dari pustaka (Media3/ExoPlayer **1.4.1**, `app/build.gradle.kts`):
- **Tidak ada API "kunci/target FPS render"** di ExoPlayer. Yang ada:
  - `TrackSelectionParameters.setMaxVideoFrameRate(n)`: hanya memilih **track** dengan fps ≤ n; file lokal bertrack tunggal **tidak terpengaruh** (nilai dilampaui bila perlu). Jadi **tidak dapat** membatasi fps pada video lokal.
  - `setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)`: mencegah layar mengganti refresh rate (relevan untuk hemat daya/stabil).
  - Pembatas nyata hanya lewat **renderer kustom** (subclass `MediaCodecVideoRenderer`, override `shouldDropOutputBuffer`) yang **membuang bingkai** agar keluaran ≤ target (mis. 30/24/15 fps). Ini **membatasi penggambaran/komposit**, bukan dekode: dekoder tetap mengeluarkan semua bingkai.
- Karena itu, opsi yang jujur: **"Otomatis (ikuti video)", 30, 24, 15 fps — "batas target"** (bukan kunci pasti). Efek hemat: GPU/komposit turun, CPU dekode hampir sama. Tidak akan saya klaim terkunci.
- Pengaturan hanya memengaruhi `PreviewPlayerHolder`, tidak menyentuh pemutar video utama (instans ExoPlayer berbeda). Disimpan di `app_settings` seperti pengaturan header lain. Diterapkan di pembuatan player berikutnya (`PreviewPlayerHolder.get()`); mengubah saat header terbuka perlu rilis ulang player (atau berlaku pada preview berikutnya).
- Perlu dicek di perangkat: apakah drop frame di renderer kustom menurunkan CPU/GPU yang terukur, dan apakah `shouldDropOutputBuffer` di 1.4.1 tetap `protected` (akan diverifikasi saat build).

## 6. Rencana optimasi tanpa perubahan perilaku (belum dikerjakan)
1. O1: tunda pembacaan `collapse` ke fase layout/draw (nol recomposition per frame scroll).
2. O3: pindahkan penyusunan daftar video Home ke luar main thread / cache di ViewModel.
3. O4: query ringan khusus kolam header.
4. O2: tidak menerapkan Ken Burns pada slide video yang sedang memutar preview (**mengubah tampilan**, perlu persetujuan) — atau cukup menurunkan frekuensi.
5. O7: `videoChangeFrameRateStrategy = OFF` untuk preview.
6. Opsi frame rate (bagian 5), default **Otomatis** = perilaku saat ini.
7. Pengukuran release build sebelum/sesudah (CPU, janky, PSS, jumlah dekoder dibuat per menit).

## 7. Keputusan yang saya butuhkan sebelum Tahap C
1. Maksud "10 rekomendasi": header (5 slot), 12 baris Home, atau yang lain?
2. P1–P5: biarkan apa adanya, atau ubah (setiap perubahan = mengubah perilaku)?
3. O2 (Ken Burns pada video) — ubah atau biarkan?
4. Opsi frame rate: setuju 4 pilihan (Otomatis/30/24/15) sebagai **batas target** lewat pembuang bingkai?
