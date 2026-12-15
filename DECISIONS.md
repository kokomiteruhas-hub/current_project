# DECISIONS — Register keputusan Localify

Sumber kebenaran tunggal untuk **keputusan pengguna** (bukan rekomendasi). Dibuat 2026-11-14; **dikoreksi 2026-11-14 22:44** (dokumentasi saja; source v0.8.1 tidak berubah).
Prinsip: hanya yang dinyatakan pengguna yang berstatus keputusan. Revisi dicatat, bukan menimpa. **[U]** = belum terverifikasi.

## Catatan koreksi pencatatan
Versi pertama dokumen ini (22:41) keliru menyatakan bahwa nilai D-R3, D-R5, D-R6–D-R11, D-R13, D-R14 tidak dinyatakan pengguna dan memberi label "kolektif"/"tertunda". **Pengguna mengoreksi (22:44): semua pilihan itu sudah dinyatakan eksplisit di percakapan sebelumnya.** Register di bawah mengikuti daftar koreksi pengguna; label "kolektif" dan "D-R1 tertunda" dihapus. Tidak ada keputusan yang diubah oleh pencatatan ini.

## 1. Keputusan sebelumnya (tidak diubah)
| Kode | Keputusan | Rujukan |
|---|---|---|
| Urutan | Phase 8 → 9.0 (Universal Scanner) → 9 (Video) → 10 | MASTER_SPEC |
| D1–D6 scanner | 9.0 setelah Phase 8; blacklist kosong + preset opsional; media dikecualikan tetap di playlist; `.nomedia` dihormati; `.lrc` otomatis dipertahankan; `1.json` dari pengguna (**dikonfirmasi 2026-11-15, §2F-5**) | SCANNER_DESIGN §10 |
| Lirik (3 butir + 8 ketentuan) | Kolom aditif, LRC diperluas, editor di Phase 8; origin FILE/MANUAL_IMPORT/AI_GENERATED/USER_EDITED; USER_EDITED terlindungi; dst. | LYRICS_AUDIT §4, PHASE8 §1 |
| D-P8-1..6 | A (impor SAF, tanpa INTERNET); Spike 8.0 (ID/EN/JP/KR, cabang terpisah, lagu & perangkat pengguna — **diamandemen terbatas oleh K1/K2, §2F-1**); tier base+small; WorkManager+native bersyarat; lirik lama→FILE; `1.json` asli wajib (**dikonfirmasi pengguna 2026-11-15, §2F-5**) | PHASE8 §13 |

## 2. Keputusan D-R1..D-R15 — DISETUJUI pengguna (dicatat/dikoreksi 2026-11-14)
| Kode | Pilihan | Status | Catatan |
|---|---|---|---|
| **D-R1** Distribusi | **B — Sideload APK** | DISETUJUI | Tidak lewat Play Store: kebijakan izin media Play (S-2), AAB, dan formulir Play Console tidak berlaku. Kriteria "Release APK" tetap. Syarat 16 KB di D-P8-4 **tidak diubah** (lihat P-4). Catatan teknis (bukan keputusan): update sideload berkelanjutan butuh **kunci tanda tangan yang konsisten**; tanpa `keystore.properties`, APK rilis memakai kunci debug (HANDOVER §13) — lihat R-1 |
| **D-R2** Perangkat | Infinix X6815D, Android 13 (API 33), RAM fisik 8 GB, microSD 128 GB, satu perangkat uji, penggunaan pribadi, **minSdk 26** | DISETUJUI | Implikasi di §3. SoC/ABI/RAM virtual **[U]** (P-3) |
| **D-R3** Antrean | **A+** — antrean homogen; antrean musik terakhir disimpan terpisah; BT Auto-Play hanya memutar antrean musik | DISETUJUI | — |
| **D-R4** Cakupan video | **B** — menggantikan A: Library Video terpisah + pencarian internal + **Search global menyertakan video**. Home/Statistik/Playlist/Widget/Smart Shuffle/Radio untuk video tetap di luar iterasi awal | DISETUJUI (revisi A→B) | Search wajib mengecualikan `isExcluded` (Folder Rules) dan `isHidden` (Vault). UX ketuk video saat musik diputar: terbuka (P-5) |
| **D-R5** Subtitle | **A** — render subtitle sendiri di Compose | DISETUJUI **SEMENTARA** | Menunggu validasi Spike 9.2 (belum dilakukan); dapat ditinjau ulang ke `media3-ui` |
| **D-R6** allowBackup | **A** — `allowBackup="false"` sementara; tinjau ulang setelah Backup 10.6 | DISETUJUI | Perubahan manifest = patch terpisah yang butuh persetujuan implementasi; belum dieksekusi |
| **D-R7** Visualizer | **A** — `AudioProcessor`/`TeeAudioProcessor`, tanpa `RECORD_AUDIO` | DISETUJUI | Dikerjakan setelah Smart Volume (satu perubahan builder ExoPlayer pada satu waktu) |
| **D-R8** Smart Volume | **A** — hanya ReplayGain bertag; default hanya meredam; status "tidak ada tag" ditampilkan | DISETUJUI | Analisis loudness sendiri tidak dikerjakan |
| **D-R9** Tag Editor | **D** — bertahap: (a) override di database dulu; (b) tulis ke file bersyarat (lisensi pustaka, izin tulis, konfirmasi) | DISETUJUI | Format file untuk 10.7b ditetapkan saat 10.7b dirancang (detail rancangan) |
| **D-R10** Vault | **A** — hide-only (tidak mengenkripsi), PIN wajib, biometrik opsional; flag `isHidden` terpisah dari `isExcluded`; daftar tersembunyi dikecualikan dari backup default | DISETUJUI | Detail rancangan 10.5: sembunyikan judul di notifikasi, `FLAG_SECURE`, jalur lupa-PIN, dukungan biometrik perangkat [U] |
| **D-R11** Wallpaper | **A** — satu salinan ter-resize di penyimpanan privat, pengaturan non-destruktif; wallpaper tidak ikut backup secara default | DISETUJUI | — |
| **D-R12** Backup | **A + model AI ikut Backup Localify** *[bagian "model AI ikut Backup" DIAMANDEMEN 2026-11-15 — model AI TIDAK masuk Backup Localify; lihat §2G]* — playlist, favorit, riwayat, statistik, lirik+timing, subtitle, bookmark video, setelan, Folder Rules, tema JSON; tanpa enkripsi (peringatan di UI); kunci kanonik; SAF; merge default + ganti dengan konfirmasi; Vault & wallpaper dikecualikan default | DISETUJUI (+ tambahan) | **Bentuk penyimpanan model AI dalam Backup belum ditentukan** (P-6) *[semula; dimootkan oleh §2G (2026-11-15): model AI tidak masuk Backup; bagian D-R12 lain tidak berubah]* |
| **D-R13** Bahasa/aksesibilitas | **A** — UI Indonesia; string baru di `strings.xml`; baseline aksesibilitas | DISETUJUI | — |
| **D-R14** Terjemahan | **A** — di luar lingkup awal | DISETUJUI | — |
| **D-R15.1** (P8-1) | `lyrics_jobs` → `ai_jobs` generik | DISETUJUI | Masuk desain Phase 8 |
| **D-R15.2** (P8-3) | Baris "Restore" pada aturan penimpaan §6.3 | DISETUJUI | Masuk desain Phase 8 |
| **D-R15.3** (P8-5) | Model AI di luar auto-backup (`noBackupFilesDir`) | DISETUJUI | Masuk desain Phase 8 |

Semua persetujuan di atas adalah persetujuan **keputusan desain/arah**; tidak satu pun berarti izin memulai Spike 8.0 atau implementasi.

## 2A. Keputusan desain baru — DISETUJUI pengguna (2026-11-14 23:30)
| Kode | Keputusan | Status | Catatan |
|---|---|---|---|
| **D-R16** Penyimpanan Theme Studio (10.1) | **DataStore.** Tidak membutuhkan tabel atau migrasi Room khusus untuk penyimpanan tema | DISETUJUI | Selaras `MASTER_SPEC` (DataStore untuk preferensi) dan D-R12 ("tema JSON" ikut Backup). Wallpaper tetap D-R11 (satu salinan ter-resize) |
| **D-R17** Progres putar video | **Kolom `lastPositionMs` pada tabel `videos`.** Tidak membuat tabel `video_progress` | DISETUJUI | Kolom sudah ada di rancangan `videos` (`SCANNER_DESIGN.md` §7, migrasi v4). Daftar kolom `videos` final ditetapkan saat 9.1 dirancang |

Penomoran Room yang **ditetapkan**: v1 baseline v0.8.1, v2 Phase 8, v3 Phase 9.0, v4 Library Video. Usulan v5–v8 dari audit 2026-11-14 **BELUM disetujui** dan hanya proyeksi (lihat P-11). Persetujuan D-R16/D-R17 adalah keputusan desain, bukan izin implementasi.

## 2B. Keputusan desain baru dari audit P-11 — DISETUJUI pengguna (2026-11-14 23:50)
ID dilanjutkan setelah D-R17 (D-R1–D-R17 tidak diubah dan tidak dipakai ulang).
| Kode | Keputusan | Status | Catatan |
|---|---|---|---|
| **D-R18** Data pengguna: Vault & Tag Editor | **A — data pengguna disimpan dalam tabel terpisah**, bukan kolom yang dapat tertimpa scanner. Data Vault (status tersembunyi) dan override Tag Editor terpisah dari data scanner dan memakai **identitas media kanonik** | DISETUJUI | Memperjelas penyimpanan untuk D-R9 (a) dan D-R10 (arti/semantik keduanya tidak berubah). Status tersembunyi **bukan** kolom `isHidden` pada `songs`/`videos`. Nama tabel, kolom, dan nomor migrasi: rancangan teknis lanjutan (belum ada dasar) |
| **D-R19** Override tag dalam Backup | **A — seluruh override metadata Tag Editor ikut Localify Backup** (dan Restore) | DISETUJUI | Menambah isi Backup di luar daftar D-R12 tanpa mengubah teks D-R12. Restore **tidak boleh menimpa lirik `USER_EDITED` tanpa persetujuan eksplisit** (aturan §6.3 PHASE8, D-R15.2) |
| **D-R20** Pending Restore | **A — item Backup yang medianya belum ditemukan tetap disimpan sebagai pending dan tidak dibuang** | DISETUJUI (perilaku) | **Bentuk penyimpanan teknis belum ditetapkan (P-12).** Syarat: tidak boleh memerlukan FK ke media yang belum tersedia |
| **D-R21** Preferensi subtitle | **A — preferensi subtitle dan offset per video disimpan terpisah dari data subtitle** | DISETUJUI | Data subtitle (isi/cue; ikut Backup, D-R12) dan preferensi pemutaran (pilihan, offset; gaya global di DataStore) adalah dua hal berbeda. Tempat penyimpanan preferensi per video: rancangan lanjutan (P-14) |
| **D-R22** Antrean video | **A — antrean video tidak dipulihkan setelah aplikasi ditutup.** Antrean musik tetap mengikuti D-R3 (A+) | DISETUJUI | Tidak ada tabel/penyimpanan antrean video. Posisi putar per video tetap `videos.lastPositionMs` (D-R17) |

**Aturan perlindungan data pengguna (turunan D-R17/D-R18/D-R19; dicatat di `SCANNER_DESIGN.md` §7.1):** scanner tidak boleh menimpa data pengguna saat scan atau rescan — status tersembunyi, override tag, dan `videos.lastPositionMs`. Risiko `@Upsert`: lihat R-2.

Penomoran Room tidak berubah: hanya v1–v4 ditetapkan. Tabel pengguna baru dan nomor migrasi v5+ tetap **proyeksi, belum ditetapkan** (P-11). Persetujuan D-R18–D-R22 adalah keputusan desain, bukan izin implementasi.

## 2C. Keputusan desain baru dari audit P-12/P-13/P-14 — DISETUJUI pengguna (2026-11-14, setelah entri 23:50)
ID dilanjutkan setelah D-R22 (D-R1–D-R22 tidak diubah dan tidak dipakai ulang; register diperiksa: sebelumnya tidak ada D-R23 atau lebih). Semua baris di bawah adalah **keputusan desain**, bukan izin implementasi. Nama tabel, nama kolom, struktur schema, dan nomor migrasi **tidak ditetapkan** di sini (rancangan teknis lanjutan).
| Kode | Keputusan | Status | Catatan |
|---|---|---|---|
| **D-R23** Identitas media: strategi pencocokan (P-13) | **Fallback F4 tanpa hash isi pada tahap awal**, berurutan: (1) `canonicalKey` cocok persis; (2) URI cocok persis; (3) bukti pendukung: ukuran, `lastModified`, durasi, metadata asli. **`canonicalKey` mengidentifikasi LOKASI, bukan menjamin isi file sama**; kecocokan key tidak boleh dianggap bukti mutlak konten identik | DISETUJUI (desain) | Melengkapi D-R18 (identitas kanonik). Tidak boleh ada klaim bahwa relink otomatis aman hanya karena `canonicalKey` cocok. Hash isi: bukan bagian tahap awal. Penanganan provider tanpa kunci kanonik (`canonicalKey` NULL) mengikuti rantai F4 di atas |
| **D-R24** Konfirmasi relink (P-13) | **Kandidat relink dengan bukti moderat atau ambigu wajib meminta konfirmasi pengguna** | DISETUJUI (desain) | Belum ditetapkan (rancangan lanjutan): batas bukti "kuat" vs "moderat", dan apakah/kapan ada relink otomatis. Selama belum ditetapkan, tidak ada klaim bahwa relink otomatis aman |
| **D-R25** Vault: kandidat dipindah (P-13) | **Kandidat media Vault yang diduga dipindah disembunyikan sementara dari pustaka normal sampai dikonfirmasi.** Sediakan tampilan verifikasi/relink | DISETUJUI (desain) | Turunan D-R10 (hide-only; tidak mengubahnya) dan D-R18. Hanya berlaku bila dugaan terdeteksi — risiko sisa: R-3. Perlakuan pada Search (D-R4 mengecualikan media tersembunyi) dipastikan saat desain teknis |
| **D-R26** Pending ikut Backup (P-12) | **Pending Restore ikut disertakan dalam Backup berikutnya** | DISETUJUI (desain) | Menambah isi Backup di luar daftar D-R12 tanpa mengubah teks D-R12 (pola yang sama dengan D-R19). Interaksi dengan "Vault dikecualikan dari backup default" (D-R10/D-R12): **terbuka, P-15** |
| **D-R27** Pengelolaan pending (P-12) | **Sediakan layar pengelolaan pending: lihat status, coba ulang, dan buang secara eksplisit.** Pending **tidak boleh dihapus otomatis** akibat scan, Restore, atau aplikasi ditutup; penghapusan **hanya** melalui tindakan pengguna | DISETUJUI (desain) | Menegaskan D-R20 ("tidak dibuang"). Bentuk penyimpanan teknis tetap rancangan lanjutan; syarat D-R20 (tanpa FK ke media yang belum tersedia) tetap berlaku |
| **D-R28** Retry pending (P-12) | **Retry dilakukan setelah scan/rescan, penambahan folder, atau tindakan manual** | DISETUJUI (desain) | Sesuai rancangan sebelumnya. Aturan Restore tidak berubah: lirik `USER_EDITED` tidak ditimpa tanpa persetujuan eksplisit (D-R19, D-R15.2) |
| **D-R29** Identitas data pengguna (P-12/P-14) | **Bookmark video, subtitle AI/hasil edit, preferensi subtitle per video, override metadata, dan data Vault mengacu pada identitas media, bukan FK ke `songs.id` atau `videos.id`.** Referensi internal ke subtitle boleh memakai ID subtitle aplikasi, tetapi hubungan subtitle dengan video **harus dapat dipulihkan tanpa FK ke baris video** | DISETUJUI (desain) | Memperluas D-R18 ke bookmark, subtitle, dan preferensi. `lastPositionMs` tetap kolom `videos` (D-R17, tidak diubah) — celah saat video dipindah: P-16. Berdampak pada rancangan `subtitles` (9.4) dan `video_bookmarks` (10.2) |
| **D-R30** Subtitle: gaya dan isi (P-14) | **Gaya subtitle global disimpan di DataStore.** **Isi subtitle disimpan terpisah** | DISETUJUI (desain) | Gaya global selaras D-R16 (DataStore); isi subtitle = data subtitle (D-R21; ikut Backup, D-R12) |
| **D-R31** Preferensi subtitle per video (P-14) | **Preferensi subtitle per video dan offset disimpan di Room berdasarkan identitas media.** **Ikut Backup dan Restore** | DISETUJUI (desain) | Menetapkan tempat penyimpanan yang dibiarkan terbuka oleh D-R21 (semantik D-R21 tidak berubah). Nama tabel/kolom/nomor migrasi: tidak ditetapkan. Penyimpanan data Backup/Restore ini juga dapat menjadi pending (D-R26–D-R28) bila videonya belum ditemukan |
| **D-R32** Offset saat durasi video berubah jauh (P-14) | **Offset dipertahankan dan peringatan ditampilkan. Tidak di-reset otomatis.** Pengguna dapat mempertahankan, mengubah, atau menghapus offset | DISETUJUI (desain) | Belum ditetapkan (rancangan lanjutan): ambang "berubah jauh" dan acuan durasi pembanding (tidak ada struktur penyimpanan yang ditetapkan untuk itu) |

**Status P-12, P-13, P-14: SELESAI pada tingkat keputusan desain** (bukan implementasi). Detail teknis yang tersisa dicatat di §5 (P-15, P-16, dan "Detail rancangan teknis lanjutan"). Aturan perlindungan data pengguna dari scanner (`SCANNER_DESIGN.md` §7.1, risiko `@Upsert` R-2) **tetap berlaku**. Penomoran Room tidak berubah: hanya v1–v4 ditetapkan; tabel pengguna baru dan nomor v5+ tetap **proyeksi, belum ditetapkan** (P-11).

## 2D. Keputusan desain baru dari penyelesaian K-R dan K-S — DISETUJUI pengguna (2026-11-14, setelah C5)
ID dilanjutkan setelah D-R32 (register diperiksa: tidak ada D-R33 atau lebih sebelumnya; D-R1–D-R32 tidak diubah dan tidak dipakai ulang). Keputusan desain, bukan izin implementasi. Nama tabel, kolom, struktur schema, dan nomor migrasi **tidak ditetapkan**.
| Kode | Keputusan | Status | Catatan |
|---|---|---|---|
| **D-R33** Pending Vault dan Backup (K-R, P-15) | **Pending Vault mengikuti aturan Backup Vault: dikecualikan dari Backup default.** Pending non-Vault tetap mengikuti aturan Backup yang berlaku (D-R26). **Metadata Vault tidak boleh ikut secara tidak sengaja melalui mekanisme Pending Restore.** Bila pengguna **secara eksplisit** memasukkan Vault dalam Backup, ikuti pilihan dan aturan Vault yang sudah berlaku | DISETUJUI (desain) | Selaras D-R10 dan D-R12 (Vault dikecualikan default) serta D-R26. Tidak bertentangan dengan D-R27/D-R20: "dikecualikan dari Backup" bukan "dibuang"; pending Vault tetap tersimpan di aplikasi dan tidak dihapus otomatis. Teks "terbuka, P-15" pada catatan D-R26 adalah teks historis (D-R26 tidak diubah); status terkini = D-R33 |
| **D-R34** Posisi video saat relink (K-S, P-16 sebagian) | **Saat relink media berhasil dikonfirmasi, `videos.lastPositionMs` dipindahkan dari identitas/baris media lama ke media baru.** Tidak dipindahkan berdasarkan kandidat ambigu atau relink yang belum dikonfirmasi. Proses **tidak boleh menimpa posisi baru yang sudah lebih mutakhir**. Bila sumber dan tujuan sama-sama punya posisi, **tidak dipilih sembarangan** | DISETUJUI (desain) | Selaras D-R17 (tetap kolom `videos`; tidak diubah), D-R23/D-R24 (konfirmasi untuk bukti moderat/ambigu) dan D-R29. Aturan konflik saat kedua sisi punya posisi: **detail teknis lanjutan, belum cukup dasar** (P-16). Teks "celah/P-16" pada catatan D-R29 adalah teks historis; status terkini = D-R34 |

**Status K-R dan K-S: SELESAI pada tingkat keputusan desain.** P-15 selesai. P-16 **sebagian** selesai (posisi video diputuskan; lirik terikat `songs.id`/R-4 dan aturan konflik posisi masih terbuka). Detail yang tersisa: P-16 dan P-17 di §5.

## 2E. Keputusan Pra-Spike K1–K6 — dicatat 2026-11-15 (dibawa pengguna dari percakapan eksternal)
Sumber: instruksi pengguna 2026-11-15 yang menyatakan K1–K6 sebagai keputusan terbaru (diambil dalam percakapan ChatGPT, bukan di percakapan ini; isi dicatat sesuai pernyataan pengguna tanpa tambahan). Label K1–K6 mengikuti penomoran pengguna dan menjawab blocker K1–K6 pada audit pra-Spike; **tidak sama** dengan label konflik historis K-A..K-U di §4. **Pencatatan ini bukan izin memulai Spike 8.0, menambah dependensi, mengunduh model, atau coding.** Potensi pertentangan dicatat di §4 (K-V..K-Z); penyelesaiannya oleh pengguna dicatat di §2F.

| Kode | Keputusan (sesuai pernyataan pengguna) | Catatan pencatatan |
|---|---|---|
| **K1** Dataset pengujian | (a) Dataset lagu pribadi **ditunda** sampai aplikasi siap diuji secara fungsional. (b) **Jepang dan Korea** menjadi prioritas pengujian akhir menggunakan lagu pilihan pengguna. (c) **Inggris dan Indonesia** diterima apa adanya, tanpa benchmark akurasi khusus dari dataset pribadi. (d) **Spike 8.0 tetap melakukan benchmark teknis** engine dan model. | **Diselesaikan 2026-11-15:** amandemen terbatas terhadap D-P8-2 (§2F-1; K-V). Waktu/rincian "pengujian akhir" belum didefinisikan (P-19; **protokol disetujui di §2H-D (A8)**; definisi konkret "aplikasi siap diuji" masih terbuka). |
| **K2** Benchmark teknis | Periksa: offline, kompatibilitas, pemuatan model, pemrosesan audio, stabilitas, RAM puncak, waktu pemrosesan, RTF, verifikasi dukungan bahasa. Klasifikasi hasil: **LULUS, LULUS BERSYARAT, GAGAL**. **Batas RAM dan kecepatan tidak ditetapkan secara spekulatif**; ditentukan berdasarkan hasil pengukuran. | **Diselesaikan 2026-11-15:** daftar metrik teknis ini menjadi fokus benchmark Spike (§2F-1). Kriteria operasional tiap kelas dan audio uji: **disetujui** di §2H-D (A1–A9); batas angka RAM/RTF sengaja menunggu data (A7). |
| **K3** Perangkat uji | Infinix ZERO 5G 2023, model X6815D; Android 13/API 33; MediaTek Dimensity 920 (MT6877V/TZA); CPU 8-core: 2× Cortex-A78 + 6× Cortex-A55; GPU Mali-G68 MC4; ABI utama `arm64-v8a`, tambahan `armeabi-v7a`, `armeabi`; RAM terdeteksi 7.566 MiB; RAM bebas saat pengukuran 1.711 MiB. | RAM bebas 1.711 MiB = **kondisi sesaat**, bukan batas kapasitas perangkat. Melengkapi D-R2 (tidak mengubahnya). Menjawab sebagian P-3; RAM virtual tidak disebut (tetap belum diketahui). Nilai ini laporan pengguna, belum diverifikasi di sandbox. |
| **K4** Kompatibilitas 16 KB | Native library harus kompatibel dengan 16 KB memory page. Gunakan toolchain NDK yang mendukung. Periksa ELF alignment dan APK secara **statis**. **Uji runtime 16 KB terpisah** menggunakan emulator/perangkat yang mendukung. Hasil pemeriksaan statis **tidak disamakan** dengan bukti runtime. | Menjawab sebagian P-4 (metode = statis + runtime terpisah). Perangkat/emulator runtime konkret belum ditentukan; perangkat K3 (Android 13) tidak dapat menguji runtime 16 KB (P-20). |
| **K5** Engine native dan antrean AI | whisper.cpp = kandidat utama Spike 8.0; sherpa-onnx = pembanding/alternatif. Keduanya **tidak dimasukkan ke produksi** sebelum hasil Spike dibandingkan. Target native utama `arm64-v8a`. Gunakan NDK/CMake sesuai kebutuhan engine. WorkManager = mekanisme eksekusi antrean AI generik `ai_jobs`. Pekerjaan panjang memakai mekanisme foreground Android yang sesuai. Catat ukuran APK, penggunaan RAM, dan stabilitas. | Sejalan dengan D-P8-4 dan D-R15.1. **Bukan** persetujuan menambah dependensi/konfigurasi (ditegaskan di §2F-4; K-X, P-22). |
| **K6** Sumber dan integritas model | Impor model melalui SAF. Tanpa unduhan otomatis atau INTERNET. Sumber resmi dan lisensi wajib jelas. Catat versi, ukuran, format, dan SHA-256 setiap model. Verifikasi SHA-256 setelah impor. Model disimpan di `noBackupFilesDir` **atau** mekanisme pengecualian Android Auto Backup. Menghapus model tidak menghapus lirik yang sudah tersimpan. | Sejalan dengan D-P8-1 dan D-R15.3; **diselaraskan 2026-11-15 (§2F-2; K-Y)**. Sumber/daftar hash acuan belum ditetapkan (P-21). **[P-21 2026-11-15, §2J: kandidat disetujui; verifikasi byte/SHA-256/lisensi artefak/sumber unduhan dilakukan saat Spike diizinkan mulai.]** |

## 2F. Penyelesaian konflik 1–5 — DISETUJUI pengguna (2026-11-15)
Pengguna menyetujui seluruh penyelarasan konflik 1–5 (K-V, K-Y, K-Z, K-X, dan konfirmasi schema v1). Ini revisi **dokumentasi** saja: **bukan** izin memulai Spike 8.0, menambah dependency/konfigurasi, mengunduh model, mengubah/meregenerasi schema, atau migrasi database.

**2F-1. K1/K2 = amendemen TERBATAS terhadap D-P8-2 (bukan pembatalan Spike 8.0)**
- Spike 8.0 tetap **tahap pertama Phase 8** (cabang terpisah; pengguna menjalankan pengujian di perangkatnya; tidak ada klaim dukungan/kualitas bahasa sebelum benar-benar diuji; hasil di `PHASE8_SPIKE_REPORT.md`) — bagian D-P8-2 yang tidak bertentangan **dipertahankan**.
- Dataset lagu pribadi **tidak diwajibkan** untuk benchmark Spike.
- Spike tetap **wajib menguji pipeline audio** memakai audio uji yang tersedia/layak, tanpa mewajibkan dataset pribadi.
- Benchmark Spike berfokus pada: pemuatan model, pemrosesan audio, kompatibilitas, stabilitas, RAM, waktu pemrosesan, RTF, dan verifikasi dukungan bahasa (klasifikasi LULUS / LULUS BERSYARAT / GAGAL; batas dari hasil ukur — K2).
- **Pengujian akhir** dengan lagu pilihan pengguna dilakukan **setelah aplikasi siap diuji secara fungsional**; **Jepang dan Korea** = prioritas pengujian akhir; **Inggris dan Indonesia** diterima apa adanya tanpa benchmark akurasi khusus dari dataset pribadi.
- Teks asli D-P8-2 (PHASE8 §13), baris §11 "8.0 Spike" dan tabel §6 ROADMAP_AUDIT **tidak dihapus**; masing-masing diberi penanda amendemen. Bagian yang diamandemen: syarat "lagu uji nyata dari pengguna / ≥10 lagu / empat bahasa dievaluasi terpisah" untuk **benchmark Spike** (butir kualitas transkripsi, ketepatan aksara, timestamp pada lagu pengguna tidak lagi menjadi syarat Spike).
- **P-19 — DISETUJUI 2026-11-15 (§2H-D); sisa yang belum ditetapkan (tidak diasumsikan):** ambang RAM/RTF; definisi "aplikasi siap diuji"; lisensi primer CSD. **Rincian awal yang kini diputuskan:** audio uji apa yang dipakai Spike dan sumber/lisensinya; apakah definisi unit timestamp JP/KR dalam D-P8-2 tetap dilaporkan di Spike atau dipindah ke pengujian akhir; rincian dan waktu pengujian akhir.

**2F-2. K6 diselaraskan dengan D-R15.3**
- Pilihan utama penyimpanan model: **`noBackupFilesDir`** (D-R15.3 tidak berubah).
- Alternatif: lokasi lain **hanya jika** model dikecualikan **secara eksplisit** dari Android Auto Backup dengan mekanisme pengecualian yang benar. (Catatan faktual: manifest saat ini `allowBackup="true"` tanpa aturan `fullBackupContent`/`dataExtractionRules`; tidak diubah di sini.)
- Model AI tidak boleh ikut dicadangkan oleh Android Auto Backup. Lirik dan metadata tersimpan tetap mengikuti kebijakan backup yang sudah disetujui. Menghapus model **tidak** menghapus lirik tersimpan.
- **[Semula terbuka; DISELESAIKAN 2026-11-15 di §2G (K-AA/P-24).] Catatan semula (K-AA/P-24):** kalimat "Model AI tidak boleh ikut dicadangkan" ditafsirkan terbatas pada **Android Auto Backup** (konteks D-R15.3 dan K-B). D-R12 menyatakan **model AI ikut Backup Localify buatan pengguna** (bentuk belum ditentukan, P-6); teks D-R12 tidak diubah. Apakah pembatasan ini juga berlaku untuk Backup Localify memerlukan keputusan pengguna.

**2F-3. Dokumentasi lama dan README**
- `README.md`: instruksi membuat Gradle Wrapper 8.9 dihapus (koreksi: baseline memakai wrapper 9.6.0; 8.9 belum disetujui). Isi README lain (mis. baris Status v0.8.0) tidak diubah.
- `MASTER_SPEC.md`, `HANDOVER.md`, `TEST_PLAN.md` **tidak diganti** dan tidak disalin dari versi mana pun. Perbedaan versi cabang vs C6 dicatat sebagai **pekerjaan audit dokumentasi terpisah** (P-23).
- `LYRICS_AUDIT.md` **tidak dibuat** (belum ada sumber yang memadai); rujukan ke file itu tetap tercatat sebagai rujukan yatim.

**2F-4. Batas K5 dan dependensi**
- Persetujuan K5 adalah persetujuan **desain dan kandidat teknis**, **bukan** izin menambahkan dependency atau mengubah konfigurasi.
- **Belum boleh ditambahkan:** WorkManager, NDK, CMake, `abiFilters`, native library, dan dependency lain. Semuanya menunggu **instruksi implementasi eksplisit** pengguna.
- whisper.cpp = kandidat utama Spike; sherpa-onnx = kandidat pembanding; **bukan** keputusan integrasi produksi.

**2F-5. Schema Room v1**
- Pengguna **mengonfirmasi** `app/schemas/com.localify.app.data.local.LocalifyDatabase/1.json` sebagai schema Room versi 1 untuk acuan migrasi berikutnya. Syarat D-P8-6 (`1.json` asli tersedia) **terpenuhi**; status "menunggu" pada P-10 untuk berkas ini dihapus.
- Berkas **tidak dibuat ulang, diubah, atau diregenerasi**. Status Git (belum di-commit) dan pemeriksaan integritas dilaporkan terpisah di `C6_DOCS_INTEGRATION_REPORT.md`. **Tidak ada izin migrasi database.**

**Status konflik 1–5**
| # | Konflik | Status |
|---|---|---|
| 1 | K-V: K1/K2 vs D-P8-2 | **Selesai** (amendemen terbatas, §2F-1); detail audio uji = P-19 |
| 2 | K-Y: K6 vs D-R15.3 | **Selesai** (§2F-2); K-AA/P-24 (D-R12) kemudian **selesai** (§2G) |
| 3 | K-Z: versi dokumen, README, LYRICS_AUDIT | **README selesai; sisanya dicatat sebagai audit dokumentasi terpisah** (§2F-3, P-23) |
| 4 | K-X: batas K5 | **Selesai** (ditegaskan, §2F-4) |
| 5 | Schema v1 | **Selesai** (§2F-5) |

## 2G. Keputusan K-AA / P-24 — DISETUJUI pengguna (2026-11-15, setelah revisi §2F)
Menyelesaikan konflik K-AA (cakupan "model AI tidak boleh ikut dicadangkan" terhadap D-R12) dan P-24; memootkan P-6. Hanya dokumentasi; **bukan** izin memulai Spike 8.0, menambah dependency/konfigurasi, mengunduh model, atau migrasi.
1. Model AI **tidak boleh** masuk **Android Auto Backup**.
2. Model AI **juga tidak boleh** masuk **Backup Localify buatan pengguna**.
3. **Lirik, timestamp, dan metadata** tetap dicadangkan sesuai kebijakan backup Localify yang telah disetujui (D-R12 untuk lirik+timing, D-R19, D-R26–D-R28, D-R33 tidak diubah).
4. **Restore Backup Localify tidak wajib memulihkan model AI.** Pengguna dapat mengimpornya kembali melalui SAF (D-P8-1).
5. **Menghapus model AI tidak boleh menghapus lirik atau timestamp** tersimpan (selaras D-R15.3, K6).

**Dampak terhadap keputusan lama (riwayat dipertahankan; tidak ada keputusan lain diubah):**
| Keputusan | Dampak |
|---|---|
| **D-R12** | **Amendemen terbatas:** hanya frasa "model AI ikut Backup Localify" yang tidak berlaku lagi. Bagian lain D-R12 (playlist, favorit, riwayat, statistik, lirik+timing, subtitle, bookmark video, setelan, Folder Rules, tema JSON; tanpa enkripsi; kunci kanonik; SAF; merge/ganti; Vault & wallpaper dikecualikan default) **tidak berubah**. Teks D-R12 tidak dihapus; diberi penanda |
| D-R15.3 | Tidak berubah; kini diperkuat (model di luar Auto Backup **dan** di luar Backup Localify) |
| K6 / §2F-2 | Konsisten; kalimat "model tidak ikut dicadangkan" kini berlaku untuk **kedua** jenis backup |
| K-B | Konsisten (model tidak masuk jenis backup mana pun) |
| K-C | Tidak lagi relevan untuk restore model (model tidak ada di Backup); D-P8-1 (impor SAF, tanpa INTERNET) tetap satu-satunya jalur |
| K-D / P-6 | Dimootkan: tidak ada bagian `models/` dalam Backup; pertimbangan lisensi redistribusi model dalam Backup tidak berlaku. Rancangan sementara "bagian `models/` opsional + manifes referensi" **tidak berlaku** |
| D-R19, D-R26–D-R28, D-R33, D-R15.2 | Tidak berubah |

**[Riwayat; kini DISETUJUI di §2I] Tidak ditetapkan oleh keputusan §2G (P-25):** apakah Backup menyimpan *metadata rujukan* model (mis. id/versi/SHA-256) agar pengguna tahu model apa yang perlu diimpor ulang; perilaku/UX layar Restore dan Pengaturan AI bila lirik hasil AI dipulihkan tetapi model belum terpasang; status model setelah Restore. (Lirik yang sudah ada tetap dapat dibuka/diedit tanpa model, menurut poin 3 dan 5.)

## 2H. P-19 — Protokol benchmark Spike 8.0 — **DISETUJUI pengguna (A1–A9, 2026-11-15, setelah usulan awal)**
*Riwayat:* usulan awal dicatat 2026-11-15 (butir A1–A9 berstatus [USUL]); pengguna kemudian **menyetujui seluruhnya** dengan penyesuaian di §2H-D. Tabel B di bawah dipertahankan sebagai riwayat usulan; **teks keputusan final = §2H-D**. Hanya dokumentasi. **Bukan** izin memulai Spike 8.0, menambah dependency/konfigurasi, mengunduh audio atau model, atau migrasi. Tidak ada pengukuran yang sudah dilakukan. Rincian protokol: `PHASE8_AI_LYRICS_DESIGN.md` §11A.

**A. Sudah dapat dinyatakan tetap (bersumber langsung dari keputusan yang sudah disetujui; tidak ada asumsi baru):**
| # | Butir | Sumber |
|---|---|---|
| S1 | Spike 8.0 adalah benchmark **teknis**; metrik: offline, kompatibilitas, pemuatan model, pemrosesan audio, stabilitas, RAM puncak, waktu proses, RTF, verifikasi dukungan bahasa | K2, §2F-1 |
| S2 | Klasifikasi hasil: LULUS / LULUS BERSYARAT / GAGAL | K2 |
| S3 | Batas RAM dan kecepatan **tidak** ditetapkan sebelum pengukuran; ditentukan dari hasil ukur | K2 |
| S4 | Dataset lagu pribadi **tidak diwajibkan** untuk Spike; kualitas transkripsi/timestamp pada lagu pribadi bukan syarat Spike | K1, §2F-1 |
| S5 | Pengujian akhir dengan lagu pengguna: **JP dan KR prioritas**; EN dan ID tanpa benchmark akurasi pribadi | K1 |
| S6 | Tanpa `INTERNET`, tanpa unduh otomatis; audio/model sampai ke perangkat lewat tindakan manual pengguna (SAF) | K6, D-P8-1 |
| S7 | 16 KB: pemeriksaan statis ELF/APK dan uji runtime **dipisah**; runtime butuh perangkat/emulator konkret (P-20) | K4 |
| S8 | Perangkat acuan: X6815D, Android 13/API 33, Dimensity 920, `arm64-v8a` | K3 |
| S9 | Hasil di `PHASE8_SPIKE_REPORT.md`; tidak ada klaim dukungan/kualitas bahasa sebelum diuji | D-P8-2 |
| S10 | Kandidat: whisper.cpp utama, sherpa-onnx pembanding; belum ke produksi sebelum dibandingkan | K5 |

**B. Usulan awal (RIWAYAT — kini DISETUJUI dengan penyesuaian §2H-D; bila berbeda, §2H-D yang berlaku):**
| # | Usulan | Rekomendasi (alasan singkat) | Opsi lain |
|---|---|---|---|
| A1 | **Himpunan audio uji & sumber:** sintetis buatan sendiri + ucapan Common Voice (CC0) dan FLEURS (CC BY 4.0) untuk `id/ja/ko/en` + nyanyian PJS (JP, CC BY-SA 4.0) + CSD (KR/EN) **hanya setelah lisensi diverifikasi di halaman primer** | Satu-satunya jalur berlisensi jelas yang ditemukan; menutup JP/KR/EN | Hanya sintetis + ucapan (tanpa nyanyian publik); atau menunggu lagu pengguna (bertentangan dengan K2 "pemrosesan audio" bila tak ada audio nyata) |
| A2 | Rekaman suara **buatan sendiri** pengguna sebagai audio uji Spike | Opsional; hak jelas | Dianggap "dataset pribadi" → tidak dipakai (K1a) |
| A3 | Parameter protokol: proses baru (cold) + ulangan (warm); **usul ≥3 ulangan per sel**; build rilis non-debuggable; nilai mentah selalu dilaporkan | Menampakkan variasi tanpa klaim statistik. **Bukan ambang kelulusan** | Jumlah ulangan lain |
| A4 | Metode ukur: RAM = `VmHWM` + PSS (`dumpsys meminfo`) terpisah; waktu = muat/decode/inferensi/total; RTF = waktu ÷ durasi audio (inferensi saja dan ujung-ke-ujung); stabilitas = urutan baku; kompatibilitas = matriks per berkas | Sesuai alat Android standar; batasnya dicatat | Alat profil lain (perlu alasan) |
| A5 | Verifikasi bahasa: **L1 (klaim resmi) + L2 (uji teknis ucapan: tidak kosong, aksara benar, UTF-8 utuh)** wajib; **L3 (CER/WER informatif terhadap teks acuan publik)** opsional tanpa ambang | Memenuhi K2 tanpa skor akurasi pada lagu pribadi | Hanya L1+L2 (tanpa L3) |
| A6 | Unit timestamp JP/KR: Spike melaporkan **kemampuan + definisi unit + validitas struktural** (primitif = baris + token; karakter = estimasi berlabel; "kata" JP tidak dilaporkan tanpa aturan); **kualitas sinkronisasi dipindah ke pengujian akhir** | Tidak ada kualitas yang dikarang; definisi tetap tercatat (menjaga catatan [U] D-P8-2) | Memindahkan seluruh definisi ke pengujian akhir; atau menambah analis morfologis (dependency → P-22) |
| A7 | Prosedur dua tahap: Tahap 1 ukur; Tahap 2 pengguna menetapkan batas RAM/RTF dari data; sebelum itu dimensi tsb "BELUM DINILAI". Kriteria kelas: gerbang keras G1–G9 + batas; BERSYARAT = pembatasan tertulis yang disetujui; GAGAL = gerbang keras gagal tanpa mitigasi. Penilaian per sel (mesin × model × bahasa/format) | Menaati K2 tanpa angka spekulatif | Kriteria lain |
| A8 | Pembagian Spike vs pengujian akhir (§11A.3) **dan definisi/waktu "pengujian akhir"** (apa yang dihitung "aplikasi siap diuji fungsional") | K1 hanya menyebut "setelah aplikasi siap"; definisi konkret belum ada | Pengguna menetapkan kriteria "siap" sendiri |
| A9 | Kebijakan audio uji: tidak masuk APK/repo/ZIP; manifes (sumber, lisensi, atribusi, SHA-256); lisensi diverifikasi primer saat diperoleh (khususnya **CSD: CC BY vs CC BY-NC-SA bertentangan antar-sumber**) | Mencegah pelanggaran lisensi dan membengkaknya paket | — |

**C. Risiko/keterbatasan baru (bukan keputusan):**
- **R-5:** satu perangkat kelas menengah; ucapan ≠ nyanyian; ID nyanyian [U]; tidak ada sumber nyanyian ID berlisensi jelas yang terverifikasi.
- **R-6:** lisensi dataset hanya dicek dari ringkasan pencarian (sekunder); CSD bertentangan antar-sumber; PJS ShareAlike membatasi redistribusi turunan.
- **R-7:** metode RAM (RSS vs PSS, `VmHWM` butuh proses baru), API termal minimal 29, uji runtime 16 KB mustahil di Android 13 (P-20), token byte-level dapat memecah karakter JP/KR.

**D. KEPUTUSAN FINAL P-19 — DISETUJUI pengguna (A1–A9)**
| # | Keputusan final |
|---|---|
| A1 | Audio uji: **sintetis**, **Common Voice** dan **FLEURS** (ucapan), **PJS** (nyanyian Jepang). **CSD DITUNDA** sampai lisensi pada sumber primer terverifikasi (CC BY 4.0 vs CC BY-NC-SA 4.0 bertentangan antar-sumber). **Dilarang mengklaim** pengujian nyanyian Indonesia tercakup (juga tidak ada nyanyian KR/EN di Spike karena CSD ditunda; KR/EN/ID hanya via ucapan) |
| A2 | Rekaman pribadi **tidak wajib** untuk Spike. Lagu pribadi dipakai pada **pengujian akhir** setelah aplikasi siap |
| A3 | **Minimal 3 ulangan per skenario**; **setiap hasil dicatat**, bukan hanya rata-rata. (Bukan ambang kelulusan) |
| A4 | Ukur **VmHWM**, **PSS**, waktu tiap tahap, **RTF**, dan stabilitas; catat kondisi perangkat dan aplikasi |
| A5 | Verifikasi bahasa **L1 dan L2 wajib**; **L3 opsional dan informatif**, tanpa ambang kelulusan |
| A6 | Laporkan kemampuan timestamp tiap mesin, unit yang digunakan, dan validitas struktural. **Estimasi karakter tidak boleh dianggap timestamp kata yang akurat** |
| A7 | Gerbang **G1–G9** dan klasifikasi **PASS / CONDITIONAL PASS / FAIL** (= LULUS / LULUS BERSYARAT / GAGAL, K2). **RAM dan RTF tetap BELUM DINILAI** sampai data awal tersedia **dan** batas disetujui pengguna |
| A8 | Spike = **kelayakan teknis**; **pengujian akhir** = kualitas lirik dan sinkronisasi dengan lagu pilihan pengguna, **JP/KR prioritas** (K1) |
| A9 | Audio uji **di luar APK, repository, dan ZIP distribusi**; sertakan **manifes sumber, lisensi, dan checksum** |
| Penegasan | **Ucapan tidak membuktikan kemampuan transkripsi nyanyian.** Hasil pada ucapan hanya membuktikan jalur pemrosesan/bahasa secara teknis |

**Dampak:** K1/K2, D-P8-2 (amendemen terbatas, §2F-1) dan P-19 konsisten; tidak ada keputusan lama yang diubah. Menutup sebagian P-19; **sisa yang belum diputuskan** (tidak diasumsikan): ambang RAM/RTF (sengaja menunggu data, A7); definisi konkret "aplikasi siap diuji fungsional" dan jadwal pengujian akhir (A8 hanya menetapkan pembagian peran); lisensi primer CSD; daftar akhir berkas audio uji dan manifesnya (P-21 untuk model; manifes audio diisi saat berkas diperoleh). Protokol **belum dijalankan**; Spike 8.0 **belum dimulai**.



## 2I. Keputusan P-25 — Metadata model dalam Backup — DISETUJUI pengguna (2026-11-15, bersama A1–A9)
Hanya dokumentasi. Menyelesaikan P-25; **tidak** mengubah K-AA/P-24 (§2G).
1. Backup Localify **boleh** menyimpan **metadata referensi model**: **ID, versi, format, SHA-256**.
2. **File model maupun salinannya tidak boleh** dimasukkan ke Backup.
3. Bila model tidak tersedia setelah Restore, UI menampilkan status **"Model belum terpasang"**.
4. **Lirik dan timestamp** hasil Restore tetap dapat **dibaca dan diedit**.
5. Pengguna dapat **mengimpor model kembali melalui SAF** (D-P8-1).
6. **K-AA dipertahankan:** model tidak masuk Android Auto Backup maupun Backup Localify.

**Konsistensi:** metadata referensi ≠ file model, sehingga tidak bertentangan dengan §2G poin 1–2, D-R15.3 dan K6 (impor SAF, `noBackupFilesDir`). "Boleh" menetapkan izin menyimpan metadata; bentuk teknis belum diputuskan (**P-26**). Tidak ada perubahan schema/migrasi dibuat oleh keputusan ini.

## 2J. Keputusan P-21 — Kandidat model AI Lyrics untuk Spike 8.0 — DISETUJUI pengguna (2026-11-15)
Hanya dokumentasi. Hasil riset: `P21_MODEL_CANDIDATES_REPORT.md` (dokumen riset terpisah). Tabel kandidat: `PHASE8_AI_LYRICS_DESIGN.md` §2.2A.
1. **H1** Whisper base multilingual q5_1 dan **S1** Whisper small multilingual q5_1 = **KANDIDAT** Spike 8.0, **bukan** model final.
2. **sherpa-onnx Whisper-ONNX** = pembanding **OPSIONAL**, bukan syarat kelulusan Spike.
3. **SenseVoice dikeluarkan** dari kandidat saat ini (risiko lisensi bobot; tidak mencakup Indonesia).
4. **Dolphin-small ditunda** sampai jalur Android dan runtime resmi terverifikasi.
5. Verifikasi **ukuran byte, SHA-256 penuh, lisensi artefak, dan sumber unduhan** dilakukan **saat Spike telah mendapat izin mulai**.
6. Tabel kandidat diterapkan ke `PHASE8_AI_LYRICS_DESIGN.md` dengan status "proposal disetujui untuk Spike". Model **tidak** dinyatakan final atau lolos pengujian.

**Pemeriksaan konsistensi (2026-11-15):** K1/K2 (benchmark teknis; tanpa dataset pribadi) — tidak berubah. K3 (X6815D/`arm64-v8a`) — tidak berubah. K4 (16 KB) — tidak berubah; dua kandidat belum diperiksa 16 KB (G8, P-20). **K5** — whisper.cpp tetap kandidat utama; sherpa-onnx tetap pembanding (kini dinyatakan opsional); tetap bukan izin dependency/NDK/CMake (§2F-4, P-22). **K6** — sumber resmi/lisensi/versi/ukuran/format/SHA-256 dicatat saat Spike; impor SAF, `noBackupFilesDir`, tanpa `INTERNET` tidak berubah. **D-P8-3** — Hemat (base) + Standar (small) selaras dengan H1/S1; Turbo (S2) tetap ditunda. **P-19/§2H-D** — G3/G7 menuntut SHA-256 terverifikasi dan lisensi terdokumentasi; ini dipenuhi saat Spike, bukan sekarang; dukungan bahasa ucapan tidak membuktikan kualitas nyanyian; nyanyian ID tetap tidak tercakup (R-5). K-AA/P-24 dan P-25 — tidak tersentuh. Tidak ada konflik baru.
**Belum terverifikasi (tidak diasumsikan):** SHA-256 penuh (hanya fragmen `ggml-base-q5_1.bin`), ukuran byte, tabel RAM resmi, lisensi artefak per berkas, kualitas lirik nyanyian. Spike 8.0 **belum dimulai**.

## 2K. P-22 R1 DISETUJUI PENUH + izin memulai Spike 8.0 — dicatat 2026-11-15 (09:55)
1. **P-22 R1 disetujui penuh** (`P22_TECHNICAL_PROPOSAL.md` §1/§12): T1–T10 sesuai rekomendasi R1.
2. **T9 = Opsi B**: pertahankan seluruh ABI yang saat ini didukung; engine Whisper hanya `arm64-v8a`; ABI lain memakai stub JNI.
3. **Spike 8.0 diizinkan dimulai**, ruang lingkup P-22 §8-A, hanya di salinan/cabang terpisah (`spike-8.0-native`), tanpa mengubah source utama.
4. Batasan tetap: tidak ada WorkManager, migrasi Room, manifest Phase 8, atau fitur produksi AI Lyrics; tidak ada `INTERNET`; tidak ada unduhan model otomatis; tidak ada klaim build/ABI/uji tanpa log aktual. Izin Spike **bukan** izin implementasi Phase 8 (menunggu laporan Spike + persetujuan terpisah).

## 2L. Keputusan penutupan Spike 8.0 — D1–D4 — DISETUJUI pengguna (2026-11-15, 14:13)
| # | Keputusan | Dampak/Catatan |
|---|---|---|
| **D1** | Spike 8.0 **diterima** dengan status **LULUS BERSYARAT** (syarat: `PHASE8_SPIKE_REPORT.md` §14.4) | Persetujuan syarat; **bukan** izin memulai coding Phase 8 (menunggu persetujuan terpisah) |
| **D2** | Batas RAM/RTF **ditunda** sampai ada hasil pengukuran Phase 8 | Melaksanakan A7 Tahap 2 secara tertunda; RAM/RTF tetap **BELUM DINILAI**; pengukuran wajib mengikuti A3/A4 (≥3 ulangan, `VmHWM`+PSS, build non-debuggable). Tidak ada LULUS penuh sebelum batas disetujui |
| **D3** | **G4** (format non-WAV), **sisa G6** (batal, latar/layar mati, klip terpanjang, berkas rusak, kill+pemulihan, ulangan tanpa restart) dan **G9** (UTF-8 sampai repositori lirik Phase 5) menjadi **gerbang penerimaan Phase 8** | Sejalan T10; tercatat di `PHASE8_FOLLOWUPS.md` (FU-06/07/08) |
| **D4** | Semua temuan, kekurangan, risiko, dan tindak lanjut Spike **wajib didokumentasikan dan dilacak sampai selesai** | Pelacak tunggal: `PHASE8_FOLLOWUPS.md`; item hanya boleh ditutup dengan bukti aktual (log/keluaran) dan dicatat di sana |
**Pilihan B — "SANGAT KETAT" (2026-11-15 14:26 WIB):** pengguna menetapkan Pilihan B; diterapkan sebagai audit klasifikasi FU (PCB/IG/DEF/BLK) di `PHASE8_FOLLOWUPS.md` §D: 8 PCB, 14 IG, 4 DEF, 1 BLK, 0 DONE. Kriteria "SIAP CODING" (SC-1..SC-9) dan mitigasi FU-22 berstatus **USULAN menunggu persetujuan**.
**Koreksi 2026-11-15 14:34 (hanya pencatatan):** (1) FU-17 DONE — lisensi engine dan model H1 = MIT dari sumber primer (`PHASE8_FOLLOWUPS.md` §E.2); nilai acuan H1 (59.707.625 B; SHA-256 `422f1ae4…8898`) kini terbaca dari pointer LFS primer; (2) FU-25 memerlukan rantai provenance build (§E.1); (3) dua status dipisah: **SIAP CODING** (bukti) vs **DIIZINKAN CODING** (persetujuan eksplisit pengguna), keduanya saat ini TIDAK; (4) **P-22 hanya mengizinkan lingkup Spike 8.0** (§2K.4) — bukan implementasi WorkManager/Room v2/manifest produksi/dependensi Phase 8; persetujuan implementasi mengikuti keputusan Phase 8 yang berlaku; konfirmasi cakupan T3–T8 diminta pada persetujuan DIIZINKAN CODING (belum diputuskan); (5) FU-22 tetap BLOCKED, mitigasi = usulan belum disetujui.
**Tidak berubah:** seluruh keputusan Phase 8 sebelumnya (K1–K6, P-19 A1–A9, P-21, P-22 R1/T1–T10, D-P8-1..6, K-AA/P-24, P-25). Ucapan ≠ nyanyian; tidak ada klaim kualitas. Blocker prasyarat yang tersisa (FU-01..FU-04) **belum selesai** — lihat `PHASE8_SPIKE_REPORT.md` §15. Phase 8 **belum dimulai**.

## 3. Perangkat uji (D-R2) — implikasi (analisis, bukan klaim uji)
- **Dapat diuji pada perangkat ini (API 33):** izin `READ_MEDIA_AUDIO/VIDEO` runtime, Photo Picker bawaan, PiP termasuk auto-enter (API ≥31), blur `RenderEffect` (API ≥31), API termal (≥29), `loadThumbnail` (≥29), pemindaian **microSD** (SAF + MediaStore).
- **TIDAK dapat diuji (label "tidak diuji", bukan "didukung"):** API 26–32 (jalur `DATA`, thumbnail `MediaMetadataRetriever`, `READ_EXTERNAL_STORAGE`), API 34–35 (akses video parsial Android 14, perilaku foreground-service target 35). minSdk 26 = batas deklarasi; emulator boleh melengkapi tanpa menguji termal/codec nyata.
- **16 KB:** perangkat Android 13 tidak dapat menguji perilaku runtime halaman 16 KB **[U — kernel 16 KB umumnya Android 15+]**. Dua jenis pemeriksaan harus dibedakan: **(a) statis** APK/ELF (penyelarasan; bukan bukti perilaku runtime) dan **(b) uji runtime** pada Android 15+ dengan page size 16 KB (emulator Android 15 **[U ketersediaan]** atau perangkat 16 KB) — hanya (b) yang menvalidasi kompatibilitas runtime. Metode yang dipakai untuk memenuhi D-P8-4 **belum diputuskan (P-4)**; belum ada validasi 16 KB yang dilakukan. 16 KB tetap **target teknis**, bukan kewajiban Play: D-R1 = sideload meniadakan kewajiban Play, tetapi **tidak mengubah** D-P8-4.
- **Satu perangkat:** hasil Spike (RTF, RAM puncak, suhu) hanya berlaku untuk perangkat ini dan tidak digeneralisasi. SoC dan ABI (`arm64-v8a` dibutuhkan D-P8-4) **[U]**. RAM 8 GB fisik dipakai sebagai dasar tier; RAM virtual/ekstensi tidak dihitung. Pembatasan proses latar OEM (Infinix) terhadap job AI **[U]**.

## 4. Konflik/ketidakkonsistenan & penyelesaian
| ID | Temuan | Penyelesaian / status |
|---|---|---|
| K-A | D-R15.1 vs desain Phase 8 (`lyrics_jobs`, FK songId) | **Selesai:** desain diubah ke `ai_jobs` (kind, mediaType, mediaId; tanpa FK ke `songs`; pembersihan yatim di repository) |
| K-B | D-R12 "model AI dalam Backup" vs D-R15.3 (model di luar auto-backup) | **Tidak bertentangan:** auto-backup Google ≠ Backup buatan pengguna (SAF) **Pembaruan 2026-11-15 (§2G):** model AI kini tidak masuk Android Auto Backup **maupun** Backup Localify |
| K-C | D-R12 model AI vs D-P8-1 (impor SAF, tanpa INTERNET) | **Konsisten** bila restore memakai file lokal + verifikasi SHA-256; tanpa unduh, tanpa INTERNET **Pembaruan 2026-11-15 (§2G):** restore model tidak ada (model tidak di Backup); impor ulang via SAF |
| K-D | Bentuk model AI dalam backup (file utuh ratusan MB vs manifes referensi); lisensi redistribusi per model **[U]** (Whisper MIT secara umum mengizinkan) | **SELESAI/DIMOOTKAN 2026-11-15 (§2G):** model AI tidak masuk Backup (K-AA/P-24); rancangan semula "bagian `models/` opsional + manifes referensi" tidak berlaku. Sisa: P-25 |
| K-E | D-R4=B vs D-R3 (antrean homogen), Vault, Folder Rules | Aturan hasil Search sudah jelas (kecualikan hidden/excluded). **UX ketuk video saat musik diputar TERBUKA** (P-5); antrean musik terakhir tersimpan (D-R3 A+) |
| K-F | D-R2 (Android 13, satu perangkat) vs syarat 16 KB D-P8-4 | **TERBUKA:** metode verifikasi (P-4). Versi lain berlabel "tidak diuji". **Pembaruan 2026-11-15 (K4):** metode = pemeriksaan statis + uji runtime terpisah (emulator/perangkat yang mendukung); perangkat/emulator konkret masih terbuka (P-20) |
| K-G | D-R6 A vs P8-5 | Selaras (lapisan ganda) |
| K-H | D-R11 "wallpaper tidak ikut backup" vs D-R12 "tema JSON ikut" | Restore tanpa gambar → wallpaper default + pesan |
| K-J | Penomoran Room berbeda antar dokumen (SCANNER_DESIGN: scanner=v2; PHASE8/ROADMAP: scanner=v3) | **Selesai (koreksi C-1):** v1 baseline, v2 Phase 8, v3 Phase 9.0, v4 Library Video; `SCANNER_DESIGN.md` §7 disinkronkan; desain migrasi tidak berubah |
| K-K | Narasi 16 KB sebagai kewajiban Google Play (PHASE8 §9) vs D-R1 sideload | **Selesai (koreksi C-2):** 16 KB = target teknis (D-P8-4); statis vs runtime dibedakan; **metode & validasi tetap terbuka (K-F, P-4)** |
| K-L | Penyimpanan tema: ROADMAP_AUDIT 10.1 bernomor Room "v6" padahal tidak ada bukti schema; DataStore vs Room belum diputuskan | **Selesai (D-R16):** DataStore; asumsi perubahan Room untuk Theme Studio dihapus |
| K-M | Progres video: `video_progress` (ROADMAP V-13) vs kolom `lastPositionMs` (SCANNER §7) | **Selesai (D-R17):** kolom `videos.lastPositionMs`; tabel `video_progress` dihapus dari rancangan |
| K-N | v5/v6 ganda (bookmark v5 vs v6; v6 dipakai tiga subfase) di ROADMAP_AUDIT | **Selesai sebagian:** nomor v5+ diubah menjadi "proyeksi" tanpa nomor; penomoran final TERBUKA (P-11) |
| K-O | `isHidden` sebagai kolom `songs`/`videos` (ROADMAP V-13, §4 G, 10.5) vs D-R18 (tabel terpisah) | **Selesai (D-R18):** rancangan kolom `isHidden` dihapus dari dokumen; status tersembunyi di tabel pengguna terpisah |
| K-P | Override tag (D-R9 a) tidak tercatat di roadmap dan tidak ada di isi Backup D-R12 | **Selesai (D-R18, D-R19):** override di tabel terpisah dan ikut Backup/Restore |
| K-Q | D-R22 (tanpa pemulihan antrean video) vs D-R17 (`lastPositionMs`) | **Tidak bertentangan:** antrean tidak dipulihkan; posisi putar per video tetap tersimpan |
| K-R | D-R26 (pending ikut Backup berikutnya) vs D-R10/D-R12 (data Vault dikecualikan dari backup default) | **Selesai (D-R33):** pending Vault dikecualikan dari Backup default (mengikuti aturan Backup Vault); pending non-Vault mengikuti D-R26; tidak bertentangan dengan D-R27 (tidak dihapus otomatis). Detail klasifikasi: P-17 |
| K-S | D-R29 (data pengguna mengacu identitas, bukan FK `videos.id`) vs D-R17 (`lastPositionMs` kolom `videos`) | **Selesai (D-R34):** `lastPositionMs` dipindahkan hanya saat relink dikonfirmasi; tidak menimpa posisi lebih mutakhir; D-R17 tidak diubah. Aturan konflik (kedua sisi punya posisi) = detail teknis lanjutan (P-16) |
| K-T | D-R20 ("tidak dibuang") vs D-R27 (tidak dihapus otomatis; buang hanya oleh pengguna) | **Konsisten:** D-R27 menegaskan D-R20 |
| K-U | D-R21 (tempat preferensi per video terbuka, P-14) | **Selesai (D-R30, D-R31):** gaya global DataStore; preferensi/offset per video di Room berdasarkan identitas media; ikut Backup/Restore |
| K-I | Dokumen lama menyebut D-R/amandemen "belum disetujui" atau D-R1 "tertunda" | **Selesai (22:44):** semua dokumen diperbarui; teks lama hanya tersisa sebagai riwayat berlabel |
| K-V | K1/K2 (2026-11-15) vs **D-P8-2** ("tambahan wajib": Spike 8.0 menguji ID/EN/JP/KR terpisah dengan lagu nyata pengguna; kualitas transkripsi, ketepatan aksara, sinkronisasi timestamp, performa) dan `PHASE8_AI_LYRICS_DESIGN.md` §11 (≥10 lagu uji, WER kasar, kualitas timing) | **SELESAI 2026-11-15 (§2F-1):** K1/K2 = amendemen terbatas D-P8-2 (bukan pembatalan Spike). Bagian D-P8-2 yang tidak bertentangan dipertahankan; teks asli tetap tercatat dengan penanda amendemen. Sisa detail: P-19 |
| K-W | K3 (RAM 7.566 MiB, ABI, SoC) vs D-R2 / §3 ("RAM fisik 8 GB", SoC/ABI [U]) | **Konsisten:** K3 melengkapi D-R2 (7.566 MiB terdeteksi ≈ 8 GB nominal). P-3 terjawab sebagian; RAM virtual tidak disebut |
| K-X | K5 (WorkManager + NDK/CMake sebagai mekanisme) vs D-P8-4 ("tidak ada dependensi ditambahkan sebelum implementasi disetujui") | **SELESAI 2026-11-15 (§2F-4):** K5 = persetujuan desain/kandidat teknis, bukan izin menambah dependency/konfigurasi; semuanya menunggu instruksi implementasi eksplisit (P-22) |
| K-Y | K6 ("`noBackupFilesDir` atau mekanisme pengecualian Auto Backup") vs D-R15.3 (`noBackupFilesDir`) | **SELESAI 2026-11-15 (§2F-2):** utama `noBackupFilesDir`; alternatif hanya bila dikecualikan eksplisit dari Android Auto Backup; D-R15.3 tidak diubah. **Muncul konflik baru K-AA** |
| K-Z | Versi dokumen berbeda: `HANDOVER.md`, `MASTER_SPEC.md`, `TEST_PLAN.md`, `CHANGELOG.md` di cabang `spike-8.0` lebih lama daripada versi C6; `MASTER_SPEC.md` C6 merujuk `LYRICS_AUDIT.md` yang tidak ada | **SEBAGIAN SELESAI 2026-11-15 (§2F-3):** README diperbarui; `MASTER_SPEC`/`HANDOVER`/`TEST_PLAN` tidak diganti; perbedaan versi = audit dokumentasi terpisah (P-23); `LYRICS_AUDIT.md` tidak dibuat |
| K-AA | Pembatasan K6/§2F-2 "Model AI tidak boleh ikut dicadangkan" vs **D-R12** ("model AI ikut Backup Localify", bentuk = P-6) | **SELESAI 2026-11-15 (§2G):** model AI tidak masuk Android Auto Backup maupun Backup Localify; D-R12 diamandemen terbatas hanya pada frasa model; lirik/timestamp/metadata tetap dicadangkan; Restore tidak wajib memulihkan model (impor ulang via SAF). Sisa detail P-25 **diselesaikan di §2I**; sisa teknis: P-26 |

## 5. Hal yang MASIH TERBUKA (benar-benar belum diputuskan/diketahui)
| Kode | Hal |
|---|---|
| P-3 | Informasi teknis perangkat: SoC, ABI (`arm64-v8a`?), ada/tidaknya RAM virtual **Pembaruan 2026-11-15 (K3): sebagian terjawab** — SoC MediaTek Dimensity 920, ABI utama `arm64-v8a` (+ `armeabi-v7a`, `armeabi`), RAM terdeteksi 7.566 MiB. **Masih belum diketahui:** ada/tidaknya RAM virtual. |
| P-4 | Metode verifikasi 16 KB (statis / emulator Android 15 / lainnya) untuk syarat D-P8-4 **Pembaruan 2026-11-15 (K4): sebagian terjawab** — statis + runtime terpisah; perangkat/emulator runtime konkret = P-20. |
| P-5 | UX saat video dipilih dari Search ketika musik sedang diputar (D-R4=B) |
| P-6 | ~~Bentuk penyimpanan model AI dalam Backup (file utuh vs manifes referensi; opsional?)~~ — **DIMOOTKAN 2026-11-15 (§2G):** model AI tidak masuk Backup |
| P-9 | **Validasi Spike 9.2** (surface/PiP) — belum dilakukan; menentukan final D-R5 |
| P-10 | ~~`app/schemas/.../1.json` asli dari pengguna~~ — **DIKONFIRMASI pengguna 2026-11-15 (§2F-5)** (berkas belum di-commit; tidak ada izin migrasi). **Masih menunggu:** instruksi eksplisit memulai Spike 8.0 / implementasi |
| P-11 | **Urutan dan nomor migrasi Room v5+** (sebagian selesai: perilaku penyimpanan diputuskan di D-R18–D-R22). Kandidat perubahan schema dengan bukti: `subtitles` (9.4), `video_bookmarks` (10.2), tabel data pengguna terpisah (Vault, override tag; D-R18), penyimpanan Pending Restore (D-R20, D-R26–D-R28), penyimpanan preferensi subtitle per video (D-R31) — urutan, nama tabel/kolom, dan nomor **proyeksi, belum ditetapkan** |
| P-12 | ~~Bentuk penyimpanan Pending Restore~~ — **SELESAI pada tingkat keputusan desain (D-R26–D-R29):** ikut Backup berikutnya, layar pengelolaan, tanpa penghapusan otomatis, retry setelah scan/folder baru/manual, mengacu identitas media. **Sisa teknis lanjutan:** bentuk penyimpanan konkret (tabel/kolom/nomor migrasi), struktur muatan item, kunci anti-duplikat Restore berulang, urutan penerapan item playlist, masa simpan — belum ada dasar, tidak ditetapkan |
| P-13 | ~~Identitas kanonik untuk media tanpa kunci kanonik~~ — **SELESAI pada tingkat keputusan desain (D-R23–D-R25, D-R29):** fallback F4 tanpa hash isi; bukti moderat/ambigu wajib konfirmasi; kandidat Vault yang diduga dipindah disembunyikan sementara + tampilan verifikasi/relink. **Sisa teknis lanjutan:** batas bukti kuat vs moderat dan ada/tidaknya relink otomatis (D-R24); format dan pembobotan bukti; ambang waktu `lastModified`; perilaku pemetaan volume MediaStore/SAF di perangkat (belum diuji; hanya Android 13 + microSD) **[U]**; verifikasi lewat Search untuk media menunggu konfirmasi |
| P-14 | ~~Tempat penyimpanan preferensi subtitle per video~~ — **SELESAI pada tingkat keputusan desain (D-R30–D-R32):** gaya global DataStore; isi subtitle terpisah; preferensi/offset per video di Room berdasarkan identitas media, ikut Backup/Restore; offset dipertahankan + peringatan bila durasi berubah jauh. **Sisa teknis lanjutan:** ambang "berubah jauh", acuan durasi pembanding, struktur penyimpanan (nama/kolom/nomor) — tidak ditetapkan |
| P-15 | ~~Pending Vault dan Backup default~~ — **SELESAI pada tingkat keputusan desain (D-R33):** pending Vault dikecualikan dari Backup default; Vault eksplisit mengikuti aturan Vault |
| P-16 | **Relink dan data di luar identitas — SEBAGIAN selesai.** Diputuskan (D-R34): `videos.lastPositionMs` dipindah saat relink dikonfirmasi. **Masih terbuka:** (a) aturan konflik bila sumber dan tujuan sama-sama punya posisi dan cara menetapkan "lebih mutakhir" (belum cukup dasar); (b) apakah nilai di baris lama dikosongkan atau dipertahankan setelah dipindah; (c) apakah relink otomatis (bila ada; D-R24) dihitung sebagai "dikonfirmasi" — **tidak dianggap begitu** sampai ditetapkan; (d) lirik terikat `songs.id` (termasuk `USER_EDITED`; R-4) dan posisi putar lagu, bila ada — belum diputuskan |
| P-17 | **Klasifikasi pending terkait media tersembunyi** (turunan D-R33): apakah item pending non-Vault (mis. bookmark/subtitle/preferensi) yang merujuk media bertanda Vault dihitung sebagai pending Vault; cara memastikan tidak ada metadata Vault bocor lewat Pending Restore; dan perlindungan tampilan pending Vault pada layar pengelolaan (D-R27) — **belum diputuskan, belum cukup dasar** |
| P-18 | ~~Status D-P8-2 terhadap K1/K2~~ — **SELESAI 2026-11-15 (§2F-1):** amendemen terbatas |
| P-19 | ~~Protokol benchmark Spike 8.0~~ — **SELESAI/DISETUJUI 2026-11-15 (§2H-D; A1–A9; protokol: `PHASE8_AI_LYRICS_DESIGN.md` §11A).** **Sisa yang tetap terbuka:** batas RAM/RTF (BELUM DINILAI sampai data awal ada dan pengguna menyetujui batas; A7); definisi konkret "aplikasi siap diuji fungsional" untuk pengujian akhir; lisensi primer CSD (ditunda); manifes audio uji diisi saat berkas diperoleh |
| P-20 | **Perangkat/emulator uji runtime 16 KB** konkret beserta ABI-nya (lanjutan K4/P-4); desain hanya mengirim `arm64-v8a` |
| P-21 | ~~Sumber resmi, lisensi, versi, ukuran, format, dan SHA-256 acuan setiap model yang akan diuji; dari mana hash acuan diperoleh (K6)~~ — **SEBAGIAN SELESAI 2026-11-15 (§2J):** kandidat H1/S1 disetujui untuk Spike (bukan final); sherpa-onnx opsional; SenseVoice dikeluarkan; Dolphin-small ditunda. **Sisa (diverifikasi saat Spike diizinkan mulai):** ukuran byte, SHA-256 penuh, lisensi artefak, sumber unduhan |
| P-22 | **Instruksi implementasi eksplisit** sebelum menambah WorkManager, NDK, CMake, `abiFilters`, native library, atau dependency lain (K5 = persetujuan desain/kandidat saja; §2F-4). **Pembaruan 2026-11-15:** **[2026-11-15 09:55: R1 DISETUJUI PENUH, T9=Opsi B, Spike 8.0 diizinkan — lihat §2K]** (riwayat: proposal teknis terpadu DIAJUKAN, MENUNGGU PERSETUJUAN — `P22_TECHNICAL_PROPOSAL.md` (paket T1–T10 di §1; **revisi R1 2026-11-15** — tabel penutup §12; keputusan yang benar-benar butuh pengguna: T9 kebijakan ABI). Izin Spike TIDAK sama dengan izin implementasi Phase 8: WorkManager/Room v2/manifest Phase 8 tetap belum diizinkan sampai laporan Spike + persetujuan terpisah) |
| P-23 | **Audit dokumentasi terpisah:** perbedaan versi `HANDOVER.md`/`MASTER_SPEC.md`/`TEST_PLAN.md`/`CHANGELOG.md` (cabang vs C6) dan rujukan `LYRICS_AUDIT.md` yang tidak ada (file tidak dibuat). README (instruksi wrapper) sudah diperbarui; baris Status README (v0.8.0) belum |
| P-24 | ~~Cakupan "Model AI tidak boleh ikut dicadangkan" terhadap D-R12 (konflik K-AA)~~ — **SELESAI 2026-11-15 (§2G):** model tidak masuk Android Auto Backup maupun Backup Localify |
| P-25 | ~~Detail turunan §2G~~ — **SELESAI/DISETUJUI 2026-11-15 (§2I).** Backup boleh menyimpan metadata referensi model (ID, versi, format, SHA-256); file model/salinannya tidak boleh masuk Backup; status "Model belum terpasang" bila model tak tersedia setelah Restore; lirik/timestamp hasil Restore tetap dapat dibaca/diedit; impor ulang via SAF. **Sisa teknis → P-26** |
| P-26 | **Detail teknis turunan §2I (belum diputuskan, tidak diasumsikan):** tempat penyimpanan metadata referensi model (tabel Room/DataStore/hanya di berkas Backup; nomor migrasi bila tabel), kunci/format dalam format Backup terdokumentasi, apakah SHA-256 referensi dipakai untuk memverifikasi model yang diimpor ulang (K6) dan perilaku bila tidak cocok, cara menurunkan status "Model belum terpasang" (per model vs global), teks/UX layar Pengaturan AI dan Restore |
| R-2 | **Risiko `@Upsert` scanner** (RISIKO, bukan keputusan): `SongDao.upsert` menulis ulang seluruh baris `songs` saat file berubah (semantik Room); kolom baru yang tidak diisi scanner bisa kembali ke default. Mitigasi dicatat sebagai aturan di `SCANNER_DESIGN.md` §7.1 (data pengguna di tabel terpisah; `lastPositionMs` dilindungi); bentuk implementasi (pembaruan parsial/salin nilai lama) ditetapkan saat desain 9.0/9.1 dan belum dibuat |
| R-3 | **RISIKO** (bukan keputusan): D-R25 hanya menyembunyikan sementara kandidat Vault yang **diduga** dipindah. File Vault yang dipindah dengan bukti terlalu lemah untuk terdeteksi sebagai kandidat akan muncul di pustaka normal sebagai media baru yang tidak tersembunyi. Ditandai untuk desain teknis (ambang deteksi, D-R24); tidak ada klaim bahwa Vault tahan pemindahan file |
| R-4 | **RISIKO** (ditemukan di source v0.8.1, di luar lingkup P-12/13/14, tidak diubah): lirik (termasuk `USER_EDITED`) menempel pada `songs.id` (= sha1 URI) dengan FK CASCADE; bila file dipindah dan baris lagu baru dibuat, lirik bisa tertinggal di baris lama (`isMissing`). Terkait P-16 |
| R-5 | **RISIKO** (§2H): hasil Spike hanya untuk satu perangkat kelas menengah; ucapan ≠ nyanyian; kualitas nyanyian ID [U]; belum ada sumber nyanyian ID berlisensi jelas yang terverifikasi |
| R-6 | **RISIKO** (§2H): lisensi dataset uji diperiksa dari ringkasan pencarian (sekunder); CSD bertentangan antar-sumber (CC BY 4.0 vs CC BY-NC-SA 4.0); PJS CC BY-SA membatasi redistribusi turunan — wajib verifikasi primer saat audio diperoleh |
| R-7 | **RISIKO** (§2H): metode ukur RAM (RSS vs PSS; `VmHWM` butuh proses baru), API termal minimal 29, uji runtime 16 KB mustahil di Android 13 (P-20), token byte-level dapat memecah karakter JP/KR |
| R-1 | Risiko (bukan keputusan): penandatanganan rilis untuk sideload — kunci debug vs keystore sendiri (HANDOVER §13/§18 opsional) |
| Detail rancangan (tidak memblokir) | Rincian Vault 10.5 (judul di notifikasi, `FLAG_SECURE`, lupa-PIN); format file Tag Editor 10.7b; persentase file ber-ReplayGain — ditetapkan saat subfase terkait dirancang |

Dihapus dari daftar tertunda (selesai): P-1 (D-R1 = B) dan P-2 (konfirmasi nilai D-R); penyimpanan tema dan progres video (D-R16, D-R17); empat kandidat P-11 yang bergantung D-R18–D-R22; **P-12, P-13, P-14 selesai pada tingkat keputusan desain (D-R23–D-R32)** — sisa teknis ditandai di P-12/P-13/P-14 dan P-15/P-16 (belum diputuskan).
