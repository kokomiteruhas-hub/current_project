# TEST PLAN — Localify (Phase 7)

Kolom **Hasil** diisi saat pengujian (Lolos / Gagal + catatan). Baris bertanda — **BELUM DIUJI**.

## A. Build & tes otomatis
| ID | Perintah | Diharapkan | Hasil |
|---|---|---|---|
| A1 | `./gradlew :app:assembleDebug` | BUILD SUCCESSFUL | Lolos (0.8.0-fix1, pengguna); 0.8.1: — |
| A2 | `./gradlew :app:testDebugUnitTest` | semua unit test lolos (Parser LRC, algoritma smart, antrean, sortir, gerbang Bluetooth, ukuran widget, dll.) | — |
| A3 | `./gradlew :app:connectedDebugAndroidTest` (perangkat/emulator terhubung) | `LocalifyDatabaseTest` + `ComposeComponentsTest` lolos | — |
| A4 | `./gradlew :app:assembleRelease` | BUILD SUCCESSFUL (R8 + shrink aktif) | Lolos (0.8.0-fix1, pengguna, 2026-11-14); 0.8.1: — |
| A5 | `.\scripts\verify_apk.ps1 -Apk app\build\outputs\apk\release\app-release.apk` | tanda tangan valid, tidak debuggable, TANPA INTERNET | — |
| A6 | `./gradlew :app:assembleRelease -PnoMinify` (hanya jika A4/A7 bermasalah) | pembanding untuk diagnosis crash khusus R8 | — |

Catatan: Gradle JDK 17/21, Offline Mode mati. Tanpa `keystore.properties`, APK rilis ditandatangani kunci debug (uji saja, bukan distribusi).

## B. Regresi fungsional manual (APK debug DAN release)
| ID | Fitur | Langkah singkat | Hasil |
|---|---|---|---|
| B1 | Scanner (P2) | Settings > Tambah folder (ada subfolder) > tunggu; Pindai ulang | — |
| B2 | Metadata/artwork (P2) | Library > Songs: judul, artis, artwork tampil | — |
| B3 | File hilang (P2) | pindahkan 1 file, pindai ulang: "File tidak tersedia", playlist/favorit utuh | — |
| B4 | Putar (P3) | ketuk lagu: suara keluar, mini player muncul | — |
| B5 | Background/notifikasi/lock screen (P3) | tekan Home, kunci layar: kontrol prev/play/next bekerja | — |
| B6 | Antrean & pemulihan (P3) | tambah lagu, tutup paksa, buka: antrean pulih (jeda) | — |
| B7 | Home/Search/Library/detail (P4) | carousel, cari semua kategori, 6 tab, sortir/filter, playlist CRUD | — |
| B8 | Now Playing (P4) | seek, shuffle, repeat, favorit, antrean, animasi buka/tutup | — |
| B9 | Lirik, kecepatan, sleep timer, equalizer (P5) | `.lrc` sefolder, 1.5x, timer 5 mnt/akhir lagu, preset EQ + simpan | — |
| B10 | Crossfade, Smart Shuffle, radio, statistik (P5) | fade 6 dtk, tombol Smart Shuffle, "Mulai radio", Settings > Statistik | — |
| B11 | **Widget (P6, WAJIB)** | tambah widget; ubah ukuran (kecil/sedang/besar); play/pause, **Previous, Next**; saat app ditutup; setelah Force stop; Next cepat 3x tanpa lompat ganda | — |
| B12 | Bluetooth/headset (P6) | tombol fisik, cabut -> jeda, audio focus (telepon/app lain) | — |
| B13 | Auto-play Bluetooth (P6) | OFF (default): tidak memutar; ON: memutar sekali, tidak berulang saat koneksi flapping | 0.8.0-fix1: **Gagal** (ON tidak memutar). 0.8.1: — (uji ulang: Android 12+ dan bila ada Android 8-11; app terbuka, di latar belakang, dan setelah force stop; putus-sambung cepat; cabut saat memutar -> jeda; log `LocalifyBtAutoPlay`) |
| B14 | Data tetap (P1) | tutup app + restart perangkat: playlist, favorit, pengaturan masih ada | — |

## C. Phase 7 — performa, memori, baterai, stabilitas
| ID | Pengujian | Cara | Diharapkan | Hasil |
|---|---|---|---|---|
| C1 | Baterai idle | jeda lagu, layar mati 30 mnt; `adb shell dumpsys batterystats --reset` lalu `dumpsys batterystats com.localify.app` | tidak ada wakeup/CPU berkala (ticker & fade berhenti saat idle) | — |
| C2 | Memori | putar 30 mnt, buka Library besar; `adb shell dumpsys meminfo com.localify.app` | stabil, tidak naik terus (Android Studio Profiler: tanpa leak Activity) | — |
| C3 | Pemindaian besar | folder >= 2000 lagu | selesai tanpa ANR/crash; UI responsif saat scan | — |
| C4 | Library besar | filter/sortir 2000+ lagu | tidak patah-patah | — |
| C5 | Lifecycle | rotasi layar di Now Playing/Library; `adb shell am kill com.localify.app` saat memutar lalu buka | tidak crash; state pulih | — |
| C6 | Equalizer geser | geser slider cepat | tidak patah-patah; nilai tersimpan setelah berhenti | — |
| C7 | Artwork | scan album dengan cover besar | file di `files/artwork` <= ~1024 px; tampil normal | — |
| C8 | Release vs debug | ulangi B4-B13 pada APK release | perilaku sama; jika beda -> uji `-PnoMinify` (A6) | — |
| C9 | Izin notifikasi | instal bersih: diminta sekali; tolak: tidak diminta lagi saat dibuka ulang | — |

## D. Visualizer — Resolusi bass (uji manual di HP)
| ID | Pengujian | Cara | Diharapkan | Hasil |
|---|---|---|---|---|
| D1 | Empat mode | putar satu lagu yang bass-nya jelas; buka panel visualizer (tombol di sudut sampul atau kotak video, atau ⋮ > Visualizer di layar penuh); ganti "Resolusi bass (uji)" antara FFT 1024, 2048, 4096, dan Gabungan | semua mode tampil baik; ganti mode saat lagu diputar tidak menjeda atau mengganggu pemutaran | 2026-11-18: keempat mode terlihat bagus (diuji pemilik) |
| D2 | Detail bass | lagu dengan beberapa nada bass berdekatan; bandingkan 1024 dengan 2048, 4096, Gabungan | 1024 lebih seperti blok; 2048, 4096, dan Gabungan memisahkan batang bass lebih jelas | — |
| D3 | Keterlambatan | bandingkan awal dentuman pada 1024 dan 4096 atau Gabungan | 4096 dan Gabungan sekitar 30 ms lebih lambat pada bass; dapat dikompensasi lewat "Penyelarasan waktu" | — |
| D4 | Treble di Gabungan | bandingkan hi-hat dan vokal antara 4096 dan Gabungan | Gabungan menjaga treble secepat 1024 | — |
| D5 | Reset | pilih mode selain 1024, ketuk "Kembalikan ke FFT 1024" | kembali ke FFT 1024; tombol hilang; pilihan tersimpan setelah aplikasi ditutup dan dibuka | — |
| D6 | Berlaku bersama | ubah mode di panel Musik lalu buka panel Video | pilihan sama (satu pengaturan untuk keduanya) | — |

## E. Redesain Visualizer "Kapsul Aurora" — kriteria penerimaan (Tahap 1-6 selesai; uji manual di HP: tandai tiap baris)
Konsep: Kapsul Aurora (gradasi dua warna, pendar tanpa blur, pantulan tipis hanya di Musik); empat varian lama lewat "Klasik"; semua gaya memakai satu sistem warna. Konsep 2 (Cermin Horizon) disimpan untuk evaluasi nanti.
Syarat umum: satu renderer, `SpectrumAnalyzer`, dan jalur audio yang sama untuk semua layar; tanpa mesin kedua. Diperkecil dulu, disembunyikan bila tinggi aman < 24 dp. Zona aman memperhitungkan system bars dan display cutout. Rotasi tidak mereset pengaturan atau playback.
| # | Layar | Kriteria | Tes |
|---|---|---|---|
| E1 | Musik potret | batang di slot sampul; pantulan tak menimpa judul, seek bar, kontrol | JVM `VisualizerRedesignTest.music_*` + manual |
| E2 | Lirik (potret; di lanskap hanya saat Music mewarisi lanskap dari video, lihat bagian G) — Normal dan Karaoke | strip khusus di antara area lirik dan informasi lagu; area lirik menyusut (min 160 dp), tak pernah tertimpa: teks, baris aktif, gulir tetap normal; tak cukup ruang → strip diperkecil, lalu hilang | JVM `lyricsPortrait_*` + manual |
| E3 | Musik lanskap (pemutar biasa) | tetap didukung lewat layout Musik (E1) di lanskap: zona aman, cutout, perkecil lalu sembunyikan | JVM `music_cutoutAndSystemBars...` + manual |
| E4 | Musik ↔ Lirik | playback, posisi lirik, timestamp, dan pengaturan visualizer (satu pengaturan Musik) tetap; data lirik tidak diubah atau digandakan | manual (data lirik tak masuk layout; `lyricsLayouts_areIdentical...`) |
| E5 | Video kotak/layar penuh (Kapsul, Klasik, Gelombang) | pita hitam di luar gambar dulu; tanpa pita: dok tipis di dasar gambar, subtitle naik di atasnya, dok hilang saat HUD tampil, tak menimpa indikator volume/kecerahan di tengah; ruang < 24 dp: sembunyi; system bars dan notch dihormati | JVM `video_*`, `videoMatrix_*`, `videoLandscapeFullscreen_*` + manual (lanskap fullscreen, kotak, subtitle 1-2 baris) |
| E6 | Warna | bawaan Musik "Dari sampul" (tanpa warna layak → Cyan–Teal), Video Cyan–Teal; Palet/Manual; kontras ≥ 4,5:1 | JVM |
| E7 | Pengaturan | desain, warna, pantulan, ukuran, mode hemat tersimpan dan pulih setelah aplikasi dibuka ulang; nilai lama (Latar, varian, ukuran small/medium/large) tak hilang; Latar Adaptif/Kaca/Mati berlaku untuk Kapsul dan Klasik | JVM persistensi + manual |
| E8 | Mode hemat | AUTO mengikuti Battery Saver; preferensi manual tak tertimpa dan kembali setelah Battery Saver mati | JVM + manual |
| E9 | Kontras di atas sampul | batang terlihat di sampul putih, hitam, serupa warna batang, ramai, dan bergradasi tinggi; scrim hanya bila sampul ramai dan tak menutupi sampul; "Dari sampul" hanya di atas sampul, di luar sampul mengikuti palet | JVM `CoverContrastTest` + manual |
| E10 | Ukuran slider | 0..100 halus, nilai langsung terlihat dan tersimpan; ukuran maksimum tak menutupi judul, lirik, subtitle, kontrol, HUD; ruang kurang = diperkecil/disembunyikan tanpa mengubah preferensi | JVM `PlayerLayoutTest` + manual |
| E11 | Sedang Diputar satu layar | potret: album/lirik, visualizer luar sampul, info, seekbar, kontrol tanpa gulir halaman; lanskap Musik/Video dua kolom; font sistem besar atau layar pendek: cadangan gulir; Lirik Normal dan Karaoke, auto-follow, dan highlight utuh | JVM `PlayerLayoutTest` + manual (potret, lanskap, font besar) |
| E12 | Jendela pengaturan Visualizer | pratinjau langsung ikut berubah; pilihan membungkus (tak terpotong); Lanjutan dilipat; posisi terkunci tampil redup; lanskap dua kolom; permukaan seperti menu Lirik | manual |
| E13 | Performa mode hemat | log `VizPerf` (debug) untuk 4 kondisi: Manual-Mati, Manual-Hidup, Otomatis tanpa Battery Saver, Otomatis dengan Battery Saver; catat analisis/dtk, ms kerja, ms gambar; BELUM lengkap (hanya Manual-Mati); baterai tak diklaim | manual (`adb logcat -s VizPerf`) |

## F. Equalizer — pengujian perangkat dan loopback (PENDING; belum dilakukan)
Perangkat uji: Infinix X6815D, Android 13, MT6877 (efek NXP LVM, DTS vendor). Catatan pembacaan baca-saja `dumpsys` setelah perbaikan: session Localify kini 3 efek (Equalizer, Loudness Enhancer, Virtualizer); Dynamic Bass Boost tidak lagi dibuat.
**CATATAN: pengguna memutuskan TIDAK memakai loopback eksternal; tabel A/B di bawah dipertahankan hanya sebagai referensi, dan pengujian yang dipakai adalah checklist dengar di HP (F-manual).**
| # | Kondisi | Yang dibandingkan |
|---|---|---|
| F1 | Semua efek Localify OFF (saklar "Efek suara" mati) | acuan |
| F2 | EQ ON, semua band datar | loudness dan respons harus sama dengan F1 (toleransi dicatat); bila turun, itu akibat bundel perangkat |
| F3 | EQ ON dengan satu preset | RMS, puncak, keseimbangan bass/mid/treble, preamp yang tampil |
| F4 | EQ ON, satu band +6 dB (tiap band bergantian) | respons mengikuti band; puncak tidak lebih dari F1 |
| F5 | Bass ON saja (25%, 50%, 100%) | mid/vokal tidak turun lebih dari sekitar 1 dB; bass naik; tanpa clipping |
| F6 | EQ + Bass | puncak dan clipping; preamp bekerja |
| F7 | "Efek suara" OFF lalu ON | kembali ke F1 dan ke pengaturan semula; tanpa klik atau efek tertinggal |
Ukur: LUFS terintegrasi dan short-term, RMS, puncak sampel, respons frekuensi (sapuan atau musik), dan clipping (jumlah sampel di skala penuh). Hasil di tabel harus dari rekaman nyata, bukan dari grafik filter.
Periksa juga: pergantian lagu, seek, jeda/lanjut, background dan layar mati, speaker, headset kabel, Bluetooth, 44,1 dan 48 kHz, MP3 dan FLAC, serta snapshot `adb shell dumpsys media.audio_flinger` (efek yang aktif, flag Enabled) tiap kondisi.

### F-manual. Checklist uji dengar di HP (pengganti loopback; keputusan pengguna: tanpa loopback eksternal)
Hasil di bawah adalah penilaian pendengaran, BUKAN pengukuran loudness/clipping pada keluaran perangkat. Matikan Mono audio sistem dulu. Pakai lagu, bagian lagu, dan volume sistem yang sama; ulangi di speaker, headset kabel, dan Bluetooth bila ada.
- [ ] Saklar "Efek suara" mati lalu hidup: suara asli saat mati; kembali ke pengaturan semula saat hidup; tanpa klik atau efek tertinggal.
- [ ] EQ hidup dengan semua band datar (Reset ke datar): volume terasa sama dengan EQ mati. Bila lebih pelan, catat (bundel efek perangkat).
- [ ] Bass saja di 25%, 50%, 100%: bass lebih tebal, vokal tidak tenggelam, volume tengah/vokal tidak terasa turun, tidak ada kresek.
- [ ] Bass hidup lalu EQ tetap mati: EQ tidak ikut menyala; matikan Bass: EQ tidak berubah.
- [ ] EQ + Bass bersamaan dengan satu band dinaikkan: preamp otomatis tampil (negatif) dan tidak ada suara pecah; coba "Pertahankan keras suara" (lebih keras, awasi pecah).
- [ ] Tiap band (60, 230, 910, 3,6k, 14k) digeser -6/0/+6 dB: perubahan terdengar sesuai, nilai dB yang tampil mengikuti nilai aktual, slider tidak melompat.
- [ ] Preset: pilih beberapa, lalu tutup dan buka aplikasi: preset terakhir tampil terpilih; geser satu band: preset jadi kustom; Reset ke datar: semua 0 dB.
- [ ] Spasial, Spasial 3D, Penguat volume: jangan menyala bersamaan berlebihan; peringatan muncul bila Spasial dan Spasial 3D menyala bersamaan.
- [ ] Ganti lagu, seek, jeda/lanjut, layar mati/background: tanpa klik, tanpa efek ganda (opsional: `adb shell dumpsys media.audio_flinger` menunjukkan satu Equalizer).
- [ ] Beberapa genre (vokal, EDM berat bass, akustik) dan 44,1 vs 48 kHz, MP3 vs FLAC.

## G. Player Continuity — orientasi dan transisi (JVM lulus; uji perangkat PENDING kecuali dinyatakan lain)
Aturan: aplikasi Potret (manifest); hanya Video Fullscreen yang mengatur orientasi (Otomatis = sensor, Lanskap, Potret; awal selalu Potret). Keluar Fullscreen kembali Potret. Video lanskap -> Music (Next/Previous, auto-next, antrean) mewariskan lanskap termasuk Lirik; Music yang mewarisi lalu pindah ke video membuka Fullscreen lanskap. Kembali atau menutup Sedang Diputar melepas warisan. Menutup video tidak mewariskan. PiP tidak mengubah orientasi dan pilihan dipulihkan sesudahnya.
JVM: `OrientationPolicyTest`, `PlayerViewTransitionTest`, `PlayerLayoutTest`, `LyricsViewLayoutTest`. Logika Compose (pendingFull, penahan transisi, pemblokir sentuhan) tidak tercakup JVM; semuanya uji perangkat.

| # | Skenario | Hasil yang diharapkan |
|---|---|---|
| G1 | Putar HP di Home, Library, Settings, Antrean, Music, Lirik, Video Kotak | tetap Potret |
| G2 | Fullscreen: Otomatis, Potret, Lanskap, lalu putar HP | Otomatis ikut sensor; Potret dan Lanskap tetap sesuai pilihan |
| G3 | Keluar Fullscreen dari Potret dan dari Lanskap | kembali Potret, playback tidak terganggu |
| G4 | Fullscreen Lanskap -> Next ke Music | Music dan Lirik lanskap; Kembali: Potret dan tetap di Music |
| G5 | Fullscreen Lanskap -> auto-next atau pilih dari antrean ke Music | sama dengan G4 |
| G6 | Music mewarisi lanskap -> Next ke video | Fullscreen lanskap langsung (tanpa tampilan Music berjudul video, tanpa kilatan hitam yang kasar) |
| G7 | Fullscreen -> Kembali | Kotak Potret, warisan hilang |
| G8 | Masuk PiP dari Fullscreen Lanskap dan Otomatis, lalu kembali | tidak ada rotasi saat masuk PiP; pilihan orientasi sama seperti sebelum PiP |
| G9 | Fullscreen Lanskap -> "Tutup video" | tidak ada kedipan lanskap; layar Potret |
| G10 | Video dimulai dari Library saat Sedang Diputar tertutup | jendela mini muncul tanpa penundaan |
| G11 | Selama transisi hitam (pendingFull): sentuh layar, tekan Kembali | tidak diteruskan ke Music; tidak ada perubahan orientasi |
| G12 | Fullscreen Lanskap aktif, ganti mode gelap sistem atau paksa Activity dibuat ulang | tetap Lanskap, tanpa lompat ke Potret |
| G13 | Music <-> Video berulang cepat, Next/Previous cepat | tanpa kedip, orientasi akhir sesuai aturan |
| G14 | Tutup Sedang Diputar (geser turun atau buka Equalizer) saat Music mewarisi lanskap | kembali Potret |
Keterbatasan Android: pada layar besar dan perangkat lipat (Android 16 mengabaikan batas orientasi pada layar >= 600 dp), aplikasi bisa ikut berputar di semua halaman; ini dibatasi sistem, bukan aturan aplikasi, dan belum diuji.

## H. Decoder, seek, dan berkas (cabang `mx-player-adaptation`)
Yang terverifikasi di HP (Infinix X6815D, Android 13) tertulis; lainnya PENDING. Indikator dekoder yang andal: `adb logcat | grep "Created component"` (baris `D/MediaCodec CreateByComponentName` tidak selalu muncul).
| # | Skenario | Hasil |
|---|---|---|
| H1 | HEVC: HW ke SW ke HW lewat menu ⋮ | Lolos (log: `c2.mtk.hevc.decoder` ke `c2.android.hevc.decoder` ke `c2.mtk.hevc.decoder`, tanpa crash); header menampilkan "SW (dipilih)" saat SW |
| H2 | Switch decoder lalu seek, A-B, putar/jeda, subtitle, trek audio, rotasi | Seek dan A-B pada HEVC lolos (pengguna); subtitle, trek audio, rotasi: PENDING |
| H3 | H.264 dan 1080p/4K: performa SW, frame drop | PENDING |
| H4 | fMP4 dengan mfra (Ai Scream): seek, akhir video, durasi | Lolos (durasi 4:48, akhir normal) |
| H5 | fMP4 tanpa mfra dan sidx (salinan terpotong): bilah redup, pesan, A-B tidak bisa diatur | Lolos (pengguna) |
| H6 | fMP4 + A-B, subtitle, trek audio, PiP | PENDING |
| H7 | Delay seek lagu dan video (suara langsung setelah lompat), kecepatan 2x mulus | Lolos (pengguna); kecepatan 3x-4x pada perangkat lambat: PENDING |
| H8 | Sampah: hapus lagu dan video, tampil di Sampah, pulihkan | Lolos (pengguna) |
| H9 | Ganti nama lagu dan video lewat dialog sistem; favorit/playlist/bookmark menempel | Lolos (pengguna) |
| H10 | Ganti nama langsung (Akses semua berkas aktif) | PENDING (izin belum pernah aktif di HP) |
| H11 | Subtitle kedua: dua subtitle tampil bersamaan | Lolos (pengguna) |
| H12 | Subtitle kedua ikut berpindah saat video diganti namanya | PENDING |
