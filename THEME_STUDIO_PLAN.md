# THEME STUDIO (Phase 10.1) — rencana pra-implementasi (diperbarui dengan keputusan D1–D8)

Status: DOKUMENTASI SAJA. Belum ada perubahan source, build, commit, tag, atau ZIP. Menunggu persetujuan pengguna untuk checkpoint (CLAUDE.md §1, §5) sebelum 10.1a. Audit awal: lihat percakapan 2026-11-26 (bagian A–J); ringkasannya ada di bagian 1 di bawah.

## 1. Temuan audit yang menjadi dasar
- Tema = satu `darkColorScheme` 7 token (`core/design/Theme.kt`), dipasang di `MainActivity`; tidak ada Light/Dynamic. Latar halaman = `Scaffold(containerColor = background)` di `LocalifyApp`.
- Pengaturan lain memakai `app_settings` (Room) dan SharedPreferences (`UiPrefs`); `datastore-preferences` 1.1.1 sudah dideklarasikan tetapi BELUM dipakai (Theme Studio = pemakai pertama).
- Warna hardcoded: 16 `Color(0x…)` (overlay video/feed) dan 99 `Color.Black/White` (scrim di atas video/foto): dipertahankan. Hanya ±5 referensi `background/surface` penutup layar penuh yang perlu ditinjau.
- Dapat dipakai ulang: `MaterialTheme.colorScheme`, `LocalWindowAlpha`/`windowTint` (tetap untuk transparansi window pemutar video, TIDAK diganti), `CoverContrast` (validator kontras), Coil + `ThumbnailMemoryCache`, `SystemBarsController` (ikon bar sistem untuk Light), pola `ImmersivePageEffect` (registrasi per halaman), `org.json` (tanpa dependensi baru).

## 2. Decision Log (final)
| # | Keputusan | Konsekuensi desain |
|---|---|---|
| D1 | Light Theme masuk 10.1a | Audit layar untuk asumsi latar gelap; ikon status/nav bar mengikuti mode; Visualizer, video player, Feed, overlay tetap memakai warna khususnya |
| D2 | DataStore (D-R16) tetap; pengaturan lain TIDAK dipindah dari Room | Berkas DataStore `theme_studio` berdiri sendiri; tanpa migrasi Room |
| D3 | System Photo Picker utama, SAF (`OpenDocument`) alternatif; URI persisten bila didukung | Gambar SELALU disalin ter-resize ke penyimpanan privat, jadi aplikasi tidak bergantung pada izin URI sumber; `takePersistableUriPermission` hanya dipanggil bila didukung (SAF) dan hanya untuk metadata "sumber asal" opsional. Tanpa izin baru |
| D4 | Dynamic Color opsional, API 31+ | Mode "Dinamis" memakai `dynamicDark/LightColorScheme` TETAP lewat satu `MaterialTheme.colorScheme`; kontrol aksen dimatikan di mode ini; disembunyikan di API < 31 |
| D5 | Halaman awal: Home, Search, Library, Settings, Detail; Sedang Diputar DITUNDA | Rute lain (Equalizer, Statistik, Trash) mengikuti global; Sedang Diputar, layar penuh video, PiP, Shorts, Feed, penampil foto tidak berwallpaper |
| D6 | Maks 10 wallpaper, sisi panjang maks 2048 px | Impor ke-11 ditolak dengan pesan; gambar lebih besar diperkecil saat impor |
| D7 | Export/Import hanya JSON konfigurasi, tanpa gambar | Impor dengan wallpaper hilang → warna latar + pesan, konfigurasi tetap valid (K-H) |
| D8 | Bottom Navigation dan Mini Player tetap opak | Scrim/keterbacaan hanya untuk konten halaman |

## 3. Koreksi teknis wajib (kebijakan)
1. Tanpa `runBlocking` di main thread untuk DataStore.
2. Tanpa flash tema: lihat 4.2.
3. Satu Theme Engine = `MaterialTheme.colorScheme`; tidak ada sistem warna/wallpaper kedua. Lapisan wallpaper hanya menggambar gambar di belakang konten; semua warna komponen tetap dari `colorScheme`.
4. Visualizer, video player, Media Feed, dan overlay yang butuh warna sendiri tidak disentuh.
5. Wallpaper asli pengguna tidak pernah diubah; yang disimpan = salinan ter-resize + parameter non-destruktif (crop, zoom, posisi, blur, brightness, opacity, saturasi, fit/fill).
6. Penghapusan wallpaper tidak boleh meninggalkan referensi menggantung (4.4).
7. Tanpa izin luas baru (Photo Picker/SAF cukup; `READ_MEDIA_IMAGES` yang sudah ada tidak dipakai Studio).

## 4. Arsitektur (diperbarui)
### 4.1 Lapisan
- `domain/theme/` (murni, dites JVM): `ThemeConfig`, `ThemePreset`, `BackgroundSpec`, `PageKey`, `ThemeJson` (parse/serialize + validasi + jepit), `ThemePalette` (turunan `onPrimary`/`onSurface` dari kontras), `WallpaperIndex` (aturan batas 10, referensi).
- `data/theme/`: `ThemeRepository` (DataStore `theme_studio`), `WallpaperStore` (berkas di `filesDir/wallpapers/`).
- `core/design/`: `LocalifyTheme` membaca `ThemeConfig` dan membangun `ColorScheme` (Dark/Light/Dinamis); `LocalThemeState` hanya membawa `ThemeConfig` + lapisan latar. Tidak ada token warna paralel.
- `feature/theme/`: `ThemeStudioScreen` (+ ViewModel), entri dari Pengaturan.
### 4.2 Tanpa flash tema (tanpa runBlocking)
`ThemeRepository` memuat konfigurasi asinkron di `Application.onCreate` (scope aplikasi). `MainActivity` menahan frame pertama dengan `ViewTreeObserver.OnPreDrawListener` sampai konfigurasi siap (batas waktu pengaman ±400 ms, lalu tema default Localify); `setContent` membaca nilai yang sudah ada dari `StateFlow` (tanpa menunggu di komposisi). Tanpa dependensi baru. Terbuka: jendela awal sistem (splash/`windowBackground` gelap) bisa tampak gelap sesaat pada pengguna Light; ditinjau di 10.1a dengan opsi `windowBackground` netral (lihat Risiko R1).
### 4.3 Lapisan wallpaper
Satu `Box` di akar `LocalifyApp` di belakang `Scaffold`; `Scaffold` dan halaman bersasaran memakai container transparan HANYA bila halaman itu punya wallpaper. Halaman dipetakan dari rute aktif ke `PageKey` (HOME, SEARCH, LIBRARY, SETTINGS, DETAIL). Pergantian halaman = crossfade satu lapisan (maks dua bitmap aktif). Scrim keterbacaan otomatis dari luminans rata-rata (dihitung sekali saat impor, disimpan di indeks) + batas minimum yang tidak bisa dilewati pengguna; validasi memakai `CoverContrast`. Adjustment tanpa blur lewat `ColorFilter`/`graphicsLayer` (tanpa recomposition per frame); blur dibakar ke satu varian berkas saat Apply (semua API); live preview blur memakai `RenderEffect` pada API 31+ dan pendekatan lebih kasar di bawahnya.
### 4.4 Wallpaper dan referensi
- Penyimpanan: `filesDir/wallpapers/{id}.webp` (sumber ter-resize), `{id}.t.webp` (thumbnail), `{id}.b.webp` (varian blur, hanya bila blur > 0). Indeks metadata (id, nama, ukuran, dimensi, luminans, waktu) ada di DataStore.
- Hapus wallpaper: bila direferensikan preset atau halaman, tampilkan daftar pemakai; pengguna memilih batal atau hapus. Saat dihapus, semua `wallpaperId` yang merujuknya diatur ke "tanpa wallpaper" dalam SATU penulisan atomik bersama indeks, lalu berkas dihapus. Konfigurasi yang memuat id tak dikenal (mis. hasil Import) dianggap "tanpa wallpaper" tanpa error dan tidak mengubah konfigurasi lain.
- Pembersihan yatim: berkas tanpa entri indeks dihapus saat Studio dibuka (tanpa pemindaian berat).
### 4.5 Prioritas
per-halaman (bila bukan "ikuti global") > wallpaper global > warna latar global > default Localify. Mode (Light/Dark/Dinamis) dan aksen SELALU global.

## 5. DataStore Schema (diperbarui)
Berkas `theme_studio` (Preferences DataStore):
| Kunci | Tipe | Isi |
|---|---|---|
| `schema` | Int | 1 |
| `active_preset` | String | id preset aktif (`localify_default` bawaan) |
| `user_presets_json` | String | JSON array preset buatan pengguna |
| `wallpapers_json` | String | JSON indeks wallpaper (maks 10) |
| `draft_json` | String? | draf Studio (opsional; dibuang saat Apply/Cancel) |

`ThemePreset` (JSON; preset bawaan hidup di kode, tidak disimpan):
```
{ id, name, mode: SYSTEM|LIGHT|DARK, dynamic: false,
  accent: "#RRGGBB",
  palette: { background, surface, surfaceHigh, textSecondary },   // null = turunan dari mode+aksen
  global: BackgroundSpec,
  pages: { HOME|SEARCH|LIBRARY|SETTINGS|DETAIL: BackgroundSpec | null } }  // null = ikuti global
BackgroundSpec { color?: "#RRGGBB", wallpaperId?: String,
  fit: FIT|FILL, zoom: 1.0..4.0, offsetX/Y: -1..1,
  blur: 0..25, brightness: -50..50, opacity: 0..100, saturation: 0..200 }
WallpaperMeta { id, name, w, h, bytes, luma: 0..1, addedAt, hasBlurVariant }
```
Semua nilai dijepit saat parse. `dynamic=true` hanya berlaku di API ≥ 31 (selain itu diabaikan). Export = `{schemaVersion, preset(s)}` tanpa gambar dan tanpa `wallpapers_json`; Import memvalidasi versi, menjepit nilai, menolak yang korup, dan mengganti `wallpaperId` yang tidak ada dengan warna.

## 5b. Status implementasi 10.1c (wallpaper store)
Selesai: `WallpaperStore` (impor Photo Picker/SAF, resize 2048 px, thumbnail 320 px, WebP; berkas `{id}.webp` dan `{id}.t.webp`), indeks `wallpapers_json` di DataStore (maks 10), Gallery di Studio, hapus atomik (indeks + referensi preset dalam satu transaksi). Varian blur (`{id}.b.webp`) belum dibuat (10.1d).

## 5c. Status implementasi 10.1d
Selesai: layer global di belakang Scaffold transparan, scrim berwarna latar tema (35-85%) dari luminans terhadap teks sekunder, pratinjau draf, Apply/Batal/hapus. Penyesuaian gambar (crop/zoom/blur/dst.) dan per halaman BELUM (menyusul).

## 5d. Status implementasi 10.1e
Selesai: per halaman (HOME/SEARCH/LIBRARY/SETTINGS/DETAIL) + FEED + NOW_PLAYING (tambahan atas permintaan pemilik), prioritas halaman > global > tema, validasi berkas, UI Studio. Keputusan D8 diganti: bar bawah dan mini player semi-transparan di atas wallpaper; ListItem transparan.

## 5e. Status implementasi 10.1f
Selesai: simpan sebagai preset, pilih/terapkan, ganti nama, duplikat (konfigurasi penuh), hapus dengan konfirmasi (wallpaper tidak disentuh), kembalikan default; validasi nama unik; batas 50; semuanya transaksi DataStore tunggal tanpa penyimpanan kedua. Belum: Export/Import (10.1g), QA (10.1h).

## 6. Pembagian subfase (diperbarui)
| Sub | Isi | Bergantung |
|---|---|---|
| 10.1a | `ThemeConfig` + JSON + `ThemeRepository` (DataStore) + `LocalifyTheme` dinamis (Dark/Light/Dinamis API 31+) + preset bawaan + ikon bar sistem sesuai mode + gerbang frame pertama (4.2) + audit/perbaikan layar berasumsi gelap. Belum ada UI Studio | – |
| 10.1b | Layar Studio: mode, Dinamis, aksen, palet, warna latar, Apply/Cancel, live preview, Kembalikan default | a |
| 10.1c | `WallpaperStore`: Photo Picker + SAF, salin ter-resize (≤2048 px), thumbnail, luminans, galeri, batas 10, hapus aman (4.4), pembersihan yatim | a |
| 10.1d | Lapisan wallpaper global + scrim + adjustment + live preview | b, c |
| 10.1e | Background per halaman (5 halaman) + prioritas | d |
| 10.1f | Manajemen preset (buat, simpan, ganti nama, hapus, terapkan) | b |
| 10.1g | Export/Import JSON + validasi + wallpaper hilang | d, e, f |
| 10.1h | QA: jank, PSS, rotasi, regresi (Immersive, PiP, Feed, playback), keterbacaan | semua |
Tidak ada pekerjaan yang sudah tersedia di kode: yang dipakai ulang tercantum di bagian 1 dan tidak dibangun ulang. Sedang Diputar ditunda (bukan bagian subfase ini).

## 7. Risiko yang masih terbuka
- R1 Flash tema pada jendela awal sistem (starting window gelap) bagi pengguna Light; gerbang frame pertama tidak mencakupnya. Perlu uji perangkat; opsi: `windowBackground` netral atau pengingat mode di preferensi kecil (tetap bukan runBlocking).
- R2 Light Theme: layar yang diam-diam mengasumsikan gelap; hanya ditemukan lewat uji tiap layar.
- R3 Keterbacaan wallpaper ramai (daftar, lirik di Detail/Library); mengandalkan scrim + batas minimum + uji manual.
- R4 Memori: ±10,6 MB per bitmap layar; crossfade memegang dua; perlu diukur.
- R5 Photo Picker: URI tidak dijamin persisten; ditangani dengan salinan, tetapi alur SAF alternatif perlu diuji di API 26–29.
- R6 Container opak di halaman (±5 titik) dan sheet/dialog (24 berkas) yang menutupi/menimpa wallpaper; ditinjau di 10.1d.
- R7 Perubahan akar aplikasi (`LocalifyTheme`/`LocalifyApp`) berisiko pada Immersive, PiP, Feed, transisi Music↔Video.
- R8 `allowBackup="true"` (K3): konfigurasi tema bisa ikut Auto Backup Google; keputusan terpisah di 10.6.
- R9 Dynamic Color hanya bisa diuji di perangkat API 31+ (X6815D = Android 13: tersedia; API < 31 tidak teruji).

## 8. Kesiapan
Rancangan siap masuk checkpoint (branch, HEAD, status tree, tag, Full Source ZIP + verifikasi, lalu laporan pra-implementasi). Belum dilakukan; menunggu persetujuan pengguna.
