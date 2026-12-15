# IMMERSIVE_FOUNDATION_DESIGN — Tahap 1: fondasi Global Immersive Fullscreen

Status: RANCANGAN. Tidak ada source yang diubah. Belum ada bagian yang disetujui. Turunan dari `VIDEO_PLAYER_MX_STYLE_AUDIT.md` (bagian 4-5) dengan keputusan K1-K8.
Baseline: cabang `mx-player-adaptation` (dari `phase9` = `8709c00`), `versionName 0.10.0`.

Keputusan yang sudah diambil dan dipakai di sini: immersive untuk Video Fullscreen, Music Now Playing, Lirik dan Karaoke, Library video; selain video bawaan nonaktif dengan saklar; aturan orientasi tidak berubah (K1); tidak ada permission baru.

---

## 1. Fakta source yang membatasi rancangan

| Fakta | Dampak |
|---|---|
| Satu-satunya pengelola bar: `MainActivity.setVideoImmersive(on)` (`hide/show(systemBars)`, perilaku `SHOW_TRANSIENT_BARS_BY_SWIPE`), dipanggil dari `DisposableEffect` di `FullscreenControls`. | Perlu satu pengelola yang menggantikannya tanpa mengubah perilaku layar penuh video. |
| Jendela sekunder: 19 `AlertDialog`, 2 `Dialog`, 9 `ModalBottomSheet`, 18 `DropdownMenu` (total 48 titik panggil di 20 berkas). | Membungkus semuanya sekaligus terlalu besar; hanya yang muncul selagi halaman immersive aktif yang wajib. |
| `DropdownMenu` memakai `Popup`, yang adalah `View` yang ditambahkan ke `WindowManager`, **bukan** objek `Window`. `Dialog`/`AlertDialog`/`ModalBottomSheet` punya `DialogWindowProvider.window`. | `WindowInsetsController` hanya bisa diterapkan ke dialog dan sheet. Untuk popup menu perlu pendekatan lain (bagian 4.4). **Ini membuat opsi K3 "terapkan flag ke popup" tidak bisa dipakai apa adanya untuk `DropdownMenu`.** |
| Compose BOM `2024.10.00` (Material3 1.3.x): `DropdownMenu(properties = PopupProperties(...))` tersedia. | Opsi `focusable = false` tersedia. |
| `targetSdk 35`: edge-to-edge dipaksa sistem; tidak ada `enableEdgeToEdge()`, `windowLayoutInDisplayCutoutMode`, atau `windowSoftInputMode` di aplikasi. | Mode cutout lanskap perlu ditetapkan eksplisit saat immersive; keyboard tidak diubah. |
| Halaman memakai `WindowInsets.systemBars` (Now Playing, Visualizer) dan `Scaffold`/`NavigationBar` (navigasi aplikasi). | Saat bar disembunyikan nilai inset menjadi 0 dan konten melebar otomatis; saat bar sementara muncul ia menimpa konten (tidak mengubah ukuran). |
| State yang harus tetap terpisah sudah terpisah: `VideoUi.fullscreen`, `VideoUi.orientationMode`, `VideoUi.inheritLandscape`. | Immersive mendapat state sendiri. |

## 2. Akar masalah (hipotesis; perlu verifikasi sebelum mengubah kode)

Menu ⋮ memunculkan navigation bar karena popup (jendela baru) mengambil fokus, dan bar sistem mengikuti status jendela yang berfokus; jendela popup tidak membawa status "bar tersembunyi". Setelah menu ditutup, `hide` pada jendela utama tidak dipanggil ulang, sehingga bar bisa tertinggal terlihat. Hal yang sama berlaku pada dialog dan sheet.

**Langkah verifikasi (disarankan sebelum 1b):** rekam `logcat` (alat yang sama seperti sesi uji PiP) sambil membuka menu ⋮, menu kecepatan, dan satu dialog di layar penuh; cari baris `InsetsPolicy`/`WindowManager` yang menunjukkan perubahan kontrol bar dan fokus jendela. Hasilnya menentukan apakah cukup (a) menerapkan ulang saat fokus kembali atau (b) perlu mengubah cara menu dibuat.

## 3. Arsitektur usulan

```
ImmersivePolicy (domain, murni, tes JVM)      -> menentukan "bar disembunyikan?" per halaman
ImmersiveRequests (domain, murni, tes JVM)    -> daftar permintaan berprioritas (token); hasil efektif
SystemBarsController (core/window)            -> menerapkan hasil ke jendela Activity; pemulihan fokus/resume
ImmersiveWindow (core/window)                 -> efek + pembungkus untuk dialog dan sheet
ImmersiveSettings (data kecil)                -> 3 saklar, kunci baru app_settings
```

### 3.1 `ImmersivePolicy` (murni)
- `enum class PageKind { VIDEO_FULLSCREEN, MUSIC_NOW_PLAYING, LYRICS, VIDEO_LIBRARY, OTHER }` (Karaoke memakai `LYRICS`, satu saklar sesuai K2).
- `wantsHidden(page, settings)`: `VIDEO_FULLSCREEN` selalu true; tiga lainnya mengikuti saklar (bawaan false); `OTHER` selalu false.
- Prioritas (tinggi ke rendah): VIDEO_FULLSCREEN, LYRICS, MUSIC_NOW_PLAYING, VIDEO_LIBRARY.

### 3.2 `ImmersiveRequests` (murni)
- `register(token, page)` / `unregister(token)` / `effective(): Boolean`. Halaman mendaftar lewat `DisposableEffect` saat tampil dan otomatis lepas saat keluar, sehingga perpindahan halaman memulihkan kebijakan halaman berikutnya.
- Tidak ada halaman yang memanggil `hide/show` langsung (inti "satu pengelola").

### 3.3 `SystemBarsController`
- Satu instance per `MainActivity` (disediakan lewat `CompositionLocal`). Memegang `StateFlow<Boolean> hidden` dan menerapkannya dengan `WindowInsetsControllerCompat` (`SHOW_TRANSIENT_BARS_BY_SWIPE`, tanpa menyembunyikan paksa di luar kebijakan).
- Penerapan ulang pada: perubahan `hidden`; `onWindowFocusChanged(true)`; `Lifecycle.ON_RESUME`; komposisi pertama setelah Activity dibuat ulang; keluar PiP. **Tidak mengubah apa pun saat PiP** (sejalan dengan aturan orientasi PiP).
- Saat immersive aktif: set `layoutInDisplayCutoutMode` ke `SHORT_EDGES` (API 28+; `ALWAYS` di API 30+) agar konten menempati area notch di lanskap, dan kembalikan ke bawaan saat tidak aktif. Kontrol layar penuh memakai padding `displayCutout` selain `statusBarsPadding`.
- `MainActivity.setVideoImmersive` dipertahankan sebagai pembungkus tipis ke pengelola selama peralihan, lalu dihapus setelah verifikasi.

### 3.4 Jendela sekunder
- **Dialog dan sheet** (`AlertDialog`, `Dialog`, `ModalBottomSheet`): efek `ImmersiveWindowEffect()` mengambil `DialogWindowProvider.window` dan menerapkan status `hidden` yang sama ke jendela itu, serta mengikuti perubahannya. Dibungkus sebagai fungsi dengan tanda tangan sama (`AppAlertDialog`, `AppDialog`, `AppModalBottomSheet`) sehingga adopsi cukup mengganti impor. Tahap ini hanya mengadopsi yang muncul selagi halaman immersive aktif (lihat 5).
- **Popup menu (`DropdownMenu`)**: tidak punya `Window`, jadi tiga pendekatan berikut dibandingkan:

| Opsi | Cara | Kelebihan | Kekurangan |
|---|---|---|---|
| A | Menu lapisan Compose (di dalam komposisi yang sama, tanpa jendela) untuk 3 menu di layar penuh video (⋮, kecepatan, trek audio) | tidak ada jendela baru, tidak ada perubahan fokus, tanpa kedip bar | harus menulis komponen menu sederhana; hanya 3 titik panggil |
| B | `DropdownMenu(properties = PopupProperties(focusable = false))` | perubahan kecil, pemakaian ulang menu yang ada | tombol Back tidak menutup menu; perilaku dismiss perlu diuji; belum tentu mencegah semua pengambilan fokus |
| C | Biarkan popup, terapkan ulang `hide` saat fokus jendela utama kembali | tanpa perubahan UI | bar tetap sempat muncul sesaat (kedip) |

Rekomendasi rancangan: **A untuk layar penuh video** (kasus yang Anda laporkan), **B atau C untuk menu di halaman Music/Lirik** setelah hasil verifikasi (bagian 2). Ini pertanyaan lanjutan untuk K3.

### 3.5 State dan penyimpanan
- State immersive berdiri sendiri (pengelola + saklar), tidak digabung dengan `orientationMode`, `fullscreen`, atau pengaturan Visualizer, dan tidak direset oleh rotasi atau perpindahan halaman.
- Kunci baru di `app_settings`: `immersive_music`, `immersive_lyrics`, `immersive_library` (`"1"`/`"0"`, bawaan `"0"`). Tidak ada kunci lama yang diubah; tanpa migrasi database.
- UI: satu bagian "Layar penuh imersif" di Pengaturan dengan tiga saklar.

## 4. Perilaku per halaman

| Halaman | Immersive | Catatan |
|---|---|---|
| Video Fullscreen | selalu | perilaku sekarang dipertahankan; menu dan dialog tidak memunculkan bar |
| Music Now Playing | saklar (bawaan mati) | konten melebar; bar sementara lewat geser dari tepi |
| Lirik dan Karaoke | saklar (bawaan mati) | termasuk tata letak lanskap hasil pewarisan |
| Library video | saklar (bawaan mati) | `NavigationBar` aplikasi tetap tampil |
| Halaman lain | tidak | tetap seperti sekarang |

Keyboard, dialog izin sistem, dan navigasi (gestur maupun 3 tombol) tidak diubah; bar sementara tidak disembunyikan paksa.

## 5. Daftar file (perkiraan)

Baru: `domain/ui/ImmersivePolicy.kt`, `domain/ui/ImmersiveRequests.kt`, `core/window/SystemBarsController.kt`, `core/window/ImmersiveWindow.kt`, tes `ImmersivePolicyTest`, `ImmersiveRequestsTest`.
Diubah: `MainActivity.kt` (pembungkus tipis, `onWindowFocusChanged`), `navigation/LocalifyApp.kt` (menyediakan pengelola), `feature/video/VideoFullscreenControls.kt` (mendaftar permintaan, tiga menu lapisan Compose, dialog dibungkus), `feature/video/VideoPlayerHost.kt` (tidak ada logika baru selain daftar), `feature/player/NowPlayingScreen.kt` dan halaman Lirik (mendaftar), `feature/video/VideoBrowser.kt` atau `VideoLibraryContent.kt` (mendaftar), `data/local/SettingKeys.kt`, repositori pengaturan, `feature/settings/SettingsScreen.kt` (tiga saklar).
Dialog yang dibungkus pada tahap ini: yang dipicu dari layar penuh video (`VideoScaleDialog`, `SubtitleDialog`, `BookmarkDialog`, `VideoInfoDialog`, `SongPickerDialog`, `VisualizerSheet`, `EqualizerDialog`) dan sheet di Now Playing/Lirik (`LyricsMenuSheet`, `VisualizerSheet`). Dialog di Pengaturan dan halaman non-immersive tidak disentuh.

## 6. Urutan kerja di dalam tahap 1 (tiap sub-tahap commit terpisah)

- **1a. Fondasi tanpa perubahan perilaku:** `ImmersivePolicy`, `ImmersiveRequests`, `SystemBarsController`, layar penuh video didaftarkan lewat pengelola. Hasil harus identik dengan sekarang. Uji JVM + uji perangkat layar penuh.
- **1b. Perbaikan menu dan dialog di layar penuh video:** verifikasi log, tiga menu lapisan Compose (opsi A), dialog dibungkus, penerapan ulang saat fokus. Ini menyelesaikan laporan navigation bar.
- **1c. Halaman lain:** saklar dan pendaftaran untuk Music, Lirik, Library video; bagian pengaturan.

Syarat lanjut: tiap sub-tahap lulus build dan tes JVM, dan uji perangkat dilaporkan terpisah.

## 7. Risiko, performa, dan rollback

| Risiko | Mitigasi |
|---|---|
| Regresi layar penuh video saat dipindah ke pengelola | 1a bertujuan identik; tes perangkat G-series dan layar penuh dijalankan ulang |
| Bar tidak pulih setelah dialog/menu | penerapan ulang saat fokus dan resume; wrapper dialog; opsi A untuk menu |
| Tata letak (insets) berubah di Music/Lirik/Library | bawaan nonaktif; uji Potret dan Lanskap, cutout, bar sementara |
| PiP | pengelola tidak mengubah apa pun saat PiP; diuji ulang |
| Activity dibuat ulang | penerapan ulang pada komposisi pertama; sumber state process-level |
| Performa/RAM/baterai | tidak ada beban terus-menerus; penerapan hanya saat perubahan; tanpa polling |

Rollback: tiap sub-tahap satu commit; `setVideoImmersive` lama dipertahankan di balik pengelola sampai 1b selesai, sehingga membatalkan 1c atau 1b tidak merusak layar penuh video. Tidak ada kunci lama yang diubah, jadi tidak ada migrasi untuk dibalik. Jangan memakai reset/clean/checkout destruktif.

## 8. Pengujian

- **JVM:** `ImmersivePolicy` (semua halaman x saklar), `ImmersiveRequests` (prioritas, lepas saat keluar, fallback), 754 tes baseline tetap lulus.
- **Perangkat (dilaporkan terpisah, belum dilakukan):** masuk/keluar di tiap halaman; bar sementara; menu ⋮, kecepatan, trek, dialog Subtitle/Bookmark/Skala/Info/Visualizer/Equalizer, sheet Lirik, keyboard, dialog izin; Music↔Video; Potret↔Lanskap; Fullscreen↔Kotak; Activity dibuat ulang; PiP; cutout; navigasi gestur dan 3 tombol; Equalizer/Visualizer/Lirik tidak berubah perilaku.

## 9. Keputusan yang diperlukan sebelum implementasi

- **D1.** Pendekatan menu di layar penuh video: opsi A (menu lapisan Compose) sesuai rekomendasi, atau B/C. Opsi "flag ke popup" tidak feasible untuk `DropdownMenu`.
- **D2.** Menu di halaman Music/Lirik: B atau C (diputuskan setelah verifikasi log) atau samakan dengan A.
- **D3.** Mode cutout saat immersive (`SHORT_EDGES`/`ALWAYS`) disetujui.
- **D4.** Bagian pengaturan "Layar penuh imersif" dengan tiga saklar disetujui.
- **D5.** Verifikasi log (bagian 2) dilakukan sebelum 1b.
- **D6.** Urutan 1a, 1b, 1c disetujui.
