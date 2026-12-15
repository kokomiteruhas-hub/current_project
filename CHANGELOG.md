# CHANGELOG

## History: angka header hari naik setiap media dibuka
- Header hari ("N x video · M x musik diputar") kini bertambah +1 begitu lagu, video, atau Shorts mulai diputar (dibuka), tanpa ambang 30 detik atau aturan video pendek. Jeda lalu lanjut tidak menghitung ulang; membuka lagi media yang sama dihitung lagi. Pemulihan item utama setelah Shorts tetap tidak dihitung. Hanya `WatchHistoryRecorder` yang berubah (kode penghitung waktu di sana dihapus); hitungan "N x diputar" di kartu video (playCount resmi, aturan 30 detik), Statistik, dan rekomendasi tidak disentuh. Angka lama di database tidak diubah.
- Diuji: build dan tes unit saja; perilaku di HP diuji sendiri oleh pengguna.

## HUD video: sembunyi otomatis ditunda selama jari menyentuh
- Selama ada jari yang menekan layar saat HUD layar penuh tampil (tombol, geser baris alat, slider, dll.), HUD tidak disembunyikan walau durasi tampil sudah lewat; hitungan durasi dimulai lagi dari awal saat jari terlepas. Pengamat sentuhan (`HudTouchElement`) memakai lintasan Initial tanpa mengonsumsi event dan berbagi event dengan lapisan di bawahnya, jadi gestur dan ketuk layar tidak berubah. Pengecualian lama (menu terbuka, umpan balik gestur, seek bar) tetap.
- Diuji di HP: ditahan 9 dtk di area HUD dengan durasi bawaan, HUD tetap tampil sampai jari dilepas. BELUM TERVERIFIKASI: ketepatan hitungan ulang setelah dilepas (hanya dipastikan HUD tetap tampil saat ditekan), dan sentuhan jari asli.

## Pratinjau di pengaturan Subtitle video (portrait + landscape)
- Dialog Subtitle kini memakai `VideoMenuWindow` (jendela yang sama dengan Peningkat Video: tombol tutup, transparansi pilihan pengguna) dan punya grup "Pratinjau": kotak latar putih dengan baris contoh Jepang dan Korea (waktu per kata) plus satu baris subtitle kedua, digambar dengan penggambar baris yang sama seperti lapisan subtitle video. Ukuran, warna, huruf, latar, "Jarak", Mode Normal/Karaoke, Renderer, dan Romaji berubah seketika; Karaoke beranimasi berulang hanya selama dialog terbuka. Tidak mengubah subtitle video atau data apa pun.
- Layar sempit: pratinjau tersemat di atas isi yang menggulir (`VideoMenuWindow` punya parameter baru `pinnedTop`, bawaan null sehingga Peningkat Video tidak berubah). Layar lebar (landscape, >= 600 dp): dua kolom, kiri pengaturan menggulir, kanan pratinjau tetap terlihat.
- Diuji di HP (portrait; landscape sebelum perbaikan tinggi kotak pratinjau). Perbaikan terakhir tinggi kotak landscape hanya dikompilasi, belum dilihat di layar (pengguna menguji sendiri).

- Pengaturan > Data dan penyimpanan > Diagnostik (layar baru, hanya memantau Localify dan perangkat): kartu RAM perangkat dengan bar horizontal (biru = Localify, oranye = aplikasi lain, abu-abu = bebas; `ActivityManager.MemoryInfo` + `Debug.MemoryInfo` proses sendiri) dan kartu daya perangkat PERKIRAAN dari arus x tegangan baterai (`BatteryManager`, tanpa izin), rata-rata 5 pembacaan; tampil dalam mA (seperti aplikasi Ampere, bawaan) atau W, berganti dengan mengetuk kartu daya. Satuan arus dinormalkan (mikro/miliampere), tanda arus diabaikan; saat mengisi daya angka = arus bersih ke baterai (label berubah). Pembacaan tiap 1 detik HANYA selama layar terbuka (collectAsStateWithLifecycle). Tidak ada CPU/GPU/daya per aplikasi (tidak tersedia untuk aplikasi biasa). Warna kartu dari MaterialTheme (Theme Studio) kecuali oranye aplikasi lain (tetap). `domain/diagnostics`, `data/diagnostics/DiagnosticsSampler`, rute `diagnostics`. +7 tes. Diuji di HP: layar tampil, RAM dan daya terbaca (daya sesuai kisaran Ampere: sekitar 0,7-0,8 W pada 200 mA x 3,9 V). BELUM diuji setelah perbaikan bar proporsional dan mode mA: tampilan akhir, ketuk ganti satuan, perangkat tanpa pembacaan arus. Checkpoint: tag `checkpoint/pre-diagnostics`.

## Folder berbasis jalur berkas dengan penjelajah sendiri (Settings > Aturan folder > "Tambah folder tersembunyi")
- Revisi tampilan: tombol dipindah tepat di bawah saklar "Sertakan Folder Tersembunyi dan .nomedia" di Aturan folder dan dinamai "Tambah folder tersembunyi"; dialog kecil di tengah (gaya MX Player: "(Folder indukan)", tombol OKE). Daftar HANYA memuat folder bertitik / ber-.nomedia yang berisi musik atau video (subfolder di dalamnya ikut); folder biasa muncul tanpa kotak centang hanya sebagai jalan menuju folder tersembunyi yang punya media. Teruji di HP (internal: `Recordings` > `.Foldera` tercentang). Belum diuji: waktu muat pada kartu SD sangat besar.
- Tombol awal membuka penjelajah folder Localify (layar penuh, gaya "Pilih folder" MX Player): daftar volume (internal / kartu SD), tiap folder punya kotak centang tiga keadaan (centang / sebagian / kosong), folder bertitik dan ber-`.nomedia` ikut tampil. Mengatasi akar kartu SD yang tidak bisa dipilih lewat SAF di Android 13. Memakai izin Semua Berkas yang sudah ada di manifest (tombol "Beri izin" bila belum diberikan); tanpa izin baru, tanpa INTERNET.
- Folder tersembunyi (titik / `.nomedia`) bersifat opt-in: baru diindeks bila dicentang eksplisit (saklar global dinyalakan otomatis). Folder biasa mengikuti bawaan lama. Centang/lepas centang ditulis sebagai Folder Rule (`FolderPermission`, scope ALL); "Selesai" memicu `rescanAll()`.
- `FileTreeSource` (walker `java.io.File`, URI `file://`, pelindung siklus, lewati `Android/data` dan `Android/obb`; akar tak terbaca = galat tanpa menandai hilang). `CanonicalKey` mengenali `file://` agar penggabungan kembar, pemindahan, Sampah, dan ganti nama tetap bekerja. `FileScanPolicy` dan `FileFolderChoice` murni dan dites. Rename `file://` didukung; Hapus/Sampah untuk baris tanpa id MediaStore menampilkan pesan, Bagikan `file://` gagal dengan toast (keterbatasan terdokumentasi).
- Uji HP (Infinix, Android 13, rilis tertandatangani): penjelajah menampilkan internal dan kartu SD termasuk folder bertitik; `.jb` + `.NewJ` dicentang = 23 video baru (cocok MX Player); `Recordings/.Foldera` dicentang = 23 video baru lagi (total 2644); dilepas = "23 video tidak tersedia" (tidak dihapus, total 2621); dicentang lagi = pulih 2644, 0 baru. Kotak centang diperbarui langsung. Unit test: 1678 lulus, 0 gagal.
- BELUM TERVERIFIKASI: ganti nama baris `file://` di HP, perilaku saat izin Semua Berkas dicabut, duplikat dengan akar SAF `Movies` pada folder yang sama, performa kartu SD penuh, sentuhan jari asli vs adb, navigasi gestur.

## Saklar global "Sertakan Folder Tersembunyi dan .nomedia" (pemindaian SAF)
- Settings > Folder musik: satu saklar global (bawaan MATI) menyertakan folder berawalan titik (`.JAVB`, `.jb`, ...) dan folder ber-`.nomedia` beserta subfoldernya pada SEMUA folder SAF terdaftar. Disimpan di `app_settings` (`scan_include_hidden`), tanpa migrasi Room dan tanpa izin baru.
- `DirectoryPolicy.decide(..., includeHidden)` dan `shouldDescend`, diteruskan `LocalScanRepository.scanFolder` -> `SafTreeSource.enumerate` -> `AudioFileWalker.walk`; walker kini punya pelindung siklus (ID dokumen ditelusuri sekali). Saklar OFF = perilaku D4 lama persis; MediaStore tidak diubah; Folder Rules tetap berlaku.
- Mengubah saklar memicu `rescanAll()`. Saklar dimatikan: item folder tersembunyi hanya ditandai `isMissing` (tidak dihapus) dan pulih saat saklar dinyalakan lagi.
- Keterbatasan SAF terbukti di Android 13 (Infinix X6815D): akar kartu SD TIDAK bisa dipilih ("Tidak dapat menggunakan folder ini"); folder di dalamnya bisa (mis. `Movies`, folder bertitik di akar dipilih satu per satu). Sistem picker mendaftar folder bertitik dengan benar.
- Uji HP (kartu SD 01CA-D220, folder `Movies` + fixture `.nomedia` sementara, sudah dihapus): OFF = 5 video, `.nomedia` dilewati; ON = `.audiobooks` 62, `.audiobooks 2_0` 18, `.javb` 34, `.video downloader` 5, fixture 2 (subfolder ikut); OFF lagi = "121 video tidak tersedia" tanpa dihapus; ON lagi = pulih (2583 video); tersimpan setelah restart; video dari folder tersembunyi dapat diputar. 1649 unit test lulus. BELUM TERVERIFIKASI: pemindaian akar internal, iterasi SD card besar penuh (ribuan file), Folder Rules mengecualikan folder tersembunyi di HP.

- Pengaturan > Data dan penyimpanan > Pemakaian penyimpanan (layar baru): total ruang yang dipakai Localify, bilah warna per jenis (thumbnail video, sampul lagu, wallpaper, lainnya), dan baris per jenis. Thumbnail video dan cache sementara bisa dibersihkan (konfirmasi dulu, menyebut ukuran yang dibebaskan, pesan hasil dari selisih ukuran terukur); sampul lagu dan wallpaper hanya dilihat (ikon gembok). Penghapusan HANYA di bawah `cacheDir` (`data/storage/StorageFiles`, murni java.io.File): filesDir, basis data, folder `tag_work`, dan berkas yang diubah < 1 menit tidak pernah dihapus. Warna dari `MaterialTheme.colorScheme` (Theme Studio), latar kartu ikut `windowTint` (Transparansi window), dialog `ImmersiveAlertDialog`, `ImmersivePageEffect(SETTINGS)`. Rute `storage_usage`. +5 tes (1645 lulus). Diuji di HP: layar dan angka tampil sesuai sketsa, konfirmasi muncul, pembersihan thumbnail menurunkan ukuran ke 0 KB. BELUM diuji: pembersihan cache sementara dengan isi nyata, ukuran besar (GB), pesan hasil setelah perbaikan (cache thumbnail kosong saat uji), layar lanskap. Checkpoint: tag `checkpoint/pre-storage-usage`; baris lama "Cache thumbnail video" di Pengaturan tetap ada.

- Notifikasi rekomendasi: (1) waktu kirim ACAK, bukan tiap 60 menit: rantai pekerjaan WorkManager sekali-jalan dengan penundaan acak 45-180 menit (rata-rata sekitar 2 jam) yang dijadwalkan ulang tiap siklus (`RecommendationScheduler.scheduleNext`, dua nama unik bergantian; jadwal periodik lama dibatalkan); (2) JAM SUNYI 00.00-05.00 waktu lokal: tidak dikirim, dan penundaan yang jatuh di jam itu dimajukan ke 05.00 + 0-60 menit acak (`domain/reco/RecommendationTiming`, murni); (3) maksimal 10 per hari (sebelumnya 3). Aturan lain tidak berubah: hanya saat Localify TIDAK terlihat di layar (terlihat/PiP = ditahan tanpa memakai kuota; siklus berikutnya tetap acak). Teks pengaturan diperbarui. +3 tes waktu, tes kuota disesuaikan ke 10. BELUM diuji di HP: pengiriman nyata di latar belakang (butuh menunggu), rantai setelah reboot, Doze. Checkpoint: tag `checkpoint/pre-reco-schedule`.

- Minimize Sedang Diputar lewat geseran singkat dihaluskan: kecepatan lepas jari kini dibawa ke animasi (pegas kritis, kekakuan 380; sebelumnya tween 110-300 ms dari kecepatan nol sehingga berhenti dulu lalu melaju), termasuk saat batal dan kembali (pegas 500). Tombol panah/Back tetap tween. Berlaku untuk video dan musik (kotak video mengikuti progres yang sama). `VideoUi.minimizeReleaseVelocity`, `LocalifyApp.minimizeNow`, `NowPlayingScreen` (lepas jari). Diuji di HP: geseran singkat 90 ms dari header, rekaman layar memperlihatkan kotak video bergerak kontinu ke jendela mini tanpa jeda. BELUM diuji: batal (geser lalu kembali), musik, geseran lambat. Checkpoint: tag `checkpoint/pre-minimize-fling`.

- Pemutar MUSIK: geser tegak di sepertiga KANAN sampul mengatur volume (seperti gestur volume di pemutar video: bilah di tepi kanan, langkah sama, volume stream musik). Hanya geseran dominan tegak melewati ambang sentuh yang diambil alih; ketukan, chip Visualizer, dan gulir tidak terganggu. `NowPlayingScreen.albumVolumeGesture`. BELUM diuji: mode gulir (sampul di dalam kolom), mode Visualizer melingkar. Checkpoint: tag `checkpoint/pre-album-volume`.

- Minimize pemutar MUSIK: ukuran layar TETAP (tidak mengecil), ikut turun bersama jari/animasi dan mulai memudar setelah 65 % geseran lalu makin pudar semakin ke bawah (alpha = 1 - (progres - 0,65) / 0,35; turun 45 % tinggi layar); durasi tombol/Back 180-440 ms. Pemutar VIDEO tidak berubah. `LocalifyApp.kt` lapisan Sedang Diputar + `minimizeNow`. BELUM diuji: Back, beralih musik/video saat animasi. Checkpoint: tag `checkpoint/pre-music-minimize`.

- Media Feed (potret): geser ke BAWAH di area kotak video mini menutup panel dan kembali ke Sedang Diputar, sama seperti menyeret handle (pegas dan kecepatan lepas yang sama). Hanya saat feed terbuka penuh; ketukan dan tombol tetap berfungsi, hanya geseran vertikal yang melewati ambang sentuh dan dominan vertikal yang diambil alih. `VideoUi.feedDrag` (jembatan) diisi `MediaFeedLayer`, dipakai `FeedMiniOverlay`. Diuji di HP: geser dari video menutup panel. BELUM diuji: sentuh tombol/ketuk setelah perubahan, video lanskap, geser ke atas. Checkpoint: tag `checkpoint/pre-feed-video-swipe`.

## History: total putaran per hari di header (Room v14)
- Header tiap hari (Hari ini, Kemarin, hari-hari sebelumnya) menampilkan total putaran hari itu di sisi kanan: "N video · M lagu diputar" (video termasuk Shorts; jenis bernilai 0 dihilangkan; satu jenis saja: "N video diputar"). Dihitung dari SELURUH riwayat per hari (agregat DB `observeDayTotals`, bukan hanya baris yang sedang dimuat) dan ikut berubah langsung lewat Flow; disembunyikan saat mencari karena daftar sudah difilter.
- Aturan hitungan putar video di bawah 30 dtk DISAMAKAN di semua tempat: `PlayTimeCounter.addPlaying(delta, durasi)`; durasi < 30 dtk (berapa pun) tercatat di separuh durasi (min 1 dtk), tanpa menunggu selesai/looping; dipakai `VideoProgressTracker` (playCount, riwayat, Statistik, rak Home) dan History. Video >= 30 dtk tetap 30 dtk. +1 tes (1637 lulus). Checkpoint: tag `checkpoint/pre-shortvideo-rule`.
- Untuk itu tiap baris menyimpan `plays` (berapa kali media diputar pada hari itu): `WatchHistoryRecorder` menghitung `plays` SENDIRI (mandiri; tidak ada kait ke `playCount`/riwayat lagu/Statistik, dan tidak mengubahnya) dengan SYARAT yang sama: video biasa = 30 dtk waktu putar nyata lewat instance `PlayTimeCounter` terpisah (video pendek < 30 dtk, mis. 5/10/15 dtk: khusus History, tercatat begitu diputar separuh durasinya, min 1 dtk, tanpa menunggu selesai), lagu = saat mulai diputar, Shorts tidak dihitung; baris yang baru dicatat = 0 sampai syarat terpenuhi; baris lama = 1 (jumlah putar harian sebelum perubahan ini tidak dapat direkonstruksi). `MIGRATION_13_14`: ALTER TABLE ADD COLUMN plays (DEFAULT 1) + indeks `day`; skema 14 diekspor; data pengguna utuh (diuji: pembaruan di atas data pengguna di HP). Backup/Restore ikut membawa `plays` (opsional di JSON; restore memakai MAX). `HistoryRules.totalsLabel` + 1 tes; seluruh suite 1636 lulus. Dilihat di HP: header "Hari ini" menampilkan "243 video · 6 lagu". Checkpoint: tag `checkpoint/pre-history-daycount`.

## Shorts: skala video dikunci "Pas ke Layar"
- Selama sesi Shorts skala video selalu `VideoScaleMode.FIT` (Pas ke Layar): mode skala pilihan pengguna (Potong/Rentangkan/100%/Kostum) tidak berlaku, cubit zoom dimatikan (`allowZoom = !shorts`, `GestureSettings.zoom = false`), zoom/geser diabaikan (`onTransform`). Pengaturan skala global pengguna TIDAK diubah dan berlaku lagi di luar Shorts. Halaman tetangga (`ShortsPeek`/`ShortsCover`) ikut memakai FIT sehingga bingkainya sama. Checkpoint: tag `checkpoint/pre-shorts-fixed-scale`. Uji: build rilis berhasil dan Shorts terbuka tanpa crash; BELUM diuji: cubit zoom saat mode skala global bukan Pas ke Layar.

## Sedang Diputar (video): ikon pojok kanan bawah kotak video = Peningkat Video
- Ikon Layar penuh di pojok kanan bawah kotak video Sedang Diputar diganti ikon Peningkat Video (`EnhanceHudButton`: ketuk = ON/OFF, tahan = buka jendela pengaturan dengan sampel, ikon aksen bila efek aktif; hanya bereaksi setelah chip terlihat seperti chip lain). Masuk layar penuh tetap lewat ketuk dua kali di tengah, geser ke atas dari area di luar video, dan HUD. Checkpoint: tag `checkpoint/pre-np-enhance-chip`. Dilihat di HP: ikon tampil (aksen); ketuk/tahan di lokasi ini belum diuji.

## Peningkat Video: sampel perubahan, ikon ketuk/tahan, tata letak landscape
- **Sampel (`EnhanceSample`, `domain/video/EnhanceSample.kt`):** jendela Peningkat Video menampilkan thumbnail video yang sedang dibuka sebagai "Asli" dan "Hasil" berdampingan, berubah langsung mengikuti sakelar/slider/preset. Hasil dihitung di CPU (port rumus shader: denoise bilateral, unsharp luma, brightness/gamma, kontras S-curve, vibrance) pada gambar <= 360 px di luar main thread; murni JVM, 7 tes (`EnhanceSampleTest`). Perkiraan; hasil di video bisa sedikit berbeda; HDR tidak diproses. Tidak ada gambar yang disimpan.
- **Ikon (HUD video dan bar atas HUD Shorts):** ketuk = peningkat ON/OFF (master), tahan = buka pengaturan, seperti Visualizer; toast petunjuk bila dinyalakan tanpa efek aktif.
- **Landscape:** `VideoMenuWindow(rightPinned)`: kolom kiri (pengaktif, preset, efek) menggulir, kolom kanan (sampel) tetap di tempat; tinggi sampel mengikuti rasio gambar (maks. 300 dp). Potret tidak berubah (pengaktif, sampel, efek). HUD video lama juga tidak lagi muncul di belakang dialog saat Shorts. Checkpoint: tag `checkpoint/pre-enhance-sample`, `checkpoint/pre-enhance-tap-hold`. Pengguna menguji sendiri di HP dan berhasil.

## Shorts: bisa langsung digeser lagi + daftar Feed tidak ikut bergulir
- **Geser beruntun:** sebelumnya geseran baru diabaikan selama transisi menunggu frame pertama item baru. Kini `ShortsSlide.release` hanya menunggu sampai item baru terpasang (puluhan ms), lalu menaruh penutup frame pertama (`VideoUi.shortsCoverId` + `ShortsCover` di atas permukaan video, ikut bergeser bersama halaman) dan langsung `busy = false`; persiapan frame pertama berlangsung di latar (`coverUntilReady`) lalu penutup dilepas. Penutup dibersihkan saat sesi Shorts berakhir. Di HP: tiga geseran berjarak ~450 ms semuanya terdaftar (4 judul berbeda terhitung dari rekaman layar). Checkpoint: tag `checkpoint/pre-shorts-fastswipe`.
- **Daftar Feed di belakang tidak bergulir:** `userScrollEnabled` LazyColumn Beranda/Media Player (`FeedList`) dan grid tab Shorts dimatikan selama layar penuh Shorts aktif, dan Host menyerap semua sentuhan selama Shorts layar penuh. Di HP (tab Shorts): setelah buka Shorts, geser 4 kali, kembali, grid identik dengan sebelumnya (selisih piksel 0). Beranda dan Feed Media Player memakai kode yang sama (`FeedList`), belum diuji terpisah di HP.

## Shorts dari rak Beranda Home: antrean acak (maks. 20 berikutnya) + Favorit khusus Shorts
- **Antrean acak:** Shorts yang dibuka dari rak Shorts tab Beranda Home kini memutar video yang diketuk lalu maksimal 20 Shorts ACAK dari seluruh video portrait (`MediaFeedViewModel.randomShortsQueue`, sumber `portraitIds` yang ikut diperbarui saat video baru dipindai), diacak ulang tiap dibuka; bukan lagi isi rak yang sedang tampil. Karena antrean tetap, geser prev kembali ke Shorts yang baru dilihat (riwayat tetap ada); di Shorts pertama yang dibuka prev menampilkan "Awal antrean Shorts". Media Player tetap memakai isi rak seperti sebelumnya. Checkpoint: tag `checkpoint/pre-random-home-shorts`.
- **Favorit khusus Shorts:** tombol Favorit di HUD Shorts (hanya di sesi Shorts) menyimpan ke playlist bawaan baru "Favorit Shorts" (`PlaylistKind.SHORTS_FAVORITES`, anggota di tabel item; dibuat otomatis oleh `VideoPlaylistRepository.setShortsFavorite`/`ensureSystem`; tanpa migrasi). Terpisah dari Favorit biasa dan tidak dihitung sebagai "Simpan" (`inPlaylists`), tidak muncul di sheet "Simpan ke playlist" (`isSaveTarget`). Muncul di bagian Playlist Video Home. Checkpoint: tag `checkpoint/pre-shorts-favorites`.
- Uji: seluruh unit test lulus, build rilis berhasil; di HP: ketuk Favorit di Shorts -> hati merah, "Simpan" tidak aktif, kartu "Favorit Shorts - 1 video" muncul di Playlist Video. BELUM diuji di HP: perilaku acak Beranda (pembukaan dari rak Beranda tidak sempat dicapai lewat adb), geser prev, mencabut favorit (ketuk lagi), isi halaman detail playlist Favorit Shorts, backup/restore playlist baru.

## HUD Shorts gaya YouTube Shorts (`ShortsHud`)
- Sesi Shorts kini punya HUD sendiri yang SELALU tampil (tanpa auto-hide): bar atas "Shorts" + tombol mute (speaker, memakai `setAudioDisabled`) + menu ⋯ (membuka menu video yang ada); kolom aksi kanan Favorit (hati, merah bila favorit), Simpan ke playlist (aksen bila sudah di playlist), Detail (Informasi video); judul maks. 2 baris di kiri bawah; garis progres tipis di tepi bawah; tombol kembali tetap di pojok kanan bawah. Semua aksi memakai fungsi yang sudah ada (`LocalVideoPlaylistUi`, menu ⋮, dialog info), tidak ada sistem baru.
- Ketuk layar = putar/jeda (ikon putar/jeda sesaat di tengah), bukan lagi menampilkan/menyembunyikan HUD; double-tap lompat dan gestur lain tidak diubah. HUD video lama TIDAK pernah tampil di Shorts (dipaksa tersembunyi), sehingga HUD lama yang muncul sendiri saat geser (laporan pengguna) tidak terjadi lagi; teks sisa waktu di pojok juga disembunyikan di Shorts.
- **Status bar di Shorts:** `SystemBarsController.setStatusPeek` (baru) menampilkan HANYA status bar (hitam, ikon terang) selama sesi Shorts di mode HIDDEN_ALL; bar navigasi tetap tersembunyi; dibersihkan otomatis saat Shorts ditutup/mode berubah dan tidak mengganggu `setHudPeek` video biasa. Terlihat di HP (jam dan ikon status di atas Shorts); kembali ke feed memulihkan tampilan semula.
- Uji: build rilis berhasil; di HP: HUD baru tampil, ketuk menampilkan ikon jeda, geser ke Shorts berikutnya mempertahankan HUD baru (tanpa HUD lama), mute/⋯/Favorit/Simpan/Detail terlihat. BELUM diuji fungsinya: ketukan masing-masing tombol (mute, ⋯, favorit, playlist, detail), tombol kembali, dan rotasi.

## Geser Shorts gaya YouTube Shorts: item berikutnya/sebelumnya ikut terlihat dan mengikuti jari
- Referensi pengguna: video layar `WhatsApp Video 2026-12-10 at 16.10.18.mp4` (frame dibaca lewat OpenCV; halaman tetangga menempel di tepi video aktif dan bergerak bersama jari, bisa ditahan di tengah, lalu dilepas = pindah atau kembali).
- `ShortsPeek` (baru, `feature/video/ShortsPeek.kt`): selama geser, thumbnail Shorts BERIKUTNYA (geser ke atas) atau SEBELUMNYA (geser ke bawah) digambar tepat menempel di tepi video aktif dan ikut bergerak (`graphicsLayer.translationY` dari `VideoUi.shortsSlide`, tanpa recomposition per frame). Hanya gambar diam: tetap satu ExoPlayer/satu TextureView, tidak ada pemutar baru. Thumbnail tetangga dipra-muat ke `ThumbnailMemoryCache` (kunci `peek:<id>`) saat item aktif berganti, jadi langsung tampil. Id tujuan dikunci sekali saat geseran dimulai (tidak ikut berubah ketika antrean maju di tengah transisi).
- `ShortsSlide.release`: setelah video lama keluar dan item baru terpasang (+ jeda frame pertama), video langsung menggantikan halaman tetangga pada frame yang sama (`snapTo(0)`); animasi "masuk dari sisi berlawanan" yang kedua dihapus karena halaman tetangga sudah berada di tempatnya. Ambang lepas, resist di ujung antrean, spring kembali, dan auto-next tidak berubah (auto-next ikut mendapat efek yang sama). `VideoPlayerViewModel.thumbnailPath` ditambahkan.
- **Perbaikan getar dan terasa berat (laporan pengguna):** (1) Akar getar: pointerInput geser Shorts berada di dalam layer yang ikut bergeser (`graphicsLayer.translationY`), sehingga posisi sentuh LOKAL berubah tiap layer bergeser (umpan balik). Kini dy dan kecepatan dihitung dalam koordinat layar (posisi lokal + `positionInRoot` node gestur, yang memuat translasi layer). (2) `ShortsSlide.drag` menulis `VideoUi.shortsSlide` sinkron (tanpa coroutine `snapTo` per event) agar halaman tidak tertinggal dari jari; `release` melanjutkan dari nilai itu. (3) Lepas jari memakai pegas (kekakuan 700) dengan kecepatan awal = kecepatan jari (sebelumnya tween 170 ms mulai dari nol, terasa kaku), pegas kembali juga membawa kecepatan; jeda frame pertama 90 -> 50 ms.
- **Transisi mulus (laporan pengguna, rekaman layar dianalisis frame demi frame):** (1) Gambar halaman tetangga kini FRAME PERTAMA video itu (MediaMetadataRetriever, diperkecil 540x960, cache 6 gambar, cadangan thumbnail), bukan poster thumbnail yang berbeda dari frame awal; bingkainya memakai `VideoScale.layout` dan mode skala yang sama dengan video asli. Saat video menggantikannya isinya identik (terverifikasi di rekaman). (2) Ujung geseran sebelumnya terbaca sebagai ketukan oleh detektor gestur di bawah (posisi dibaca di dalam layer yang bergeser): menjeda video, memunculkan ikon jeda, dan memunculkan HUD lama. Kini geseran dikonsumsi dan `ShortsSlide.recentSwipe` (600 ms) memblokir ketukan palsu. (3) Penantian pindah item: sampai 2,5 dtk untuk id berganti (di HP uji hanya 16 ms), lalu menunggu penanda frame pertama pemutar (`VideoFirstFrame`, dari `onRenderedFirstFrame` di service) ATAU posisi putar bergerak >= 60 ms, maksimal 450 ms; gagal pindah = halaman lama dikembalikan (tidak lagi menukar ke video lama). Ikon putar/jeda dipindah state-nya ke kontrol sehingga hanya muncul karena ketukan pengguna. Tahan thumbnail rata-rata sekitar 0,6 dtk setelah geser di HP uji.
- **Ikon alat di HUD Shorts (pilihan pengguna lewat kuesioner):** kolom kanan kini Favorit, Simpan, Detail, **Visualizer** (ketuk = ON/OFF, tahan = pengaturan, aksen bila aktif) dan **Equalizer**; **Peningkat Video** (ikon di bar atas, sebelum mute dan menu). Semua memakai dialog/viewmodel yang sudah ada.
- **Ambang pindah Shorts 45%:** `ShortsSlide.passes(dy, velocity, hasTarget, height)` lolos bila digeser >= 45% tinggi layar (next maupun prev); lemparan cepat searah tetap lolos; auto-next memakai `force`. Tes `ShortsSlideTest` diperbarui (45% next/prev, tepat di bawah 45%, flick, arah berlawanan, tanpa tujuan).
- **Dijeda lalu geser = langsung putar:** setelah `next()`/`previousItem()` geser Shorts memanggil `resume()` (baru di `VideoPlayerViewModel`); di HP: video dijeda (progres diam), setelah geser Shorts berikutnya langsung berjalan. Pengguna mengonfirmasi bekerja saat dicoba sendiri.
- Checkpoint: tag `checkpoint/pre-shorts-swipe-peek`, `H:\Project\release_checkpoint_pre_shorts_swipe_peek\` (working tree ZIP + bundle). Uji: build rilis dan tes `feature.video.*` lulus; di HP (adb swipe 4 dtk) tengah geser terlihat video aktif naik dan thumbnail berikutnya menempel di bawahnya, setelah lepas video baru tampil. BELUM diuji: geser ke bawah (sebelumnya), ditahan lalu dilepas di bawah ambang (pegas kembali), thumbnail tetangga belum tersedia, rotasi, dan perasaan sentuhan jari asli.

## Shorts dari Media Feed lewat Media Player: tanpa HUD otomatis (sama dengan Home)
- `openShortsFromFeed` kini selalu mengatur `VideoUi.shortsQuietHud = true` (sebelumnya `= home`), jadi Shorts yang dibuka dari Feed Media Player juga mulai tanpa HUD; ketuk layar menampilkannya. Hanya satu baris perilaku; jalur buka Now Playing (`openNowPlaying = !home`) tidak berubah. Checkpoint: tag `checkpoint/pre-shorts-quiet-hud-player`, `H:\Project\release_checkpoint_pre_shorts_quiet_hud_player\`.
- Uji: build rilis berhasil; di HP satu Shorts dari Feed Media Player terlihat terbuka tanpa HUD (screenshot), tetapi pengujian itu tidak runtut (gestur geser ikut memicu pindah item). BELUM diuji: ketuk-untuk-HUD pada Shorts Media Player, rotasi, dan Shorts yang dibuka dari entry point selain Feed.

## Media Feed: judul Shorts di dalam thumbnail
- Semua kartu Shorts Media Feed (rak Shorts tab Beranda Home = grid 2 kolom, tab Shorts Home = masonry, rak Shorts Feed Media Player = carousel) menampilkan judul DI DALAM thumbnail: gradasi gelap di bawah + teks putih maks. 2 baris (`ShortsTitleOverlay` di `FeedList.kt`, dipakai ketiganya), seperti kartu Shorts di History. Teks judul di bawah kartu dihapus; lencana durasi pindah ke kiri atas agar tidak bertabrakan dengan judul. Tidak ada perubahan perilaku buka/putar, batas (`flyOrigin`) tetap di thumbnail. Checkpoint: tag `checkpoint/pre-feed-shorts-title`, `H:\Project
elease_checkpoint_pre_feed_shorts_title\`.
- **Revisi:** kartu musik Feed (`MusicCard` 16:9 dan `MusicShelf`) disamakan: judul + artis di dalam thumbnail lewat `ShortsTitleOverlay(subtitle)`, durasi pindah ke kanan atas. Hanya di Media Feed Home: jarak tambahan 12dp (`HOME_GROUP_GAP`) di bawah grid Shorts, kartu musik, dan rak musik agar terpisah dari video landscape yang menempel di bawahnya; Media Player tidak berubah jaraknya. Dilihat di HP: kartu musik Beranda (judul di dalam, jarak ke video bawah). BELUM dilihat: grid Shorts Beranda dengan jarak baru, rak musik, dan tampilan Media Player.
- Uji: build rilis berhasil; tab Shorts Home dilihat di HP (screenshot): judul di dalam gradasi, durasi kiri atas. BELUM dilihat di layar: rak Shorts di tab Beranda dan carousel Shorts di Feed Media Player (kode komposisinya sama persis, tetapi belum diverifikasi visual). Tidak ada unit test (murni UI).

## History (riwayat putar gabungan musik + video + Shorts), Room v13
- **Pencatatan (satu titik):** `playback/WatchHistoryRecorder` = `Player.Listener` ketiga di `MusicService` (di samping `QueuePersister` dan `VideoProgressTracker`; satu ExoPlayer, tanpa instance baru). Mencatat saat `isPlaying` menjadi true atau saat berganti item/ulang sambil diputar; lanjut setelah jeda tidak mencatat ulang (`HistoryRecordGate`, direset di transisi item dan `STATE_ENDED`). Semua sumber (Feed, folder, Library, playlist, Music Player, Shorts) lewat pemutar yang sama sehingga tidak ada yang terlewat/ganda. Shorts memakai `PlaybackStatsGate.inShorts` HANYA untuk menandai `isShorts`; hitungan putaran/statistik tidak diubah. Pemulihan item utama setelah Shorts tidak dicatat (`PlaybackStatsGate.shouldSkipHistory`, penghitung terpisah agar tidak saling mengonsumsi dengan `shouldSkip`).
- **DB:** tabel baru `watch_history` (Room v12 -> v13, `MIGRATION_12_13`, hanya CREATE TABLE/INDEX; tabel lain dan data tidak disentuh; skema diekspor `13.json`). Kolom: type (MUSIC/VIDEO), mediaId (id lagu / id video tanpa awalan), isShorts, day (epoch day lokal), playedAt, title, subtitle, artworkPath (hanya teks/jalur, TIDAK ada salinan gambar). Indeks unik (type, mediaId, day) + indeks playedAt. Upsert `WatchHistoryDao.record` = UPDATE lalu INSERT IGNORE dalam satu transaksi (minSdk 26 tidak punya ON CONFLICT DO UPDATE): satu media satu baris per tanggal lokal, diputar lagi hari itu hanya memajukan `playedAt`; tanggal berbeda = baris baru dan baris lama tidak berubah. Klasifikasi Shorts lengket (OR).
- **UI:** `feature/history/HistoryScreen` + `HistoryViewModel`, rute `history`, item "History" di Settings tepat di atas grup "Lirik untuk lagu otomatis" (pola `ListItem` + ikon seperti item lain). AppBar panah + judul + cari + menu (Hapus semua dengan konfirmasi), header per hari (Hari ini, Kemarin, nama hari 2-6 hari, tanggal), video = thumbnail 16:9 kiri (lencana durasi, bilah progres merah dari `videos.lastPositionMs`) + teks kanan + menu; Shorts berurutan = baris horizontal kartu portrait (judul di gradasi bawah); musik = sampul kiri + judul/artis. Menu baris: Putar, Hapus dari History. Ketuk = putar ulang lewat pemutar yang ada (lagu `playTracks`, video `VideoPlayerViewModel.play` yang melanjutkan posisi tersimpan; Shorts dari History diputar sebagai video biasa karena penampil Shorts milik Media Feed). Membuka History TIDAK mengubah timestamp. Thumbnail lewat `ThumbnailMemoryCache` + `VideoRepository.thumbnailPath`.
- **Performa:** daftar = Flow Room dengan LIMIT yang bertambah 60 tiap mendekati ujung (tanpa Paging 3), pencarian = LIKE di SQL (escape %/_), hapus satu/semua langsung tercermin lewat Flow, DB/gambar di luar main thread.
- **Backup/Restore:** awalnya tidak disertakan; atas permintaan pengguna kini disertakan (lihat revisi di bawah).
- **Revisi (2026-12-10, permintaan pengguna):** (1) Settings: item History diganti pratinjau "History >" + baris kartu 16:9 yang bisa digeser (maks. 20, `HistoryPreview`, lebar kartu 142dp = dua penuh + ±1/4 ketiga di layar 360dp; selebihnya lewat halaman History). (2) Halaman History: kartu Shorts diperkecil ke 96dp rasio 2:3 (setara referensi YouTube), menu horizontal kecil, teks 11/9sp. (3) Lagu berurutan = baris horizontal kartu yang sama (`HistoryListItem.MusicRow`). (4) Klasifikasi Shorts di History mengikuti Media Feed: video portrait (`VideoOrientation.isPortrait`, tinggi:lebar >= 1,1 dari tabel videos) = Shorts APA PUN cara dibuka (Feed, folder, pemutar biasa); flag yang dicatat saat putar hanya cadangan bila ukuran tak diketahui. Suite unit: 1625 lulus, 0 gagal. HP: pratinjau Settings, baris lagu/Shorts, dan baris video landscape dilihat langsung (screenshot).
- **Urutan per hari + Backup (2026-12-10):** (1) Di tiap tanggal: baris horizontal Shorts dulu (terbaru paling kiri), lalu baris horizontal lagu tepat di bawahnya, lalu video biasa/landscape (`HistoryRules.buildItems`, apa pun urutan putarnya). (2) History kini ikut Backup & Restore: bagian JSON opsional `watchHistory` (format tetap versi 1; backup lama tanpa bagian ini tetap valid, `BackupWatchEntry`: jenis, MediaRef key/uri, shorts, day, at, title, subtitle; tanpa id internal dan tanpa jalur gambar). Restore memetakan MediaRef ke id lokal; media tak ditemukan dilewati (dihitung "missing"); baris (jenis, media, hari) yang sudah ada tidak digandakan, hanya `playedAt` dimajukan (MAX) dan flag Shorts lengket (dihitung "duplikat"); ringkasan memuat jumlah History. Sampul lagu yang dipulihkan memakai sampul album (`COALESCE` ke albums.artworkPath). Uji: BackupCodecTest +1 (jenis tak dikenal, tanpa identitas, tanggal negatif, backup lama) dan round-trip berisi watchHistory; seluruh suite 1626 lulus. BELUM TERVERIFIKASI di HP: ekspor dan restore backup nyata (butuh pemilih berkas sistem; HP juga sedang dipakai sesi lain), dan restore ke instalasi bersih.
- Uji: 9 unit test baru (`HistoryRulesTest`: identitas, hari lokal vs UTC, label, pengelompokan, progres, escape LIKE, gerbang pencatat, `shouldSkipHistory`); seluruh suite 1623 lulus (3 skip). HP (build release, Infinix X6815D): migrasi 12->13 di atas data pengguna tanpa crash; lagu dan video dari Feed tercatat; Shorts dari tab Shorts Feed Home tercatat sebagai kartu portrait; putar RUDE! dua kali = satu baris; jam HP dimajukan sehari -> baris baru "Hari ini" dan baris lama jadi "Kemarin" utuh (jam dikembalikan otomatis); putar ulang dari History memajukan timestamp tanpa duplikat dan melanjutkan posisi; hapus satu, cari, hapus semua (dialog) berhasil; ±36 ribu baris fixture sementara (sudah dihapus dari kode dan HP): 6+60 gulir cepat jank 0,3-0,9%, p99 17-18 ms, heap Java 41-71 MB. BELUM TERVERIFIKASI: sentuhan lagu dari folder/playlist spesifik (hanya jalur pemutar yang sama diuji lewat Home), pencatatan lewat widget/headset/Bluetooth auto-play (secara kode melewati listener yang sama), tema terang, rotasi layar, TalkBack, uji instrumented Room (androidTest tidak dijalankan: debug APK tak bisa dipasang di atas build rilis bertanda produksi), upsert diuji hanya lewat HP bukan unit test JVM.

## Media Feed Home: tab Beranda / Shorts / Gallery dengan bilah tab auto-hide; klasifikasi portrait 1,1:1
- **Tab (bilah di atas Feed Home):** Beranda (feed campuran yang ada, TIDAK berubah), Shorts (HANYA video portrait), Gallery (HANYA foto). Tab SELALU mulai di Beranda tiap Feed dibuka lewat swipe dari Home. Pindah tab HANYA lewat ketukan bilah tab (koreksi pengguna 2026-12-10): pager dengan animasi geser horizontal tetapi `userScrollEnabled = false`, jadi tidak ada swipe antar-tab dan swipe kiri Home <-> Feed tidak bentrok (swipe kiri di tab mana pun menutup Feed). Indikator tab bergerak halus mengikuti posisi pager.
- **Auto-hide bilah tab:** `TabBarState` (nested scroll di atas pager; tidak mengonsumsi gulir): gulir ke bawah menyembunyikan, ke atas menampilkan, di posisi mana pun, mengikuti besar gulir jari; berhenti = kondisi terakhir dipertahankan (tanpa snap/pewaktu); sisa fling tidak menggerakkan bilah; di puncak daftar bilah dipaksa tampil agar tidak ada celah kosong. Bilah dianimasikan keluar/masuk (translasi, dipotong di tepi atas halaman Feed), bukan ikut tergulung; NavigationBar utama tidak tersentuh.
- **Klasifikasi orientasi (satu sumber):** `VideoOrientation.isPortrait(w, h)` = tinggi:lebar >= 1,1 (bilangan bulat, tanpa pembulatan desimal) pada lebar/tinggi yang sudah dikoreksi rotasi pemindai; dipakai `FeedVideoCandidate.isPortrait` sehingga rak Shorts Beranda, kartu landscape Beranda, tab Shorts, dan indeks feed konsisten. Sebelumnya `height > width` (1:1 dan 1,05:1 yang tinggi sedikit masuk Shorts). 1:1, 1,05:1, 1,09:1 = landscape; 1,1:1, 3:4, 9:16 = portrait.
- **Tab Shorts/Gallery (masonry 2 kolom, `LazyVerticalStaggeredGrid`):** tinggi kartu mengikuti rasio asli (video portrait 0,3..0,91; foto 0,5..2 dengan orientasi EXIF dibaca dari MediaStore), tanpa memotong komposisi. Dimuat bertahap (batch 24) sampai SELURUH media yang memenuhi syarat habis: tanpa batas 4/6/8, tanpa putaran ulang, tanpa duplikat; setelah habis scroll berakhir normal. Gallery selalu acak (susunan stabil selama sesi; refresh = susunan baru); Shorts mengikuti urutan feed. `FeedSource.nextShortsTabBatch/nextGalleryBatch` (mesin yang SAMA, instance tersendiri; kursor tidak dibagi).
- **Independensi:** tiga tab = tiga instance `MediaFeedViewModel` di ViewModelStore Activity (kunci `HOME_KEY`, `SHORTS_TAB_KEY`, `GALLERY_TAB_KEY`), masing-masing punya `FeedSource`, daftar, `refreshJob`, `listMutex`, status loading/habis, dan state scroll (`listState` / `gridState`); Media Player Feed memakai instance default. Refresh/muat lanjut satu tab tidak menyentuh yang lain (diuji JVM: kursor kolam terpisah; kode: tiap instance menulis hanya `_entries` miliknya). Tab Shorts/Gallery dibuat malas saat pertama dibuka; Gallery tidak membaca indeks video, Shorts tidak membaca foto/musik.
- **Interaksi:** Shorts membuka fullscreen lewat `openShortsFromFeed` (diekstrak dari rak Shorts; transisi kartu, `playShorts`, HUD awal tersembunyi `shortsQuietHud`, tanpa Now Playing; sesi `beginShortsSession/endShortsSession` tidak berubah); Back kembali ke tab dan posisi scroll yang sama (Feed tetap tersusun). Foto membuka `PhotoViewerHost` yang ada (daftar foto yang sudah dimuat). Tarik-untuk-segarkan (`FeedPullState`) dan tombol refresh melayang (`FloatingRefreshButton`, kini internal) dipakai ulang per tab. Item lama yang sudah memenuhi spesifikasi dan DIPERTAHANKAN tanpa perubahan: grid Shorts Beranda 4/6/8 (genap), foto 3-20, landscape edge-to-edge, mini video di atas bar Sedang Diputar, tombol refresh bergeser kiri/kanan, ikon Visualizer ketuk/tahan, NavigationBar menyusut, gate `MediaFeedSettings.enabled`.
- Uji: 1576 unit test lulus (+32: `VideoOrientationTest`, `ShortsTabSourceTest`), build release berhasil. HP (adb, build release): bilah tab tampil di Feed; indikator Beranda/Shorts/Gallery berpindah tepat saat bilah diketuk; tab default Beranda setelah menutup dari Shorts lalu membuka lagi; grid masonry 2 kolom dengan tinggi kartu berbeda; bilah tersembunyi saat gulir ke bawah dan kondisi tetap setelah berhenti. Pengguna menguji sendiri di HP dan menyatakan LOLOS (2026-12-10; tanpa laporan per butir). BELUM TERVERIFIKASI secara otomatis (otomasi adb tidak andal untuk gulir bolak-balik): posisi scroll tiap tab setelah pindah, Gallery membuka penampil foto, Shorts fullscreen + Back + pemulihan sesi dari tab, Back gesture tepi kiri, video dengan rotasi metadata.

## Seek Preview video: dekoder pratinjau disiapkan di muka, lepas jari mengikuti "Seek presisi" (gaya MX Player)
- **Acuan (rekaman layar MX Player dari pengguna, 2026-12-09):** MX melompat langsung ke keyframe tanpa spinner. Ini menjelaskan "masih loading" di Localify: lepas jari dari bilah waktu memakai seek EXACT (dekode pra-gulung dari keyframe sebelumnya), 0,8-1,4 dtk pada F7sG 1080p dengan dekoder SW (0,2-0,67 dtk dengan HW).
- **`SeekPolicy` (SCRUB):** sebelumnya selalu EXACT; kini mengikuti "Seek presisi": MATI (bawaan) = keyframe terdekat, langsung jalan; HIDUP = bingkai tepat. Titik A pada ulang A-B tetap selalu EXACT; ketuk dua kali tidak berubah. Pratinjau saat jari diam memakai ketepatan yang sama (`SeekHints.userExact`), jadi gambar pratinjau = tempat mendarat. Teks pengaturan "Seek presisi" diperbarui. Tes `SeekPolicyTest` disesuaikan (+3 tes).
- **Pratinjau disiapkan di muka:** `SeekPreviewEngines` (satu mesin per video, dibagi bilah layar penuh dan kotak Sedang Diputar); `prewarm()` 1 dtk setelah layar video tampil (`SeekPreviewKeeper` di layar penuh, bukan Shorts), `cool()` saat aplikasi tidak tampil. Gestur pertama tidak lagi menunggu pembuatan pemutar dan dekoder.
- **Perbaikan sampingan (sumber beban saat seek):** klip pratinjau header Home (`VideoPreviewLoop`) tetap tersusun di belakang Sedang Diputar/layar penuh dan menyiapkan dekoder video+audio tak terlihat setiap video utama berhenti sesaat; kini tidak aktif selama Sedang Diputar atau layar penuh terbuka.
- **Hasil HP (F7sG 1080p, dekoder pemutaran HW, Seek presisi mati; sebelumnya SW + EXACT):** lepas jari ke frame pertama median 90 ms (78-123), 60-96 ms pada tahan-lepas; sebelumnya 794/177/738/836/1008/361 ms (SW, EXACT). Pratinjau: mesin sudah siap pada 7 dari 7 gestur (state READY), bingkai pertama saat jari bergerak 29-300 ms. Tanpa crash. Audio terdengar sekitar 340-360 ms setelah seek (pola lama, tidak diubah).
- **Perilaku yang perlu diketahui:** dengan Seek presisi mati, lepas jari mendarat di keyframe (bisa meleset sampai sekitar 2,7 dtk dari titik jari pada video keyframe 5 dtk, seperti MX). Ingin tepat: hidupkan Seek presisi di Pengaturan.
- Uji: 1544 unit test lulus, build release berhasil. BELUM TERVERIFIKASI: sentuhan jari asli, dekoder pemutaran HW pada HEVC/video lain, pengaruh pratinjau prewarm pada baterai jangka panjang, Shorts, header Home setelah keluar dari Sedang Diputar.

## Seek Preview video: pemutar pratinjau berdekoder tetap (menggantikan satu dekoder per bingkai)
- **Masalah (diukur di HP, Infinix X6815D Android 13):** pratinjau bilah waktu memakai `MediaMetadataRetriever` (`OPTION_CLOSEST`); SATU retriever tetapi setiap bingkai membuat dekoder baru (26 `c2.mtk.hevc` untuk 26 bingkai DLBunny). Waktu per bingkai 208-286 ms (DLBunny HEVC 720p), sekitar 560 ms (`1000531183` H.264), 650-800 ms sampai 1,5 dtk (F7sG H.264 1080p); diproses berurutan, sekitar 57% hasil selesai setelah jari pindah, hanya sekitar 1 dari 7,5 posisi yang tampil.
- **Solusi:** `SeekPreviewEngine` (feature/video): satu ExoPlayer bisu khusus pratinjau (pola sama dengan `PreviewPlayerHolder` Home), hanya trek video (audio dan teks dimatikan: tanpa dekoder audio, AudioTrack, atau fokus audio), digambar ke `TextureView` di gelembung pratinjau yang sama (tampilan tidak berubah). Seek digabung `PreviewSeekCoalescer` (domain/video, murni): satu seek berjalan, hanya tujuan terbaru menunggu (pola penggabungan scrubbing mode Media3 1.8+, dibuat sendiri karena proyek memakai Media3 1.4.1). Keyframe terdekat selagi jari bergerak, bingkai tepat setelah jari diam 150 ms (sama dengan seek EXACT saat jari dilepas). Seek yang diabaikan ExoPlayer 1.4.1 tanpa callback (posisi hasil penyesuaian sama, `ExoPlayerImplInternal.seekToInternal`) dideteksi lewat `PlayerMessage` sehingga antrean tidak macet. Dekoder dipakai ulang antar-gestur, dilepas setelah 5 dtk tanpa gestur (langsung bila seek tepat pratinjau masih berjalan saat jari dilepas, agar tidak bersaing dengan seek pemutar utama); instance dilepas setelah 20 dtk atau saat layar/video berganti.
- **Cadangan:** bila pemutar pratinjau gagal (format/dekoder), pratinjau kembali ke `VideoFrameLoader` lama. `VideoFrameLoader.close()` kini aman dari balapan (retriever dilepas di dalam kunci setelah pengambilan yang berjalan selesai) dan bingkai gagal dicoba paling banyak 2 kali per detik posisi (sebelumnya berulang tiap 250 ms tanpa batas).
- **Hasil HP (sebelum -> sesudah; dekoder pemutaran SW sesuai pengaturan pengguna; pratinjau memakai HW):** dekoder dibuat 1 per bingkai -> 1 per video (dipakai ulang antar-gestur); bingkai saat jari bergerak median 38 ms (`1000531183`), 53-209 ms (DLBunny), 64-66 ms (F7sG); bingkai tepat saat jari diam 136 / 273 / 360 ms (sebelumnya 560 / 208-286 / 650-800 ms per bingkai); bingkai pertama gestur dingin 237-545 ms, gestur berikutnya 15-66 ms; layar penuh 433 ms dingin lalu 65-67 ms. CPU saat geser F7sG: aplikasi 39-70%, dekoder MediaTek 14-26% (sebelumnya 63-71% dan 86-94%); DLBunny serupa dengan sebelumnya (lebih banyak bingkai tampil per detik). PSS 377-392 MB (sebelumnya 423-478 MB). Tanpa frame drop, crash, atau galat pemutar pratinjau.
- **Tidak diubah:** seek pemutar utama (EXACT saat jari dilepas, ketuk dua kali, `SeekPolicy`, `ShiftedSeekMap`), AudioTrack, pilihan dekoder pemutaran, A-B, Media Feed (`FramePreviewHolder`), MusicService. Latensi seek pemutar utama untuk target sama tidak berubah (F7sG SW: 807/177/781/841/1025/358 ms -> 794/177/738/836/1008/361 ms).
- Uji: 1542 unit test lulus (9 tes `PreviewSeekCoalescerTest`), build release berhasil. HP (adb, build release dengan instrumentasi sementara yang sudah dicabut): kotak video Sedang Diputar (3 video: geser lambat, geser cepat, tahan) dan layar penuh (1 video). BELUM TERVERIFIKASI: sentuhan jari sungguhan, VP9/AV1/HEVC 10-bit/60 fps, video portrait dan sangat panjang, kombinasi dengan Media Feed aktif, dekoder pemutaran HW (hanya SW diuji ulang; pratinjau selalu HW).

## Media Feed Home: Shorts tanpa HUD otomatis, jendela mini di atas bar Sedang Diputar; ikon Visualizer video ketuk ON/OFF
- **Shorts dari Home:** layar penuh dimulai tanpa HUD (`VideoUi.shortsQuietHud`); ketuk menampilkan HUD dan HUD tersembunyi otomatis lewat pengatur waktu yang sudah ada. Shorts dari Media Player tetap menampilkan HUD saat masuk.
- **Jendela mini video di Media Feed Home:** tepat di atas bar Sedang Diputar (tinggi MiniPlayer + inset bilah navigasi sistem, `VideoUi.miniPlayerHeightPx`), bukan melayang di tengah konten; berganti di separuh geser halaman dan dianimasikan oleh rect pemutar yang sudah ada. Area `keepClear` yang berada di luar layar secara mendatar (section Home yang digeser keluar) tidak lagi menghalangi `MiniPlacement`.
- **Ikon Visualizer pemutar video** (HUD layar penuh dan kotak video Sedang Diputar): ketuk = ON/OFF langsung, tahan = pengaturan/pemilihan gaya (combinedClickable; tahan tidak memicu ketuk). Ikon hijau (warna aktif HUD) saat Visualizer menyala. Menyalakan kembali memakai gaya aktif terakhir (`VisualizerToggle`, kunci `vis_video_last_style`); hanya kunci gaya yang ditulis. Ikon Visualizer musik tidak berubah.
- Uji: 1532 unit test lulus (5 tes `VisualizerToggleTest`). HP (adb, build release): Shorts Home tanpa HUD, ketuk menampilkan HUD lalu tersembunyi, Back + pemulihan; jendela mini di atas bar; ketuk/tahan ikon Visualizer di HUD dan kotak video (6 ketukan beruntun benar, gaya Galaxy dipulihkan). BELUM TERVERIFIKASI: sentuhan jari sungguhan, Back tepi kiri navigasi gesture, ikon Visualizer musik di HP (kode tidak diubah). Satu kali gaya yang dinyalakan kembali adalah "Batang" alih-alih gaya terakhir; tidak dapat direproduksi pada 14+ ketukan berikutnya.

## Media Feed Home: feed independen, Shorts per entry point, landscape edge-to-edge di jendela mini, tombol refresh bergeser
- **Feed independen (menggantikan keputusan "satu daftar bersama"):** Media Feed Home memakai INSTANCE `MediaFeedViewModel` terpisah (kunci `MediaFeedViewModel.HOME_KEY` di ViewModelStore Activity) dengan `FeedSource` sendiri: daftar entri, refresh, muat lanjut, posisi scroll, dan rak tidak bercampur dengan Media Feed Media Player. Mesin feed (`FeedSource`), sumber media, aturan folder, dan playback (satu ExoPlayer/MusicService/MediaSession) tetap sama. Refresh kembali hanya mereset posisi feed yang di-refresh; `homeListState`/`homeShelfState` dihapus.
- **Shorts:** Home = grid 2 kolom 4/6/8 video (`FeedSource(gridShorts = true)`); Media Player = carousel horizontal seperti sebelumnya (kartu 118x210 dp, 3-10 video, `SHELF_MIN/SHELF_MAX` dipulihkan). Rak musik tetap 3-8.
- **Landscape Home:** thumbnail selebar layar (edge-to-edge, tanpa sudut membulat, 16:9), teks tetap berpadding. Memilihnya memutar video di jendela mini (PiP internal) tanpa membuka Sedang Diputar dan tanpa refresh (`play(openNowPlaying = false)`); daftar dan posisi Feed Home tetap. Media Player tidak berubah (Sedang Diputar + refresh).
- **Tombol refresh melayang:** bergeser halus ke pojok kiri bawah selama jendela mini video tampil (`VideoUi.miniWindowBounds`) dan kembali ke kanan saat ditutup; pendaftaran `keepClear` dicabut.
- Uji: 1527 unit test lulus. HP (adb, build release): grid Home vs carousel Media Player, landscape edge-to-edge, landscape Home ke jendela mini tanpa Sedang Diputar/refresh, tombol bergeser kiri/kanan, Shorts Home + pemulihan, independensi refresh/muat lanjut dua arah, landscape Media Player tetap lama. BELUM TERVERIFIKASI: sentuhan jari sungguhan, Back tepi kiri di navigasi gesture, spinner tombol refresh secara visual.

## Immersive Media Feed dari Home (Tahap 0-6) — satu sistem feed, dua entry point
- **Home ↔ Media Feed:** Media Feed kini bisa dibuka dari Home sebagai halaman di sisi kiri Home (bukan menu baru): swipe kanan di area tanpa carousel, atau swipe kanan pada carousel yang sudah di posisi awal (handoff nested scroll; sisa geseran pertama langsung memulai geser halaman), swipe kiri/Back kembali ke Home. Header "Rekomendasi" (pager looping) dan tepi kiri layar (Back sistem) tidak membuka Feed. Saklar "Media Feed aktif" berlaku untuk Home dan Media Player.
- **Menu bawah:** NavigationBar menyusut dan memudar mengikuti progres geser halaman; mini player (akses Sedang Diputar) tetap tampil.
- **Satu sistem:** `FeedSource`, `MediaFeedViewModel` (scope Activity), mesin refresh, dan playback yang sama; posisi scroll feed dan rak dipisah per entry point. Refresh dari mana pun mengganti daftar bersama sehingga kedua posisi kembali ke atas; scroll dan muat lanjut tetap independen.
- **Shorts:** grid 2 kolom thumbnail portrait, 2-4 baris (4-8 video) per rak, diundi per rak dan tetap selama sesi; konfigurasi rak musik dipisah dan tidak berubah (3-8 lagu). Shorts dari Home dibuka layar penuh tanpa membuka Sedang Diputar (`playShorts(openNowPlaying = false)`); Back kembali ke Feed Home dengan playback utama dipulihkan (`beginShortsSession/endShortsSession` tidak diubah). Shorts dari Media Player tetap seperti sebelumnya.
- **Foto Community Post:** 3-20 foto acak per post (sebelumnya maks. 7), tanpa duplikat; kurang dari 3 = semua ditampilkan.
- **Tombol refresh melayang** (pojok kanan bawah, Home dan Media Player): mesin refresh yang sama dengan tarik-untuk-segarkan, indikator saat berjalan, menolak refresh bersamaan; di Home jendela mini video menghindarinya lewat `keepClear`.
- Uji: 1526 unit test lulus (6 test baru jumlah Shorts/foto). Diuji di HP (Infinix X6815D, Android 13) via adb dengan build release. BELUM TERVERIFIKASI: sentuhan jari sungguhan, gesture Back tepi kiri pada mode navigasi gesture (HP memakai 3 tombol), spinner tombol refresh secara visual (refresh selesai sebelum tangkapan layar).

## Theme Studio — wallpaper lebih jelas (scrim secukupnya) dan Live Preview penuh — Release 0.10.0 (versionCode 15)
### Audit (ringkas)
- Penyebab wallpaper "tertutup warna" pada Opacity 100%: SATU lapisan, scrim di `WallpaperBackdrop` (warna latar tema, alpha dari `WallpaperScrim.alpha`). Pengukuran (tema gelap, teks sekunder `#B3B3B3`): scrim 51-78% untuk SEMUA wallpaper, termasuk wallpaper sangat gelap (luma 0,05 kena 51% padahal sudah terbaca). Penyebab: `MIN_ALPHA` 0,35, `TARGET_CONTRAST` 4,5 pada teks TERLEMAH, dan `PESSIMISM` 0,15 (mengira area lebih terang daripada rata-rata). Lapisan lain tidak menutup wallpaper: Scaffold dan `ListItem` transparan saat wallpaper aktif, Studio tidak menambah Surface di atas latar (kartu pratinjau memiliki backdrop sendiri dengan scrim yang sama).
- Peta Live Preview (sebelum): mode/Dynamic/aksen/palet hanya terlihat di kartu pratinjau (MaterialTheme lokal dari draf); sisa Studio (header, chip, teks, bilah, latar) memakai tema TERSIMPAN; wallpaper dan efek sudah mengikuti draf (latar root + kartu). Tombol/Garis/Chip/Switch di kartu pratinjau sudah memakai skema draf; tidak ada kontrol terpisah untuk bentuk tombol, ketebalan garis, atau gaya chip/switch di Studio (hanya mode, Dynamic, aksen, empat warna, wallpaper): tidak dibuat pengaturan baru.
### Changed
- Scrim (penyetelan halus): `MIN_ALPHA` 0,35 -> 0,10, `TARGET_CONTRAST` 4,5 -> 3,5 (teks terlemah; teks utama jauh lebih tinggi), `PESSIMISM` 0,15 -> 0,05. Hasil (tema gelap): luma 0,05: 0,51 -> 0,10; 0,3: 0,68 -> 0,46; 0,6: 0,75 -> 0,65; 0,9: 0,78 -> 0,71. Wallpaper gelap tampil hampir alami; wallpaper terang tetap diberi scrim kuat demi keterbacaan (secara fisik teks abu pada wallpaper putih menuntut scrim besar). Blur, Saturasi, Kecerahan, Posisi, Opacity (alpha grup), dan rentang slider TIDAK diubah; nilai tuning tersimpan tidak disentuh.
- Live Preview penuh: Studio menerbitkan skema warna DRAF (`LocalifyColorSchemes.build`; hanya bergantung mode/Dynamic/aksen/palet) lewat `StudioDraftPreview.scheme`; `LocalifyApp` membungkus isi dengan satu `MaterialTheme(colorScheme = skemaDraf ?: skemaAktif)` selama rute Studio sehingga seluruh Studio (latar, header, chip, teks, bilah, mini player) langsung berubah saat mode, Dynamic, aksen, palet, atau preset diganti. Batal/keluar melepas skema dan override (kembali ke tema tersimpan); Terapkan memakai jalur yang ada. Ikon bar sistem (status/navigasi) tidak ikut berubah saat pratinjau.
- versionCode 14 -> 15 (versionName 0.10.0). Signing produksi dan R8/shrink tidak diubah.
### Tes
- JVM `domain.theme` + `data.theme` lulus; tes baru `WallpaperScrimTest.tunedScrim_...` (wallpaper gelap di tema gelap <= 0,20, wallpaper terang >= 0,60 dan <= MAX, monoton naik, teks terlemah >= TARGET). Tes lama tetap lulus (memakai konstanta). Suite penuh tidak dijalankan ulang. Skema draf (Compose) tidak dites JVM. TIDAK diuji di perangkat.
### Release build
- `:app:assembleRelease` berhasil (R8 + shrink aktif). Sertifikat SHA-256 `f83086dc3fc872729b49b28dd1b70b715feeeaafffcbc39c5fdee2ef04b639b3` (sama dengan produksi sebelumnya, bukan debug), `com.localify.app` versionCode 15. Dapat memperbarui instalasi tanpa uninstall; TIDAK dipasang otomatis.
- Artefak: `H:\Project\release_0.10.0_vc15\localify-0.10.0-vc15-release.apk` (SHA-256 `3e01aea49f814c372c89c70ae1e6e2101f7a9782ca1e617dfb12e94dc237a87b`) dan `mapping.txt`.

## Theme Studio — Wallpaper Global dan per halaman mandiri (tab horizontal), perbaikan Opacity — Release 0.10.0 (versionCode 14)
### Audit (ringkas)
- Model sudah memadai tanpa migrasi: `ThemePreset.pages: Map<PageKey, BackgroundSpec>` (override per halaman, seluruh parameter), disimpan di JSON preset yang ada; `ResolvedWallpapers.forPage` sudah memakai spec per halaman (halaman > Global > tema); `sameLook`/`toApply`/`toApplyIn` sudah membawa spec halaman; halaman tanpa kunci (Equalizer, Statistik, Sampah, Studio) memakai Global. Kekurangan: setter dan editor hanya untuk Global (halaman hanya bisa memilih wallpaper), latar/pratinjau Studio dan gestur hanya mengikuti Global, dan daftar halaman memanjang vertikal.
- Penyebab Opacity: opacity dipasang sebagai alpha gambar sedangkan luma scrim dicampur dengan opacity (`effectiveLuma`), sehingga scrim menipis lebih cepat daripada opacity: kekuatan wallpaper = opacity x (1 - scrim) tidak monoton (di opacity menengah wallpaper tampak LEBIH jelas daripada 100% pada wallpaper terang).
### Changed
- Tab horizontal (dapat digeser, `ScrollableTabRow`): Global, Home, Search, Library, Pengaturan, Detail, Media Feed, Sedang Diputar; hanya panel tab terpilih; titik penanda pada tab halaman yang punya konfigurasi khusus. Tab yang sama menentukan sasaran pratinjau, latar seluruh Studio, dan gestur (cubit/geser). Bagian "Wallpaper per halaman" dilebur ke "Atur wallpaper".
- Per halaman: "Ikuti Global" (entri halaman dihapus) atau "Khusus halaman" (salinan penuh Global sebagai titik awal, lalu mandiri): pilih wallpaper sendiri + Posisi (Isi/Pas, Zoom, X, Y) + Efek (Blur, Opacity, Saturasi, Kecerahan) + Reset. Mengubah satu halaman tidak memengaruhi halaman lain atau Global; mengubah Global tidak menimpa override. Setter mendapat parameter `page` (default Global); halaman tanpa override tidak berubah.
- Opacity: kini alpha pada GRUP (gambar + scrim) di `WallpaperBackdrop`; luma scrim tidak lagi mencampur opacity (`effectiveLuma` hanya kecerahan). Kekuatan wallpaper = opacity x (1 - scrim): 0% tidak terlihat, 100% penuh (dengan scrim keterbacaan seperti sebelumnya), nilai tengah linear dan monoton.
- Versi: versionCode 13 -> 14 (versionName 0.10.0 tetap). Signing produksi dan R8/shrink tidak diubah.
### Tes
- JVM `domain.theme` + `data.theme` lulus (tes baru `WallpaperPageTargetTest` 7: salin Global, independensi, Global tidak menimpa override, no-op tanpa override, followGlobal/reset, dirty/apply, resolver + JSON persist, gestur per halaman, Opacity linear/monoton; tes `effectiveLuma` diperbarui). Suite JVM penuh tidak dijalankan ulang. TIDAK diuji di perangkat.
### Release build
- `:app:assembleRelease` berhasil (R8 + shrink aktif; mapping baru). APK ditandatangani keystore produksi yang sama: sertifikat SHA-256 `f83086dc3fc872729b49b28dd1b70b715feeeaafffcbc39c5fdee2ef04b639b3` (= rilis sebelumnya, bukan debug), package `com.localify.app`, versionCode 14. Dapat memperbarui instalasi produksi tanpa uninstall. TIDAK dipasang otomatis ke HP.
- Artefak: `H:\Project\release_0.10.0_vc14\localify-0.10.0-vc14-release.apk` (6.831.659 byte) dan `mapping.txt`.

## Release 0.10.0 (versionCode 13) — APK produksi ditandatangani
- **Status:** APK rilis produksi dibuat dan diverifikasi. Ditandatangani keystore produksi (`H:\files\Secrets\localify\localify-release.jks`, alias `localify`, di luar repo); `keystore.properties` dibuat lokal lewat skrip input aman (password diketik pemilik, tidak ditampilkan/dicatat) dan di-ignore Git. Gradle memakai `signingConfigs.release` (bukan debug) karena `keystore.properties` ada.
- **Verifikasi:** `apksigner verify --print-certs` — Verifies (skema v2), 1 penanda tangan, `CN=leonardo, OU=personal, O=localify, L=indonesia, ST=central java, C=ID`, RSA 2048, sertifikat SHA-256 `f83086dc3fc872729b49b28dd1b70b715feeeaafffcbc39c5fdee2ef04b639b3` = sidik jari keystore (`F8:30:86:DC:...:39:B3`); bukan `CN=Android Debug`. Aplikasi `com.localify.app` versionName `0.10.0`, versionCode `13`, targetSdk 35, tidak debuggable.
- **R8/shrink:** `isMinifyEnabled`/`isShrinkResources` aktif (tanpa `-PnoMinify`); keluaran R8 (`mapping.txt`, `usage.txt`, `resources.txt`) ada. Build ini hanya menandatangani ulang (R8 up-to-date, masukan sama).
- **Artefak:** `H:\Project\release_0.10.0_production\` — `localify-0.10.0-release.apk` (6.815.279 byte, SHA-256 `a28cbe4a184fd891588974f17b7fdc1cd73109147a024617907390c90921f708`) dan `mapping.txt` (81.509.656 byte, SHA-256 `7876cf1e326f0a258fb6b23f899a6addfa2aefd3fb22d846f9146cc506f9df72`); simpan mapping untuk setiap rilis. Tanpa keystore di folder itu.
- **Belum dilakukan:** APK produksi TIDAK dipasang ke HP. Sertifikat berbeda dari APK debug yang terpasang: memasang di atasnya akan ditolak, dan menghapus aplikasi lama menghapus data aplikasi (Backup JSON tidak mencakup lirik, subtitle, Folder Rules, tema, wallpaper, override tag, media, model AI). Uji pasang bersih APK rilis dan uji fungsi di HP belum dilakukan.

## Git Review 0.10.0 dan persiapan production signing
- Commit `e4d63f3` memuat Phase 10.7 Tag Editor, migrasi Room v12 (+ `schemas/.../12.json`), perbaikan keyboard Tag Editor, perbaikan jendela mini video di Theme Studio, dan perbaikan `androidTest/AudioLibrarySinkTest`; 14 berkas termodifikasi dan 18 berkas baru ditinjau per diff (tanpa baris hilang/tertimpa, tanpa rahasia).
- Production signing: konfigurasi Gradle membaca `keystore.properties` dan sudah benar (tidak diubah); `.gitignore` menutup `keystore.properties`, `*.jks`, `*.keystore`; keystore produksi BELUM ada, jadi APK produksi belum dibuat. Langkah manual dan peringatan data (sertifikat berbeda dari APK debug yang terpasang; cadangkan lewat Backup JSON sebelum beralih) ada di HANDOVER bagian "Status Git dan Production Signing".

## Phase 10.8 — Final Verification & Release (0.10.0, versionCode 13)
- **Status:** semua fase 10.1–10.7 dikodekan dan lulus uji JVM relevan; verifikasi akhir dilakukan dari source, dokumen, dan bukti tes yang ada (tanpa mengulang tes fase lama, tanpa benchmark). Versi tidak diubah.
- **Regresi yang ditemukan dan diperbaiki saat penutupan:** `androidTest/.../AudioLibrarySinkTest` gagal dikompilasi karena konstruktor `AudioLibrarySink` bertambah `TagOverrideDao` (10.7); argumen `db.tagOverrideDao()` ditambahkan (hanya berkas tes; `:app:compileDebugAndroidTestKotlin` lulus).
- **Pemeriksaan:** `:app:testDebugUnitTest` untuk `domain.scanner`, `data`, `domain.tags`, `domain.backup`, `feature.tags` — 263 tes, 0 gagal, 0 error (hasil pada saat penutupan). Instrumentation (termasuk migrasi v11→v12 dan `AudioLibrarySinkTest`) TIDAK dijalankan.
- **Build Release:** `:app:assembleRelease` BUILD SUCCESSFUL (3 mnt 10 dtk), R8 + shrink resource aktif (`minifyReleaseWithR8`, mapping `app/build/outputs/mapping/release/mapping.txt`), `isDebuggable` tidak aktif, `minSdk 26`, `targetSdk 35`. APK: `app/build/outputs/apk/release/app-release.apk` (±6,8 MB; classes.dex + liblocalify_whisper.so arm64-v8a). Terpasang di HP uji dan terbuka tanpa crash (buffer crash kosong).
- **Signing: BELUM siap distribusi.** `keystore.properties` tidak ada di proyek (hanya `keystore.properties.example`), jadi `signingConfig` rilis jatuh ke kunci DEBUG: `apksigner verify` lulus (skema v2) tetapi sertifikat `CN=Android Debug`. APK ini hanya untuk uji pasang, bukan untuk distribusi publik. Untuk rilis sungguhan: buat `keystore.properties` dari contoh (kunci rahasia tidak dibuat/diubah di sini) lalu bangun ulang.
- **Keputusan terbuka (tidak diubah):** manifest masih `allowBackup="true"` tanpa aturan ekstraksi (D-R6 menyarankan `false` sementara; menunggu persetujuan). Override tag belum ikut Backup JSON (D-R19). AAC (ADTS) belum didukung Tag Editor. Seek Preview: audit selesai, belum ada persetujuan implementasi.
- **Batasan uji:** belum diuji di perangkat — penulisan tag nyata ke SAF/MediaStore, kompresi sampul Bitmap, migrasi 11→12, Backup & Restore, tampilan halaman baru; Android 14/15, 16 KB runtime, dan hal lain yang tertulis di bagian fase masing-masing.

### Catatan rilis (0.10.0)
Baru: Playlist Video, Theme Studio (preset, wallpaper per halaman), Media Feed, Rekomendasi (notifikasi dan overlay), AI Lirik dan AI Subtitle (Whisper), Karaoke bersama (Lompat/Halus) untuk lirik dan subtitle, ekspor subtitle .srt, Backup & Restore JSON, Tag Editor (MP3/FLAC, Simpan ke File dan Simpan Lokal). Perbaikan: sampul dan jendela mini di Theme Studio, keyboard Tag Editor, swipe kartu rekomendasi. Perlu diketahui: pasang hanya sebagai uji sampai kunci rilis dibuat.

## Phase 10.7 — Tag Editor (belum diuji di perangkat)
- **Akses:** menu lagu ⋮ → **Edit Tags**, dan Detail lagu → **Edit Tags**; halaman penuh `TagEditorScreen` (route `tag_editor/{songId}`, tanpa tab/menu utama baru). Form compact: judul (wajib), artis, album, album artist, genre, tahun, nomor trek, sampul (pratinjau, Ganti/Hapus), indikator "Belum disimpan", dua tombol **Simpan ke File** dan **Simpan Lokal**, kartu status berhasil/gagal.
- **Format yang benar-benar didukung untuk Simpan ke File: MP3 (ID3v2.3 dan 2.4) dan FLAC.** M4A/AAC, OGG/Opus, WAV, ID3v2.2, dan tag ber-unsynchronisation ditolak dengan alasan jelas (tanpa library baru; penulis tag sendiri di `domain/tags`). Audio tidak pernah di-re-encode; byte audio disalin utuh dan di-hash.
- **Perlindungan file asli (`SafeTagWriter`):** uji izin tulis tanpa mengubah isi → salin asli ke cadangan permanen (`filesDir/tag_backups`) → tulis ke berkas sementara → validasi (tag terbaca ulang persis, frame/blok lain utuh lewat sidik jari SHA-256, hash audio sama dengan asli, MediaMetadataRetriever dapat membuka hasil dan durasi sesuai) → baru menimpa asli → baca ulang dari tujuan dan cocokkan hash → bila gagal, pulihkan dari cadangan dan verifikasi. Cadangan dihapus hanya setelah penulisan (atau pemulihan) terverifikasi; bila pemulihan juga gagal, cadangan dipertahankan dan lokasinya dilaporkan. Status berhasil hanya setelah baca ulang. SAF/DocumentProvider tidak atomik; risiko jendela timpa-tulis tetap ada tetapi dijaga pemulihan otomatis.
- **Sampul:** kompresi otomatis (`CoverPolicy`, `CoverCompressor`): gambar JPEG/PNG yang sudah ≤1200 px dan ≤1 MB dipakai apa adanya; selain itu diperkecil (rasio aspek tetap, tidak diperbesar, EXIF dirotasi) dan JPEG dikompres bertahap (kualitas 90→50, lalu sisi diperkecil 20% sampai ≥300 px) menuju ≤~1 MB; PNG bertransparansi tetap PNG; gagal = tidak menulis apa pun. File gambar sumber tidak diubah (hanya salinan di memori). Penggantian/penghapusan sampul menghapus semua gambar tersemat lalu menulis satu sampul depan.
- **Simpan Lokal:** tabel baru `tag_overrides` (Room **v12**, `MIGRATION_11_12`, schema `12.json`) berkunci `canonicalKey` (D-R9a, D-R18); scanner menerapkan override saat membaca ulang (`TagOverrides.apply`, jalur SAF dan MediaStore). File asli tidak diubah. Field teks, plus sampul baru yang disimpan sebagai sampul ALBUM di database (berlaku untuk seluruh album; tidak tertimpa pindai ulang karena scanner tidak menimpa sampul album yang sudah ada; wajib mengisi Album; hapus sampul hanya lewat Simpan ke File). Simpan ke File yang berhasil melepas override lagu itu.
- **Sinkron database:** `AudioLibrarySink.applyEditedTags` (memakai `resolveArtist/resolveAlbum` scanner); sampul tersimpan per album (mengganti sampul satu lagu mengubah sampul albumnya).
- Berkas baru: `domain/tags/{TagModel,Id3v2Codec,FlacCodec,SafeTagWriter,CoverPolicy}.kt`, `data/tags/{CoverCompressor,TagEditorRepository}.kt`, `data/scanner/TagOverrides.kt`, `data/local/{entity/TagOverride,dao/TagOverrideDao}.kt`, `feature/tags/{TagEditorScreen,TagEditorViewModel}.kt`; diubah: `LocalifyDatabase` (v12), `LocalifyMigrations`, `DatabaseModule`, `AudioLibrarySink`, `ArtworkStore`, `LibraryEntityDaos` (getById), `AppNavigator`, `LocalifyApp`, `TrackListItem`, `MediaMenuSupport`.
- Tes JVM: `TagCodecTest` 11, `SafeTagWriterTest` 11 (termasuk kegagalan tulis di tengah, korupsi senyap, pemulihan gagal), `CoverPolicyTest` 4, `TagOverridesTest` 3, `TagFormTest` 3 — semua lulus. Belum diuji: penulisan nyata ke SAF/MediaStore, izin tulis, kompresi gambar (Bitmap), migrasi v11→v12 di perangkat, tampilan.
- Keterbatasan: override tag belum masuk Backup JSON (D-R19 ditunda); AAC (ADTS) ditunda; satu video/audio besar (>512 MB) ditolak; ID3v2.4 footer/extended header dibuang saat menulis ulang tag.

## Phase 10.6 — Simple JSON Backup & Restore (belum diuji di perangkat)
- Halaman baru Settings → Data dan penyimpanan → **Backup & Restore** (tombol Create Backup / Restore Backup, waktu backup terakhir). Satu berkas JSON lewat SAF (CreateDocument/OpenDocument), UTF-8, tanpa ZIP/cloud/enkripsi (peringatan di UI).
- Isi: playlist musik dan video, favorit, riwayat, statistik video (jumlah putar, terakhir diputar, posisi lanjut), bookmark video, pengaturan aplikasi. TIDAK: lirik, subtitle dan preferensinya, Folder Rules, tema, wallpaper, file media, model AI. Pengaturan lirik/subtitle/AI/karaoke, kunci per-media (berisi ":") dan keadaan sementara disaring dari tabel app_settings.
- Format `{"format":"localify-backup","version":1,...}`. Lagu/video dirujuk lewat canonicalKey (lalu uri persis sama), bukan id internal; kecocokan nama file tidak pernah dipakai.
- Restore = **Merge saja** dalam satu transaksi: hanya menambah, tidak menghapus; berkas divalidasi penuh (format, versi, tipe, batas) dan ditampilkan untuk konfirmasi sebelum ada perubahan. Item yang medianya tidak ditemukan dilewati dan dihitung (tetap ada di berkas). Bookmark video tidak memakai FK sehingga selalu dipulihkan dan tidak dihapus walau videonya hilang (dilaporkan sebagai tidak tersedia).
- Tanpa skema/migrasi baru (Room tetap v11). Kunci baru `backup_last_at` (tidak ikut backup). Berkas baru: `domain/backup/{BackupModel,BackupCodec}.kt`, `data/backup/BackupRepository.kt`, `feature/settings/BackupRestore{Screen,ViewModel}.kt`; diubah: `SettingKeys`, `AppNavigator`, `LocalifyApp`, `SettingsScreen`.
- Tes JVM: `BackupCodecTest` (8 lulus). SQL restore dicocokkan dengan skema Room v11 tetapi belum dijalankan; belum ada uji di perangkat.
- Keterbatasan: playlist digabung berdasarkan nama yang sama; pengaturan di backup menimpa nilai lokal yang sama; `allowBackup` di manifest tidak diubah (D-R6).

## Theme Studio 10.1 — RESMI CLOSED (Final QA: READY TO CLOSE)
Theme Studio 10.1 dinyatakan selesai berdasarkan Final QA berbasis bukti (keputusan: `READY TO CLOSE`). Titik akhir implementasi: commit `7b31d08`, tag `studio-cancel-fix-done`.
### Cakupan yang selesai
- 10.1c — Wallpaper Store dan Gallery (impor Photo Picker/SAF, resize 2048, thumbnail, hapus aman).
- 10.1d-2A — Fondasi rendering wallpaper (zoom, posisi, blur, opacity, saturasi, kecerahan, scrim dari luma efektif).
- 10.1d-2B — UI Wallpaper Editor (slider, FIT/FILL, Reset, gestur pada pratinjau, Draft/Apply membawa seluruh `BackgroundSpec`).
- 10.1d-2C — Optimalisasi layout/UX (bagian lipat, pratinjau kompak, FlowRow preset, perbaikan Terapkan terpotong dan kontrol tertutup mini video lewat `keepClear` dan `miniCut`).
- 10.1d-2D — Validasi akhir editor dan perbaikan area kosong mode FILL (`b433747`).
- Pratinjau langsung draf wallpaper pada seluruh latar Theme Studio (`e84a0c9`) dan perbaikan tombol Batal agar tetap di Studio (`7b31d08`).
- 10.1e — Background per halaman (termasuk Media Feed dan Sedang Diputar).
- 10.1f — Manajemen preset (simpan, ganti nama, duplikat, hapus, terapkan, pulihkan default).
- Pendukung: bugfix proteksi data wallpaper (`0047fdc`), status bar transparan/edge-to-edge dan saklar "Tampilkan Status Bar" (`6982ccd`).
### Dilewati
- 10.1g — Export/Import JSON sengaja dilewati atas keputusan pengguna (bukan bug dan bukan pekerjaan yang tertunda).
### Keterbatasan yang belum diuji (tetap tercatat)
- Gestur cubit (pinch) di HP (hanya tes JVM `applyGesture`; drag sudah teruji).
- Blur di Android API 26-30 (perangkat uji API 33; jalur cadangan `BoxBlur` hanya dites JVM, performa belum diukur).
- Equalizer, Statistik, dan Sampah dengan wallpaper (belum diuji sejak 10.1e), serta video layar penuh dengan tema.
- Landscape: tidak berlaku (aplikasi dikunci potret).
- Suite JVM penuh terakhir dijalankan di `6982ccd` (1466 lulus); tiga commit sesudahnya hanya diuji dengan tes tema dan build.

## Belum dirilis — Fix: tombol Batal di Theme Studio tidak lagi menutup Studio
### Penyebab
- Callback Batal memanggil `vm.discard()` lalu `onClose()` (kebiasaan sejak 10.1b: Batal = buang draf + keluar). Dengan editor wallpaper dan latar langsung, itu terasa seperti Studio tertutup tanpa diminta.
### Fixed
- Batal kini hanya memanggil `vm.discard()` (draf kembali ke preset aktif tersimpan; latar Studio ikut kembali lewat jembatan draf yang sama; bilah Batal/Terapkan hilang karena tidak lagi kotor) dan pengguna tetap di Studio. Keluar lewat panah Kembali/Back sistem yang tetap meminta konfirmasi bila ada perubahan ("Buang" tetap membuang lalu keluar). Terapkan tidak diubah; tidak ada perubahan pada DataStore, preset, wallpaper, renderer, atau layout.
### Build
- Build debug dibuat dan dipasang; pengujian dilakukan sendiri oleh pemilik.

## Belum dirilis — Pratinjau langsung draf wallpaper di seluruh latar Theme Studio
### Changed
- Latar root aplikasi (`WallpaperBackdrop` di `LocalifyApp`) kini mengikuti DRAF Studio selama rute Theme Studio aktif: Studio menerbitkan layer global dari `ResolvedWallpapers.of(draft, ...)` (sumber yang sama dengan kartu pratinjau) lewat jembatan sempit `StudioDraftPreview` (StateFlow, bukan renderer/draf/penyimpanan baru). FIT/FILL, zoom, posisi, blur, opacity, saturasi, kecerahan, dan gestur pada kartu otomatis ikut karena memakai draf dan renderer yang sama; scrim dan keterbacaan tetap dari `WallpaperBackdrop`.
- Dilepas (null) saat Studio keluar dari komposisi (Batal, Terapkan, Kembali): latar kembali ke konfigurasi tersimpan, dan draf tidak memengaruhi rute lain. Terapkan tetap lewat jalur Apply yang ada. Tidak ada perubahan pada DataStore, preset, wallpaper, `keepClear`/`miniCut`, status bar, atau halaman lain.
### Build
- Build debug dibuat dan dipasang; pengujian fungsional/visual dilakukan sendiri oleh pemilik (tidak diuji oleh pengembang).

## Belum dirilis — Fix: area kosong mode FILL pada editor wallpaper (10.1d-2D)
### Penyebab
- `WallpaperRender.transform` menghitung batas geser FILL dari ukuran gambar penuh, padahal lapisan yang digambar (Coil Crop) sudah dipotong tengah seukuran wadah; geser/zoom ekstrem memindahkan lapisan keluar dan membuka pita kosong (terlihat di pratinjau Studio: FILL, zoom 1,0x, Posisi Y -100%).
### Fixed
- FILL: batas geser = wadah x (zoom - 1) / 2 (zoom 1 = tanpa geser). FIT tidak berubah. `applyGesture` memakai rentang yang sama (otomatis ikut benar). Hanya `WallpaperRender.transform` yang diubah.
### Tes
- JVM `domain.theme` lulus: tepi tidak kosong untuk berbagai bentuk gambar dan zoom, zoom 1 tanpa translasi pada posisi ekstrem (kartu pratinjau lebar), batas horizontal dan vertikal ekstrem dari wadah, FIT tetap. Build debug terpasang di HP. NOT TESTED ulang secara visual di HP.

## Belum dirilis — 10.1d-2C: dua temuan UX Theme Studio (mini video)
### Penyebab
- Terapkan terpotong: bilah Batal/Terapkan dipersempit sebesar lebar jendela mini video (hingga setengah layar) walau jendela mini tidak berada pada tinggi bilah; di 320 dp sisa lebar hanya ~128 dp.
- Mini video menutupi kontrol: daftar pengaturan memenuhi tinggi layar sampai ke atas mini player, sedangkan jendela mini mengambang di kanan bawah di atasnya, sehingga baris yang tergulir ke sana tertutup.
### Fixed
- Bilah Batal/Terapkan kini selalu selebar layar; keberadaannya dilaporkan ke penempatan mini video yang sudah ada lewat `VideoUi.keepClear` ("studio-bar", pola yang sama dengan section Playlist Video di Home), jadi jendela mini yang menyesuaikan diri bila perlu. Penyempitan `avoidEnd` dihapus.
- Daftar pengaturan dipotong di tepi atas jendela mini video bila tumpang tindih (`ThemeStudioLogic.miniCut`, murni, dites; sisa tinggi minimal 96 dp), sehingga kontrol (Reset, chip Kustom, dll.) tidak pernah di bawah mini video. Sistem mini video tidak diubah.
### Validasi HP (X6815D, layar 320 dp + mini video aktif)
- Sebelum: "Terapka" terpotong; Reset dan chip Kustom tertutup. Sesudah: Batal/Terapkan utuh dan bisa diketuk (Batal dicoba), Reset dan chip Kustom terlihat penuh, item terakhir ("Sedang Diputar") terjangkau dan bisa diketuk; tidak ada crash.
- Catatan: di 320 dp dengan pratinjau terbuka + mini video, tinggi daftar menyempit (~2 baris); ciutkan pratinjau (tombol di header) untuk ruang lebih. Landscape tetap tidak teruji (kunci potret).

## Belum dirilis — Mode immersive: status bar transparan tetap tampil
### Changed
- Halaman immersive biasa (Home, Library, Pengaturan, Sedang Diputar, Lirik; sesuai saklar masing-masing) kini hanya menyembunyikan BAR NAVIGASI; status bar tetap tampil transparan di atas latar edge-to-edge (area notch ikut jadi latar), seperti Search/Studio. Layar penuh video tetap menyembunyikan semuanya.
- `BarsMode` (SHOWN / NAV_HIDDEN / HIDDEN_ALL) + `ImmersiveRequests.effectiveMode` (murni, dites); `SystemBarsController` menerapkan mode dan memakai `EdgeToEdgeWindow` bersama (dihitung penggunanya) untuk NAV_HIDDEN; jendela dialog/popup menyembunyikan jenis bar yang sama.
- `FullscreenWindow.exit` tidak lagi mengembalikan `decorFits=true` bila halaman di bawah masih edge-to-edge (`EdgeToEdgeWindow.active`); ini juga menutup keterbatasan Search/Studio yang tercatat sebelumnya.
- Search dan Theme Studio terdaftar sebagai halaman immersive tetap (tanpa saklar halaman): bar navigasi disembunyikan, status bar tampil transparan.
- Pengaturan baru "Tampilkan Status Bar" (Pengaturan -> grup "Layar penuh imersif", baris pertama; bawaan ON; disimpan di penyimpanan ImmersiveSettings yang ada, kunci `status_bar_search_studio`, field `statusBarImmersive`): ON = di SEMUA halaman mode imersif (termasuk Search dan Theme Studio) status bar tampil transparan dengan latar sampai notch dan hanya bar navigasi disembunyikan; OFF = status bar ikut disembunyikan penuh (perilaku imersif lama). Video layar penuh selalu sembunyi total; halaman non-imersif tidak terpengaruh; berlaku langsung tanpa restart. Deskripsi: "Mengatur visibilitas Status Bar pada semua halaman yang tersedia pada mode imersif." Penempatan: grup "Tampilan" tingkat atas tidak ada, jadi ditaruh di grup imersif yang sudah ada (tanpa grup/pengaturan duplikat).
- Tes JVM diperbarui: 1466 lulus (+4 tes mode/saklar).
### Tes
- JVM penuh: 1464 lulus (+2 tes mode). Pengujian di HP dilakukan sendiri oleh pemilik; tidak diuji oleh saya (Home, Library, Pengaturan, Sedang Diputar, Lirik, Feed, mini video, video layar penuh, dialog/menu, keyboard).

## Belum dirilis — Status bar transparan + edge-to-edge (Search dan Theme Studio)
### Changed
- Immersive untuk Search/Theme Studio (commit `a3c364a`) dibatalkan lewat commit revert `14fadc6` (status bar harus tetap terlihat).
- `core/window/EdgeToEdgeWindow.kt` (baru): `TransparentStatusBarEffect()` lokal untuk Search dan Studio. Status bar tampil dan transparan; latar aplikasi (Scaffold/wallpaper) memanjang ke belakangnya dan ke area notch (cutout SHORT_EDGES, API 28+; API 26-27 hanya transparan + edge-to-edge). Jarak aman konten tetap dari Scaffold (tanpa inset ganda). Jendela dipulihkan penuh (warna status bar, cutout, decorFits, reset inset) saat keluar; perubahan di-POST dan dihitung penggunanya (pola `FullscreenWindow`).
- `imeAvoid()`: padding bawah hanya sebesar bagian elemen yang tertutup keyboard (jendela tidak lagi diperkecil oleh sistem saat edge-to-edge), dipakai di Search dan Studio.
- `LocalifyApp`: kolom bawah memakai `navigationBarsPadding()` hanya di rute Studio (NavigationBar yang menangani inset bawah disembunyikan di sana).
- Tidak ada perubahan pada Home, Library, Now Playing, Video, PiP, Pengaturan, konfigurasi global, atau tema XML.
### Validasi HP (X6815D, punch-hole)
- Search dan Studio: status bar (jam, sinyal, baterai) tampil transparan di atas latar yang memanjang ke area notch; tidak ada pita hitam/solid; toolbar dan kolom cari berada di posisi yang sama dengan sebelumnya (tanpa inset ganda). NavigationBar, mini player, dan bar sistem bawah tidak bergeser/terpotong; keyboard muncul dan daftar hasil dapat digulir di atasnya. Kembali ke Pengaturan/Home: tampilan identik dengan sebelumnya; tidak ada crash di log.
- NOT TESTED: API < 28 (tanpa cutout), rotasi (aplikasi dikunci potret), video layar penuh dibuka dari Search/Studio lalu ditutup (FullscreenWindow mengembalikan decorFits=true sehingga edge-to-edge halaman bisa terlepas sampai pindah halaman), kedip satu bingkai pada wallpaper saat masuk (tidak diukur), halaman non-immersive (semua halaman yang bisa dicoba sudah immersive sesuai pengaturan pengguna).

## Belum dirilis — Bugfix: proteksi data wallpaper (`cleanOrphans`)
### Akar masalah
- `ThemeRepository` memetakan kegagalan baca DataStore (dan JSON indeks korup) menjadi daftar wallpaper KOSONG yang tampak valid; `WallpaperStore.cleanOrphans` lalu menganggap semua berkas di `filesDir/wallpapers` sebagai yatim dan menghapusnya (terjadi di HP setelah pemulihan berkas pengaturan yang rusak; 6 gambar salinan aplikasi hilang, foto asli tidak terpengaruh).
### Fixed
- `ThemeRepository.indexTrusted`: true hanya bila pembacaan berhasil dan JSON indeks terbaca (atau memang belum ada); gagal/korup = tidak tepercaya. `WallpaperLogic.decodeIndexStrict` membedakan "kosong valid" dari "tidak terbaca".
- Pembersihan lewat `WallpaperMaintenance.reconcile` / `WallpaperLogic.safeOrphans`: dilewati sepenuhnya bila indeks tidak tepercaya, dan juga bila indeks kosong padahal folder berisi berkas wallpaper. Kegagalan I/O ditelan per berkas dan tidak memperluas penghapusan. Perilaku normal (indeks valid + yatim sungguhan) tidak berubah.
- `ThemeRepository.pruneMissingWallpapers`: entri indeks yang berkasnya benar-benar tidak ada dipangkas secara atomik (Galeri tidak lagi menampilkan thumbnail kosong/hitungan keliru); tidak menyentuh berkas atau preset (referensi menggantung tetap memakai fallback halaman -> global -> tema); dilewati bila indeks tidak terbaca.
### Tes
- JVM penuh: 1462 lulus (3 dilewati; +12). Skenario: DataStore gagal dibaca -> tidak ada penghapusan; indeks korup -> tidak ada penghapusan/pemangkasan; 6 entri valid -> 6 berkas utuh; indeks kosong + folder berisi -> dilewati; entri tanpa berkas -> dipangkas, gambar lain utuh; yatim sungguhan -> dibersihkan normal; kegagalan saat membersihkan -> tidak memperluas penghapusan.
- Tidak dijalankan di HP (HP dipakai pengguna; tidak ada perubahan UI). Enam wallpaper yang hilang tidak dipulihkan; pengguna menambahkannya lagi lewat Galeri (entri indeks lama akan dipangkas otomatis saat Studio dibuka).

## Belum dirilis — Theme Studio 10.1d-2C revisi (panjang scroll, bagian lipat)
### Penyebab scroll berlebihan
- Semua bagian (preset, mode, 5 baris warna, galeri wallpaper, editor 7 slider, 7 baris per halaman) selalu terbuka: perkiraan konten sekitar 4200 px (sekitar 3 layar); pilihan halaman pratinjau memakai satu bagian penuh sendiri.
### Changed
- Bagian lipat (progressive disclosure): Preset, Mode dan warna, Galeri wallpaper, Atur wallpaper, Wallpaper per halaman. Awalnya hanya Preset terbuka; bagian tertutup tinggal satu baris judul + ringkasan keadaan (nama preset, mode, "n/10 · dipilih", "Diubah dari default", "n halaman diatur"); banyak bagian boleh terbuka sekaligus; keadaan buka/tutup bertahan saat rotasi.
- Pilihan halaman pratinjau menjadi dropdown "Global ▾" di kartu pratinjau (bagian "Pratinjau halaman" dihapus).
- Atur wallpaper dikelompokkan: tab "Posisi" (Isi/Pas, Zoom, Posisi X/Y) dan "Efek" (Blur, Opacity, Saturasi, Kecerahan) + Reset selalu terjangkau; paling banyak 4 slider tampil sekaligus.
- Tidak ada perubahan pada logika, rendering, BackgroundSpec, DataStore, atau sistem preset.
### Validasi HP (X6815D, build ini)
- Tampilan awal: header + pratinjau + Preset terbuka + 4 judul bagian ringkas muat dalam satu layar (tanpa scroll untuk melihat semua bagian). Bagian dibuka/ditutup lewat ketukan dan menampilkan konten yang benar (Galeri: tombol + thumbnail; Atur wallpaper: Posisi/Efek/Reset/Pas/Isi/Zoom/Posisi X/Y). Preset Kustom dan 6 wallpaper terbaca.
- NOT TESTED: ukuran scroll terukur sebelum/sesudah (hanya perkiraan), tab Efek, bilah Terapkan saat dirty, mini video menutupi bagian bawah (jendela mini terlihat menutupi sebagian baris saat bagian bawah), rotasi dan layar kecil. Sesi uji dihentikan karena HP dipakai pengguna.

## Belum dirilis — Theme Studio 10.1d-2C (tata letak ruang kerja)
### Changed
- Struktur ruang vertikal dirombak: yang menempel hanya header satu baris 44 dp dan pratinjau kompak; seluruh sisanya adalah daftar pengaturan.
- Pratinjau dipadatkan (kartu lagu + satu baris kontrol), `NavigationBar` tiruan dan judul "Pratinjau" dihapus (sekitar 240 px lebih lega), dapat diciutkan/ditampilkan dengan tombol di header; gestur cubit/geser tetap.
- Menu bawah aplikasi disembunyikan di rute Theme Studio (hanya `LocalifyApp.kt`, satu kondisi); mini player tetap tampil. Studio punya tombol Kembali dan bilah sendiri, dan draf tidak terbuang tak sengaja oleh pindah tab.
- Bilah Batal/Terapkan hanya muncul saat ada perubahan (tanpa perubahan seluruh tinggi layar dipakai pengaturan); tetap menghindari jendela video mini; padding dikurangi.
- Chip halaman pratinjau pindah ke dalam daftar (ikut bergulir, membungkus); preset memakai `FlowRow` (preset Kustom/buatan sendiri terlihat tanpa geser horizontal); tombol Simpan baru/Ganti nama/Duplikat/Hapus/Kembalikan Localify Default menjadi satu baris yang membungkus.
- Tujuh slider Wallpaper Editor menjadi satu baris per slider (label | slider | nilai), kira-kira setengah tinggi.
- Landscape: pratinjau di kiri, daftar pengaturan memenuhi tinggi layar di kanan.
### Tidak diubah
- Logika rendering, model konfigurasi, preset, Gallery, editor wallpaper (fungsi), halaman lain.
### Tes
- JVM penuh: 1450 lulus (3 dilewati); tidak ada tes JVM khusus tata letak.
- NOT TESTED di perangkat: seluruh tata letak (HP sedang dipakai pengguna): ukuran riil area daftar, rotasi, layar kecil, mini player/mini video, bilah Terapkan. Ditunda ke 10.1d-2D.

## Belum dirilis — Theme Studio 10.1d-2B (Editor wallpaper)
### Added
- Bagian "Atur wallpaper" di Studio (wallpaper global pada draf): pilihan Isi layar/Pas (FIT/FILL), slider Zoom 1-4, Posisi horizontal/vertikal (-100..100%), Blur 0-25, Opacity 0-100%, Saturasi 0-200%, Kecerahan -50..+50, dan tombol Reset penyesuaian (wallpaper terpilih tidak berubah).
- Gestur langsung pada kartu pratinjau (pratinjau Global dengan wallpaper terpilih): cubit = zoom, geser = posisi; memakai rentang yang sama dengan renderer sehingga tidak melewati tepi (`WallpaperRender.applyGesture`).
- Live preview memakai renderer `WallpaperBackdrop` yang sama; perubahan hanya pada draf sampai Terapkan, Batal membuangnya.
### Fixed (integrasi Draft/Apply, ditemukan di audit)
- `sameLook` membandingkan seluruh `BackgroundSpec` global (kecuali `color` cadangan yang belum dipakai) dan spec halaman; perubahan parameter menyalakan "Belum diterapkan".
- `toApply`/`toApplyIn` menyimpan seluruh spec global dan spec halaman (sebelumnya hanya `wallpaperId`). Save/Duplicate preset sudah membawa seluruh spec lewat `PresetManagement`.
### Tidak diubah
- Per halaman tetap hanya memilih wallpaper; `WallpaperStore`, file gambar, format JSON, dan penyimpanan tidak berubah; layout Studio (2C) belum dikerjakan.
### Tes
- JVM penuh: 1449 lulus (3 dilewati; +24 dari 1425: `WallpaperRenderTest` 15 dari 2A, `WallpaperEditorTest` 9, `ThemeRepositoryTest` +1 untuk persistensi spec utuh setelah restart repositori).
- NOT TESTED di perangkat: tampilan editor, slider, dan gestur di HP (HP sedang dipakai pengguna, ditunda ke 10.1d-2D). Preview memakai kartu berbeda rasio dari layar penuh, jadi area potong pada pratinjau dapat sedikit berbeda dari halaman aplikasi (posisi relatif sama).

## Belum dirilis — Theme Studio 10.1d-2A (fondasi rendering wallpaper)
### Added
- `WallpaperLayer` kini membawa `BackgroundSpec` utuh (sudah dijepit) + ukuran gambar; `ResolvedWallpapers` meneruskannya untuk global dan per halaman. Constructor lama tetap valid (default = tampilan lama).
- `domain/theme/WallpaperRender.kt` (murni, dites JVM): transformasi zoom+posisi (offset dibatasi `(ukuranTampil - wadah)/2`, tanpa tepi kosong pada FILL maupun FIT), ColorMatrix saturasi+kecerahan (satu matriks, null bila default), opacity, luma efektif untuk scrim, parameter blur; `BoxBlur` untuk cadangan.
- `WallpaperBackdrop` merender semua parameter: `graphicsLayer` (zoom/posisi), `ColorFilter.colorMatrix`, alpha gambar, scrim dari luma efektif. Crossfade kini berkunci ID: perubahan spec pada wallpaper yang sama langsung terlihat tanpa memudar (siap untuk slider 10.1d-2B).
- Blur: API 31+ `Modifier.blur` (RenderEffect GPU, tepi dijepit). API 26-30: Coil memuat bitmap kecil (sisi <= 360 px, < 1 MB), box-blur 3 lintasan di CPU (`BoxBlurTransformation`, di-cache per radius), lalu di-upscale GPU; fitur tidak dihilangkan di perangkat lama.
- Spec default: tanpa `graphicsLayer`, tanpa ColorFilter, tanpa blur/transformasi Coil, scrim dari luma asli = tampilan identik versi lama.
### Tidak diubah
- Tidak ada UI/slider (10.1d-2B), tidak ada perubahan layout (10.1d-2C), file gambar sumber tidak disentuh, format JSON/penyimpanan tidak berubah.
### Tes
- JVM: `WallpaperRenderTest` 15 tes baru (default identik, spec lewat resolver, tepi FILL/FIT, tanda dan batas offset, saturasi/kecerahan, opacity, luma efektif+scrim, radius blur, BoxBlur); seluruh paket `domain.theme` lulus.
- NOT TESTED di perangkat: render visual (HP sedang dipakai pengguna; ditunda ke 10.1d-2D), jalur cadangan blur API 26-30 (perangkat uji API 33; hanya `BoxBlur` yang dites JVM), performa blur.

## Belum dirilis — Theme Studio 10.1f (Manajemen preset)
### Added
- Simpan konfigurasi saat ini sebagai preset pengguna (nama divalidasi: tidak kosong, maks 30 karakter, unik tanpa membedakan huruf besar/kecil terhadap preset bawaan dan pengguna), langsung diaktifkan dalam satu transaksi DataStore.
- Ganti nama, Duplikat (seluruh konfigurasi: mode, aksen, palet, latar global, wallpaper per halaman; nama "X (salinan)", "X (salinan 2)"), Hapus dengan konfirmasi, Pilih/Terapkan, dan Kembalikan Localify Default (preset pengguna tidak dihapus).
- Terapkan pada preset pengguna memperbarui preset itu di tempat (id/nama tetap); preset "Kustom" lama tetap berfungsi. Batas 50 preset pengguna.
### Aturan keselamatan
- Preset bawaan tidak pernah disalin/ditulis ke penyimpanan pengguna dengan id-nya; tidak bisa diganti nama atau dihapus (duplikat hanya membaca).
- Menghapus preset tidak menyentuh indeks/berkas wallpaper; preset lain yang memakai wallpaper itu tetap utuh. Referensi wallpaper yang tidak ada di indeks dilepas saat menyimpan; yang rusak saat dirender tetap jatuh ke global (10.1e).
- Tanpa dependensi/izin baru; satu penyimpanan (DataStore `theme_studio`, `active_preset`, `user_presets_json`); format JSON tidak berubah.
### Tes
- JVM: 1425 lulus (3 dilewati; +16: `PresetManagementTest` 9, `ThemeRepositoryTest` +7 — simpan/rename/duplikat/hapus/terapkan/pulihkan default/persistensi/nama ganda/kompatibilitas wallpaper/batas).
- HP (X6815D): simpan "Uji A", duplikat, rename (nama ganda ditolak, tombol nonaktif), hapus duplikat, hapus preset aktif -> kembali ke Default; isi DataStore dicek: preset "Kustom" lama dan 6 wallpaper utuh; keadaan awal pengguna dipulihkan. NOT TESTED: pratinjau visual tiap preset di HP, rotasi saat dialog terbuka.

## Belum dirilis — Validasi perangkat 10.1e + perbaikan baris Playlist Video
### Fixed
- Halaman detail Playlist Video memakai `Surface(color = background)` per baris (opak) sehingga wallpaper tertutup blok (ditemukan pemilik; tidak tertangkap saat penggantian `ListItem`). Kini transparan saat `LocalWallpaperActive`; baris yang sedang diseret/menetap tetap opak agar efek angkat terlihat. Satu-satunya situs `colorScheme.background` penutup baris yang tersisa.
### Validasi HP (X6815D, build 10.1e + perbaikan ini; tanpa perubahan JVM)
- Sedang Diputar: wallpaper halaman (cerah) tampil dengan scrim terang, teks terbaca. Media Feed: wallpaper khusus (gelap) tampil, teks sekunder 4,7:1. Hapus wallpaper Feed -> Feed kembali ke global (warna berubah ke wallpaper global), global dan wallpaper Sedang Diputar tetap ada; berkas dan indeks terhapus.
- Studio (halaman dikecualikan) identik piksel dengan Pengaturan (global). Transisi Home <-> detail Playlist Video: 6+9 bingkai terukur konstan (tanpa kedip/wallpaper salah), navigasi cepat 21 ketukan, 0 crash.
- Bar bawah semi-transparan: wallpaper terlihat, label terbaca (cek visual). Mini player: terukur visual pada sesi sebelumnya (tidak diulang karena pemutaran ditutup).
- Pengamatan: pada panel Sedang Diputar/Feed gambar wallpaper muncul beberapa bingkai setelah panel tampil (decode asinkron); sesaat hanya warna latar polos.
- NOT TESTED: Equalizer, Statistik, Trash secara individual (kode tidak berubah), layar penuh video.


## Belum dirilis — Theme Studio 10.1e: background per halaman
### Added
- Prioritas: wallpaper halaman > global > tema. `PageKey` kini: HOME, SEARCH, LIBRARY, SETTINGS, DETAIL (semua halaman detail satu pengaturan), FEED (panel Media Feed), NOW_PLAYING (Sedang Diputar: musik dan video mode kotak). `navigation/PageKeys.kt` (`pageKeyOf(route)`, dari konstanta `Routes`); Equalizer, Statistik, Trash, Studio, dan route lain mengikuti global. Tanpa perubahan skema/DataStore/migrasi: `ThemePreset.pages` sudah ada sejak 10.1a (preset lama = ikut global).
- `ResolvedWallpapers` (domain): ID tak dikenal atau berkas tak dapat dipakai (`WallpaperStore.isUsable`: ada, tidak kosong, ukuran terbaca) jatuh ke global, lalu ke tema. `WallpaperLayerViewModel` menghitungnya di IO (memo per id). Hanya SATU `WallpaperBackdrop` (satu Crossfade yang kini menerima layer nullable, scrim per layer) di belakang Scaffold mengikuti ROUTE AKTIF; Media Feed dan Sedang Diputar memasang backdrop yang sama di panelnya masing-masing. Tanpa bitmap/renderer kedua.
- Theme Studio: bagian "Wallpaper per halaman" (baris per halaman, dialog pemilih dari gallery yang sama, "Ikuti global" satu-satunya cara menghapus pilihan halaman) dan chip pratinjau (Global/Home/Search/Library/Pengaturan/Detail/Media Feed/Sedang Diputar) pada kartu pratinjau. `ThemeStudioLogic.setPageWallpaper`; `sameLook`/`toApply` memuat `pages`; Draft/Apply/Buang tidak berubah. Hapus wallpaper melepas referensi di `global` dan `pages` (atomik, 10.1c): halaman kembali ke global; menghapus global tidak menyentuh wallpaper halaman.
- Permintaan pemilik (di tengah pengerjaan, referensi foto aplikasi lain): wallpaper tidak lagi tertutup blok. `core/design/ListItem` (wrapper M3 ListItem; impor diganti di 22 berkas) transparan saat `LocalWallpaperActive`; NavigationBar dan Mini Player menjadi semi-transparan (78%) di atas wallpaper. Ini MENGGANTI keputusan D8 ("Bottom Navigation dan Mini Player tetap opak") atas perintah pemilik.
### Technical Notes
- Tes: `PageWallpaperTest` + `FeedWallpaperTest` (12): pemetaan route, prioritas, ID tak dikenal/berkas rusak, hapus wallpaper halaman/global, preset lama, Feed/Sedang Diputar bukan route, JSON; total 1409 JVM lulus (3 dilewati).
- HP (X6815D; satu build + sesi): halaman Search (gelap), Library (cerah), Home/Settings (global) menampilkan wallpaper masing-masing dan bertahan setelah mulai ulang dingin; 21 ketukan navigasi cepat tanpa crash dan tiap halaman kembali ke wallpapernya; Apply tersimpan di DataStore; setelah penggantian ListItem, Library dan Pengaturan memperlihatkan wallpaper di balik daftar (tanpa blok), teks terbaca.
- TIDAK diuji di HP: wallpaper Media Feed dan Sedang Diputar (atas permintaan pemilik), transisi bersama Home <-> Playlist Video (uji otomatis berulang keluar dari aplikasi karena tombol Back; tidak ada bukti), penghapusan wallpaper halaman di perangkat (hanya JVM + bukti atomik 10.1c), halaman yang dikecualikan (kode tidak berubah), kinerja/memori. Catatan: area daftar Studio sempit (pratinjau + chip menyita sekitar separuh layar); pertimbangkan memadatkan pratinjau.


## Belum dirilis — Theme Studio 10.1d: lapisan wallpaper global dan scrim
### Added
- `feature/theme/WallpaperBackdrop` + `WallpaperLayerViewModel`: wallpaper preset AKTIF digambar sebagai latar global di belakang `Scaffold` (`LocalifyApp`); bila ada, Scaffold transparan sehingga semua halaman NavHost memperlihatkannya (Home, Search, Library, Settings, Detail, Equalizer, Statistik, Trash, Studio). Bar bawah dan mini player tetap opak; Now Playing, layar penuh video, PiP, Feed, dan penampil foto di atasnya tidak berubah. Gambar dari salinan internal 10.1c (FILL = menutup dengan pemotongan tengah, FIT = utuh), decode sesuai ukuran layar oleh Coil, `Crossfade` saat berganti (tidak ada gambar lama tertinggal); berkas hilang atau id tak dikenal = hanya warna latar, tanpa error.
- Scrim (`domain/theme/WallpaperScrim`): warna = warna LATAR tema, opasitas otomatis dari luminans wallpaper (disimpan saat impor) sehingga teks SEKUNDER tema tetap >= 4,5:1; dijepit 35%..85% (selalu ada scrim minimum, wallpaper tidak hilang). Perhitungan pesimis (+0,15 luminans di tema gelap / -0,15 di tema terang).
- Pratinjau draf: kartu pratinjau Studio menggambar wallpaper draf + scrim memakai skema draf; tema/latar aplikasi tidak berubah sebelum Apply. Apply menerapkan; Batal/Buang tidak mengubah preset aktif; hapus wallpaper yang dipakai melepas referensi (aturan 10.1c) dan latar kembali polos.
### Fixed
- Dengan container Scaffold transparan, teks tanpa warna eksplisit menjadi HITAM di latar gelap: `contentColor` Scaffold kini ditetapkan eksplisit ke `onBackground`.
- Scrim awal dihitung terhadap teks utama sehingga teks sekunder di wallpaper cerah hanya 2,3:1; kini terhadap teks sekunder (diukur 4,7:1).
### Technical Notes
- Tanpa dependensi/izin baru, tanpa perubahan `WallpaperStore`/format metadata (hanya helper path aditif); satu-satunya perubahan pada 10.1c: `ThemeStudioLogic.sameLook`/`toApply` sudah memuat wallpaper sejak 10.1c.
- Tes: `WallpaperScrimTest` (8, batas, monotonik, kontras target, layer tak dikenal); total 1398 JVM lulus (3 dilewati). HP (X6815D; wallpaper uji gradasi cerah/gelap/berwarna diimpor lewat Photo Picker): Gelap + cerah/gelap/berwarna teks utama 9,8/19,2/13,0 dan sekunder 4,7/9,2/6,2; Terang + cerah/gelap teks utama 17,4/12,6 dan sekunder 6,5/4,7; pratinjau tidak mengubah halaman aplikasi; Batal/Buang tidak mengubah preset aktif; hapus wallpaper aktif -> latar polos, 0 crash; semua halaman (Home, Search, Library, Settings, Studio) menampilkan wallpaper (solid-bg 0%).
- Tidak diuji: tampilan wallpaper di Equalizer/Statistik/Trash/halaman Detail (diasumsikan sama; Scaffold yang sama), mode FIT (hanya jalur kode, belum ada kontrol UI), kinerja/memori dengan wallpaper (tidak diukur: satu bitmap <= ~12 MB), jank saat scroll di atas wallpaper.


## Belum dirilis — Theme Studio 10.1c: Wallpaper Store dan Gallery
### Added
- `data/theme/WallpaperStore` + `domain/theme/Wallpaper.kt` (`WallpaperLogic`, `WallpaperMeta`): impor lewat System Photo Picker (utama) atau pemilih berkas SAF (alternatif), tanpa izin penyimpanan baru. Sumber dibaca sekali: decode berskala (`inSampleSize`, tanpa memuat resolusi penuh), koreksi orientasi EXIF, sisi terpanjang <= 2048 px (tidak diperbesar), simpan WebP + thumbnail 320 px di `filesDir/wallpapers/` (`{id}.webp`, `{id}.t.webp`), luminans rata-rata untuk scrim 10.1d. Berkas asli pengguna tidak diubah. Maks 10 wallpaper (ditolak dengan pesan jelas); berkas bukan gambar/rusak/gagal tulis menjadi hasil bertipe (tanpa crash dan tanpa berkas setengah jadi).
- Indeks wallpaper di `ThemeRepository` (DataStore, kunci `wallpapers_json`); `addWallpaper` memutuskan batas di dalam transaksi (tahan balapan). `removeWallpaper` menghapus dari indeks DAN melepas semua referensi dari preset pengguna (latar global dan halaman) dalam satu transaksi, baru berkas dihapus; sisa berkas yatim dibersihkan saat Studio dibuka.
- Theme Studio: bagian "Wallpaper (n/10)" dengan tombol Tambah foto / Pilih berkas, thumbnail (Coil, 300 px), ketuk = pilih/lepas untuk tema, menu Info dan Hapus; hapus meminta konfirmasi dan menyebut pemakai bila masih dipakai. Pilihan wallpaper ikut draf/Apply (preset "Kustom"); penggambaran sebagai latar BELUM ada (10.1d).
### Fixed (ditemukan oleh uji perangkat)
- Impor selalu gagal "Berkas tidak bisa dibuka": `BitmapFactory.decodeStream` mengembalikan null pada mode `inJustDecodeBounds`; keberhasilan dibuka kini diperiksa terpisah.
- Penamaan berkas turunan `_t`/`_b` bisa bertabrakan dengan id yang berakhiran sama; diganti `.t.`/`.b.`.
### Technical Notes
- Tes: `WallpaperLogicTest` (11) dan 2 tes repository baru (batas 10 + persistensi; hapus atomik tanpa referensi menggantung); `WallpaperStoreTest` instrumented (7, di HP: resize 4000x3000 -> 2048x1536, tidak diperbesar, 8000x6000 berhasil, korup/non-gambar gagal bersih, batas 10, hapus + lepas referensi, bersih yatim, berkas asli tak berubah) memakai direktori dan DataStore sendiri. Total JVM 1390 lulus (3 dilewati).
- Alur nyata di HP: Photo Picker sistem tanpa izin -> 1/10, berkas gambar + thumbnail tersimpan; pilih + Terapkan; Hapus menampilkan dialog dengan pemakai "Kustom"; Batal menjaga berkas; hapus menghasilkan 0/10 dan 0 berkas; 0 crash.
- Tidak diuji: jalur SAF dengan penyedia nyata dan API 26-29 (kontrak yang sama dengan Photo Picker fallback AndroidX; hanya kompilasi), gambar EXIF berotasi dari kamera nyata, memori Gallery dengan 10 thumbnail (tidak diukur; thumbnail <= 320 px, perkiraan < 3 MB).


## Belum dirilis — Perbaikan crash lookahead saat ganti tema
### Fixed
- Crash Compose "Placement happened before lookahead" tercatat sekali saat uji ganti tema: penyebabnya `movableContentOf` (dipakai di 10.1b untuk menghindari cache warna komponen M3 yang basi) memindahkan seluruh isi aplikasi, termasuk `SharedTransitionLayout`. Diganti: `LocalifyTheme` tidak lagi memindahkan isi; saat skema berganti setelah komposisi pertama, Activity dibuat ulang sekali (`recreate()`), sehingga ColorScheme dan cache komponen baru, tanpa kilatan (warna jendela/bar sudah disetel) dan state (ViewModel, NavController, pemutaran di service) tetap.
- Uji HP: 8 kali ganti Terang-Gelap beruntun, 0 crash, warna benar (tanpa komponen basi), layar Theme Studio tetap terbuka setelah Apply.


## Belum dirilis — Perbaikan kontras window/overlay Terang-Gelap (mengikuti Theme Engine)
### Fixed
- `windowContainer` memaksa latar hitam + isi putih saat transparansi < 100% sementara kontrol di dalamnya (ListItem, Switch, Slider, chip) memakai warna tema, sehingga di tema Terang teks gelap di atas latar hitam. Kini latar = warna TEMA (`surfaceContainer*`) dengan opasitas per peran, dan `windowContent` = warna tema.
- Panel overlay video (kecepatan, A-B, rekomendasi) memakai latar/isi hardcoded; kini `overlayPanelColors()`: tema Gelap = tampilan lama persis (101010 + putih, 90%), tema Terang = permukaan tema + `onSurface` (94%). Scrim khusus video/foto tidak diubah.
### Changed
- Opasitas bawaan (hanya bila pengguna belum menyetel "Transparansi window"): Terang dialog 96%, sheet 96%, overlay 94%, scrim 40%; Gelap dialog 94%, sheet 92%, overlay 90%, scrim 50% (`domain/ui/WindowAlpha`, dites). Nilai pengguna tetap berlaku: penuh untuk overlay/jendela video di tema Gelap; dialog dan sheet aplikasi dijaga minimal 85% dan overlay di tema Terang minimal 80% agar teks tidak bertabrakan dengan isi di belakang (pengguna di HP uji menyetel 55%).
- Semua `AlertDialog` aplikasi (14 titik) dialihkan ke `ImmersiveAlertDialog` (satu jalur: warna tema, opasitas, scrim); `ModalBottomSheet` (Library, Playlist, Mini Player, Lirik) memakai scrim dan opasitas sheet; dialog memakai `dimAmount` sesuai scrim. Sheet Visualizer dan menu jendela video memakai peran overlay.
### Technical Notes
- Tes: `WindowAlphaTest` (5); total 1377 tes JVM lulus. HP (X6815D, diukur lewat piksel): Gelap dialog 26242A teks putih 15,3:1, sheet 1B191D 17,5:1, scrim 50%; Terang dialog DCDCDC teks 13,7:1, sheet E8E8E8 15,3:1, scrim 40%; Visualizer dan Equalizer Terang terbaca (dicek visual). 12 kali ganti tema beruntun tanpa crash.
- BELUM diuji di perangkat: panel kecepatan/A-B/rekomendasi di layar penuh video (hanya kompilasi + jalur Gelap identik tampilan lama). Satu crash Compose "Placement happened before lookahead" tercatat sekali (14:52) selama uji ganti tema dan tidak bisa direproduksi; diduga terkait `SharedTransitionLayout` yang sudah ada, perlu dipantau.


## Belum dirilis — Theme Studio 10.1b: layar Theme Studio dan kustomisasi dasar
### Added
- Pengaturan > Tema > Theme Studio (`feature/theme/ThemeStudioScreen`, `ThemeStudioViewModel`, rute `theme_studio`): pratinjau langsung (MaterialTheme lokal dari `LocalifyColorSchemes`, Theme Engine 10.1a yang sama), preset bawaan + "Kembalikan Localify Default", mode Gelap/Terang/Ikuti sistem, Dynamic Color (API 31+), aksen dan warna latar/permukaan/permukaan tinggi/teks sekunder (palet siap pakai, masukan hex #RRGGBB, "Otomatis"), Terapkan/Batal, konfirmasi saat keluar dengan perubahan belum diterapkan.
- `domain/theme/ThemeStudioLogic` (draf, kesamaan tampilan, hasil Apply, palet); `ThemeRepository.apply` menyimpan preset DAN mengaktifkannya dalam satu transaksi (tanpa keadaan setengah jadi). Hasil kustom disimpan sebagai satu preset pengguna "Kustom"; bila sama dengan preset bawaan, yang bawaan diaktifkan (tanpa salinan).
### Fixed
- Setelah Apply, komponen tertentu (mis. ListItem) tetap berwarna tema lama: Material3 1.3 memperbarui ColorScheme yang diingat di tempat dan tidak mengosongkan cache warna komponen. `LocalifyTheme` kini memakai `key(scheme)` + `movableContentOf` sehingga skema baru = MaterialTheme baru, tanpa kehilangan state aplikasi (NavController tetap).
- Tombol Terapkan/Batal tidak boleh tertutup jendela video mini: bilah dipersempit di sebelah kiri jendela itu (`VideoUi.miniWindowBounds`).
### Technical Notes
- Tes: +`ThemeStudioLogicTest` (8) dan tes `apply` atomik; total 1372 tes JVM lulus (3 dilewati).
- Perangkat (X6815D, Android 13), diukur lewat uiautomator dan piksel (tanpa tangkapan layar tersimpan): pratinjau berubah tanpa mengubah tema aplikasi; Terapkan menerapkan; Gelap, Terang, Ikuti sistem (night yes/no), Dynamic Color (terang FFF4F9, gelap 1D0F13), aksen kustom (disesuaikan kontras di latar terang), bar status dan navigasi mengikuti tema, draf selamat dari recreate Activity, tema bertahan setelah force-stop, Batal membuang draf. Rotasi layar tidak berlaku (aplikasi terkunci Potret). Belum dicek manual oleh pemilik: keterbacaan visual menyeluruh semua layar di Terang/Dinamis.


## Belum dirilis — Theme Studio 10.1a: fondasi Theme Engine (belum ada UI Studio; belum diuji Light/Dinamis di perangkat)
### Added
- `domain/theme`: `ThemeConfig`/`ThemePreset`/`BackgroundSpec` (kolom wallpaper dicadangkan untuk 10.1c-e, dijepit), preset bawaan (Localify gelap = tampilan lama persis, terang, ikuti sistem, dinamis, biru, ungu), `MiniJson` (tanpa org.json/dependensi baru), `ThemeJson` (serialisasi, parse toleran, validasi, jepit, dokumen ekspor ber-`schemaVersion`), `ThemeColorLogic` (kontras WCAG, foreground otomatis, `ensureContrast`), `ThemeResolver` (turunan token Terang/Gelap dari mode+aksen+penimpaan palet).
- `data/theme/ThemeRepository` (DataStore `theme_studio`, D-R16): dimuat asinkron dari `Application.onCreate`; setActive/upsert/delete/reset membaca keadaan tersimpan di dalam transaksi edit (bukan salinan StateFlow). Pengaturan lain tidak dipindah dari Room; tanpa migrasi Room.
- `LocalifyTheme(config)` + `LocalifyColorSchemes`: Dark, Light, dan Dynamic Color (API 31+) lewat satu `MaterialTheme.colorScheme`; preset bawaan memakai skema lama persis (identitas tidak berubah). `SystemBarsController.applyTheme` menyelaraskan warna bar sistem, ikon terang/gelap, dan latar jendela (sebelumnya tetap #121212 dari XML).
- Tanpa kilatan tema, tanpa `runBlocking`: cermin warna latar terakhir (`ThemeBoot`, SharedPreferences kecil) menyetel jendela/bar sebelum frame pertama; `MainActivity` menahan frame pertama (`OnPreDrawListener`, batas pengaman 400 ms) sampai konfigurasi siap.
### Audit komponen berasumsi gelap
- Layar utama (Home, Library, Search, Settings, Detail, Player) tidak memakai warna hardcoded; semua lewat token. `Color.Black/White` yang tersisa adalah scrim/lencana di atas thumbnail/video dan sengaja dipertahankan. Tidak ada komponen yang perlu diubah.
### Technical Notes
- Tes: `ThemeLogicTest` (17) dan `ThemeRepositoryTest` (4, DataStore asli di berkas sementara termasuk berkas korup); total 1363 tes JVM lulus (3 dilewati). Tes menemukan dan memperbaiki balapan di `setActive` (memvalidasi terhadap StateFlow yang belum diperbarui).
- Belum diuji di perangkat: mode Terang, Dinamis, preset non-bawaan (belum ada UI untuk mengubahnya), jendela awal sistem pada pengguna Light (R1).


## Perbaikan: swipe horizontal daftar kartu Overlay Rekomendasi sering tidak merespons
- Akar masalah: panel overlay memasang `pointerInput` yang mengonsumsi SEMUA event (termasuk gerak) di Main pass. Drag LazyRow di bawah touch slop menunggu Final pass dan membatalkan diri bila ada ancestor yang sudah mengonsumsi event itu, sehingga swipe pertama/berikutnya gagal secara acak (terjadi sama di potret dan lanskap, semua tab).
- Perbaikan (satu baris di `RecommendationOverlay.kt`): penyerap sentuhan panel diganti `detectTapGestures { }` (pola yang sama dengan SpeedPanel/AbRepeatPanel) yang tidak mengonsumsi gerak. Tidak ada perubahan ambang, ukuran, desain, swipe vertikal, atau tab.
- Diuji di HP (Infinix X6815D, Android 13) via adb: potret dan lanskap, kedua tab. Belum teruji: rotasi fisik saat overlay terbuka (adb tidak bisa memicu rotasi karena Putar otomatis memakai SENSOR), swipe jari nyata, gestur tiga zona/seek/zoom (hanya sebagian, video uji 6 detik berulang).

## AI Subtitle video (M2) + perbaikan Romaji subtitle
- Buat subtitle dari suara video (offline, Whisper yang sudah ada): chip di mode kotak video, pratinjau + sunting/hapus baris, simpan lewat SubtitleRepository sebagai ASS dengan tag karaoke kf.
- Satu panggilan Whisper per jendela 30 dtk (25 dtk + 5 dtk tumpang tindih); loop halusinasi dalam satu panggilan panjang terbukti menghapus 0:00-1:56, jadi potongan pendek + pengulangan per irisan 15 dtk bila keluaran macet.
- Pekerjaan: slot tunggal global, manifest + sewa + epoch, checkpoint per potongan, pemulihan setelah proses mati, jeda otomatis (ProtectionPolicy, AI Lirik diutamakan, menunggu playback), penahanan playback untuk pekerjaan yang dimulai pengguna, Batal membersihkan semua berkas.
- Romaji subtitle kini sama dengan Romaji AI Lirik (Jepang dan Korea, teks campuran); baris Romaji hanya muncul bila berbeda dari teks asli.
- Tidak ada perubahan skema Room, dependency, manifest, atau AI Lirik.
- Belum teruji di HP: SAF-tree, worker macet dalam proses sama (hanya JVM), FAILED(STUCK), Android 15.

## Penyesuaian penempatan 16 gaya visualizer baru (Musik dan Video; tanpa menyentuh gaya lama)
- Musik: gaya baru hanya memakai area yang tidak menimpa sampul, mengikuti Gelombang: Antara info dan kontrol (bawaan) dan Di bawah sampul; gaya abstrak juga boleh Latar layar (seperti Ambient) dengan kepekatan digambar 50% agar sampul dan teks terbaca. Posisi di atas sampul (Atas/Tengah/Bawah) dan Mengelilingi sampul tidak ditawarkan untuk gaya baru (hanya Batang/Lingkaran).
- Video: 10 gaya berbentuk strip (Spectrum, Mirror, 3D, LED, Line, Oscilloscope, Gradient Flow, Fire, Smoke, Liquid) kini memakai tata letak otomatis yang SAMA dengan Batang/Gelombang (`VisualizerLayout.video`: pita hitam di luar gambar, dok tipis di atas zona subtitle/HUD, mengikuti orientasi, layar penuh, dan inset; subtitle naik; disembunyikan bila ruang kurang); posisi di panel dikunci seperti Batang/Gelombang. 6 gaya ringkas (Radial, Particle, Plasma, Geometric, Tunnel, Galaxy) hanya di Sudut seperti Lingkaran. LED menyesuaikan jumlah baris dengan tinggi area (segmen minimal ~4,5 dp).
- Perubahan pada file lama terbatas pada: kondisi cabang strip Video (menambah gaya baru), pengali kepekatan latar, dan kunci posisi di panel; renderer lima gaya lama tidak disentuh. Uji: 5 tes baru (total 1238, 0 gagal); HP: Fire (strip, pita hitam di bawah gambar), Plasma (sudut, inline dan layar penuh), LED (layar penuh, HUD tersembunyi/terlihat sama seperti Batang), Galaxy dan Mirror di Musik (di bawah sampul). BELUM di HP: Latar layar Musik, lanskap, subtitle aktif bersama gaya baru, PiP, dan mode hemat.

## Belum dirilis — 16 gaya visualizer baru (premium; ADD ONLY)
- Gaya tambahan di menu Gaya Visualizer (Musik dan Video) tanpa mengubah lima gaya lama (Mati, Batang, Gelombang, Lingkaran, Ambient): Spectrum, Mirror Spectrum, 3D Spectrum, LED Equalizer, Line Spectrum, Radial Spectrum, Particle, Liquid, Plasma, Geometric, Tunnel, Oscilloscope, Gradient Flow, Fire, Smoke, Galaxy. CATATAN JUMLAH: daftar pada spesifikasi bernomor 6–21 = 16 gaya bernama (tertulis "15" dan total 20); seluruh 16 diimplementasikan, total menu 21 pilihan (5 lama + 16 baru).
- Arsitektur: `VisualizerStyle` mendapat 16 entri baru (nilai tersimpan baru: spectrum, mirror_spectrum, spectrum_3d, led, line_spectrum, radial, particle, liquid, plasma, geometric, tunnel, oscilloscope, gradient_flow, fire, smoke, galaxy; alias lama "mirror"/"line" tetap ke Batang/Gelombang). Renderer terisolasi di `feature/player/PremiumVisualizer.kt` (`PremiumViz`), dipanggil dari satu cabang `else` di `VisualizerOverlay`; aturan murni (keluarga gaya, posisi per gaya, matematika pita, riwayat, medan partikel) di `domain/playback/PremiumVizMath.kt`. Jalur data audio sama (40 pita dari `SpectrumTapProcessor` + `MusicalMotionEngine`): tanpa Visualizer API/RECORD_AUDIO, tanpa player/service baru, tanpa library atau dependensi, tanpa perubahan manifest. Sistem warna, ukuran, posisi, transparansi, latar, mode hemat, dan penyimpanan yang ada dipakai apa adanya; tanpa pengaturan baru (jadi tanpa kebutuhan reset tambahan). Posisi tersedia per keluarga: spektrum (strip) dan abstrak (tengah/latar/sudut/tepi).
- Teknik: FFT/pemetaan logaritmik/penghalusan dari mesin lama; ditambah follower attack/release (bass/mid/treble/dentuman) per bingkai, medan partikel struktur-larik, riwayat spektrum untuk kedalaman 3D, sprite pendar 64x64 sekali dibuat (pendar tanpa blur/shader), kurva mulus (Bezier titik tengah), brush/filter/stroke di-cache dan dibangun ulang hanya saat ukuran/warna berubah (tanpa alokasi per bingkai selain objek kecil value-class). Mode hemat/Battery Saver (`renderProfile.glow` false) = kualitas rendah: pendar dilewati dan jumlah elemen dikurangi (LED 16x10, Fire 12 lidah tanpa bara, Galaxy setengah bintang, dst.); kualitas tinggi = normal. Medium tidak dibuat (tidak ada pengaturan kualitas tiga tingkat).
- Uji: JVM 26 kasus baru (aturan gaya/posisi/nilai tersimpan, matematika pita, riwayat, medan partikel); seluruh suite 1233 tes, 0 gagal (3 dilewati sejak sebelumnya); assembleDebug berhasil. HP (Infinix, Android 13, adb, video diputar, panel Visualizer video): semua 16 gaya dipilih dan tersimpan (diverifikasi di basis data) dan dilihat tampil; gaya lama Batang/Gelombang/Lingkaran/Ambient tetap memutar. Perf (log VizPerf debug, ~30 fps stabil): waktu gambar gaya baru sekitar 0,4–2,7 ms vs gaya lama 0,1–1,1 ms; gfxinfo 10 dtk: jank 0,5–4,0% (Batang lama 2,4%), median 9–11 ms; PSS 260–274 MB tanpa tren naik antar gaya. BELUM: uji dengar bass/mid/treble terpisah dengan lagu uji, uji baterai/GPU/FPS jangka panjang, pause/resume/ganti lagu per gaya, mode hemat di HP, dan tampilan 16 gaya di pemutar Musik (hanya Video yang dicoba); semuanya perlu pemeriksaan manual.

## Revisi UI Feature 2 (2): latar overlay mengikuti Transparansi window Video Player
- Latar panel "Video lainnya" memakai pola yang sama dengan panel kecepatan/A-B: `Color(0xE6101010)` × `LocalWindowAlpha` (sumber tunggal `UiPrefs.windowAlpha`, slider "Transparansi window" di menu ⋮). Tidak ada preference, state, atau pemetaan nilai baru; hanya latar yang terpengaruh (teks, thumbnail, tombol tetap jelas). Perubahan slider langsung tercermin. Diuji di HP: 55% (awal) vs 99% (panel jelas lebih gelap), nilai dikembalikan 55%.

## Revisi UI Feature 2: overlay rekomendasi gaya YouTube (hanya tampilan)
- Overlay kini translusen di atas video (video tetap terlihat): header "Video lainnya" kiri-atas, tombol tutup (X) kanan-atas, tab berupa pil horizontal, dan kartu video berjajar horizontal (thumbnail 16:9, badge durasi, judul 2 baris, ukuran berkas; lebar 240 dp potret / 220 dp lanskap) yang digeser kiri-kanan. Tinggi panel potret 0,62 → 0,45 layar (ambang 50% tetap relatif panel). Logika tab, sumber data, picker, pemilihan/playback, gestur, HUD/Shorts/PiP/kunci, dan penutupan (latar, seret header, Back, X memanggil penutupan yang sama) tidak diubah. Uji: seluruh suite lulus; HP lanskap: tampilan, geser horizontal, X; potret belum diuji di HP.

## Belum dirilis — Feature 2: Overlay rekomendasi video (swipe-up) + gesture tiga zona (diuji sebagian di perangkat)
- Konteks sumber playback (`VideoPlaySource`: None, Home, Folder, Playlist) dicatat EKSPLISIT saat pemutaran dimulai (`VideoUi.playSource`): Home, Folder (video tunggal = folder yang dilihat, tanpa subfolder; Putar semua/Acak = cabang folder termasuk subfolder; baik tab Video maupun tab Media), Playlist (id; nama diambil langsung dari playlist). Notifikasi rekomendasi dan Media Feed = tanpa sumber. Memilih video dari overlay TIDAK mengubah sumber (`playFromOverlay`). Konteks hanya di memori: setelah proses mati overlay hanya menampilkan tab dasar.
- Overlay "Video lain" (`RecommendationOverlay`, `RecommendationOverlayViewModel`, penyusun tab murni `RecommendationTabs`): tab Semua, Dari [Folder], Dari [Playlist], Terkait (folder fisik video aktif lewat volume+path ternormalisasi; disembunyikan bila identik dengan Dari Folder), Untuk Anda (acak lokal lewat `RecommendationPicker` Stage 0 dengan pool video terpisah, tanpa klaim AI, tanpa ulang antar pembukaan sampai pool habis). Tab kosong disembunyikan; playlist sumber dihapus = tab hilang; media hilang/tidak playable tidak tampil; daftar lazy dengan thumbnail dari cache yang ada, tanpa pemindaian ulang (data dibaca hanya selagi overlay terbuka). Memilih video memutar lewat `playVideos` yang ada (antrean = daftar tab); menutup overlay tidak menghentikan video.
- Swipe-up (hanya layar penuh): dimulai dari pita 96 dp tepat di atas inset gestur sistem (`WindowInsets.systemGestures`), hanya bila HUD tersembunyi, tidak terkunci, bukan Shorts/PiP, dan bukan di teks subtitle. Panel mengikuti jari (progres dibaca di fase gambar), ambang buka 50%, lalu animasi pegas; ketuk latar, seret kepala ke bawah, atau Back menutup. Overlay digambar di atas video tanpa mengubah ukuran/posisi rect video. Gerak lain (mendatar, diagonal, ke bawah) dilepas ke gestur video seperti biasa; HUD terlihat = swipe-up tidak melakukan apa pun. Tanpa handle tambahan.
- Tiga zona horizontal untuk geser tegak (`VideoGestureZones`): kiri = kecerahan, tengah = pergantian mode (kotak: ke atas; layar penuh: ke bawah), kanan = volume; diagonal (|dy| < 1,5·|dx|) diabaikan; zona tengah mati selama sesi Shorts; gestur area hitam di luar gambar, seek mendatar, cubit, subtitle, ketuk tetap seperti sebelumnya; terkunci = semua gestur dan overlay mati.
- Uji: JVM 27 kasus baru (`RecommendationTabsTest` 15, `VideoGestureZonesTest` 7, `RecommendationOverlayGestureTest` 5); seluruh suite 1207 tes, 0 gagal (3 dilewati sejak sebelumnya); `assembleDebug` berhasil. HP (adb, Android 13, Infinix): swipe-up saat HUD terlihat tidak membuka overlay; HUD tersembunyi membuka overlay (tab dasar), rect video tidak bergeser; di bawah 50% menutup; ketuk latar menutup; tab Untuk Anda; memilih video memutar video lain di layar penuh; konteks Folder (tab "Dari Alarms", Terkait tersembunyi); zona tengah turun (layar penuh → kotak) dan naik (kotak → layar penuh); zona kiri = kecerahan (dikembalikan). BELUM di HP: konteks Playlist, Putar semua/Acak folder, tab Terkait berbeda dari Dari Folder, sesi Shorts, layar terkunci, PiP, gestur navigasi sistem, lanskap, zona kanan (volume), dan pemulihan setelah proses mati.
- Tanpa perubahan manifest, dependensi, minSdk/targetSdk, INTERNET, `RecommendationPicker`, atau notifikasi Feature 1.

## Belum dirilis — Feature 1: Notifikasi rekomendasi media acak (Android 13+; diuji sebagian di perangkat)
- Revisi terbatas (disetujui): batas minimum 30 menit antar notifikasi DIHAPUS sepenuhnya (tanpa pengganti); satu-satunya batas adalah 3 per hari kalender lokal. Kuota kini satu kunci atomik `reco_notif_quota` di `app_settings` (format `v1|tanggal|jumlah|waktu-terakhir-ms|jenis-terakhir`; reservasi sebelum kirim dan rollback seluruh catatan tetap). Catatan rusak, terpotong, atau berversi lain dibaca sebagai keadaan kosong. Kunci lama `reco_notif_day/count/last_ms/last_kind` tidak lagi dibaca (sisa di HP uji tidak berbahaya). Tanpa migrasi, manifest, atau dependensi baru. Uji: 13 kasus `RecommendationQuotaTest` (hanya ini yang dijalankan; seluruh suite, `assembleDebug`, dan uji HP tidak dijalankan pada revisi ini).
- Satu notifikasi senyap berisi lagu (artwork, judul, artis) atau video (thumbnail, judul, durasi) lokal acak. Pengaturan: kelompok "Rekomendasi notifikasi" di Pengaturan (master opt-in, musik, video; berlaku langsung, jadwal WorkManager disinkronkan seketika). Di Android 12 ke bawah fitur tidak aktif dan hanya ada keterangan; `minSdk` tidak berubah.
- Penjadwalan: `RecommendationScheduler` = satu pekerjaan periodik unik (`reco_notification_check`, 60 menit, inexact, `KEEP`, tanpa exact alarm/foreground service). Master OFF atau kedua jenis mati = jadwal dibatalkan.
- `RecommendationWorker` (satu-satunya worker): tahan bila Localify terbuka di layar (`ForegroundGate`: PiP dianggap bukan foreground; kuota tidak disentuh), periksa izin/pemblokiran notifikasi dan channel, kuota harian 3 per hari kalender lokal, tanpa jarak minimum (kuota dicadangkan sebelum kirim, dikembalikan bila gagal), kandidat disaring aturan folder Home dan diperiksa nyata bisa dibuka, pilih lewat `RecommendationPicker` (pool dan riwayat lagu/video terpisah, tersimpan di `app_settings`; tidak direset saat toggle), lalu kirim. Notifikasi: channel LOW, id tetap 7201 (memperbarui, tidak menumpuk), gambar bila ada dengan fallback teks.
- Ketuk notifikasi: `MainActivity` memproses intent di `onCreate`/`onNewIntent` (nonce disimpan permanen, tidak diproses dua kali); `RecommendationOpener` memutar lewat `playTracks` (antrean satu lagu) atau `playVideos` (antrean satu video) dan membuka layar Sedang Diputar; media yang sudah hilang = toast, tanpa mengubah playback. `playMixed` tidak dipakai. Tidak ada perubahan manifest, izin, dependency, atau perilaku notifikasi playback.
- Uji: JVM 38 kasus baru (55 di paket reco): pengaturan dan semua 8 kombinasi toggle, kuota/reset tanggal/rollback, ForegroundGate, chooser (pool terpisah, fallback jenis, kedua kosong, tak valid dilewati, riwayat pulih), codec, intent/nonce, rencana jadwal (ON/OFF saat sudah terjadwal). HP (adb, Android 13): jadwal unik 60 menit, toggle batalkan/jadwalkan ulang, tahan saat terbuka, kirim saat di latar, notifikasi LOW bergambar, ketuk memutar, nonce sama tidak memutar ulang, nonce baru memutar, id media palsu aman, kuota, izin dicabut. Belum di HP: batas 3/hari (hanya unit), PiP, channel diblokir, Android 12 ke bawah, perilaku Doze nyata.

## Belum dirilis — Stage 0: RecommendationPicker bersama (fondasi, belum dipakai fitur)
- `domain/reco/RecommendationPicker.kt`: pemilih acak murni Kotlin (tanpa Android/Compose/ExoPlayer/database) dengan anti-duplikat: tidak mengulang id sebelum semua kandidat terpakai, lalu siklus baru (tanpa pengulangan beruntun bila ada alternatif); id kembar = satu item; kandidat kosong = null; id yang tak lagi menjadi kandidat tidak pernah dipilih dan dipangkas dari riwayat; `exclude` untuk id yang sedang diputar; `pickMany` (id berbeda); `usedSnapshot`/`restoreUsed` untuk riwayat yang disimpan pemanggil; `Random` dapat disuntikkan. Satu instance = satu pool (musik dan video memakai instance terpisah).
- Uji: `RecommendationPickerTest` (17 kasus). Belum dipakai oleh notifikasi maupun overlay (Feature 1 dan 2 menyusul); tidak ada perubahan manifest, izin, repository, atau perilaku yang sudah ada.

## Belum dirilis — Video Enhancement (GL real-time; diuji sebagian di perangkat)
### Added
- Lima efek independen (sakelar + slider, semua OFF bawaan): Sharpening (unsharp mask luma dengan coring dan batas anti-halo), Denoise (bilateral 3x3 berbobot luma, menjaga tepi), Contrast (kurva-S luma terlindungi di bayangan/highlight), Warna (vibrance dengan perlindungan warna kulit + saturasi ringan), Brightness & Gamma (dua slider terpisah; angkat tengah-tonal tanpa washed-out). Satu shader gabungan satu pass; varian dikompilasi hanya untuk efek aktif; dither statis anti banding.
- Master ON/OFF (menyimpan konfigurasi), preset Original/Natural/Vivid/Sharp/Low Light/Custom (ubah manual = Custom; preset non-Original menyalakan master), Reset ke Original. Konfigurasi global, tersimpan di `app_settings` (`video_enhance_config`, satu string berversi; `EnhanceConfig`/`VideoEnhanceController`).
- Jendela "Peningkat video": item HUD baru `HudItem.ENHANCE` (juga di menu ⋮) yang membuka `VideoMenuWindow` (jendela Localify, dua kolom di lanskap, immersive, transparansi pengguna). Video tetap berjalan; perubahan berlaku langsung.
### Arsitektur
- Tetap satu ExoPlayer/MusicService. `EnhanceSurfaceRouter` (dipasang di `FadingPlayer`) memilih jalur: langsung (bawaan) atau tahap GL (`EnhanceGlPipeline`: thread EGL, SurfaceTexture OES, window surface dari TextureView). Pergantian hanya mengganti keluaran video player yang sama. Tanpa Media3 Effect, tanpa dependency/izin/manifest baru.
- Pipeline hidup hanya bila: ada efek aktif, surface valid, item punya trek video SDR, aplikasi tampil (`MainActivity` onStart/onStop), dan tidak dijeda > 30 dtk; selain itu dilepas penuh. Hysteresis 1,5 dtk untuk trek video yang sesaat kosong saat ganti item. HDR (PQ/HLG) dan Dolby Vision di-bypass. Kegagalan EGL/shader/swap kembali ke jalur langsung. Parameter berubah: frame terakhir digambar ulang (juga saat dijeda).
### Uji
- JVM: `EnhanceConfigTest` (11), `EnhanceShadersTest` (5), `EnhanceHdrTest` (3). Perangkat (adb, Android 13): semua varian shader terkompilasi dan jalan; ukuran piksel frame dijeda OFF vs tiap efek; ganti preset, slider, master, penyimpanan setelah restart; pipeline dilepas saat dijeda lama/latar/audio saja; PiP, recreate Activity, Media Feed. Belum: lip-sync perseptual, Shorts, HDR, GPU/baterai/suhu, kualitas visual wajah/malam/noise oleh manusia.

## Belum dirilis — Layar penuh video: layar menyala, bar sistem overlay, Remaining Time; tab Your Library bukan tombol Kembali
### Fixed / Changed
- Layar tetap menyala selama VIDEO memutar: sebelumnya tidak ada mekanisme (tidak ada `FLAG_KEEP_SCREEN_ON`/WakeLock). `VideoPlayerHost` kini mengatur `view.keepScreenOn = (isVideo && isPlaying)` (satu mekanisme; dilepas saat jeda/selesai/ditutup/Host dilepas; musik tak terpengaruh).
- Overlay bar status/navigasi yang disinkronkan dengan HUD DIBATALKAN atas permintaan pemilik: `SystemBarsController`, `statusBarsPadding()` pada HUD, dan timer/siklus bar dikembalikan persis ke kondisi sebelum pekerjaan itu (immersive layar penuh video seperti semula; bar hanya muncul lewat geser tepi).
- Tab Your Library tidak lagi berfungsi sebagai tombol Kembali (sebelumnya: di dalam Library mengetuk tab = `popBackStack()`/naik folder lewat `LibraryBackBridge`, keputusan lama); kini hanya membuka Library. `LibraryBackBridge` tetap dipakai tombol Kembali immersive.
- Layar penuh video memakai area notch (edge-to-edge): `layoutInDisplayCutoutMode = SHORT_EDGES` + `setDecorFitsSystemWindows(false)` selama layar penuh (tanpa itu DecorView menambahkan padding sebesar notch sehingga video berhenti di tepi notch); wadah video kini selebar layar penuh termasuk notch, kontrol diberi jarak `displayCutout` sendiri agar tidak tertutup. Mode skala TIDAK diubah: tetap Pas ke Layar (seluruh frame terlihat, rasio asli, tanpa crop/regang); strip hitam karena rasio video tetap ada (percobaan crop otomatis dibatalkan atas koreksi pemilik).
- Remaining Time ditempatkan di pojok paling kiri layar, di dalam area notch (digeser sejauh inset cutout kiri) seperti MX Player, sementara kontrol lain tetap diberi jarak notch. Di HP: teks terlihat di x~25 px dari tepi kiri (landscape).
- Pengaturan posisi Remaining Time (menu ⋮ video > Tampilan): Kiri atas (bawaan), Kanan atas, Kiri bawah, Kanan bawah; tersimpan di `UiPrefs`; sudut kanan juga ditarik ke tepi notch kanan (`RemainingPosition`, 1 tes JVM). Belum diuji di HP.
- Perbaikan notch: (1) crash "Placement happened before lookahead" saat Back di layar penuh (perubahan jendela kini di-post, bukan sinkron di efek); (2) padding kiri basi di Sedang Diputar potret setelah kembali dari landscape (Compose menyimpan inset cutout landscape karena DecorView mengonsumsi insets; kini insets Compose di-reset saat keluar); (3) nilai cutout awal disimpan sekali dan dipulihkan lewat penghitung pengguna (masuk-keluar cepat tidak membocorkan SHORT_EDGES); (4) jarak notch hanya untuk kontrol, lapisan gestur penuh sehingga sentuhan di sekitar notch diterima (`FullscreenWindow`). Fitur video-sampai-notch dan mode Pas ke Layar tidak diubah.
### Added
- Remaining Time gaya MX Player ("30:36 / -1:43:58": posisi / sisa, tanpa latar, di sudut paling kiri atas LAYAR) (potret dan landscape; bukan di dalam gambar video) saat HUD tersembunyi; disembunyikan saat HUD tampil (`RemainingTime`, 4 tes JVM). Tidak tampil bila durasi tidak diketahui; dari state posisi yang ada (tanpa timer baru). Pengaturan di jendela menu ⋮ video > Tampilan: saklar (bawaan hidup) dan slider ukuran 10-28 sp + Default (14 sp), tersimpan di `UiPrefs`. Posisi tetap pojok kiri atas.
- Ikon HUD "Simpan ke playlist" (sudah ada sebelumnya) tidak berubah.
### Verifikasi
- JVM lulus (RemainingTimeTest). Di HP lewat adb: `fl=KEEP_SCREEN_ON` ada saat video memutar dan hilang saat dijeda; Remaining Time tampil di kiri atas saat HUD tersembunyi; saat HUD tampil bar status/navigasi muncul sebagai overlay semi-transparan (terlihat di screenshot landscape). Belum diuji: rotasi potret/landscape bolak-balik, dampak pada subtitle/enhancement, kotak sentuh ikon HUD yang tertimpa bar status, perilaku di perangkat/Android lain, tab Your Library di HP.

## Belum dirilis — Playlist Video native (Room v11; diuji sebagian di perangkat)
### Added
- Section "Playlist Video" di Home (paling bawah, tepat sesudah Genre): carousel kartu (cover landscape, nama, jumlah video, menu ⋮, "Dimulai N× · Selesai N×") + tombol tambah. Halaman detail `vplaylist/{id}`: header cover besar yang ikut menggulung, jumlah video, sesi dimulai/selesai, Putar Semua, Acak, Edit; daftar (thumbnail landscape, judul, durasi, jumlah putar, penanda "Sedang diputar", menu ⋮); sortir per playlist lewat ikon + popup (Terbaru/Terlama ditambahkan, Paling sering/jarang diputar, Nama A-Z/Z-A, Urutan manual; disimpan per playlist, tidak mengubah urutan manual tersimpan); reorder manual (tekan lama, angkat berelevasi, seret, lepas; auto-scroll tepi; tersimpan dalam satu transaksi, hanya baris yang berpindah ditulis).
- Lima playlist bawaan (tak bisa dihapus/diganti nama): Paling Sering Diputar (dari `videos.playCount`, maks 100), Favorit (tabel baru `video_favorites`; sebelumnya TIDAK ada favorit video), Lanjutkan Menonton (`lastPositionMs` > 0, hanya di section ini), Baru Ditambahkan (`dateAdded`, maks 100), Tonton Nanti (manual). Playlist buatan: buat, ganti nama, ganti cover, tambah banyak video (pemilih bercari), hapus video, hapus playlist (berkas video tidak disentuh), info. Menu ⋮ video di tab Video/Media: "Tambah ke Favorit" dan "Simpan ke playlist".
- Cover: Thumbnail video pertama, Kolase 2×2, atau gambar pilihan (disalin kecil ≤800 px ke `filesDir/playlist_covers`, tetap tersimpan saat gaya diganti); bawaan global di Pengaturan > Playlist Video > Default Cover Style; memakai `VideoThumbnail`/`ThumbnailMemoryCache` yang ada (tanpa decode ulang); berkas cover hilang jatuh ke gaya global; ganti cover = crossfade.
- Statistik: aturan SATU hitungan putar global (`PlayTimeCounter`): 30 detik waktu putar NYATA = 1 hitungan (jeda/seek tidak menambah; resume tidak mereset; video < 30 detik dihitung saat selesai bila diputar ≥ setengah; putar ulang boleh dihitung baru). `VideoProgressTracker` memakainya menggantikan "hitung saat mulai" (memengaruhi `playCount`, `lastPlayedAt`, dan `video_play_history` sehingga Statistik/rak Home ikut aturan baru); tanpa tulis DB per detik.
- Sesi playlist (`PlaylistSession`, `PlaylistSessionTracker` di service): sesi dimulai saat pengguna memulai lewat playlist; selesai bila SEMUA video wajib selesai alami (Next manual bukan selesai; video gagal diputar dilewati dan tidak menghalangi); snapshot antrean; sesi aktif disimpan di `app_settings` (`vpl_active_session`) dan tersambung lagi bila antrean pemutar sama, sehingga tutup-buka aplikasi tidak membuat sesi baru. Satu pemutar (ExoPlayer di `MusicService`), `playVideos` yang ada.
- Pengaturan > Playlist Video: Default Cover Style, Putar otomatis berikutnya (jeda di akhir video selama sesi playlist bila mati), Repeat Playlist (Ikuti pemutar/Ulangi/Jangan ulangi; diterapkan saat sesi baru dimulai).
- Animasi: shared element cover kartu -> cover besar (`SharedTransitionLayout` membungkus NavHost; fallback tanpa shared element bila lingkup tak ada atau "Hapus animasi" aktif), header/info muncul menyusul, `animateItem` untuk tambah/hapus/sortir, elevasi dan skala saat diangkat, posisi scroll Home dipulihkan (`rememberRestoredListState("home")`).
- Menu ⋮ kembali berupa menu popup biasa (tampilan lama) dengan `ImmersivePopupEffect` yang menyembunyikan bar sistem pada jendela popup bila immersive aktif (belum diverifikasi di HP dengan immersive menyala). Layar penuh video: ikon "Simpan ke playlist" (item HUD baru `PLAYLIST`, atas bawaan; juga di menu ⋮ HUD) + baris Favorit di menu Lainnya. Mode kotak video (Sedang Diputar): hati di sisi kanan judul membuka pemilih playlist (Favorit + playlist manual + playlist baru).
- PiP internal mengikuti section Playlist Video (`MiniPlacement.follow`, 6 tes JVM): section Home melaporkan tepi atasnya (`VideoUi.keepClear`); selama section terlihat, bawah jendela mini selalu di atas tepi itu (naik proporsional saat section makin muncul, kembali ke kanan-bawah saat tak terlihat), mengecil sampai 60% bila ruang kurang, lalu disembunyikan sementara (playback jalan); tepi dikuantisasi 12 px dan digerakkan pegas rect yang ada (tanpa jitter). Tanpa pencarian area kosong; PiP sistem Android tidak disentuh. Terverifikasi di HP: posisi jendela mini naik/turun mengikuti scroll Home. Halaman detail playlist terdaftar sebagai halaman Home di pengelola immersive yang ada (`ImmersivePageEffect`), jadi mengikuti saklar immersive Home; belum diuji dengan immersive menyala. Belum: landscape/layar lain.
- Simpan ke playlist kini bottom sheet "Simpan ke..." (`AddToPlaylistDialog`): hanya playlist manual (`PlaylistKind.isManual`: Tonton Nanti + buatan pengguna; bukan berdasarkan nama), cover + nama + ikon bookmark; ketuk menambah/mengeluarkan langsung (tanpa duplikat), terpilih bila semua video sudah ada; "Playlist baru" memakai alur pembuatan yang sama dan langsung menyimpan. Favorit tidak ada di sheet: di mode kotak video, ikon playlist-add membuka sheet dan hati = Favorit. Terverifikasi di HP: sheet hanya menampilkan Tonton Nanti, buat playlist baru lalu langsung tersimpan, dua playlist terpilih bersamaan, bertahan setelah restart.
- Urutan kartu Playlist Video di Home bisa diatur: tekan lama kartu playlist (bawaan maupun buatan; hanya posisi kartu yang berubah, aturan playlist otomatis tidak) lalu geser kiri/kanan (kartu lain bergeser, auto-scroll tepi, ketuk biasa tetap membuka). Urutan disimpan sekali saat dilepas sebagai daftar id stabil di `app_settings` (`vpl_card_order`); isi/nama/cover/statistik tidak tersentuh (`CardOrder`, 2 tes JVM). Terverifikasi di HP: geser UjiB melewati UjiA bertahan setelah restart; belum: scroll horizontal normal vs drag secara terukur, geser ke kanan.
- Perbaikan gesture drag kartu playlist Home: penyebab kartu "terlepas" = pertukaran memakai tata letak LazyRow yang tertinggal satu frame (log menunjukkan indeks loncat 1 -> 5 dalam satu langkah). Kini posisi slot dihitung analitik dari lebar kartu + jarak + posisi scroll, jadi indeks tujuan mengikuti jari secara kontinu (boleh melewati beberapa kartu, bolak-balik, saat auto-scroll). Pembatalan oleh sistem membuang urutan sementara tanpa menyimpan; hanya lepas jari yang menyimpan.
### Database
- Room v10 -> v11 (`MIGRATION_10_11`, `11.json`): tabel baru `video_playlists` (id, name, systemKey unik, createdAt, coverMode, coverPath, sortMode, sessionsStarted, sessionsCompleted; lima baris bawaan disemai), `video_playlist_items` (PK playlistId+videoId, position, addedAt; FK CASCADE ke playlist saja, tanpa FK ke videos), `video_favorites`. Tabel musik (`playlists`, `playlist_songs`) dan data video tidak diubah. Tanpa REPLACE, tanpa fallbackToDestructive.
### Decisions / Known limitations
- Video hilang/tidak tersedia TIDAK dikeluarkan otomatis dari playlist: ditandai "Tidak tersedia", dilewati saat diputar dan tidak dihitung; berkas yang dipindah (id sama) kembali sendiri. Hanya FileNotFound yang menandai `isMissing` (mekanisme sweep yang ada). Tombol "Bersihkan yang hilang" menghapus entri hilang atas permintaan pengguna.
- Mulai dari tengah daftar (mengetuk satu video): antrean = seluruh daftar, sesi wajib = dari video itu sampai akhir. Repeat ALL tidak membuat sesi baru di putaran berikutnya. Playlist urutan-tetap (Paling Sering, Lanjutkan, Baru Ditambahkan) tanpa sortir/reorder.
- Statistik "Paling Sering Diputar" kini mengikuti aturan 30 detik; hitungan lama (per mulai) tidak dikoreksi.
### Verifikasi
- JVM: `VideoPlaylistRulesTest` (22 kasus: hitung 30 dtk, sesi, sortir, reorder, aturan otomatis, cover); instrumentation `LocalifyMigrationTest` 11 lulus di HP (termasuk 10->11). Di HP lewat adb: Home menampilkan section, buka detail, Putar Semua (sesi dimulai +1, penanda sedang diputar), hitungan putar +1 setelah ~30 dtk, buat playlist + tambah 4 video, sortir A-Z/Z-A/manual, reorder tekan-lama-seret tersimpan setelah restart, favorit, kolase, Pengaturan, hapus playlist, Home kembali ke posisi scroll. BELUM diuji: kehalusan visual animasi (shared element, 60 FPS), sesi selesai di HP (hanya JVM), autoplay-next mati, repeat, video hilang/dipindah di playlist, ganti cover gambar pilihan, layar kecil/lanskap.


## Belum dirilis — Perbaikan minimize/buka Sedang Diputar dan PiP (diuji sebagian di perangkat)
### Fixed
- Player tidak bisa dibuka lagi setelah minimize berulang: lapisan Sedang Diputar memakai transisi keluar bawaan (`AnimatedVisibility`) sehingga isinya bertahan sebentar; bila dibuka kembali saat masih keluar, efek pembuka (progres 1 -> 0) tidak berjalan dan `VideoUi.minimizeProgress` terkunci di 1 (lapisan tak terlihat, gestur header ditolak karena progres > 0). Kini transisi keluar dihapus: progres minimize adalah satu-satunya animasi, lapisan dilepas begitu progres 1, dan setiap pembukaan menyusun ulang dari progres 1.
- Animasi minimize terasa patah: ada dua animasi pada komponen yang sama (skala/alpha oleh progres + slide/fade keluar bawaan). Durasi kini sebanding dengan jarak tersisa (110-300 ms saat menutup, 90-220 ms saat membatalkan).
- PiP melompat: rect video dianimasikan internal (tween 420 ms/pegas) menuju ukuran layar penuh sementara jendela sedang diubah sistem. Kini rect dan sudut langsung ditempatkan (snap) selama dan 550 ms sesudah perubahan mode PiP; parameter PiP memakai rasio asli video (dijepit batas sistem) dan `sourceRectHint` kotak video; `enterVideoPip` tidak berjalan bila sudah di PiP.
### Verifikasi
- adb di HP (Android 13): sebelum perbaikan 6 dari 10 siklus buka/minimize terkunci; sesudahnya 12/12 dan 10/10 (termasuk setelah masuk dan keluar PiP lewat tombol, tanpa crash). Belum terverifikasi: kehalusan visual animasi dan lompatan PiP (butuh pengamatan manual), PiP otomatis lewat tombol Home (tidak terpicu lewat adb keyevent), notifikasi/layar kunci.

## Belum dirilis — UX, Media Feed, File Manager, izin folder, dan restorasi playback (15 butir; belum diuji manual di perangkat)
### Fixed
- Seek tidak persis pratinjau: saat memutar, seek video memakai keyframe terdekat (SeekPolicy). Kini geser bilah waktu (layar penuh dan Sedang Diputar kotak video) menjeda video, MEMAKAI satu `seekTo` EXACT (`SeekReason.SCRUB`) saat jari dilepas, lalu lanjut HANYA bila sebelumnya memutar (`VideoPlayerViewModel.scrubStart/scrubEnd/scrubCancel`, `PlayerViewModel` sama). Musik tetap memutar selama geser dengan satu seek saat lepas. Now Playing menahan posisi tujuan sampai pemutar tiba (tidak melompat balik). Gestur ketuk dua kali tetap cepat.
- Restorasi: setelah aplikasi ditutup, Mini Player selalu menampilkan LAGU karena hanya antrean musik yang disimpan. Kini jenis media terakhir (`last_media_kind`) dan antrean video (`last_video_queue/index`, maks 500 di sekitar item aktif) disimpan terpisah (`LastMedia`, `QueuePersister`, `QueueManager`); `MusicService.restoreQueue` dan `onPlaybackResumption` memulihkan video (posisi dari `lastPositionMs`) tanpa memutar otomatis; file hilang jatuh ke antrean musik tanpa menghapus data; antrean musik di database tidak ditimpa. Mini Player memakai ikon dan keterangan "Video".
### Added
- Immersive: halaman Home dan Pengaturan; saklar baru Home/Pengaturan, "Your Library (semua tab)"; Sedang Diputar (musik) bawaan HIDUP. Tombol Kembali immersive tidak tampil di Home.
- Media Feed: Next = entri rekomendasi teratas (landscape/musik; bukan antrean) lalu refresh; Previous = RIWAYAT navigasi Feed (`FeedHistory`, terpisah dari antrean; tak terhapus refresh; posisi dipulihkan; media hilang dilewati; DISABLED bila media pertama dibuka dari luar Feed). Seek bar dihapus dari mini player musik dan video di Feed. Penampil foto: zoom cubit/ketuk dua kali (1x-5x), geser, tombol Info (nama, resolusi, format, ukuran, folder, tanggal, EXIF kamera bila ada), scrim atas/bawah; padding bawah Community Post foto 32 dp (video/musik/player tidak berubah). Pengaturan "Frame rate preview" 1/2/4 fps (jumlah frame diekstrak dan ditampilkan; bawaan 1 fps).
- File Manager (pemilih berkas): urutan Nama A-Z/Z-A, Terbaru/Terlama, Ukuran terbesar/terkecil (tersimpan), baris kompak dengan ukuran dan tanggal.
- Izin folder berpewarisan: Room v10 (`folder_rules.allow`, migrasi 9->10), aturan terdalam menentukan, anak boleh override induk, kotak centang tiga keadaan, "Pilih semua" subpohon, cakupan Audio+Video dan Foto (`RuleScope.IMAGE`) terpisah. UI: Pengaturan > Izin folder Audio dan Video, Media Feed > Folder foto. Foto memakai MediaStore (hormat .nomedia), tanpa indeks/pindai ulang.
### Known limitations
- Dua sistem izin folder bersama: menu folder Library lama (rekomendasi Home saja, `FeaturedFolderRules`) belum disatukan dengan izin baru. Mengizinkan lebih banyak folder A/V memicu `rescanAll()` (bukan pindai sebagian). Auto-lanjut antrean di luar navigasi Feed memutus riwayat Previous. Teks pada kartu Feed sudah berlatar gelap; scrim ditambah hanya pada penampil foto. Instrumentation `AudioLibrarySinkTest.movedFile_...` dan `VideoLibrarySinkTest.missingRowFromOldRoot_...` gagal (diduga usang terhadap perilaku rekonsiliasi `d66b5f6`/`16772c3`; tidak diselidiki).


## Belum dirilis — Rekonsiliasi Your Library: pindah, rename, dan hapus di luar aplikasi (belum diuji di perangkat)
### Fixed
- Video dipindahkan lewat aplikasi lain tetap tampil di folder lama dengan Path lama: lokasi baris MediaStore hanya ditulis saat pertama dimasukkan. Kini `MediaStoreMergePlanner` melaporkan semua pasangan yang cocok (`matched`) dan `VideoLibrarySink.syncMediaStore` memperbarui lokasi/nama/ukuran baris yang sudah ada (`LocationRefresh`, `VideoDao.refreshFromStore`); id, uri, dan data pengguna tidak berubah, judul yang sudah diubah pengguna dipertahankan, kunci lokasi yang sudah dipakai baris lain dilewati (tanpa penggabungan otomatis), dan data berkunci lokasi (subtitle, bookmark, tautan, subtitle kedua) ikut dipindah (`VideoKeyMigrator`, dipakai juga oleh rename).
- Video dihapus lewat File Manager tetap muncul dan tidak hilang setelah pindai ulang: pindai MediaStore tidak pernah memeriksa berkas fisik (entri basi MediaStore dianggap ada). Kini `VideoAvailabilitySweep` membuka berkas lewat URI-nya dan menandai `isMissing` HANYA bila penyedia melaporkan FileNotFoundException; izin dicabut dan galat sementara tidak menandai apa pun (`AvailabilityClassifier`). Berbasis anggaran dan kursor (300 pemeriksaan/1,5 dtk per pindai biasa dan saat aplikasi dibuka; 5000/10 dtk pada pindai manual); entri yang baru dipulihkan diperiksa lebih dulu. Baris tidak pernah dihapus, jadi playlist/favorit/history tetap menempel.
- Rename lewat aplikasi menyalin lokasi basi: `commitRename` kini membaca lokasi nyata dari MediaStore (`MediaRenamer.mediaStoreLocationOf`) dan menyimpan volume/path/kunci dari situ (`VideoDao.applyRenameWithLocation`).
- Berkas SAF yang dipindah di dalam pohon sama menjadi baris baru dan baris lama hilang (data pengguna tertinggal): kini dipasangkan hanya bila (ukuran, waktu ubah) unik di kedua sisi (`MoveMatcher`) dan baris yang sama dialihkan (`VideoDao.relinkMoved`); ambigu tidak digabung.
### Technical Notes
- API baru: `ScanRepository.scanDeviceMedia(thorough)`, `validateVideoAvailability`, `LibraryScanner.validateVideoAvailability`; validasi dijalankan saat aplikasi dibuka (`MediaChangeWatcher`), tiap pindai perangkat, dan pindai manual (anggaran besar). Tanpa migrasi Room, tanpa izin atau dependensi baru.
- Perlakuan sama kini berlaku untuk AUDIO (Library Musik): `AudioLibrarySink.syncMediaStore` memperbarui lokasi baris yang cocok (`SongDao.refreshFromStore`, tautan video-lagu ikut dipindah lewat `rekeySong`), `VideoAvailabilitySweep.runAudio` (kursor `audio_validate_cursor`) menandai hilang hanya bila FileNotFound, rename audio memakai lokasi nyata MediaStore (`SongDao.applyRenameWithLocation`), dan berkas audio SAF yang dipindah dipasangkan lewat `MoveMatcher` (id lama dipakai ulang).
- Uji JVM: `MediaReconcileTest` (8 kasus). Simulasi perangkat lewat adb (pindah, ganti nama, hapus berkas uji di penyimpanan internal) terbukti memperbarui baris video dan audio; File Manager sungguhan, Force Stop, dan izin dicabut belum diuji.


## Belum dirilis — Perbaikan glitch swipe minimize header (belum di-commit, belum diuji)
- Isi lapisan NP memudar cepat (selesai di 30 % pertama progres) sehingga tidak ada kartu/overlay NP tertinggal di atas Home; video terus mengecil ke PiP sendiri, musik menyusut ke mini player.
- Penyebab: header ikut mengecil bersama lapisan NP selama digeser, sehingga koordinat lokal jari (dan kecepatan) berubah terhadap jari dan progres berumpan balik; pointer-input juga dimulai ulang tiap recomposition karena kuncinya `onCollapse` (lambda baru tiap recomposition) sehingga gestur bisa terputus.
- Perbaikan: posisi dan kecepatan jari diukur di koordinat akar (`localToRoot`), pointer-input berkunci `Unit` dan memanggil `onCollapse` terbaru (`rememberUpdatedState`).


## Belum dirilis — Minimize Sedang Diputar disengaja dan mengikuti gestur; musik mengecil ke mini player, video ke PiP (belum diuji di perangkat)
### Fixed
- Penyebab terlalu sensitif: gestur header memicu `onCollapse` begitu total geser turun > 48 dp (sedikit gerakan cukup), tanpa kecepatan, tanpa pembatalan, dan penutupan memakai slide+fade boolean.
### Changed
- Gestur header (hanya header; kotak video tidak ditangkap): progres `VideoUi.minimizeProgress` mengikuti jari (jarak penuh 240 dp, dikurangi slop). Dilepas: minimize bila progres > 40 % atau lemparan > 1400 px/dtk setelah progres > 10 %, selain itu kembali ke Full Player (220 ms). Naik, mendatar, dan diagonal (geser samping lebih dari setengah geser turun) diabaikan; ketukan biasa tidak berefek; ditolak saat feed terbuka atau animasi minimize/buka berjalan.
- Satu penutup `minimizeNow` (panah, Back, dan gestur) menganimasikan progres ke 1 (260 ms) lalu menutup Sedang Diputar. Lapisan NP mengecil menuju dasar-tengah layar (skala 1 → 0,2, alpha, sudut membulat) sehingga mini player di dasar muncul di bawahnya.
- Video: `VideoPlayerHost` merender rect video = lerp(kotak video NP, jendela mini/PiP, progres) tanpa pegas tambahan, satu objek yang mengecil dan berpindah; aspek video dijaga letterbox `VideoSurface`; playback tidak disentuh.
- Membuka kembali (ketuk mini player/PiP): kebalikan persis; progres 1 → 0 (300 ms) menggantikan slide-in terpisah (`EnterTransition.None`).
- `npRestBounds` membalik skala lapisan NP agar batas diam (kotak video, sampul, Visualizer, kontrol) tetap benar saat dilaporkan di tengah animasi.


## Belum dirilis — Music Player compact di mode feed meniru video: album besar + HUD auto-hide + Visualizer penuh di kanan (belum diuji)
### Changed
- Susunan mini musik kini seperti mini video: album kotak 135 dp di kiri (setinggi kotak video mini 240×135) yang sampul Sedang Diputar berpindah dan membesar ke sana (satu elemen bersama, sudut 16 → 12 dp; `MusicMiniBox`, tujuan tunggal `FeedTargets.album`); kolom kanan: judul/artis di atas dan Visualizer penuh sampai margin kanan di bawahnya, setinggi sisa album (`FeedTargets.viz`).
- HUD prev/play/next (pil) dan bilah waktu melayang DI DALAM album (`MusicMiniHud`, sama dengan overlay video) dan hilang otomatis 5 detik tanpa interaksi (fade 320 ms + skala), muncul lagi dengan sentuhan di album (180 ms); tetap tampil selama jari menyentuh atau feed bertransformasi; tidak mengonsumsi sentuhan lain.
- Transformasi dari Sedang Diputar: kontrol utama dan bilah waktu NP berpindah ke posisi pil/bilah di album, sampul ke album, strip Visualizer ke kolom kanan (satu instance), judul NP memudar; daftar feed mulai tepat di bawah album (sama seperti video). Header lama (sampul 64 dp, transport, bilah waktu, strip Visualizer di bawah) dihapus.

## Belum dirilis — Visualizer musik penuh di header feed + bilah waktu menghilang otomatis (belum diuji)
- Visualizer musik di header feed kini strip selebar header (48 dp) tepat di bawah baris judul/transport (`FeedTargets.viz`); daftar feed turun 36 dp (strip + jarak dikurangi ruang bilah waktu lama).
- Bilah waktu header menumpang di dasar strip dan menghilang otomatis 5 detik setelah sentuhan terakhir (fade 320 ms, seperti kontrol video mini); sentuhan di header (pengamat Initial, tidak mengonsumsi) menampilkannya lagi (180 ms); tetap tampil selama jari menyentuh atau feed bertransformasi; tidak dikomposisikan saat tersembunyi sehingga tidak bisa tergeser tak sengaja. Satu instance Visualizer dan slider Ukuran tidak berubah.

## Belum dirilis — Visualizer video di jendela mini feed mentok ke bawah (belum diuji)
- Inset bawah Visualizer video berinterpolasi dari 44 dp (Sedang Diputar) ke 3 dp (di atas garis progres) mengikuti progres feed, dan ruang kontrol 44 → 0 dp, sehingga batang menempel ke tepi bawah video mini.

## Belum dirilis — Visualizer di area kosong header feed; Visualizer video tampil di jendela mini feed (belum di-commit, belum diuji)
### Changed
- Visualizer musik di header feed dipindah dari bawah bilah waktu ke area kosong di KANAN kontrol transport (sebaris dengan prev/play/next, setinggi baris itu, sampai margin kanan; `FeedTargets.viz` mengikuti hasil ukur transport) sehingga header tidak bertambah tinggi dan daftar feed tidak digeser (ruang tambahan 40 dp dihapus).
### Fixed
- Visualizer video tidak muncul saat feed terbuka: `VideoPlayerHost` menyembunyikannya selama `feedP > 0,01` dan bukan layar penuh. Pengecualian itu dihapus; Visualizer video kini tampil juga di jendela mini feed dan selama transformasi (satu instance, engine yang sama).

## Belum dirilis — Visualizer musik tampil di mode Media Feed (belum diuji di perangkat)
### Added
- Sebelumnya: saat feed dibuka strip Visualizer di Sedang Diputar hanya naik dan memudar bersama konten lalu tertutup panel feed; header compact tidak punya Visualizer.
- Kini SATU Visualizer (engine, analisis, dan pengaturan yang sama; tanpa instance ganda) digambar di lapisan feed (`FloatingFeedVisualizer`): berpindah dan menyusut dari strip di bawah sampul (`VideoUi.vizRestBounds`, ditandai placeholder berukuran sama di `NowPlayingScreen` sehingga tata letak tidak berubah) ke strip compact 36 dp tepat di bawah bilah waktu header (`FeedTargets.viz`) mengikuti progres feed. Posisi Visualizer selain strip bawah sampul: muncul bertahap di header saat feed terbuka (alphaIn) tanpa terkomposisi saat feed tertutup. Daftar feed turun 40 dp bila Visualizer aktif agar tidak tertimpa.
- Slider Ukuran tetap satu-satunya konfigurasi: skala gambar di dalam wadah (di feed wadah lebih kecil sehingga otomatis proporsional); nilai preferensi tidak ditimpa. `VisualizerOverlay` mendapat parameter `forceShow`. Tanpa Visualizer kedua yang berjalan: instance NP diganti placeholder saat feed tersedia.

## Belum dirilis — Tombol Kembali immersive menghindari jendela video mini (belum di-commit, tanpa uji perangkat)
### Fixed
- Di mode immersive tombol Kembali (Library video dan Sedang Diputar) tertutup jendela video mini (PiP dalam aplikasi, pojok kanan bawah). `VideoPlayerHost` melaporkan batas jendela mini bebas ke `VideoUi.miniWindowBounds` (null bila bukan jendela mini); `ImmersiveBackButton(avoid)` mengukur posisi diamnya dan, bila beririsan, bergeser naik tepat di atas jendela itu (graphicsLayer, tanpa mengubah layout).

## Belum dirilis — Tombol Kembali immersive adaptif terhadap handle Media Feed (belum di-commit, tanpa uji perangkat)
### Fixed
- Tombol Kembali di mode immersive (Sedang Diputar) tertutup handle Media Feed. Kini naik tepat di atas handle (`ImmersiveBackButton(extraBottom)`), tinggi handle dilaporkan `LocalifyApp` lewat `VideoUi.feedHandleDp` (0 di lanskap atau bila feed dimatikan); ruang bawah yang disisihkan layar ikut bertambah sebesar itu hanya di mode immersive.

## Belum dirilis — Perbaikan glitch slider Ukuran Visualizer Musik (belum di-commit, tanpa uji perangkat)
### Fixed
- Akar masalah slider (audit): (1) tiap langkah geser memanggil simpan penuh (`setVisualizer` menulis belasan kunci dan memancarkan ulang seluruh pengaturan); (2) emisi pengaturan basi yang tiba SESUDAH jari dilepas menimpa nilai lokal sehingga thumb melompat balik lalu maju; (3) thumb kontinu tetapi nilai di-snap ke kelipatan 5 dan disetel ulang saat dilepas (lompatan).
- Perbaikan (`VisualizerSheet.SizeSlider`): nilai lokal satu-satunya sumber selama drag, `steps` bawaan (thumb, label, dan nilai selalu kelipatan 5), pratinjau mengikuti nilai lokal (`liveSize`), simpan di-debounce 180 ms saat drag dan seketika saat dilepas, emisi basi diabaikan sampai nilai yang ditulis kembali (batas 1 dtk).
- Ukuran vs layout: wadah strip Visualizer di Music Player tetap (`STRIP_RESERVE` 80 dp); skala gambar kini berlaku juga saat tata letak memberi `heightOverride` (sebelumnya hanya bila null, jadi slider tidak berefek di Music Player) — dengan `!preview`; pratinjau sheet memakai wadah tinggi tetap. Tidak ada perubahan pada tata letak Music Player, engine, atau pengaturan lain.

## Belum dirilis — Pemulihan playback utama lebih cepat setelah Shorts (belum di-commit, tanpa uji perangkat)
### Changed
- Audit sumber delay: (1) pemulihan baru dimulai SETELAH animasi keluar selesai (+380 ms) lalu sumber media utama dibuka ulang, dekoder diinisialisasi ulang, dan prepare dijalankan; (2) pengaturan trek/kecepatan/acak diterapkan sebelum `setMediaItems` sehingga memicu pemilihan trek ganda pada item Shorts.
- Perbaikan: `restoreMainNow()` dipanggil di awal animasi keluar (`ShortsRevealDriver`), jadi persiapan item utama berjalan paralel dengan animasi dan animasi tidak menunggunya; permukaan video tetap ditahan sampai animasi selesai agar video utama tidak muncul di dalam Shorts yang memudar. `PlayerManager.restoreMain`: MediaItem lama dipakai ulang tanpa dibuat ulang, antrean diganti dulu, baru pengaturan, lalu satu `prepare`; play/jeda sesuai catatan (tanpa autoplay bila sebelumnya jeda). Pemulihan idempoten (catatan dipakai sekali, Back berulang tidak memulihkan dua kali).
- Pengaman: kegagalan memulai Shorts setelah catatan dibuat memulihkan playback utama dari catatan awal (`beginShortsSession` try/catch). Catatan tidak ditimpa saat berpindah antar-Shorts.
- Tidak dapat dihindari pada satu ExoPlayer: membuka ulang sumber dan menginisialisasi dekoder item utama (item Shorts menggantikan periode media aktif); seek ke posisi tersimpan memakai kebijakan seek bawaan (tetap akurat; pada video GOP panjang bisa memerlukan dekode maju).

## Belum dirilis — Penyempurnaan akhir transisi Shorts: satu animator, tanpa kilatan hitam (belum di-commit, tanpa uji perangkat)
### Changed
- Penyebab animasi kasar (audit kode): (1) dua animator berbeda untuk progres yang sama: masuk dengan loop manual `delay(8)` di `viewModelScope` (tidak selaras vsync, bergerigi) dan keluar dengan `animate` di Host (hanya bila Host terpasang); (2) layar penuh Host menyala (latar hitam) saat kartu masih kecil sehingga ada kilatan hitam di sekitar kartu; (3) tujuan overlay diambil dari `LocalView` (bisa beda beberapa dp dari rect layar penuh Host).
- Kini `ShortsRevealDriver` (selalu terpasang, jam frame Compose) adalah satu-satunya penggerak `shortsReveal`: masuk 420 ms, keluar 380 ms (FastOutSlowIn), arah berlawanan membatalkan dan melanjutkan dari nilai saat ini; pembersihan sesi hanya bila keluar selesai (tidak merusak masuk ulang). Layar penuh Host baru menyala pada p 0,8 → 1 dan kartu terbang memudar pada p 0,9 → 1; tujuan overlay = ukuran container saudara Host (koordinat identik). Loop manual di ViewModel dan efek penutupan di Host dihapus.
- `FeedFly` (landscape): lapisan terbang kini `Image` dari cache thumbnail (sebelumnya `VideoThumbnail` yang memuat `Surface` penyerap sentuhan); tanpa gambar di cache = tanpa animasi kartu. Kartu musik memakai `ArtworkImage` (tanpa Surface) dan tidak diubah.
- Gestur Shorts, HUD, kontrol, aturan playback, dan fallback fade tidak diubah.

## Belum dirilis — Perbaikan regresi input Shorts: swipe dan HUD mati (belum di-commit, tanpa uji perangkat)
### Fixed
- Penyebab (audit kode): `ShortsFlyOverlay` ditempatkan di atas `VideoPlayerHost` dan tetap terkomposisi selama seluruh sesi Shorts; isinya `VideoThumbnail` yang memuat Material3 `Surface` tanpa klik (menambah `pointerInput` penyerap sentuhan). Setelah kartu membesar menjadi layar penuh, lapisan itu (alpha 0 tetap dapat di-hit-test) menutupi seluruh layar sehingga swipe vertikal Shorts dan semua kontrol HUD tidak menerima sentuhan.
- Perbaikan: lapisan hanya dikomposisikan selama animasi (progres < 0,995) dan hanya berisi `Image` dari cache thumbnail (`ShortsOrigin.image`), tanpa Surface/pointerInput; gestur dan HUD Shorts tidak diubah.

## Belum dirilis — Transisi Shorts kartu ↔ layar penuh, pengaman pembukaan Shorts (belum di-commit, tanpa uji perangkat)
### Fixed
- Crash saat membuka Shorts (`MonotonicFrameClock is not available`): animasi masuk di `viewModelScope` memanggil `animate()` yang membutuhkan jam frame Compose. Kini progres masuk dihitung manual dengan jam sistem (340 ms, FastOutSlowIn).
### Changed
- Transisi Shorts satu progres (`VideoUi.shortsReveal`): kartu yang diketuk membesar menjadi layar penuh (rect, radius sudut 12 → 0, thumbnail dari cache; `ShortsFlyOverlay`) sementara layar penuh memudar masuk di bawahnya (alpha p 0,35 → 0,85); Back menjalankan kebalikannya (380 ms) kembali ke kartu asal. Kartu tidak valid/di luar layar, atau item sudah digeser ke Shorts lain: fallback fade + skala halus tanpa kartu.
- Pengaman: kegagalan memuat item atau memulai sesi membatalkan Shorts dan kembali ke feed (`abortShorts`); loop masuk berhenti bila keluar sudah dimulai; `shortsOrigin` dibersihkan di semua jalur keluar; pembuatan titik asal dibungkus `runCatching`.

## Belum dirilis — Perbaikan hasil audit optimasi Media Feed (H1, M1, M2, M3, M4) (belum di-commit)
### Fixed
- H1: memilih video landscape tidak lagi me-resolve seluruh antrean yang pernah dimuat: antrean kini jendela (20 sebelum, 100 sesudah) di sekitar video terpilih (`queueForLandscape(startId)`); audio eksternal diambil dengan satu query batch (`VideoDao.getSettingsByKeys`, per 500 id) menggantikan satu query per video di `playItems`/`videoPlayItems`.
- M1: `rebuild()` membatalkan susun ulang sebelumnya (`rebuildJob`) sehingga pembacaan indeks tidak berjalan bersamaan; refresh yang terlambat tidak lagi mengubah `landscapeQueue` setelah feed disusun ulang.
- M4: Shorts dan pemulihan playback utama tidak lagi dihitung sebagai putaran/riwayat (`PlaybackStatsGate`, dipakai `QueuePersister` dan `VideoProgressTracker`; item utama yang dipulihkan dilewati sekali).
- M2: header feed dan sampul melayang hanya dikomposisikan saat feed tidak tertutup penuh (`openish`); ambang sampul NP disamakan 0,02.
- M3: pemeriksaan Auto-Next memakai jeda adaptif (maks. 1 dtk, tepat sebelum ambang) menggantikan polling 40 ms (`ShortsSlide.autoPollDelayMs`).
### Technical Notes
- 1006 tes JVM lulus (+4). Belum diukur di HP: waktu pilih video pada sesi panjang, recomposition saat NP terbuka dan feed tertutup.

## Belum dirilis — Perbaikan animasi Player ↔ Shorts (belum di-commit, tanpa uji perangkat)
### Fixed
- Penyebab kasar (audit kode): (1) masuk dari musik: Host baru terpasang di tengah transisi, kotak hitam layar penuh langsung muncul (rect snap) sementara kartu terbang `FeedFly` dan `feedFlyBg` berjalan di sistem animasi terpisah; (2) Back: layar penuh ditutup seketika sehingga kotak video menyusut ke jendela mini kanan-bawah (atau, dengan musik utama, Host dilepas saat pemulihan) lalu hilang mendadak; (3) beberapa sistem animasi (rect, contentAlpha, surfaceHold, FeedFly) saling tumpang tindih.
- Kini satu progres `VideoUi.shortsReveal` (fade + skala 0,96 → 1) mengatur masuk (340 ms, dimulai seketika saat kartu diketuk di `playShorts`) dan keluar (300 ms, di `VideoPlayerHost`); `shortsClosing` menahan layar penuh tetap terpasang sampai fade selesai, baru sesi ditutup dan playback utama dipulihkan (urutan: fade keluar → `surfaceHold` → `endShortsSession`). Kartu terbang untuk Shorts dihapus (landscape dan musik tetap). Cadangan di `VideoPlayerViewModel` menutup sesi bila Host belum terpasang saat Back. Playback, antrean, transformasi Music Player/Media Feed tidak diubah.

## Belum dirilis — Shorts bisa dibuka lagi; Sedang Diputar bertransformasi per komponen seperti prototipe (belum di-commit, tanpa uji perangkat)
### Fixed
- Shorts tidak bisa dibuka saat playback utama musik: rak Shorts membuka layar penuh lalu memutar Shorts; pergantian Musik → Video memicu `PlayerViewTransition.fullscreenAfter` = false yang menutup layar penuh seketika, `shortsMode` direset, dan `endShortsSession` memulihkan musik. Kini layar penuh dipertahankan selama `shortsMode` aktif (`VideoPlayerHost`). Aturan playback utama tetap: satu pemutar; playback utama dicatat saat Shorts dibuka (tidak diganti antreannya) dan dipulihkan saat Back; musik/video utama dijeda selama Shorts karena tidak ada pemutar kedua.
- Sedang Diputar hanya digeser/dipudarkan sebagai satu lapisan. Kini mengikuti `render(p)` prototipe per komponen (`FeedTargets.kt`): header naik 36 dp dan judul/info/baris ikon bawah/lirik/strip Visualizer naik 60 dp sambil memudar (p 0 → 0,35); bilah waktu dan kontrol utama berpindah dan menyusut ke posisi di header feed (musik) atau di dalam kotak video mini (video) lalu bertukar dengan elemen header (p 0,55 → 1); sampul musik melayang ke slot header. Posisi tujuan diukur dari header asli (`measuredTransport/Seek`) dengan perkiraan sebagai cadangan. Lapisan Sedang Diputar sendiri tidak lagi digeser/dipudarkan; latar tetap opak. Strip Visualizer ikut bergeser dan memudar tanpa mengubah tata letak.

## Belum dirilis — Transisi masuk feed sesuai prototipe: latar tidak tembus, sampul musik melayang (belum di-commit, tanpa uji perangkat)
### Fixed
- Rekaman memperlihatkan Home (Rekomendasi, Recently Played) tembus di belakang saat feed ditarik: layar Sedang Diputar memudar (alpha) sehingga overlay menjadi transparan. Kini ada latar opak di belakangnya (`LocalifyApp`); hanya konten yang memudar.
- Musik tidak mengikuti prototipe (sampul menyusut ke slot mini): sampul kini elemen melayang (`FloatingMusicCover`) yang berpindah dan menyusut dari sampul Sedang Diputar (`VideoUi.musicCoverBounds`) ke slot sampul header feed seiring progres, sudut 16 → 8 dp; sampul asli disembunyikan selama feed bergerak agar tidak ganda.

## Belum dirilis — Perbaikan transisi masuk Media Feed (belum di-commit, tanpa uji perangkat)
### Fixed
- Rekaman menunjukkan layar Sedang Diputar terdorong jauh ke atas dan terpotong sesaat setelah feed mulai ditarik: translasi dihitung `(tinggi - peek) × p`, jauh lebih besar dari konsep prototipe. Kini geser naik hanya 60 dp × p sambil memudar (alpha 1 → 0 pada p 0 → 0,35), tanpa skala; tampilan penuh tetap seperti desain awal saat feed tertutup. Mode video memakai layar yang sama; kotak video tetap digerakkan `VideoPlayerHost` (rect) dan batasnya dikoreksi oleh `npShiftY`.

## Belum dirilis — Penghalusan transisi Shorts dan auto-hide kontrol Mini Player video (belum di-commit, tanpa uji perangkat)
### Changed
- Video di permukaan tunggal kini muncul bertahap (fade 240 ms, FastOutSlowIn) setelah penahan permukaan (`surfaceHold`) dilepas, bukan mendadak; penyembunyian saat sesi berganti tetap seketika (tanpa frame sesi lain). Akar kekasaran: video tampil tiba-tiba setelah ditahan sementara latar hitam dan rect sudah beranimasi.
### Added
- Auto-hide Previous/Play/Next di mini player video Media Feed (`FeedMiniOverlay`): hilang setelah 5 dtk tanpa interaksi (fade 320 ms + skala 0,92 → 1, tanpa mengubah layout); sentuhan apa pun di area playback (pengamat pointer Initial, tidak mengonsumsi, sehingga seek/subtitle/gestur lain tidak terganggu) menampilkannya lagi (180 ms) dan mereset hitungan. Tetap tampil selama jari di layar, feed bertransformasi, atau item berganti. Ketukan yang hanya memunculkan kontrol tidak menekan tombol. Progress bar dan ikon layar penuh/tutup tidak ikut disembunyikan; kontrol musik dan Shorts tidak tersentuh. Timer berupa satu `LaunchedEffect` yang otomatis dibatalkan saat overlay keluar dari komposisi.

## Belum dirilis — Music Player dipulihkan, geser adaptif mengikuti Media Feed, Visualizer terisolasi, minimalkan dari header (belum di-commit, tanpa uji perangkat)
### Fixed
- Music Player mengecil setelah integrasi Media Feed: `LocalifyApp` memberi padding bawah (tinggi handle) ke Sedang Diputar sehingga tinggi tersedia berkurang dan `PlayerLayout` mengecilkan sampul/komponen. Padding dihapus; layar kembali ke ukuran penuh. Saat feed digeser, Sedang Diputar kini bergeser naik sejalan dengan panel feed (`translationY = -(tinggi - peek) × p`) dan memudar, tanpa skala. `VideoUi.npShiftY` mengoreksi batas kotak video yang dilaporkan agar posisi video tidak ganda.
- Slider ukuran Visualizer memengaruhi tata letak Music Player (tinggi strip ikut slider). Wadah strip kini TETAP (`STRIP_RESERVE` = 80 dp, dipakai `NowPlayingScreen`); slider hanya menskalakan gambar di dalam wadah (30-100 % tinggi wadah, rata bawah).
### Added
- Geser ke bawah dari header "Sedang diputar" (musik dan video memakai header yang sama) meminimalkan ke Mini Player (ambang 48 dp). Hanya header yang menangkap gestur; kotak video tidak.
### Catatan
- Hanya dikompilasi; semua uji fungsional dilakukan pemilik. Wadah strip 80 dp menggantikan tinggi bawaan lama 56 dp (+24 dp bila strip Visualizer aktif). Handle feed (44 dp + bilah navigasi) menutupi bagian paling bawah layar penuh saat feed tertutup.


## Belum dirilis — Penyempurnaan Media Feed: animasi refresh terlihat, transisi Shorts lebih halus, isolasi permukaan video (belum di-commit)
### Fixed
- Animasi refresh tidak terlihat: indikator baru tampil setelah 120 ms padahal refresh nyata 54-270 ms. Kini muncul seketika saat refresh dimulai (fade-in 140 ms, fade-out 280 ms), dipakai bersama oleh refresh otomatis (landscape dipilih) dan tarik-untuk-segarkan. Konten baru masuk dengan fade + geser naik 380 ms (`refreshEpoch`, tanpa frame "akhir" sesaat). Tanpa penundaan buatan.
- Kebocoran frame antar-sesi: satu TextureView dipakai bersama, sehingga frame video utama tampak di Shorts saat dibuka dan frame Shorts tertinggal di Mini Player saat Back sampai frame pertama item baru dirender. `VideoUi.surfaceHold` menyembunyikan permukaan (alpha 0) saat pemutar berganti sesi (buka Shorts, Back) sampai item tujuan siap (id berganti + video siap + 90 ms; batas 1 dtk; dilepas bila tidak ada video).
- Kembali dari Shorts ke slot mini feed melompat (rect memakai snap saat feed terbuka): kini rect dan sudut video dianimasikan 420 ms (FastOutSlowIn) saat masuk/keluar layar penuh; transisi kartu terbang diperlambat 280 → 440 ms.
### Technical Notes
- 1002 tes JVM lulus, build debug dan release berhasil. Kehalusan visual dan durasi/easing BELUM dinilai di HP; angka 420/440/380 ms adalah awal yang perlu disetel setelah dilihat langsung.


## Belum dirilis — Media Feed: sesi Shorts terpisah, tarik-untuk-segarkan, transisi kartu, Auto-Next Shorts (belum di-commit)
### Fixed
- Shorts tidak lagi menggantikan playback utama (video landscape atau musik). Akar masalah: rak Shorts memanggil `playVideos` yang mengganti antrean pemutar tunggal, dan Back hanya menutup layar penuh sehingga Shorts tetap menjadi item aktif di Mini Player. Perbaikan: `PlayerManager.beginShortsSession/endShortsSession` mencatat playback utama (antrean, item, posisi, play/jeda, acak, kecepatan, pilihan trek, audio-saja) dan memulihkannya saat layar penuh Shorts ditutup (satu tempat: `VideoPlayerViewModel` mengamati `VideoUi.shortsMode`). Tanpa playback sebelumnya, pemutar dikosongkan (tanpa state palsu). Satu ExoPlayer/MediaSession.
### Added
- Tarik-untuk-segarkan Media Feed (`FeedPullRefresh.kt`): tarik jari di puncak daftar (feed terbuka penuh, bukan layar penuh), redaman 0,5x, ambang 72 dp; indikator Localify (cincin + logo `ic_stat_localify`) terisi mengikuti tarikan, "membal" di ambang, berputar saat menyegarkan, lalu kembali dengan pegas. Memakai mesin `MediaFeedViewModel.refresh()` yang sama dengan refresh otomatis (satu indikator untuk keduanya).
- Transisi kartu rekomendasi (`FeedFly.kt`): thumbnail terbang 280 ms dari kartu ke Mini Player (landscape), layar penuh (Shorts; latar hitam pemutar menguat 0 → 1), atau sampul header (musik); interruptible, tanpa penundaan buatan atau pemutar tambahan.
- Auto-Next Shorts: ~170 ms sebelum video habis memakai geser keluar ke atas yang sama dengan swipe manual (`ShortsSlide`), item berikutnya masuk dari bawah; hanya bila ada item berikutnya, sedang diputar, bukan ulang satu item; satu pemicu per item; `next()` hanya jika pemutar belum pindah sendiri.
### Changed
- Tarik turun di puncak daftar feed terbuka penuh kini menyegarkan (tidak lagi menutup feed); menutup feed lewat tarik panel/header, tombol tutup, atau Back. Setengah terbuka tetap seperti sebelumnya.
- `refreshAfterLandscapeSelect()` = `refresh(appendToQueue = true)`; hasil refresh lama dibuang bila feed disusun ulang. Indikator linear tipis diganti indikator Localify.
### Technical Notes
- 1002 tes JVM lulus (3 dilewati); build debug dan release berhasil. Uji HP BELUM dilakukan untuk semua butir di atas (lihat bagian 22 audit).


## Belum dirilis — Media Feed Tahap F: pengaturan Media Feed, indikator loading refresh, transisi geser Shorts (belum di-commit)
### Added
- Pengaturan > grup "Media Feed" (gaya sama dengan Header Home): aktif/mati, tampilkan info file, tata letak mini player (Kiri + teks / Lebar penuh), preview saat ditahan (on/off, 3/5/8/10 dtk), rekomendasi Shorts, rekomendasi musik, Community Post (+ foto acak), urutan video (Acak/Terbaru/Campuran), hindari duplikat. Tersimpan di `app_settings` (11 kunci `feed_*`, tanpa migrasi Room); bawaan = perilaku sebelumnya.
- Indikator loading refresh: garis tipis di atas daftar, muncul bila refresh > 120 ms, memudar saat daftar baru terpasang (satu komponen, mengikuti proses nyata).
- Transisi geser Shorts: kotak video mengikuti jari; dilepas melewati ambang jarak (140 px) atau kecepatan, video lama meluncur keluar searah geseran dan yang baru masuk dari sisi berlawanan; geseran bertumpuk diabaikan selama transisi; di ujung antrean tertahan dan kembali. Tetap satu ExoPlayer dan satu TextureView.
### Changed
- Pengaturan yang mengubah ISI feed (urutan, Shorts, musik, Community Post, foto acak, hindari duplikat) menyusun ulang feed; pengaturan tampilan (info file, preview, tata letak) berlaku langsung tanpa menyusun ulang. Media Feed dimatikan = handle/panel tidak dibuat dan padding layar Sedang Diputar kembali normal.
- Geser turun di Shorts memakai `previousItem()` (seekToPreviousMediaItem): tidak lagi mengulang item bila sudah diputar > 3 dtk.
- `VideoUi.feedPreviewEnabled/feedPreviewSeconds` dihapus (digantikan `MediaFeedSettings`).
### Technical Notes
- `domain/feed/MediaFeedSettings.kt` (+5 tes), `ShortsSlide.passes` (+6 tes): total 995 tes JVM, 0 gagal, 3 dilewati. Tanpa permission, dependensi, atau migrasi baru.
- Belum diverifikasi di HP: kehalusan visual transisi Shorts dan uji ulang halaman Pengaturan Media Feed (lihat bagian 20-21 audit).


## Belum dirilis — Media Feed: refresh saat memilih video landscape (di-commit `828f516`)
### Changed
- Memilih video rekomendasi landscape me-refresh feed: konten baru dari kolam yang sudah ada (tanpa pemindaian/pembangunan ulang indeks), pergantian daftar + lompat ke atas dalam satu pembaruan state dengan animasi item fade; anti-tumpuk; antrean, item aktif, posisi putar, subtitle, Equalizer tidak disentuh. Shorts/musik/foto tidak memicu refresh. Ukuran di `LOCALIFY_MEDIA_FEED_AUDIT.md` bagian 19; PENDING penilaian visual pemilik.

## Belum dirilis — Media Feed Tahap E: skalabilitas koleksi besar (di-commit `828f516`)
### Changed
- Indeks feed untuk koleksi besar: aturan folder dihitung per folder (bukan per video; 3,5 dtk → 0,4 dtk pada 100 ribu video sintetis), pengacakan malas O(1), indeks ringan tanpa lokasi, sinkronisasi inkremental (query agregat + hanya video baru), cache memori thumbnail terbatas, daftar feed tidak dikomposisikan saat tertutup, hasil preview dipakai ulang. **Fix:** crash `MediaController ... wrong thread` pada `appendVideos` dari IO (kini Main). 984 tes JVM lulus. Pengukuran sintetis (debug) dan batas yang diketahui di `LOCALIFY_MEDIA_FEED_AUDIT.md` bagian 18; scroll/preview dengan 10-100 rb item di dalam aplikasi BELUM diuji.

## Belum dirilis — Media Feed Tahap D: preview rangkaian frame (di-commit `828f516`)
### Added
- Preview di kartu video landscape feed: tahan 500 ms memutar rangkaian 6 frame dari satu adegan acak selama 5 dtk (3-10 dtk disiapkan), sekali jalan, lalu kembali ke thumbnail; terus berjalan walau jari dilepas; scroll, feed ditutup, aplikasi tidak tampil, atau memilih video membatalkannya; maksimal satu aktif; tanpa ExoPlayer/dekoder tambahan yang tertahan (frame diambil bergantian lewat MediaMetadataRetriever). 976 tes JVM lulus. PENDING: pengaturan (Tahap F), uji visual dan CPU/baterai. Rinci di `LOCALIFY_MEDIA_FEED_AUDIT.md` bagian 17.

## Belum dirilis — Media Feed Tahap C2-C3: swipe vertikal Shorts dan Community Post (belum di-commit)
### Added
- Shorts layar penuh dari rak Shorts: geser ke atas/bawah = Shorts berikutnya/sebelumnya (kecerahan/volume lewat geser tegak dimatikan di mode ini); Back kembali ke Media Feed yang masih terbuka dengan posisi scroll/carousel terjaga dan Shorts terakhir tetap aktif di mini player.
- Community Post: carousel foto acak (maks 7, tanpa foto berulang selama alternatif ada), penanda n/N, penampil foto layar penuh, kartu ajakan izin. Izin baru `READ_MEDIA_IMAGES` (baca lokal lewat MediaStore, tidak pernah diunggah; tanpa INTERNET). 968 tes JVM lulus. PENDING: uji perangkat Shorts/foto, pengaturan ON/OFF (Tahap F). Rinci di `LOCALIFY_MEDIA_FEED_AUDIT.md` bagian 16.

## Belum dirilis — Media Feed Tahap C1: video landscape, rak Shorts, rekomendasi musik (belum di-commit)
### Added
- Isi Media Feed: daftar tak berujung (batch 13 entri, tanpa duplikat sampai kolam habis) berisi video landscape, rak Shorts (video portrait, maks 10), kartu musik dan rak "Musik untuk kamu" (lagu beralbum). Indeks ringan dibaca sekali; aturan folder sama dengan Header Home; scroll feed/carousel dipertahankan; antrean video feed diperpanjang di akhir saat batch baru dimuat (`PlaybackController.appendVideos`). Logika murni `FeedSource` dengan 13 tes (961 tes JVM lulus). PENDING: Community Post (C3), swipe vertikal Shorts (C2), uji perangkat antrean besar. Rinci di `LOCALIFY_MEDIA_FEED_AUDIT.md` bagian 15.

## Belum dirilis — Media Feed Tahap B: handle, transformasi pemutar, mini player, kontinuitas (cabang `mx-player-adaptation`, belum di-commit)
### Added
- **Media Feed (fondasi)**: handle di bawah layar Sedang Diputar (potret) ditarik ke atas; pemutar bertransformasi mengikuti jari (satu progres `p` di `VideoUi.feedProgress`, dibaca di fase layout/gambar), lalu pegas kritis menyelesaikan ke buka/tutup menurut jarak dan kecepatan (dapat diambil alih jari). Kotak video (satu TextureView di `VideoPlayerHost`) bergerak antara kotak sampul dan slot mini; elemen lain memudar. Mini player video: video 240 dp 16:9 di kiri, kolom teks (judul maks 3 baris, folder) dan ikon layar penuh/tutup vertikal (teks disembunyikan di layar < 340 dp), pil Previous/Play-Pause/Next melayang di dalam video dan progress 3 dp. Mini player musik: sampul 64 dp, judul/artis, kontrol, progress. Back menutup feed dulu. Isi rekomendasi menyusul (Tahap C). Tata letak "Lebar penuh" tersedia di kode (`MiniPlayerLayout`), pengaturannya di Tahap F.
### Technical Notes
- Logika murni `domain/feed/FeedTransform.kt` dengan 13 tes; total 948 tes JVM lulus. Tanpa ExoPlayer/TextureView baru, tanpa permission atau dependensi baru. Perangkat (debug dan release, video diputar): 12 transisi janky ≤ 2,7 % (debug) dan ≤ 0,9 % (release), 0 dekoder baru. PENDING: subtitle/Equalizer selama transisi, Previous/Next dengan antrean besar, layar kecil dan lebar penuh, penilaian visual. Rinci di `LOCALIFY_MEDIA_FEED_AUDIT.md` bagian 14.

## Belum dirilis — Optimasi Header Home: slot 5–10, perbaikan logika P1–P5, pengaturan baru, performa (cabang `mx-player-adaptation`)
Dasar: audit `LOCALIFY_HOME_HEADER_AUDIT.md` (Tahap A, hanya baca) lalu implementasi Tahap C atas persetujuan pemilik. Aturan Featured yang dipertahankan: 5 slot bawaan, minimal 3 video, minimal 1 lagu, minimal 1 video > 5 menit (bila ada), lagu wajib bersampul dan tersedia, video tersedia/dapat diputar/thumbnail tidak hitam, prioritas item yang jarang tampil, batas tampil 3–5 kali dan istirahat 3 hari (bawaan), hasil akhir diacak.
### Added
- **Jumlah slot header 5–10** (bawaan 5) serta **minimal video** (bawaan 3) dan **minimal lagu** (bawaan 1) yang dapat diatur; minimal otomatis dijaga tidak melebihi jumlah slot (`HomeHeaderSettings.normalized()`). Mengubah jumlah slot memilih ulang header (tidak menyisakan slide berlebih).
- **Segarkan setelah di latar** (bawaan 30 menit; 5 menit, 2 jam, "Hanya saat dibuka ulang", atau nilai ketik 0–1440 menit) dan **Lama istirahat** dapat diketik sendiri (1–365 hari; pilihan cepat 1/3/7/14/30 tetap ada). Kunci pengaturan baru di `app_settings`: `home_header_slots`, `home_header_min_videos`, `home_header_min_songs`, `home_header_refresh_min` (tanpa migrasi Room; nilai lama kompatibel).
- Logika murni baru: `RecommendationSignature`, `FeaturedSong`; `FeaturedSession.markShown`.
### Changed (perbaikan logika)
- **P1 Rekomendasi untuk kamu:** dihitung ulang bila tanda data relevan berubah (daftar Recently Added dan Most Played), bukan hanya jumlah Recently Added yang selalu 10 sehingga hasilnya dulu praktis beku seumur proses.
- **P2 Recently Played / Most Played:** tidak lagi menampilkan lagu yang berkasnya hilang (`s.isMissing = 0` di query; tanpa pemindaian penyimpanan; Smart Playlist Most Played ikut lebih tepat dengan batas 50).
- **P3 Hitungan tampil:** item dicatat ke riwayat hanya setelah slide benar-benar terlihat (tenang 1 dtk, aplikasi RESUMED), sekali per item per pilihan; terpilih saja tidak dihitung.
- **P4 Segar-ulang:** minimize sebentar tidak lagi mengacak ulang header; hanya bila aplikasi di latar sedikitnya ambang pengaturan (`FeaturedRefresh.onAppStopped/onAppStarted(nowMs)` dengan jam monotonik). Pilihan lama tetap dipilih ulang bila tak lagi layak.
- **P5 Saringan thumbnail video:** tidak lagi dibatasi 8 pemeriksaan per proses; anggaran 48 per pemanggilan, bertahap (jeda singkat tiap 4 pemeriksaan), target kumpulan lolos `max(16, 2 × slot)`, hasil sementara tidak dikunci bila anggaran habis; verdict per video tetap disimpan.
- **Pengaturan Header Home dirapikan:** semua opsi berupa chip seperti "Jeda antar slide", dikelompokkan Tampilan / Isi rekomendasi / Rotasi dan istirahat / Penyegaran dengan keterangan. **Menu Settings:** Video, Pemutar video, Pemutaran lanjutan kini grup lipat; grup baru "Data dan penyimpanan" (Statistik, Akses semua berkas, Sampah).
### Technical Notes (performa)
- Header tidak lagi recompose tiap frame scroll: fraksi penyempitan dibaca di fase layout/gambar lewat lambda (`derivedStateOf` hanya untuk ambang compact).
- Pengurutan tiga baris video Home dan kunci daftar video dihitung di `Dispatchers.Default` (bukan thread utama).
- Kolam lagu header memakai query ringan `observeFeaturedPool()` (id, sampul, folder) alih-alih mengamati seluruh tabel lagu; data lengkap hanya untuk lagu terpilih (`tracksByIds`).
- Tidak diubah (di luar persetujuan): frame rate preview, Ken Burns pada video, strategi perubahan frame rate layar, renderer Media3 kustom. **Pengaturan fps preview DITUNDA** atas keputusan pemilik; rancangan: rentang 10 sampai fps sumber, butuh renderer kustom (preview saja), akan diberi label batas target, bukan kunci.
- Tes JVM seluruh proyek: **935 lulus, 0 gagal** (tes baru: markShown, ambang segar-ulang, 10 slot, minimal kustom, `RecommendationSignature`, rentang pengaturan). Debug dan release build berhasil. Tanpa permission baru, tanpa INTERNET, tanpa dependensi baru; playback, `MusicService`, ExoPlayer, `MediaSession` tidak diubah.
- Benchmark HP (release, Home dengan header + preview, 30 dtk per run, 5 run per versi): CPU rata-rata 27,4 % (17,6–38,9) sebelum vs 28,5 % (23,3–34,3) sesudah — **tidak berbeda bermakna** (didominasi dekode preview dan gerak gambar yang tidak diubah); scroll Home 0–0,8 % janky sebelum dan sesudah (release sudah mulus). Debug (1 run, sebelum perubahan): CPU 29,2 %, janky 2,84 %. Perbaikan recomposition/main thread bersifat struktural; dampaknya tidak terlihat di jank release.
### Pengujian perangkat
- Dilakukan pemilik di HP, dilaporkan **lolos**: 10 slide benar-benar tampil, refresh setelah minimize, item yang dilewati tidak terhitung, tata letak baru Settings. Bukti angka dari log/ukur untuk empat butir itu TIDAK dikumpulkan asisten (PENDING sebagai bukti terukur).
- PENDING: pengukuran CPU/RAM/baterai release per komponen (preview vs Ken Burns vs pager); pembuatan dekoder per menit; pengaruh `slotCount` 10 pada memori pager.
### Known limitations
- Catatan Sampah yatim dari uji manual berkas dapat tampil di layar Sampah sampai dihapus manual.
- Tanpa pengaturan fps preview (ditunda). Strategi perubahan frame rate layar ExoPlayer masih bawaan (`ONLY_IF_SEAMLESS`).

## Belum dirilis — Optimasi Your Library: tab Media, tab bisa diurutkan, Filter dan Urutkan gaya MX, menu ⋮ media, ingat lokasi terakhir (cabang `mx-player-adaptation`)
### Added
- **Tab Media** di Your Library: lagu DAN video di satu tempat (tanpa scanner baru: memakai daftar lagu dan Video Library yang sudah dipindai, jadi izin SAF, `.nomedia`, aturan folder, dan daftar hilang tetap berlaku). Mode "Semua" (daftar/grid) dan mode "Folder" (Tab → Folder → Berkas, memakai `VideoTree` yang sudah ada; jumlah audio dan video per folder, ikon dan keterangan jenis). Filter cepat Audio/Video di atas. Video tidak masuk daftar lagu dan sebaliknya; tab Songs tetap seperti semula (lagu + video di folder musik). Kunci baris unik per jenis ("s:id", "v:id"), jadi satu media tidak ganda.
- **Tab bisa diurutkan ulang** (`ReorderableTabRow`): tekan-tahan lalu geser; tab lain bergeser halus (FLIP), tab terangkat membesar dan berbayang, haptik, gulir otomatis di tepi; ketukan tetap membuka tab dan geseran biasa tetap menggulir. Urutan tersimpan (`LibraryPrefs`, SharedPreferences `library_prefs`); tab baru pada pembaruan disisipkan di dekat tetangga bawaannya.
- **Filter gaya MX** (panel bawah, `FilterSheet`): kategori per tab (Jenis, Durasi, Format audio, Resolusi video, Tontonan, Favorit, Jumlah lagu, Tahun), kombinasi (AND antar-kategori, OR dalam kategori), lencana jumlah aktif, chip filter aktif yang bisa dilepas, tombol Reset, dan tombol "Tampilkan N hasil". Pencarian teks tetap ada (kini ikon yang membuka kolom). Kategori khusus satu jenis tidak menyingkirkan jenis lain.
- **Urutkan** (panel bawah, `SortSheet`): Nama, Artis, Album, Tahun, Tanggal ditambahkan/dimodifikasi, Durasi, Ukuran, Terakhir diputar, Paling sering diputar, Jumlah lagu/album, hanya yang relevan per tab; arah naik/turun dengan label bermakna; berlaku langsung; tersimpan per tab. Nilai kosong selalu di akhir; pemecah seri judul (naik). Urutan hanya memengaruhi tampilan; isi dan urutan asli playlist tidak berubah.
- **Menu ⋮ setiap media** (daftar dan grid): lagu — antrean, playlist, favorit, radio, album/artis, Detail, Bagikan, Ganti nama, Hapus ke Sampah (`TrackMenu`, satu sumber untuk semua daftar lagu); video — Putar, Detail, Bagikan, Ganti nama, Hapus ke Sampah. Ganti nama dan Hapus memakai sistem berkas yang sudah ada (`LocalFileActions`; Sampah meminta persetujuan sistem; item tetap tercatat hilang sehingga playlist/favorit/riwayat tetap). "Hapus dari playlist" tetap terpisah dari "Hapus ke Sampah".
- **Ingat lokasi terakhir**: tab terakhir; folder terakhir tab Media dan Video (tersimpan); tab Folders membuka ulang folder terakhir sekali per proses. Folder yang sudah hilang/kosong → naik ke induk terdekat, akhirnya ke tingkat tab. Back: folder induk → tingkat tab.
- **Dialog Tampilan gaya MX** (satu ikon): Mode Tampilan (Semua/Folder), Tata Letak, dan Sortir berbasis ikon dengan tombol arah dan BATAL/SELESAI. Tab Media memakai kepadatan yang sama dengan tab Video (Ikon besar/sedang/kecil, Daftar, Rincian; tersimpan sendiri).
- **Folder di Media dan Video**: ubin folder abu-abu seperti tab Video (jumlah audio/video dan lencana ukuran), menu ⋮ folder (Putar semua, Acak semua, tampilkan/sembunyikan dari rekomendasi Home dengan aturan `FeaturedFolderRules` yang sama, info). Tab Video kini juga punya menu ⋮ pada video dan folder (video: Putar, Detail, Bagikan, Ganti nama, Hapus ke Sampah).
- **Immersive**: tab Media ikut mode immersive (saklar "Library video dan Media" di Pengaturan).
- **Posisi gulir diingat per lokasi** (`ScrollMemory`): membuka folder lalu kembali mengembalikan daftar ke titik yang sama (Media, Video, Folders, Songs, Favorites, koleksi).
- **F9 — Rename/Delete tanpa pemindaian penuh**: `commitRename` dan `onTrashed` tidak lagi memanggil `rescanAll()` (baris sudah diubah/ditandai hilang per id); fallback rescan bila URI tidak sesuai atau ada item tak bisa dibuang. Hapus permanen dari Sampah tanpa rescan; Pulihkan tetap rescan. `ScanCoordinator.rescanAll()` yang tiba saat scan aktif kini ditunda dan dijalankan setelahnya (tidak lagi dibuang).
### Changed
- `Track` mendapat bidang opsional `sizeBytes`, `year`, `lastModified`, `mimeType`, `volumeName`, `relativePath` (hanya membaca kolom yang sudah ada di `songs`; tanpa migrasi, Room tetap v9); `LibraryRepository.observePlayStats()` (default kosong) dan `PlayHistoryDao.observePlayStats()` untuk urutan putar.
- `MediaCard` menerima menu ⋮ opsional; `OverflowMenu` dibuat publik; `VideoLibraryContent` menerima lokasi awal dan pelapor lokasi, dan folder yang hilang kini naik ke induk (bukan langsung akar).
- Empty state: pencarian/filter tanpa hasil menampilkan "Tidak ada hasil" dengan tombol reset; transisi antar-tab memudar.
### Technical Notes
- **Audit performa Your Library** (`LOCALIFY_YOUR_LIBRARY_PERFORMANCE_AUDIT.md`): data dihitung hanya untuk tab yang tampil dengan kunci sempit, statistik putar dilanggan hanya bila dipakai urutan, agregat folder satu lintasan (`FolderStats`), antrean pemutaran disusun saat diketuk, dan menu folder tab Video tidak memindai seluruh video per baris. Diukur di JVM (bukan HP): tiga tab 12,9 ms vs satu tab 4,4 ms; agregat 300 folder 32,5 ms vs 9,6 ms. Tes: 927 lulus.
- Logika murni baru `domain/library/LibraryQuery.kt` (tab, urutan, filter) dengan 25 tes; `FolderLocTest` 3 tes. Tes JVM seluruh proyek: 921 lulus saat commit Library (935 setelah Header Home), 0 gagal. Debug build berhasil. Di-commit sebagai `16f1bd4` dengan F9; validasi perangkat di `LOCALIFY_YOUR_LIBRARY_DEVICE_VALIDATION.md`.
- Tanpa permission baru, tanpa INTERNET, tanpa dependensi baru. Playback, `MusicService`, ExoPlayer, `MediaSession`, ID lagu, dan persistensi playlist tidak diubah.
### Known limitations
- Validasi perangkat Your Library: scroll, Rename, Delete, Pulihkan, restore tab/folder, menu, regresi Music/Video diuji di HP (rinci dan angka di `LOCALIFY_YOUR_LIBRARY_DEVICE_VALIDATION.md`); sisanya diuji manual oleh pemilik dan dilaporkan lolos. Rotasi: Library terkunci Potret. Move, Copy, dan "Putar berikutnya" TIDAK ada (belum ada operasi berkas/antrean-sisip di sistem; tidak dibuat ganda). Filter tidak disimpan antar-sesi (hanya urutan, tab, dan lokasi).


## Belum dirilis — Seek fMP4 (mfra), perbaikan delay seek, Sampah, ganti nama, subtitle kedua (cabang `mx-player-adaptation`, commit `b10a57c` sampai `4ef74c1` dan perubahan setelahnya)
### Added
- **Seek untuk MP4 terfragmentasi tanpa `sidx`** (`MfraSeekingExtractor`, `MfraExtractorsFactory`, parser murni `MfraIndex`): Media3 1.4.1 hanya membaca `sidx`, jadi berkas fMP4 dengan indeks `mfra` di akhir (mis. "Ai Scream ... GoGoUp 720p") tidak seekable. Pembungkus `FragmentedMp4Extractor` ini hanya mengganti peta seek `Unseekable` dengan peta dari `mfra` (waktu ke offset moof; skala waktu dari `moov`), hanya untuk item video (`ExternalAudioMediaSourceFactory` memakai `DefaultMediaSourceFactory(context, MfraExtractorsFactory)`); tanpa indeks valid perilaku bawaan dipertahankan. Durasi: dari `moov` bila ada; bila tidak (umum pada fMP4) dihitung TEPAT dari fragmen terakhir (`tfdt` + jumlah durasi `trun`; default dari `trex`), bukan perkiraan rata-rata (perkiraan awal 286,2 dtk vs sebenarnya 288,07 dtk pada berkas uji, sehingga 1,9 dtk terakhir tak terjangkau). Berkas yang sama diverifikasi di HP: seek berfungsi, akhir video tercapai normal; salinan tanpa `mfra` tetap tidak seekable (bilah redup, pesan, A-B tidak bisa diatur).
- **Sampah sistem** (lagu dan video): "Hapus ke Sampah" di menu lagu dan dialog info video; dialog persetujuan sistem (`MediaStore.createTrashRequest`); item folder SAF dipetakan ke MediaStore (`getMediaUri`, lalu pemindaian bila belum terindeks); layar Sampah di Pengaturan (pulihkan, hapus permanen) dengan catatan Sampah milik aplikasi di `app_settings` (kunci `trash_records`) karena MediaStore menyembunyikan berkas SAF. Item yang dibuang ditandai hilang (bukan dihapus dari database), jadi playlist, favorit, dan riwayat tetap.
- **Ganti nama** lagu dan video (menu lagu; dialog info video): ekstensi dipertahankan (`FileNameRules`), lewat persetujuan tulis sistem (`createWriteRequest`) pada baris MediaStore karena folder SAF hanya diberi izin baca; jalur langsung (`File.renameTo`) bila "Akses semua berkas" aktif (belum teruji di perangkat). Baris database diperbarui di tempat (id tetap) sehingga riwayat, favorit, playlist, antrean, heat, dan pengaturan per-video tetap menempel; kunci berbasis lokasi (subtitle, preferensi subtitle, bookmark, tautan video-lagu, subtitle kedua) dipindah ke kunci kanonik baru. Berkas yang sedang dimuat pemutar tidak bisa diganti namanya.
- Baris Pengaturan "Akses semua berkas" dan "Izin baca musik dan video" (status diperbarui saat kembali dari layar sistem).
- **Subtitle kedua**: bagian "Subtitle kedua" di dialog Subtitle (subtitle impor atau lirik lagu tertaut); tampil di atas subtitle utama dengan ukuran 85%; disimpan di `app_settings` (kunci `video_sub2:<kunci media>`); duplikat dengan subtitle utama tidak ditampilkan dua kali; offset dipakai bersama subtitle utama. Trek tertanam hanya bisa menjadi subtitle utama.
### Changed
- **Ketepatan seek dipilih per kasus** (`SeekPolicy`, murni dan dites; `FadingPlayer.beforeSeek` + `SeekHints`; `MusicService` memasangnya sebelum tiap seek). Sebelumnya satu `SeekParameters` global untuk semua seek membuat "Seek presisi" menghukum lompatan yang tidak butuh bingkai tepat (audio ikut tertahan sampai renderer video siap). Kini: video SEDANG MEMUTAR selalu CLOSEST_SYNC (lompat langsung jalan; EXACT memaksa dekode dari keyframe sebelumnya dan audio ikut menunggu); video DIJEDA mengikuti "Seek presisi" (HIDUP = EXACT kecuali lompatan lebih dari 30 dtk); titik A pada ulang A-B selalu EXACT; lagu mengikuti pengaturan. Ukur di HP (HEVC HW, keyframe sekitar 5 dtk, audio ke headset Bluetooth): lompat ke luar buffer 104-260 ms; lompat maju pendek (dalam buffer) 400-660 ms. Penyebab sisa delay belum tuntas: tanpa Bluetooth, seek dijeda hanya 205-231 ms vs 443-504 ms dengan Bluetooth (latensi A2DP sekitar 250 ms); antrean MediaCodec sinkron (`forceDisableMediaCodecAsynchronousQueueing`) mengurangi sekitar 170 ms tetapi tidak dipasang karena dampaknya pada dekoder SW belum diuji. Pengukuran AudioTrack (log sementara, sudah dicabut): tiap seek Media3 1.4.1 MELEPAS dan MEMBUAT ulang AudioTrack (`DefaultAudioSink.flush`), bingkai pertama tampil sekitar 70-110 ms tetapi audio baru mulai bergerak sekitar 370 ms (Bluetooth) atau 200-280 ms (tanpa Bluetooth); jadi Bluetooth hanya menambah sekitar 100-150 ms dan sisanya adalah pembuatan ulang AudioTrack. Mematikan kecepatan lewat AudioTrack justru memperburuk (audio 670-700 ms).
- Ketuk dua kali memakai posisi LANGSUNG pemutar (bukan state yang berganti tiap 500 ms) dan ketukan beruntun dalam 700 ms menumpuk dari tujuan sebelumnya (`SkipMath`); berlaku di layar penuh dan kotak Sedang Diputar.
- Header layar penuh dan baris info codec menampilkan "SW (dipilih)" bila pengguna memilih dekoder SW (sebelumnya selalu perkiraan dari daftar dekoder, jadi tetap "HW" walau SW dipilih).
- Buffer AudioTrack dihitung untuk kecepatan 1x (`setAudioTrackBufferSizeProvider`). Sebelumnya, karena `setEnableAudioTrackPlaybackParams(true)`, Media3 menghitung buffer untuk kecepatan maksimum 8x, sehingga suara muncul sekitar 200 ms terlambat setelah lompat waktu (lagu dan video); kecepatan seketika tetap aktif dan 2x tetap mulus (uji pengguna). Risiko: suara dapat putus pada kecepatan tinggi di perangkat lambat (hanya 2x diuji).
- Komentar izin `MANAGE_EXTERNAL_STORAGE` di manifest diperbarui: selain membaca berkas pilihan pengguna, juga dipakai atas permintaan pengguna untuk mengganti nama berkas.
### Removed
- Optimasi pratinjau seekbar (batas 150 ms, buang hasil basi, cache per keyframe) dikembalikan ke perilaku sebelumnya atas permintaan pengguna; hasil ukur A/B-nya hanya sekitar 15-17 persen lebih sedikit dekoder (n=1) dan penyebab delay seek ternyata buffer AudioTrack, bukan pratinjau.
### Technical Notes
- Pilihan dekoder video (HW bawaan / SW) dan `PlaybackState.canSeek` dari `14812f2` terverifikasi di HP: HEVC HW (`c2.mtk.hevc.decoder`) ke SW (`c2.android.hevc.decoder`) dan kembali ke HW tanpa crash; indikator yang andal adalah `I/CCodec: Created component [...]` (log `D/MediaCodec CreateByComponentName` tidak selalu muncul di perangkat ini).
- Tanpa migrasi Room (tetap v9), tanpa dependensi baru, tanpa permission baru. DAO bertambah: `rekey*`, `applyRename`, `storeIdsOf`.
- Tes: tes JVM lulus (MfraIndexTest, TrashRulesTest, TrashRecordsTest, FileNameRulesTest, StoragePathsTest, SecondarySubtitleTest, dan tes decoder/canSeek).
### Known limitations
- fMP4 tanpa `sidx` dan tanpa `mfra` tetap tidak seekable (tidak ada pemindaian moof sebagai cadangan).
- Layar Sampah hanya memuat berkas yang tercatat aplikasi atau terlihat oleh MediaStore; berkas yang dibuang sebelum catatan ada tidak tampil. Item yang dibuang tetap tampil di daftar dengan label "File tidak tersedia".

## Belum dirilis — Subtitle, penyempurnaan gestur video, dan perbaikan pratinjau (cabang `mx-player-adaptation`)
Status: subtitle Tahap 4 (format SSA/ASS dan SAMI, huruf, delay tertanam, gestur subtitle) DINYATAKAN LOLOS UJI SEMUA oleh pengguna pada 2026-11-19 (pernyataan pengguna; tidak ada laporan per butir tertulis; yang diamati dari log hanya geser subtitle tertanam tanpa lompat, lihat Known limitations); penyempurnaan gestur di bawah diuji pengguna dan dinyatakan "udah ok"; panel kecepatan dan kecepatan lewat AudioTrack dinyatakan "lolos".
### Added
- Pilihan dekoder VIDEO (⋮ > "Dekoder video: Software"; bawaan Otomatis; kunci `video_decoder_sw`): Software hanya menyisakan dekoder software untuk mime video (`VideoDecoderChoice`, murni dan dites; 5 tes) lewat satu `buildVideoRenderers` di `MusicService`; Otomatis meneruskan daftar bawaan tanpa perubahan dan audio tidak tersentuh. Penerapan memakai `reloadCurrentWithNewDecoders()` (stop lalu muat ulang di posisi dan status putar yang sama) karena `reloadCurrent()` biasa hanya flush dan ExoPlayer MEMAKAI KEMBALI kodek lama untuk format yang sama. Bila perangkat tak punya dekoder software untuk format yang sedang diputar, mode tidak berubah dan pesan tampil; bila gagal dibuat saat Software aktif, pesan galat khusus (tanpa diam-diam pindah mode). Bukti log HP (2026-11-18): Otomatis memakai `c2.mtk.hevc.decoder`, sesudah beralih dekoder HW dilepas dan `c2.android.hevc.decoder` dibuat; audio tetap `c2.android.aac.decoder`; tidak ada galat atau crash. Belum diuji: kembali ke Otomatis, H.264, seek, jeda/lanjut, subtitle, trek audio, rotasi, performa HEVC software.
- Ulang A-B di layar penuh (ala MX Player): tombol "A-B" di baris alat (setelah tombol kecepatan; hijau bila A atau B sudah diatur) membuka kartu kecil "Ulangi A-B" di pojok kanan bawah tepat di atas bilah waktu (tidak menutupi HUD): tombol A dan B menyimpan posisi sekarang (waktu tampil di tombol), ikon panah di tengah mengosongkan keduanya, X menutup kartu (ulang tetap berjalan). Mengulang dari A saat mencapai B; B harus minimal 0,5 dtk setelah A. Logika murni `AbRepeat` (dites `AbRepeatTest`, 4 tes); pemantau posisi tiap 40 ms hanya berjalan saat A-B aktif dan memutar, tanpa menyentuh antrean, MusicService, atau ExoPlayer; dibersihkan saat keluar layar penuh atau video berganti. Menambah `PlaybackController.currentPositionMs()` (membaca posisi langsung dari controller, bukan state 500 ms). Tombol di baris alat dirapatkan ke 44 dp agar muat di layar Potret. Penanda di bilah waktu: pita tipis antara A dan B di jalur, garis tegak di A dan B, dan huruf kecil "A"/"B" di atas garis (hanya gambar; tidak menangkap sentuhan). Di HP: gambar memenuhi layar sampai area notch di kiri tanpa strip hitam (mode Kostum rasio asli diperlakukan seperti Pas).
### Changed
- Bilah waktu layar penuh digambar sendiri (menggantikan Slider M3): jalur, isi, titik, serta penanda A-B memakai satu geometri sehingga penanda tepat di posisinya (di Slider M3 ada celah di sekitar titik yang membuat penanda tampak bergeser); posisi diinterpolasi tiap frame dari controller saat memutar (state pemutar hanya berganti tiap 500 ms) dan hanya menggambar ulang jalur, teks waktu berganti tiap detik. Penanda A-B digambar di jalur (pita kuning, garis berbingkai hitam, huruf di lingkaran kecil; huruf digeser ke sisi bila A dan B sangat dekat). Menambah parameter `livePosition` di `VideoSeekBar`.
- Ikon headphone "Putar di latar" kini punya efek nyata: HIDUP (hijau) = video lanjut diputar saat aplikasi diminimalkan; MATI (putih) = video yang sedang memutar dijeda saat aplikasi benar-benar ke latar (ON_STOP; bukan karena rotasi; tidak saat PiP karena aktivitas tidak berhenti di PiP). Hanya video; musik tidak terpengaruh. Sebelumnya hanya mematikan PiP otomatis. Catatan: layar dikunci juga menghentikan aplikasi, jadi dengan mode MATI video dijeda saat layar mati.
- Label kecepatan di baris alat memakai pembulatan 2 desimal tanpa nol berlebih (mis. "3.6X", "1.25X"), bukan "3.6000001X".
- Geser seek satu jari tidak lagi menampilkan pratinjau adegan atau bilah waktu; hanya tulisan posisi di tengah layar ("+waktu › posisi"). Pratinjau saat menggeser bilah waktu langsung tetap ada. `VideoUi.swipeSeek` dihapus; parameter `onSeekProgress` di `videoGestures` tidak dipakai lagi oleh pemanggil.
- Cubit dua jari kini hanya zoom dan geser gambar; fitur memutar gambar (rotasi cubit) DIHAPUS beserta `VideoUi.rotation` dan `snapRotation`. Cubit dan geser dua jari baru berlaku setelah dua jari tertahan 300 ms (gerakan sebelum itu dibuang, tanpa lompatan); skala dalam 100% ± 8% ditempelkan ke 100%.
- Satu jari selalu kecerahan, volume, atau geser waktu, juga saat gambar di-zoom di atas 100% (sebelumnya satu jari menggeser gambar saat di-zoom, sehingga ketiganya mati); gambar digeser dengan dua jari.
- Ketuk 3x di layar penuh lanskap kembali ke Potret (tetap layar penuh); menggantikan gestur dua jari turun yang dihapus. Ketuk ke-2 tetap menjalankan ketuk dua kali tanpa jeda; ketuk ke-3 membatalkan efeknya (lompat dikembalikan ke posisi semula, putar/jeda dikembalikan) lalu keluar dari lanskap. Saklar "Ketuk 3x: Potret" di ⋮ > Gesture (kunci `video_gesture_exit` dipakai ulang); field `VideoGestureSettings.exitTap`. Penangan ketuk kini buatan sendiri (menggantikan `detectTapGestures`); bila ketuk dua kali dimatikan atau layar dikunci, ketuk tunggal langsung tanpa jeda.
- Posisi bawaan subtitle di dalam bingkai gambar video; saat HUD layar penuh tampil subtitle diangkat 112 dp (sebelumnya terlalu tinggi, di tengah layar).
- Panel kecepatan dipadatkan jadi satu baris (sekitar 50 dp): [-] [nilai] slider [+] [atur ulang], tombol 34 dp, lebar maksimum 560 dp (ketuk nilai untuk mengetik angka; ikon pensil dihapus).
- Panel kecepatan diletakkan di tengah-atas layar, tepat di bawah baris alat (tidak lagi di bawah), sehingga tidak menutupi HUD. Slider menerapkan setiap langkah 0,05x seketika (tanpa debounce 120 ms; nilai dari pemutar hanya menyinkronkan tampilan saat tidak digeser).
- Kecepatan putar kini diterapkan oleh AudioTrack (`setEnableAudioTrackPlaybackParams(true)` di `MusicService`), bukan SonicAudioProcessor, sehingga tidak menunggu audio lama di buffer (250 sampai 750 ms) habis diputar; Music dan Video sama-sama ikut, dan gambar video yang mengikuti jam audio ikut lebih cepat berubah. Hasil audit: jalur slider sampai ExoPlayer tidak menunda; efek audio Localify tidak menahan audio. Tanpa perubahan buffer, DSP, Equalizer, atau Visualizer. Uji pengguna di HP dilaporkan "lolos"; latensi Bluetooth A2DP (sekitar 250 ms) tidak hilang oleh perubahan ini. Rollback: hapus pemanggilan `setEnableAudioTrackPlaybackParams`.
- Dialog Subtitle dirapikan: baris pilihan lebih pendek (radio 20 dp, tombol hapus 32 dp), tombol "Impor berkas" dan "Lirik lagu" berdampingan, penyelarasan waktu satu baris (-0,5 -0,1 nilai +0,1 +0,5; ketuk nilai = atur ulang), bagian dipisah pembatas berlabel, dan "Gaya tampilan" lipat (tertutup bawaan) dengan satu baris per pengaturan (label + chip pendek, Jarak sebaris dengan slider).
### Known limitations
- Geser mendatar di atas subtitle TERTANAM tidak melompat ke baris lain (pemutar hanya memberi teks yang sedang tampil, tanpa daftar baris dan waktu); kini menampilkan pesan "Lompat baris: hanya subtitle impor atau lirik". Ditemukan lewat log perangkat (`cues=0`, trek `ms-ind`); membaca seluruh trek tertanam lewat MediaExtractor sengaja belum dikerjakan.
### Fixed
- Audit regresi seek/A-B setelah fitur decoder (diukur di HP, 2026-11-19): (1) kode mode Otomatis/HW tidak berubah oleh fitur decoder (daftar dekoder bawaan diteruskan apa adanya); keluhan "berat dan loading" bertepatan dengan mode SOFTWARE yang masih tersimpan (`video_decoder_sw=1`, dekoder terakhir `c2.android.hevc.decoder`). (2) 97 dari 121 permintaan seek (80%) DITOLAK controller ("Controller isn't allowed to call command=5" = `COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM`) karena pemutar melaporkan item itu tidak seekable dengan durasi tidak diketahui (berkas tanpa indeks waktu): keterbatasan format, bukan dekoder; sebelumnya UI diam dan loop A-B mengulang seek ditolak tiap 300 ms. Kini `PlaybackState.canSeek` (`SeekAvailability`): bilah waktu redup dan memberi pesan, gestur geser dan ketuk dua kali di zona lompat memberi pesan, A-B tidak bisa diatur dan loop tidak berjalan pada video seperti itu. BUKTI BERKAS SAMA (Ai Scream ... GoGoUp 720p h264.mp4, id `48b9f459`, MP4 TERFRAGMENTASI: `ftyp, moov+mvex, 91 moof/mdat, mfra` tanpa `sidx`, tidak punya durasi di header): seekable=false, durasi TIME_UNSET, cmdSeek=false, seek ditolak pada commit `8709c00` (sebelum seluruh pekerjaan MX), baseline `f1ec48a`, versi terbaru HW, dan versi terbaru SW. Media3 tetap 1.4.1 sejak commit pertama, dan Media3 hanya membaca `sidx` (tidak `mfra`), jadi berkas itu tidak pernah bisa di-seek di Localify; BUKAN regresi decoder. Berkas punya `mfra` lengkap (91 titik akses acak), sehingga bisa dibuat seekable dengan ekstraktor pembungkus (menunggu persetujuan). (3) Seek yang lolos: 132–950 ms di HW maupun SW, dengan pencilan 1,5 dtk (SW) dan 5 dtk (HW) pada video berindeks jarang; sebabnya seek presisi (EXACT, dekode dari keyframe sebelumnya) yang sedang aktif di pengaturan Anda. (4) Bug lama: `SeekParameters.DEFAULT` di Media3 sama dengan EXACT, sehingga "Seek presisi: mati" tidak pernah mempercepat; kini mati = `CLOSEST_SYNC` (keyframe terdekat). Pengguna yang Seek presisi-nya hidup tidak berubah.
- Subtitle SSA/ASS (dari audit kode; belum diuji di HP dengan berkas nyata): baris panjang tidak lagi hilang saat banyak baris pendek dimulai sesudahnya (`SubtitleTimeline.active` memindai mundur sampai 120 dtk atau 400 baris, bukan 8 baris); gambar vektor `{\p1}` dilewati; baris ganda dari layer bayangan digabung; gaya lagu/tanda/kredit (OP, ED, Sign, Song, Karaoke, Insert, Staff, Logo, Typeset) dan teks berposisi `\pos`/`\move` (bila minoritas, kurang dari 30%) disembunyikan selama masih ada dialog; berkas UTF-16 (BOM atau tanpa BOM) kini terbaca lewat `SubtitleText.decode`. Tes baru di `SubtitleFormatsTest`.
- Pratinjau seek di ujung video: pengambilan gambar di batas akhir ditolak dekoder MediaTek (`videoFrame is a NULL pointer`) sehingga pratinjau membeku; kini posisi dibatasi 1,5 dtk sebelum akhir, dicoba ulang sekali dengan keyframe sebelumnya, detik yang gagal tidak lagi dianggap selesai, dan kegagalan dicatat di log (`VideoFrameLoader`).
- Pratinjau geser seek tertahan di layar bila jari kedua mendarat di tengah geser seek (mulai cubit): diperbaiki dengan membatalkan seek dan mematikan pratinjau di blok `finally`; kemudian pratinjau geser seek dihapus seluruhnya (lihat Changed), dan pembatalan seek saat jari kedua mendarat tetap berlaku.
### Added
- Format subtitle impor tambahan: SSA/ASS (teks saja: bagian `[Events]`, kolom dari baris Format, kode gaya dibuang, `\N` menjadi baris baru) dan SAMI (`.smi`: blok `<SYNC>`; bila ada beberapa kelas bahasa dipakai kelas dengan teks terbanyak). Format dikenali otomatis dari isi berkas; SRT dan VTT tidak berubah. Gaya penuh SSA/ASS (posisi, warna, animasi) tidak ditiru.
- Huruf subtitle (Sans, Serif, Monospace, Santai; font bawaan Android) di Gaya subtitle; kunci baru `subtitle_font`.
- Delay untuk trek subtitle TERTANAM: hanya positif (0 sampai +5 detik; baris tampil dan hilangnya sama-sama ditunda), karena pemutar hanya mengirim "baris sekarang" tanpa waktu per baris. Subtitle impor dan lirik tetap dua arah.
- Gestur di atas teks subtitle (hanya saat jari menyentuh teks): geser mendatar = baris sebelumnya atau berikutnya (subtitle impor dan lirik), geser tegak = pindah posisi, cubit = ukuran teks. Saklar "Gestur subtitle" (⋮ > Gesture, bawaan hidup; kunci `video_gesture_subtitle`).
### Technical Notes
- Berkas: `domain/video/{SubtitleCues,SubtitleParsersExtra,VideoGestureSettings}.kt`, `feature/video/{SubtitleUi,SubtitleViewModel,VideoGestures,VideoFullscreenControls,VideoPlayerHost,VideoPlayerViewModel}.kt`, `data/repository/LocalStatsAndSettingsRepositories.kt`, `SettingKeys.kt`. Tes baru: `SubtitleFormatsTest`.
- Tes: tes JVM lulus, 0 gagal (tes rotasi `snapRotation` dihapus bersama fiturnya); `:app:installDebug` berhasil. Log diagnostik sementara `SubtitleDbg` dan `GestureDbg` sudah dihapus.
## Belum dirilis — MX Player adaptation: kontrol video, gesture, audio, dan Immersive global (cabang `mx-player-adaptation`, dari `phase9` `8709c00`; tidak digabung, tidak di-push)
### Added
- Video: kecepatan putar dengan panel ala MX (tombol -/+, kotak nilai bisa diketik, slider bertitik, atur ulang; 0,25x sampai 4x, langkah 0,05x); pengaturan Gesture di menu ⋮ (seek, kecerahan, volume, ketuk dua kali, cubit, sensitivitas seek); geser seek sebanding dengan panjang video dan menampilkan pratinjau adegan di bilah waktu (layar penuh dan kotak); kecerahan 2x lebih sensitif; (cubit sempat memutar gambar, kemudian dihapus); tombol ulangi pindah ke antara skala dan PiP; bagian bawah layar penuh dipadatkan.
- Video: audio eksternal dari penyimpanan (pemilih berkas Localify; `ExternalAudioMediaSourceFactory` di MusicService, satu ExoPlayer; disimpan per video), menu Trek Audio ala MX (trek radio, Nonaktifkan, dekoder audio SW, Buka, Mode stereo, Sinkronisasi) dengan `VideoAudioFxProcessor` (mode stereo dan penyelarasan audio, hanya untuk video), ikon putar layar Lanskap/Potret berwarna hijau saat aktif, "Putar di latar", "Putar otomatis".
- Pemilih berkas dibuka di folder media yang sedang diputar (subtitle, audio eksternal, impor lirik); berkas non-media (model AI, kamus kuromoji, lirik massal) mengingat folder terakhir per tujuan.
- Immersive 1a: pengelola bar sistem tunggal `SystemBarsController` (milik MainActivity) dengan `ImmersivePolicy` dan `ImmersiveRequests` (kebijakan dan prioritas halaman, murni dan dites); layar penuh video memakai pengelola ini tanpa perubahan perilaku.
- Immersive 1c: saklar per halaman (Sedang Diputar, Lirik dan Karaoke, Library video; bawaan mati) di Pengaturan "Layar penuh imersif"; halaman mendaftar ke SystemBarsController; dialog dan sheet Music/Lirik memakai efek immersive; tombol Kembali bulat di pojok kanan bawah saat immersive aktif (strip 56 dp disisihkan). Mode cutout ALWAYS dicoba lalu dibatalkan karena memunculkan pita abu-abu dari sistem.
- Immersive 1b: bar sistem diterapkan ulang saat jendela utama kembali berfokus; menu kecepatan, audio, dan ⋮ di layar penuh video kini menu di dalam komposisi (tanpa jendela Popup); dialog video memakai efek immersive. Ikon Visualizer di samping Equalizer, PiP di samping tombol skala, "Putar di latar" pada ikon headset, saklar "Putar otomatis", menu audio dengan "Nonaktifkan audio".
### Fixed
- Dialog pemilih berkas dan Informasi video tidak lagi menutup sendiri saat kontrol layar penuh disembunyikan; gambar tidak melebar sesaat saat sumber video dimuat ulang.
### Technical Notes
- Commit: `a0ad656` (1a), `e0c0d28` (1b), `b02b07b` (1c), `446d646` (audio eksternal, menu Trek Audio, folder awal pemilih), `fe7ae63` (panel kecepatan, gesture, seek, rotasi, bagian bawah ringkas). Rancangan: `VIDEO_PLAYER_MX_STYLE_AUDIT.md`, `IMMERSIVE_FOUNDATION_DESIGN.md`, `EXTERNAL_AUDIO_DESIGN.md`.
- Satu ExoPlayer tetap; perubahan di jalur media dan audio: `ExternalAudioMediaSourceFactory` (MergingMediaSource hanya untuk item dengan audio eksternal) dan `VideoAudioFxProcessor` (mode stereo, penyelarasan audio; aktif hanya untuk video) di sink audio yang sama dengan bass digital dan surround. Pemilih codec software lewat `AudioDecoderPrefs`. Perubahan antrean saat audio eksternal ditambah/dihapus memakai `setMediaItems` (bukan `replaceMediaItem`, yang tidak memuat sumber gabungan dengan andal).
- Kunci pengaturan baru di `app_settings` (tanpa migrasi Room): `immersive_music/lyrics/library`, `video_stereo_mode`, `video_audio_sw`, `video_audio_sync:<id>`, `video_ext_audio:<id>`, `video_gesture_{seek,brightness,volume,double_tap,zoom}`, `video_seek_sensitivity`, `picker_last_<tujuan>` (SharedPreferences UI).
- Tes: 764 (1a), 767 (1c), 784 (audio eksternal), 791 (di `fe7ae63`) tes JVM, 0 gagal. Uji pengguna di HP: Immersive 1b dan 1c serta audio eksternal dan menu Trek Audio dilaporkan "lolos"; panel kecepatan, gesture, rotasi cubit, dan pratinjau seek diuji pengguna dalam beberapa putaran umpan balik lalu di-commit atas perintah pengguna (tidak ada laporan "lolos" tertulis per butir). G9 sampai G12 di TEST_PLAN.md masih PENDING.
### Known limitations
- (Dihapus kemudian: rotasi cubit sudah dibuang; lihat bagian Subtitle di atas.)
- (Dihapus kemudian: geser seek satu jari tidak lagi menampilkan pratinjau; lihat bagian Subtitle di atas.)
- Audio eksternal: tanpa penyelarasan otomatis; penyelarasan manual lewat Sinkronisasi (batas 2000 ms); memuat ulang item menyebabkan jeda singkat dan urutan acak dapat berubah bila mode acak aktif.
- Menu `DropdownMenu` di halaman Music dan Lirik masih popup (bar sistem dapat sesaat muncul lalu disembunyikan lagi); mode cutout ALWAYS tidak dipakai.

## Belum dirilis — Player Continuity: orientasi dan audit (cabang `player-continuity-audit`, digabung ke `phase9` secara fast-forward; HEAD `8709c00`)
### Added
- Aplikasi Potret secara default (manifest); hanya layar penuh video yang mengatur orientasi (Otomatis/Lanskap/Potret, awal selalu Potret). Keluar layar penuh kembali Potret.
- Warisan lanskap: video lanskap pindah ke Music (Next/Prev, auto-next, antrean) tetap lanskap termasuk Lirik; Music yang mewarisi lalu pindah ke video membuka layar penuh lanskap. Kembali atau tutup Sedang Diputar melepas warisan.
### Fixed
- Crash saat masuk PiP: NavHost tidak lagi disusun di jendela PiP (192x108 dp), karena ListItem di lebar sekecil itu menghasilkan lebar negatif (`maxWidth(-48)`); ditemukan lewat log perangkat. Posisi gulir daftar dapat kembali ke atas setelah PiP.
- Orientasi video tahan PiP dan Activity dibuat ulang: pilihan orientasi dipindah ke `VideoUi`, requestedOrientation hanya diterapkan oleh VideoPlayerHost, dan PiP tidak mengubahnya.
- Menutup video dari layar penuh lanskap tidak lagi mewariskan lanskap (keputusan warisan diambil saat media berganti, bukan saat kontrol dilepas).
- Jendela mini dari Library tidak lagi ditunda 700 ms; layar transisi hitam kini memblokir sentuhan dan Kembali.
- Transisi Music ke Video lebih halus: video ditahan sampai tujuan dan frame siap lalu memudar masuk; pada warisan lanskap, layar penuh hitam dipasang di frame pergantian media.
- Warisan lanskap kini dilepas di satu titik (LocalifyApp) untuk semua jalur penutupan Sedang Diputar (rute Equalizer, PiP), sehingga layar tidak tertinggal lanskap di halaman lain.
### Removed
- Model transisi lama yang tidak dipakai produksi (`VideoDisplay`, `ChangeSource`, dan fungsi terkait di PlayerViewTransition) beserta tesnya.
- Plumbing pengaturan orientasi tersimpan (`video_orientation`) dan `OrientationPolicy.requested` yang tidak dipakai.
### Technical Notes
- Commit: `28824da`, `bad92a6`, `3c542a8`, `497ac06`, `8709c00` (di atas `590bd5b`). Dokumen: `TEST_PLAN.md` bagian G (G1 sampai G14).
- Tes: 754 tes JVM, 0 gagal, 3 dilewati. Log perangkat (logcat) menemukan dan memverifikasi perbaikan crash PiP; G9 sampai G12 (Tutup video lanskap, jendela mini dari Library, sentuh saat layar hitam transisi, Activity dibuat ulang) PENDING uji perangkat. Keterbatasan: layar besar dan perangkat lipat pada Android 16 dapat mengabaikan batas Potret (belum diuji).

## Belum dirilis — Equalizer: perbaikan kualitas suara (audit disetujui) — 2026-11-19
### Fixed
- **Bass tidak lagi meredam seluruh sinyal.** Peredaman global filter bass digital dikurangi dari gain/3 dB (sampai -4 dB di 100%) menjadi gain/12 dB (maks. -1 dB). Pencegahan clipping kini lewat pembatas khusus bass: hanya komponen bass yang ditambahkan filter yang dikurangi, sehingga vokal dan treble tidak ikut turun (dites: 1 kHz dengan Bass 100% sekitar -1 dB, puncak tidak pernah melewati skala penuh, bit-exact saat Bass mati).
- **Bass hanya satu lapis (Bass digital Localify).** Dorongan band EQ otomatis ("Bass+") dan Dynamic Bass Boost sistem dihapus; tidak ada lagi penumpukan tiga lapis.
- **Bass tidak lagi menyalakan Equalizer** (sebelumnya memaksa `eq.setEnabled(true)` dan menyimpan `EQ_ENABLED=1`). Bass dan EQ punya status dan penyimpanan masing-masing.
- Lifecycle: pemasangan efek dijaga `AttachGate` (tidak ada efek ganda; pembuatan usang dibatalkan saat session berganti atau dilepas).
- Slider band hanya menulis dan membaca ulang band yang berubah; nilai yang tampil adalah nilai aktual yang diterima driver; level disimpan seketika saat slider dilepas (debounce 150 ms).
### Added
- Preamp otomatis untuk Equalizer (di jalur ExoPlayer, sebelum AudioTrack) dari respons GABUNGAN band; opsi "Pertahankan keras suara" (preamp 3 dB lebih ringan). Hanya aktif saat EQ efektif menyala.
- Tombol "Reset ke datar" (semua band 0 dB; ON/OFF EQ dan efek lain tidak berubah); preset terakhir disimpan dan dipulihkan. Tanpa setelan tersimpan, EQ mulai datar (bukan preset "Normal" driver).
- Saklar induk "Efek suara": menahan sementara EQ, Bass, Spasial (Virtualizer), Spasial 3D, dan Penguat volume tanpa mengubah pilihan masing-masing. DTS/efek vendor tidak disentuh.
- Peringatan informatif: Mono audio sistem aktif (dibaca dari `Settings.System master_mono`, tanpa izin; UNKNOWN bila tak terbaca; tombol ke Pengaturan Aksesibilitas) dan Spasial + Spasial 3D menyala bersamaan.
- Kunci pengaturan baru: `eq_preset`, `eq_keep_loudness`, `fx_master_enabled` (tanpa migrasi Room).
### Technical Notes
- Berkas: `LowShelfFilter.kt`, `DigitalBassProcessor.kt` (preamp), `VirtualSurroundProcessor.kt` (saklar induk), `EqualizerManager.kt` (ditulis ulang di dalam arsitektur yang sama), `EqualizerLogic.kt` (baru), `SystemAudioStatus.kt` (baru), `EqualizerScreen.kt`, `EqualizerViewModel.kt`, model, kontrak `EqualizerController`. `MusicService`, ExoPlayer, MediaSession, dan `SpectrumTapProcessor` tidak diubah.
- Keterbatasan: preamp digital tidak dapat menjamin bebas clipping pada efek sistem Android sesudah AudioTrack (Virtualizer, Penguat volume, DTS vendor). Q band driver tidak dapat dibaca (dipakai pendekatan bel Q=1). Visualizer kini membaca sinyal setelah preamp (sedikit lebih pelan saat EQ menaikkan band).
- Pengaturan lama: pengguna yang memakai Bass sebelumnya mungkin masih punya `eq_enabled=1` dari perilaku lama; tetap dihormati.
- Tes: 732 tes JVM, 0 gagal (respons filter 40 Hz sampai 14 kHz di 25/50/75/100%, sample rate 32 sampai 96 kHz, puncak dan clipping, pemroses nyata, headroom, master, reset, preset, migrasi, AttachGate). Uji dengar di HP: PENDING (TEST_PLAN.md F-manual); loopback tidak dipakai.

## Belum dirilis — Visualizer: redesain "Kapsul Aurora" dan penyegaran (Tahap 1-6, cabang `visualizer-redesign`) — 2026-11-19
Status integrasi: cabang `visualizer-redesign` SUDAH tergabung ke `phase9` (fast-forward; `visualizer-redesign` adalah leluhur `phase9`); tidak ada push. Uji manual di HP (TEST_PLAN.md bagian E, E1 sampai E13) belum ditandai selesai di dokumen.
### Added
- Desain **Kapsul Aurora** (bawaan): kapsul ramping bergradasi dua warna, pendar alfa tanpa blur, pantulan tipis (hanya Musik, bisa dimatikan). Empat varian lama tetap tersedia lewat bentuk Klasik.
- **Sistem warna untuk semua gaya**: Palet (Cyan–Teal, Senja, Violet, Lime), Dari sampul (hanya di atas sampul; di luar sampul otomatis memakai palet), dan Manual (hue 0 sampai 359). Di atas sampul, nada batang disetel agar kontras minimal 3:1 terhadap area sampul di belakangnya (`CoverContrast`).
- **Latar** untuk Kapsul dan Klasik: Adaptif (bawaan; scrim lembut hanya bila sampul ramai, maks. 45%), Kaca (panel translucent bergaris tipis), Mati. Nilai tersimpan lama (`none`/`dim`/`gradient`) tetap terbaca.
- **Penempatan aman** (`VisualizerLayout`, murni dan dites; memperhitungkan system bars dan display cutout): Musik (sampul, strip, antara judul dan kontrol); Lirik potret (strip antara panel lirik dan info lagu, akses lewat menu ⋮ Lirik); Video (pita hitam dulu, lalu dok tipis di dasar gambar yang menaikkan subtitle dan disembunyikan saat HUD tampil; sembunyi bila ruang < 24 dp). Posisi dikunci di panel bila tata letak yang menentukan.
- **Jumlah batang adaptif** hanya di lapisan gambar (Video 40 sampai 72 menurut lebar; analisis tetap 40 pita).
- **Penyegaran bentuk**: Mengalir, Simetris, Cahaya puncak, Organik, Gelombang, Lingkaran, Ambient dengan gradasi palet dan token bersama; karakter tiap gaya tetap.
- **Ukuran sebagai slider** 0 sampai 100 (0 = Kecil, 50 = Sedang, 75 = Besar lama, 100 = maksimum baru); nilai lama `small`/`medium`/`large` terbaca. Ukuran efektif dibatasi tata letak tanpa mengubah preferensi.
- **Mode hemat**: Otomatis (Battery Saver) atau Manual (pilihan tersimpan, tidak tertimpa); hemat mematikan pendar, pantulan, dan partikel serta membatasi batang Video. Laju tetap 30/dtk (15/dtk terasa patah).
- **Layar Sedang Diputar**: satu layar tanpa gulir di potret (`PlayerLayout`), lanskap Musik dan Video dua kolom, cadangan gulir untuk layar pendek dan Lirik lanskap. Tombol Visualizer di kontrol video fullscreen berada di luar menu titik tiga.
- **Pengaturan Visualizer berupa jendela**: pratinjau langsung, Bentuk digabung (Kapsul dan empat Klasik), nama Indonesia, "Lanjutan" dilipat, dua kolom di lanskap; permukaan window seragam dengan menu Lirik.
### Changed
- Kunci pengaturan baru di `app_settings` (tanpa migrasi Room): `vis_{music,video}_{design,color_mode,palette,hue}`, `vis_reflection`, `vis_power_source`, `vis_power_manual`. Ukuran memakai kunci lama `vis_*_size` dengan nilai numerik.
### Technical Notes
- Tidak diubah: `SpectrumAnalyzer`, `BassResolution` (1024/2048/4096/Gabungan), `SpectrumTapProcessor`, `MusicalMotionEngine`, ExoPlayer, `MusicService`, MediaSession. Satu renderer dan satu jalur audio untuk semua layar.
- Berkas baru: `VisualizerDesign`, `VisualizerLayout`, `PlayerLayout`, `CoverContrast` (domain), `BatterySaverMonitor`; tes `VisualizerRedesignTest`, `CoverContrastTest`, `PlayerLayoutTest`, `VisualizerRedesignSettingsTest`. Alat ukur `VizPerf` (log tiap 5 detik, hanya build debuggable).
- Tes: 732 tes JVM lulus, 0 gagal, 3 dilewati. Commit: `df2fad1`, `a51024b`, `14faafd`, `e62c139`, `c5155fb`, `75accf6`, `73a806d`, `b5ab668` (di atas `f1a77d3`).
### Known limitations
- Perbandingan performa empat kondisi mode hemat di HP BELUM lengkap: hanya Manual-Mati terukur (build debug; analisis 30/dtk, kerja sekitar 0,5 ms, gambar sekitar 0,6 ms per bingkai; HP dicas sehingga baterai tidak terukur). Penghematan nyata hanya dari gambar yang lebih ringan; tidak ada klaim penghematan baterai.
- Latar Adaptif di Video tidak membaca bingkai video (scrim netral tipis). Ambang kontras dan keramaian (3:1; 0,10) adalah penyetelan awal.
- Gaya Lingkaran dan Ambient di Video memakai posisi sendiri (sudut/tepi), tidak mengikuti zona aman Video.

## Belum dirilis — Visualizer: Resolusi bass (FFT 1024, 2048, 4096, Gabungan) — 2026-11-18
### Added
- Pilihan "Resolusi bass" permanen di panel visualizer (tombol di sudut sampul atau kotak video; di layar penuh lewat menu ⋮ > Visualizer), tepat di bawah "Latar". Empat mode, bawaan FFT 1024 (perilaku sebelumnya):
  - FFT 1024, FFT 2048, FFT 4096: semua batang dihitung dari ukuran FFT itu.
  - Gabungan: 12 batang bass (40 sampai sekitar 221 Hz) dari FFT 4096, sisanya tetap FFT 1024 sehingga treble tetap cepat.
- Dapat diganti saat lagu diputar (analisis dibangun ulang di overlay tanpa menyentuh pemutar). Tombol "Kembalikan ke FFT 1024" muncul begitu mode lain dipilih.
- Pilihan berlaku bersama untuk Musik dan Video (soal analisis suara, bukan tampilan), disimpan di `app_settings` dengan kunci `visualizer_bass_res`.
### Changed
- `SpectrumAnalyzer` menerima `bassFftSize` dan `bassBands` serta properti `windowSize`; `analyze` kini meminta larik sampel sepanjang sedikitnya `windowSize` dengan sampel terbaru di ujungnya (tiap FFT memakai ekor larik). Konstruktor lama tanpa parameter baru berperilaku identik dengan 1024.
- `BassResolution` (enum) memetakan mode ke ukuran FFT dan membuat analyzer.
### Technical Notes
- Tanpa migrasi Room, izin, atau dependensi baru. `SpectrumTapProcessor`, `MusicalMotionEngine`, normalisasi, sensitivitas, warna, dan desain visual tidak diubah oleh tugas ini.
- Tes: `BassResolutionTest` (11 tes: ukuran jendela tiap mode, bawaan dan reset, nada tunggal, daerah bass, pemisahan nada bass, gabungan = 4096 untuk bass dan 1024 untuk sisanya, treble gabungan tidak ikut jendela panjang, hening, larik pendek ditolak, konstruktor lama) dan satu tes baru di `SpectrumTapProcessorTest` yang melewatkan buffer little-endian lewat pemroses asli untuk keempat mode. Perbaikan penyimpanan `visualizer_thump` (kepekaan dentuman sempat tidak tersimpan saat kunci `visualizer_bass_res` ditambahkan; ditemukan saat audit, sudah diperbaiki) dijaga `VisualizerSettingsPersistenceTest` (5 tes: simpan dan baca kembali kepekaan dentuman, nilai lain tetap utuh, Resolusi bass, Musik dan Video tidak saling menimpa). Seluruh proyek: 635 tes JVM, 0 gagal, 3 dilewati; build debug dan rilis berhasil.
- Perbandingan (sinyal sintetis, JVM, bukan musik nyata): jendela 23 / 46 / 93 ms; keterlambatan 50% puncak kick sekitar +5 / +15 / +30 ms; biaya relatif 1 / 2,1 / 4,7 kali; nada bass berdekatan (60 dan 90 Hz) menyatu di 1024 dan terpisah jelas di 4096. Keterlambatan dapat dikompensasi lewat "Penyelarasan waktu".
- Hasil uji pengguna di HP (2026-11-18): keempat mode terlihat bagus. Mode bawaan tetap 1024; belum ada keputusan mengganti bawaan.
- Catatan: tugas ini bertumpu pada pekerjaan visualizer dasar (analisis, `SpectrumTapProcessor` beserta perbaikan urutan byte, `MusicalMotionEngine`, panel pengaturan di pemutar) yang di-commit lebih dulu pada cabang yang sama; belum ada entri CHANGELOG terpisah untuknya.
## 0.10.0 (kode 13) — Phase 9: Pemutar Video dan Universal Media Scanner — 2026-11-17
### Added
- Scanner universal (9.0): pindai audio lewat MediaStore (saklar "Temukan media otomatis") digabung tanpa duplikat dengan folder SAF lewat kunci lokasi kanonik; aturan folder (blacklist, preset, `.nomedia`); pembaruan otomatis lewat ContentObserver; panduan akses lirik dan impor `.lrc` massal.
- Library Video (9.1): pindai video (MediaStore dan SAF), thumbnail, tab Video dengan pohon folder, 5 mode tampilan, 7 kunci urutan, Video Terbaru di Home, video folder musik di daftar lagu.
- Pemutar video terpadu gaya MX Player (9.2 dan 9.3): layar penuh dengan gestur (kecerahan, volume, seek, cubit zoom 25 sampai 500 persen, ketuk dua kali), kunci layar, rotasi, kecepatan, audio saja, trek audio, mode skala, PiP, Informasi video lengkap, kotak video di layar Sedang Diputar dengan pratinjau adegan saat menggeser, grafik "sering diulang", antrean campur lagu dan video, statistik video di Statistik mendengarkan, repeat global, equalizer berupa dialog.
- Gestur ganti mode: geser tegak dari area hitam (layar penuh ke bawah = kotak, kotak ke atas = layar penuh); kecerahan dan volume di atas gambar tetap.
- Subtitle (9.4): impor `.srt` dan `.vtt`, trek tertanam, geser waktu, gaya global (ukuran, warna, latar, jarak), pilihan diingat per video.
- Lirik lagu sebagai subtitle (9.5): usulan lagu otomatis dari judul dan durasi video, dikonfirmasi pengguna (opsi C); lirik tersinkron tampil sebagai subtitle, waktu bisa digeser.
- Bookmark video (9.6): tambah di posisi sekarang, lompat, ganti nama, hapus (menu ⋮ pemutar layar penuh).
- Header rekomendasi Home ala Steam: slide lagu dan video (minimal 3 video, 1 video lebih dari 5 menit), pratinjau video 5 detik, segar-ulang tiap aplikasi kembali dari latar, batas tampil per item dan masa istirahat yang bisa diatur, aturan folder untuk rekomendasi.
- Pemilih berkas sendiri dalam aplikasi (hanya format yang diminta; penyimpanan internal dan kartu SD) dengan akses semua berkas yang opsional.
- Menu Pengaturan dirapikan: grup yang bisa dibuka dan ditutup untuk bagian panjang.
### Changed
- Grafik "sering diulang" dibandingkan dengan dasar (median tonton utuh) sehingga hanya bagian yang lebih sering ditonton yang naik.
- Mode ulang disimpan terpisah dari antrean musik sehingga "ulangi video ini" tidak tereset.
- Versi dinaikkan dari 0.9.0 (kode 12) ke 0.10.0 (kode 13).
### Technical Notes
- Room v2 -> v9 lewat migrasi biasa (MIGRATION_2_3 sampai 8_9), tanpa `fallbackToDestructiveMigration`; `1.json` tidak diubah. Tabel baru: `folder_rules`, `videos`, `video_play_history` (v6), `subtitles` dan `video_subtitle_prefs` (v7), `video_song_links` (v8), `video_bookmarks` (v9); kolom lokasi di `songs`. Tabel media mengacu lewat kunci kanonik, tanpa FK. Pengaturan lain memakai `app_settings`.
- Manifest: tambahan izin baca video, `READ_MEDIA_VISUAL_USER_SELECTED`, dan `MANAGE_EXTERNAL_STORAGE` (opsional, hanya diminta lewat tombol di pemilih berkas). Tanpa izin INTERNET (diperiksa di manifest gabungan rilis). Tanpa dependensi baru di Phase 9.
- Pemeriksaan penutup (9.7): 563 tes JVM lulus (3 dilewati, 0 gagal) pada build bersih; build debug dan rilis berhasil; 9 tes migrasi instrumen lulus di HP (dijalankan lewat `adb instrument`).
- Belum teruji di HP: PiP dengan subtitle, trek subtitle tertanam, versi Android selain 13, kunci layar dan rotasi, audio saja, ganti trek audio, usulan lagu video untuk lirik tanpa waktu.

## 0.9.0 (kode 12) — Penutup Phase 8: fade putar/jeda, efek equalizer, tahap D — 2026-11-16
### Added
- Fade saat putar dan jeda (Pengaturan > Pemutaran lanjutan, tepat di bawah Crossfade): volume naik halus saat memutar dan turun halus sebelum jeda; pilihan Mati, 0,3, 0,5, 1, 1,5, 2 dtk (bawaan mati). Berlaku untuk semua kontrol sesi (aplikasi, notifikasi, layar kunci, headset, widget, timer tidur); jeda paksa sistem tidak di-fade. `VolumeMixer` menggabungkan faktor ini dengan Crossfade.
- Efek suara di layar Equalizer: Bass (filter digital low-shelf di jalur audio, sampai +12 dB, terdengar di speaker, kabel, dan Bluetooth; ditambah Bass+ lewat equalizer sampai +4 dB dan Bass Boost bawaan perangkat bila ada), Spasial (Virtualizer, mode Otomatis/Headphone/Speaker bila didukung driver), dan Penguat volume (Loudness Enhancer, sampai +10 dB dengan peringatan pendengaran). Semua mati secara bawaan; tiap efek diperiksa ketersediaannya sendiri-sendiri.
- Saklar "hanya saat mengisi daya" dan "jeda saat ponsel panas" untuk lirik AI (Pengaturan > Lirik AI).
- Peringatan RAM untuk model small bila RAM perangkat di bawah 4 GiB (hanya informasi).
### Changed
- Catatan pekerjaan AI yang final dan lebih tua dari 30 hari dibersihkan otomatis (FU-35). Konstanta asal lirik AI disatukan (`LyricsOrigin.AI_GENERATED`).
- Versi dinaikkan dari 0.8.1 (kode 11) ke 0.9.0 (kode 12).
### Technical Notes
- Tanpa migrasi Room (tetap v2). Jalur audio ExoPlayer kini memakai `DigitalBassProcessor` (filter Double, gain berubah bertahap, pembatas lembut); build rilis dengan efek ini diuji pengguna di HP dan lolos (2026-11-16).
- Bukti statis 16 KB pada APK rilis: `zipalign -c -P 16` lolos; semua segmen LOAD `.so` berperataan 2**14; hanya arm64-v8a. Uji runtime 16 KB (FU-22) tidak dilakukan: diterima sebagai risiko residual oleh pemilik proyek (2026-11-16), dengan batas distribusi sideload ke perangkat 4 KB.
- Rilis masih ditandatangani dengan kunci debug (keputusan pemilik: tetap sampai akan dibagikan). Hash APK `3784edb5` ditutup dengan keputusan tertulis: tidak dapat dibuktikan secara teknis, sumber sama menurut pernyataan pemilik.

## Phase 8 (8.8 dan FU-37) — Waktu per kata, Karaoke, kamus kanji lengkap opsional — 2026-11-16
### Added
- Waktu per kata dari AI: `token_timestamps` Whisper dinyalakan, token dibaca lewat JNI, kata disusun dan divalidasi (`LyricsWords`); lirik AI yang dibuat ulang menyimpan LRC diperluas dengan `timingQuality = ESTIMATED`. Baris yang waktunya janggal tetap per baris.
- Mode Karaoke (tile di menu lirik, kunci `lyrics_mode`): kata yang sudah dilewati berwarna utama, sisanya redup. Untuk lirik tersinkron tanpa waktu per kata (mis. `.lrc` biasa) dipakai perkiraan dari waktu baris (`EstimatedWords`, tanpa AI). Saat Romaji menyala, sorotan tetap per kata: waktu tiap kata dipetakan ke teks romaji (`RomajiWords`; sejak perbaikan setelah uji rilis 0.9.0, semula per baris). Ganti mode tidak mengubah lirik atau timestamp.
- Kamus kanji lengkap opsional (FU-37): jar `kuromoji-ipadic-0.9.0.jar` dipasang pengguna di Pengaturan > Romaji (tanpa INTERNET, cek ukuran dan SHA-256, bisa dihapus). Romaji memakainya untuk bacaan kanji, pemisah kata, dan partikel "wa"/"wo"; tanpa kamus lengkap Romaji memakai kamus kecil bawaan.
### Changed
- Dependensi baru: `kuromoji-core:0.9.0` (Apache-2.0, sekitar 97 KB; kamus tidak dibundel, APK rilis +20,7 KB). Layar Lisensi memuat Kuromoji dan pemberitahuan mecab-ipadic.
### Technical Notes
- Tanpa migrasi Room (tetap v2) dan tanpa perubahan manifest. Native diubah (waktu per token, JNI); tes JVM seluruhnya lulus.
- Batas: waktu per token whisper.cpp berupa perkiraan (sekitar 17% token berdurasi nol di lagu uji); dampak kecepatan `token_timestamps` belum terisolasi. Karaoke perkiraan hanya tebakan dari waktu baris. Kamus kecil dan lengkap tetap tidak sempurna untuk bacaan khusus lirik.
- Diuji pengguna di HP: Karaoke perkiraan (`.lrc` biasa), Romaji, impor dan pemakaian kamus lengkap: lolos. Karaoke dari waktu per kata AI dan build rilis 0.9.0 dengan kamus terpasang: dikonfirmasi lolos oleh pengguna di HP (2026-11-16).
- Versi tetap 0.8.1 (kode 11). Angka dan rincian: PHASE8_REPORT.md bagian 10 dan 11.

## Phase 8 (8.7) — Romanisasi lirik (huruf latin) — 2026-11-16
### Added
- Tile "Romaji" di grup Lirik pada menu lirik: menampilkan lirik Jepang (hiragana, katakana, kanji) dan Korea (hangul) dalam huruf latin. Bawaan mati, berlaku global untuk semua lagu dan semua asal lirik (file, impor, suntingan, AI).
- `Romanizer` (fungsi murni di domain, dapat dipakai ulang untuk subtitle video Phase 9): hangul dengan Revised Romanization dan aturan bunyi; kana dengan Hepburn (っ, ん, ー, gabungan kecil).
- `KanjiReader` (antarmuka) dan `KanjiReadings`: kamus kanji kecil buatan sendiri (kata terpanjang dulu, lalu kanji tunggal dengan bacaan kun atau on, bacaan alternatif menurut huruf sesudahnya). Kanji yang tidak dikenal tampil apa adanya.
- Partikel dipisah spasi (を "wo", は "wa" di ujung potongan atau setelah kanji, dan が/に/で/と/の/も setelah kanji); kata kerja majemuk tidak dipisah.
### Changed
- Menu lirik kini menampilkan semua tile; yang belum tersedia (Ekspor, Buat ulang AI, Urungkan, Geser waktu) tampil redup dan tidak bisa diketuk, tidak lagi hilang.
### Technical Notes
- Tanpa migrasi Room (tetap v2) dan tanpa dependensi baru. Pilihan disimpan di `app_settings` dengan kunci `lyrics_romanize`. Hanya tampilan: teks LRC tersimpan, timestamp, ekspor `.lrc`, dan editor tidak berubah.
- Batas diketahui: hasil Jepang berupa perkiraan. Bacaan kanji yang bergantung konteks hanya mendapat satu bacaan bawaan; teks hiragana panjang tanpa kanji tidak dipecah per kata (mis. "mayoihashinaisou"); は sesudah okurigana tetap "ha"; vokal panjang ditulis berulang (toukyou); づ ditulis "zu". Korea: bunyi tegang tidak ditandai (sesuai RR). Pustaka morfologi (mis. kuromoji) dapat diajukan terpisah untuk hasil yang lebih baik; butuh persetujuan dependensi.
- Tes: 28 tes JVM romanisasi lulus (RomanizerTest 16, KanjiReadingsTest 12), build debug lolos. Pembanding lirik uji "Against." membuat seluruh kanji di liriknya terbaca. Tampilan di HP: dipasang dan dicoba pengguna.
- Versi tetap 0.8.1 (kode 11).

## Phase 8 (8.6 gelombang 3) — Buat ulang (AI) aman, Urungkan, tampilan Now Playing — 2026-11-16
### Added
- "Buat ulang (AI)" untuk lirik dari file, impor manual, atau suntingan sendiri, lewat dialog konfirmasi. Teks lama disimpan sebagai cadangan.
- Tile "Urungkan" di menu lirik: mengembalikan lirik sebelum diganti (tukar dengan cadangan; dipanggil lagi = mengulang). Tersedia hanya bila ada cadangan dan tidak ada pekerjaan AI berjalan.
- Ikon kiri di baris bawah Now Playing berganti antara tampilan album dan lirik tanpa mengganggu pemutaran.
- Panel lirik persegi seukuran artwork dengan pita blur di atas dan bawah; blur dan pudar naik bertahap menurut jarak dari baris aktif (baris hijau tidak ter-blur).
### Changed
- Tombol menu lirik (titik tiga) pindah ke pojok kanan atas Now Playing, tampil saat tampilan lirik aktif.
- Aturan cadangan: versi buatan manusia tertua dipertahankan saat AI mengganti berulang kali, supaya teks file/suntingan asli tidak hilang.
- "Coba lagi" setelah gagal untuk lirik buatan manusia meminta konfirmasi lagi.
### Technical Notes
- Tanpa migrasi Room (tetap v2). Izin ganti disimpan sekali pakai di `app_settings` dengan kunci `ai_replace_ok:<id lagu>`; selalu ditulis atau dihapus saat mengantre, dihapus setelah hasil akhir (BUSY mempertahankannya). Query baru `SettingsDao.delete`; tanpa dependensi atau perubahan manifest.
- Batasan diterima: bila lirik tadinya FILE, tautan `sourceUri` tidak dipulihkan setelah Urungkan (pemindai tidak otomatis menyegarkan dari file).
- Tes: 30 tes Room (termasuk 5 baru, di antaranya tes hash berkas .lrc fisik tidak berubah) lulus di HP X6815D; tes JVM lulus (AiLyricsButtonTest 13, ReplaceFlagStoreTest 6). Alur worker dengan izin ganti dari ujung ke ujung (tombol sampai lirik tersimpan) belum diuji di HP. Blur butuh Android 12 ke atas; di bawahnya hanya memudar.
- Versi tetap 0.8.1 (kode 11).

## Phase 8 (8.6) — Perbaikan tampilan lirik — 2026-11-16
### Added
- Menu lirik (ikon titik tiga) berupa panel bawah berkelompok: Lirik (Edit/Tulis, Ekspor .lrc, Ganti dari file), Sinkronisasi (Geser waktu), Tampilan (rata lirik).
- Geser waktu lirik per lagu dengan slider -5 sampai +5 detik (langkah 0,1) dan tombol -0,1/+0,1; berlaku untuk semua lirik bertanda waktu, bukan hanya lirik AI. Ketuk baris tetap melompat ke waktu yang benar.
- Rata lirik kiri/tengah/kanan (bawaan tengah, berlaku untuk semua lagu); baris yang sedang dinyanyikan dipusatkan secara vertikal di panel.
- Layar Lisensi sumber terbuka di Pengaturan (whisper.cpp dan model Whisper, MIT).
- Tes JVM LyricsDisplayTest (rata, geser waktu, posisi efektif, tujuan seek).
### Changed
- Tombol Edit, Ekspor, dan Ganti dari file dipindah dari baris tombol ke panel menu lirik.
### Technical Notes
- Tanpa migrasi Room (tetap v2): pengaturan disimpan di tabel app_settings dengan kunci lyrics_align dan lyrics_offset_ms:<id lagu>.
- Hanya memengaruhi tampilan; teks dan timestamp LRC tidak diubah. Komponen baru memakai token tema (MaterialTheme, Spacing), bukan warna tertulis langsung.
- Tes JVM, build rilis, pemasangan, dan uji di HP: lolos menurut laporan pengguna.
- Belum dikerjakan (gelombang 3): "Buat ulang" aman, Urungkan (FU-33), ikon album-lirik di Now Playing. Versi tetap 0.8.1 (kode 11).
## Phase 8 (8.1 sampai 8.5) — Lirik AI offline — 2026-11-16
### Added
- Lirik AI offline: mesin whisper.cpp v1.9.5 (MIT, hanya arm64-v8a) dengan model base q5_1 yang dipasang pengguna lewat Pengaturan > Lirik AI. Tanpa izin INTERNET.
- Tombol "Buat lirik (AI)" di panel lirik Now Playing; pekerjaan lewat WorkManager dengan layanan latar, notifikasi progres dan tombol Batal, antrean satu pekerjaan sekaligus.
- Room v2: tabel `ai_jobs`, kolom asal lirik (origin), cadangan teks (backupLrcText). Tanpa migrasi destruktif.
- Edit lirik, ekspor .lrc ke lokasi pilihan pengguna, impor manual, lencana asal lirik; lirik buatan AI hanya menimpa lirik kosong atau buatan AI.
- NOTICE.md dan salinan lisensi MIT whisper.cpp di assets/licenses (FU-30).
- Model small q5_1 (tier Standar) di katalog model, tombol Gunakan/Aktif untuk memilih model aktif, dan teks header Pengaturan Lirik AI diperbaiki. Angka uji: PHASE8_REPORT.md bagian 9.
### Technical Notes
- Hasil uji dan batasnya: lihat PHASE8_REPORT.md (waktu 67 sampai 101 dtk untuk lagu 3,3 sampai 3,8 menit, memori puncak sekitar 504 sampai 556 MB). Lirik Korea masih berantakan, dengan model base (teks pengisi) maupun small. Beberapa butir TIDAK DIUJI (daftar di laporan).
- Rilis masih ditandatangani dengan kunci debug; belum layak dibagikan.
## 0.8.1 — Perbaikan Bluetooth Auto-Play (Phase 7, BELUM diuji) — 2026-11-14
Baseline: 0.8.0-fix1 (Debug + Release build berhasil menurut pengguna).
### Fixed
- Auto-play saat Bluetooth tersambung tidak pernah berjalan: receiver kini `exported="true"` (ACL_CONNECTED dikirim proses Bluetooth, bukan aplikasi ini).
- Android 8-11: menambah izin `BLUETOOTH` (`maxSdkVersion=30`) yang dibutuhkan untuk broadcast ACL.
- Menunggu rute media Bluetooth (A2DP/LE Audio) hingga 6 dtk alih-alih delay tetap 2 dtk; batal bila rute tidak muncul (tidak memutar lewat speaker ponsel).
- Gerbang anti-duplikat tidak lagi direset saat terputus (putus-sambung < 15 dtk tidak memutar ulang); cek + catat gerbang dibuat atomik dan hanya saat setelan aktif.
### Added
- Log diagnostik `LocalifyBtAutoPlay`; `BluetoothAudioRoute` + `BluetoothAudioRouteTest`.
### Technical Notes
- MediaSession, MusicService, dan background playback TIDAK diubah; Play tetap lewat MediaButtonReceiver -> MediaSession yang sama. Auto-Pause tetap via `setHandleAudioBecomingNoisy`. Room v1 tidak berubah. versionName 0.8.1, versionCode 11. Build/tes NOT RUN.

## 0.8.0-fix1 — Sinkronisasi dokumentasi — 2026-11-14
### Technical Notes
- Hanya dokumentasi (tanpa perubahan source). Dicatat: release build 0.8.0-fix1 BERHASIL (laporan pengguna) -> Commit 1 selesai, kode Commit 2 ter-compile; bug Bluetooth Auto-Play terkonfirmasi (lihat HANDOVER §13). Perbaikan BUILD_NOTES yang usang (konfigurasi release, catatan build).

## 0.8.0-fix1 — Gradle Sync fix (Phase 7) — 2026-11-14
### Fixed
- `app/build.gradle.kts`: menambahkan `import java.io.FileInputStream` dan `import java.util.Properties` yang hilang (error "Unresolved reference 'Properties'" pada baris 11). Tidak ada perubahan lain; versionName/versionCode tetap 0.8.0/10.
### Technical Notes
- Penyebab dan validasi: lihat BUILD_NOTES.md. Gradle Sync/Debug Build belum dijalankan (NOT RUN).

## 0.8.0 — Phase 7 Testing & Release (BELUM diverifikasi) — 2026-11-14
Baseline: Full Source v0.7.2 (Phase 6 final). Perubahan Phase 7 saja:
### Added
- Release: R8 + shrink, `proguard-rules.pro`, signing via `keystore.properties` (+ `.example`), `-PnoMinify`.
- Tes: `LocalifyDatabaseTest`, `ComposeComponentsTest` (androidTest), `Phase7UnitTest`; `TEST_PLAN.md`; `scripts/verify_apk.ps1`.
### Changed
- Baterai: ticker PlayerManager & FadeController berhenti/melonggar saat idle.
- Performa: debounce simpan level equalizer; `remember` pada sortir/filter Library.
- Memori/disk: artwork baru disimpan maks ~1024 px (JPEG).
- Izin notifikasi hanya diminta sekali.
- versionName 0.8.0, versionCode 10.
### Technical Notes
- Skema Room v1 tidak berubah. Tidak ada perubahan Phase 6 (widget dll.) di rilis ini. Debug/Release/tes NOT RUN.

## 0.7.2 — Phase 6 Widget Fix (BELUM divalidasi) — 2026-11-13
### Fixed
- Widget Previous/Next: kini aksi langsung ke `MusicService` yang menunggu pemulihan antrean, lalu `seekToNextMediaItem()`/`seekToPrevious()` dan memutar (sebelumnya event tombol media Media3 yang dapat diabaikan pada player kosong / aksi tak tersedia).
### Added
- Log diagnostik `LocalifyWidget` untuk aksi widget.
### Technical Notes
- Hanya Phase 6; Phase 7 belum dimulai. Versi 0.7.2 (code 9). Debug/Release/uji pemutaran NOT RUN.

## 0.7.1 — Phase 6 Enhancement (build BELUM terverifikasi) — 2026-11-13
### Added
- Widget multi-ukuran (Compact/Standard/Large) dengan perubahan ukuran dinamis dan `previewLayout`.
- Setelan "Putar otomatis saat Bluetooth tersambung" (default MATI, permanen) + receiver, gerbang anti-duplikat, izin `BLUETOOTH_CONNECT` opsional.
- `ArtworkBitmapLoader` untuk artwork notifikasi/lock screen; ikon kecil & nama kanal notifikasi; ketuk notifikasi membuka aplikasi.
- Tes `AutoPlayGateTest`, `WidgetSizeTest`; `PATCH_NOTES.md`.
### Changed
- Lompat otomatis saat lagu gagal diputar dipindah dari `PlayerManager` ke `MusicService` (hindari lompat ganda dan samakan perilaku widget/headset).
- Event tombol media widget/auto-play lewat `MediaKeys` (satu jalur ke MediaSession).
- versionName 0.7.1, versionCode 8.
### Technical Notes
- Skema Room tetap v1. Tanpa dependensi baru. Enhancement belum dikompilasi/diuji; belum FINAL.

## 0.7.0 — Phase 6 Android Integration (build BELUM terverifikasi) — 2026-11-12
### Added
- Widget layar utama (artwork, judul, artis, prev/play-pause/next, mengikuti status aktual) via RemoteViews.
- `MediaButtonReceiver` + `onPlaybackResumption`: tombol Play (Bluetooth/headset/widget) memulihkan antrean tersimpan saat service mati / setelah restart.
- Ikon launcher adaptif (+ monochrome). Tes `WidgetArtworkTest`.
### Changed
- Antrean tersimpan kini memuat shuffle & repeat; posisi disimpan tiap 15 detik saat memutar; dipulihkan saat service dibuat.
- Settings: info cara menambah widget.
- versionName 0.7.0, versionCode 7.
### Technical Notes
- Skema Room tetap v1. Tanpa dependensi/permission baru. Notifikasi/lock screen/Bluetooth/headset tetap disediakan MediaSession Media3. Phase 6 belum dikompilasi/diuji.

## 0.6.0 — Phase 5 Advanced Features (build BELUM terverifikasi) — 2026-11-12
### Added
- Lirik LRC lokal: parser, pencocokan `.lrc` saat scan, impor manual, panel lirik tersinkron di Now Playing.
- Kecepatan pemutaran, sleep timer (menit / akhir lagu), equalizer (preset + band), crossfade berbasis fade (0-12 dtk).
- Smart Shuffle, Smart Playlists, rekomendasi Home, Local Radio, statistik mendengarkan.
- Tes `LrcParserTest`, `SmartAlgorithmsTest`.
### Changed
- `AudioFileWalker` mengembalikan audio + file LRC; `ScanResult` memuat `lyricsImported`.
- `TrackActionsViewModel`/menu lagu: "Mulai radio"; halaman detail: tombol "Smart Shuffle".
- versionName 0.6.0, versionCode 6.
### Technical Notes
- Skema Room tetap v1. Crossfade = fade (bukan overlap); gapless = default ExoPlayer; ReplayGain/normalisasi TIDAK diimplementasikan. Phase 5 belum dikompilasi/diuji.

## 0.5.0 — Phase 4 Complete UI (build BELUM terverifikasi) — 2026-11-12
### Added
- Now Playing penuh (artwork animasi, seek bar interaktif, waktu, shuffle/prev/play/next/repeat, favorit, antrean) + transisi geser/fade dari mini player.
- Halaman detail Album, Artis, Playlist, Genre, Folder; tombol Putar/Acak.
- Library 6 tab dengan grid/list, sortir, filter; manajemen playlist (buat, ganti nama, hapus, tambah/hapus lagu).
- Home carousel: Favorite Albums/Artists (turunan dari lagu favorit), Genre.
- Pencarian Lagu/Artis/Album/Playlist/Genre/Folder; escape wildcard LIKE.
- Menu lagu (antrean, tambah ke playlist, buka album/artis); `CatalogRepository`, `PlaylistRepository`, `AppNavigator`.
- Tes `LibrarySortTest` (sortir, filter, escapeLike, formatDuration).
### Changed
- `TrackRow` memakai menu overflow (`TrackAction`) menggantikan tombol antrean tunggal; `MiniPlayer` dapat diketuk untuk membuka Now Playing.
- `SongRow`/`Track`/`PlaylistRow`/`UserPlaylist`/`MusicFolder` membawa data tambahan (id album/artis, dateAdded, artwork playlist, jumlah lagu).
- versionName 0.5.0, versionCode 5.
### Fixed
- Pencarian LIKE kini meng-escape `%`, `_`, `\`.
### Technical Notes
- Skema Room tetap v1 (hanya query baru). Smart Playlists dan rekomendasi Home ditunda ke Phase 5 sesuai roadmap. Phase 4 belum dikompilasi/diuji.

## 0.4.0 — Phase 3 Playback Engine (build BELUM terverifikasi) — 2026-11-12
### Added
- `MusicService` (Media3 MediaSessionService + ExoPlayer tunggal), notifikasi media/lock screen/headset via MediaSession.
- `PlayerManager` + `PlaybackController` + `PlaybackState` (satu state untuk semua UI).
- Antrean: putar dari daftar, tambah ke antrean, lompat/hapus, shuffle, repeat off/all/one; persistensi & pemulihan antrean; riwayat putar.
- Mini player dasar dan sheet Antrean; permission notifikasi/foreground service.
- Tes `PlaybackQueueTest`.
### Changed
- TrackRow punya `onClick` (putar) dan `onAddToQueue`. DAO: `getRowsByIds`, `SettingsDao.get`.
- versionName 0.4.0, versionCode 4.
### Fixed
- Build release gagal di `lintVitalAnalyzeRelease` (laporan pengguna, Gradle 9.6.0/JDK 25 + AGP 8.7.3): workaround `lint.checkReleaseBuilds=false`.
### Technical Notes
- Skema Room tetap v1. Antrean dibatasi 300 item per pemutaran (batas Binder). Phase 3 belum dikompilasi/diuji.

## 0.3.0 — Phase 2 Local Music Engine (build BELUM terverifikasi) — 2026-11-12
### Added
- Folder picker SAF + izin URI persisten; daftar folder dan "Pindai ulang" di Settings.
- Scanner rekursif (subfolder), ekstraksi metadata, ekstraksi artwork ke file, sinkronisasi DB incremental, deteksi duplikat, deteksi file hilang (`isMissing`).
- `ScanCoordinator` (scan di scope aplikasi), progres & ringkasan hasil di UI.
- Artwork pada `TrackRow` (Coil). Unit test `ScanUtilsTest`.
### Changed
- `SongRow`/`Track` membawa `artworkPath`. Teks empty state diarahkan ke Settings.
- versionName 0.3.0, versionCode 3.
### Fixed
- **Bug data-loss Phase 1:** `SongDao.upsertAll` memakai `OnConflictStrategy.REPLACE` (delete+insert) yang akan men-CASCADE-hapus favorit/playlist/riwayat saat lagu dipindai ulang. Diganti `@Upsert`; Album memakai `@Update`.
### Removed
- `SongDao.upsertAll`, `SongDao.setMissing`, `AlbumDao.upsert` (digantikan).
### Technical Notes
- Skema Room tetap v1 (tidak ada migration). Tidak ada permission baru. Phase 2 belum dikompilasi/diuji.

## 0.2.0-patch1 — 2026-11-12
### Fixed
- `Type.kt`: error kompilasi overload `TextStyle` (argumen posisi). Dilaporkan dari build nyata pengguna; setelah patch pengguna melaporkan build sukses dan Phase 1 lolos.

## 0.2.0 — Phase 1 Foundation (build BELUM terverifikasi) — 2026-11-12
### Added
- Hilt DI, `LocalifyApplication`, modul database & repository.
- Domain layer (`Track`, `UserPlaylist`, `LibraryRepository`, use case Search/CreatePlaylist/SetFavorite).
- Design system `core/design` (Color, Type, Dimens, Theme, komponen state & TrackRow).
- Entity Room baru: Artist, Album, Folder, QueueItem, Lyrics, AppSetting; DAO lengkap; projection SongRow/PlaylistRow.
- ViewModel Home/Search/Library; Library dapat membuat playlist dan toggle favorit.
- Navigasi 4 tab dengan Navigation Compose.
- Unit test `LibraryUseCasesTest` (belum dijalankan).
### Changed
- Skema Room v1 difinalkan: foreign key, indeks, `exportSchema=true`; Song kini menyimpan referensi artis/album/folder, `isMissing`, dsb.
- Struktur paket: `ui/*` -> `navigation/`, `feature/*`, `core/design/`.
- Layar placeholder diganti layar berbasis state (loading/empty/error) yang membaca database.
- versionName 0.2.0, versionCode 2.
### Fixed
- Menambahkan plugin `org.jetbrains.kotlin.plugin.compose` (wajib untuk Kotlin 2.0; scaffold V1 tidak punya).
- Mini player placeholder yang bisa mendorong konten keluar layar dihapus (Column + fillMaxSize).
- Tombol Play palsu pada mini player placeholder dihapus.
### Removed
- Layar placeholder lama dan `MiniPlayerPlaceholder`.
### Technical Notes
- Tidak ada permission INTERNET. Gradle wrapper belum ada. Tidak ada build/test yang dijalankan (sandbox tanpa Gradle/SDK/jaringan).

## 0.1.0 — Starter scaffold
### Added
- Struktur Android Kotlin/Compose awal, navigasi dasar, layar placeholder, entity/DAO/database/repository awal, dokumentasi awal.
### Technical Notes
- Scaffold, bukan pemutar musik lengkap; build tidak terverifikasi.
