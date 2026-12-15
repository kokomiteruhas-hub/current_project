# Laporan Phase 8.5 - Lirik AI offline (penutup)

Dibuat 16 November 2026. Cabang `spike-8.0-transfer`, commit dasar `607e6d5` (8.4e-2) dan `8d5f3d5` (A6-1).
Perangkat uji: Infinix X6815D (Dimensity 920), Android 13, sekitar 7,5 GB RAM, halaman memori 4 KB.
Semua angka di bawah berasal dari uji nyata di perangkat itu (APK rilis, model base q5_1). Kolom "catatan" menyebut batasnya.

## 1. Build dan tes (A1, A3)
- Build Debug, kompilasi tes HP, dan Release: BUILD SUCCESSFUL (1 m 45 s untuk A1). 135 tes JVM lulus, 0 gagal.
- 56 tes instrumentasi di HP lulus (56/56), tanpa mencopot aplikasi.
- Ukuran resmi setelah build akhir (A7): APK debug 28,49 MB (29.875.659 byte), APK rilis 5,34 MB (5.604.424 byte).

## 2. Ukuran resmi: waktu, memori, suhu (A4)
Protokol: aplikasi ditutup lalu dibuka ulang (cold start) tiap uji; memori puncak = VmHWM dari /proc/<pid>/status. RTF = waktu proses / durasi lagu, ujung ke ujung (termasuk muat model, dekode, simpan). RTF inferensi saja yang diukur terpisah di tes: 0,26.
Kondisi: HP tersambung USB (mengisi daya) dan Bluetooth tersambung. Status termal Android 0 (normal) di semua uji. Tidak ada proses yang mati.

| Uji | Durasi lagu | Waktu | RTF | Memori puncak | Suhu maks |
|---|---|---|---|---|---|
| JP-1 | 228 dtk | 84,9 dtk | 0,372 | 522 MB | 42,0 C |
| JP-2 | 228 dtk | 100,8 dtk | 0,442 | 533 MB | 42,4 C |
| JP-3 | 228 dtk | 87,2 dtk | 0,382 | 536 MB | 41,6 C |
| KR-1 | 216 dtk | 77,3 dtk | 0,358 | 504 MB | 39,9 C |
| KR-2 | 216 dtk | 74,7 dtk | 0,346 | 505 MB | 39,9 C |
| KR-3 | 216 dtk | 87,5 dtk | 0,405 | 509 MB | 40,1 C |
| EN-1 | 198 dtk | 67,6 dtk | 0,341 | 506 MB | 37,5 C |

Catatan:
- Durasi JP-1 dan JP-2 tertulis salah ketik di berkas CSV mentah (227 dan 207 dtk); durasi yang benar 228 dtk (konfirmasi pengguna). Tabel ini memakai angka yang benar.
- Jepang dan Korea masing-masing 3 kali. Inggris hanya 1 kali (belum cukup untuk menyimpulkan stabilitas). Indonesia: TIDAK DIUJI.
- JP-2 lebih lambat dari dua uji Jepang lain; sebabnya tidak diketahui.
- Memori puncak mencakup halaman model yang dipetakan ke memori.
- Baterai turun sekitar 3 persen selama 6 uji (sambil mengisi daya via USB).

## 3. Uji ketahanan (A5)
| Butir | Hasil | Catatan |
|---|---|---|
| Mode pesawat (PESAWAT-JP) | 80,5 dtk, RTF 0,353, memori 535 MB, lirik muncul | Skrip tidak merekam status mode pesawat; status berasal dari keterangan pengguna |
| Layar mati (LAYAR-MATI) | 62,5 dtk, RTF 0,274, proses tidak mati, layanan selesai otomatis | Layar padam tidak terekam skrip; pengguna mengonfirmasi layar benar-benar mati dan lirik muncul setelah dinyalakan |
| Batal dari notifikasi (BATAL) | Berhenti pada 10,9 dtk (normal sekitar 80), memori 391 MB; lirik lama utuh, notifikasi hilang, tombol normal | Latensi pembatalan murni di mesin: 189 ms (ukuran lama) |
| Musik bersamaan (MUSIC, via Bluetooth) | AI selesai normal 85,9 dtk, memori 556 MB, proses tidak mati | Suara mulus selama AI bekerja (keterangan pengguna); auto-play Bluetooth dengan fitur menyala: TIDAK DIUJI di sesi ini |
| Berkas rusak (kosong dan acak, ekstensi MP3) | Pemutar menampilkan galat dan melompat ke lagu lain; aplikasi tetap terbuka. AI gagal dengan pesan "tidak dapat membaca file" | Berkas terpotong tidak dipakai |
| Aplikasi dimatikan paksa saat AI bekerja | Pekerjaan diulang dari awal (bukan dilanjutkan); selesai dan lirik muncul | Ada jeda sekitar 2 menit sebelum mulai lagi; penyebab belum dibuktikan (tidak ada penundaan buatan di kode; dugaan penjadwal Android) |
| 4 uji berturut-turut tanpa menutup aplikasi | Memori setelah selesai: 302, 263, 308, 281, 262 MB (awal sampai putaran 4); waktu 67 sampai 80 dtk; proses sama, tidak mati | Tidak ada tanda kebocoran pada 4 putaran; puncak naik 528 ke 588 MB lalu mendatar |
| Tidak menulis ke file lirik fisik | Dari kode: folder musik hanya berizin baca; tidak ada izin penyimpanan di manifest; penulisan hanya ekspor .lrc (lokasi pilihan pengguna), sampul di penyimpanan internal, model di noBackupFilesDir/models | Ekspor dapat menimpa berkas bernama sama jika pengguna memilihnya sendiri. Uji hash file .lrc di HP menunggu fitur Buat ulang untuk lagu berlirik (tahap 8.6) |
| Catatan ai_jobs lama | Tidak dibersihkan otomatis; hanya dihapus per lagu (deleteForSong) | Dampak kecil; pemanggil deleteForSong belum diperiksa |

## 4. Mutu lirik
- Korea (model base): lirik yang muncul berupa teks pengisi (dummy), juga setelah bahasa diatur ke Korea. Ini keterbatasan model base pada nyanyian (dugaan, belum terbukti penyebabnya). Hasil model small (C3): lirik Jepang lebih baik menurut penilaian pengguna (baris lebih pendek, pemenggalan kalimat lebih pas). Lirik Korea tetap berantakan pada dua lagu Korea berbeda; penyebabnya belum terbukti. Tidak ada ukuran CER, penilaian berdasarkan pendengaran pengguna.
- Jepang: sebagian baris janggal (temuan Spike). Inggris: lebih baik, bisa mengulang baris yang sama non-beruntun.

## 5. TIDAK DIUJI
- Lagu lebih dari 15 menit (batas 15 menit adalah keputusan desain; penolakannya tidak dibuktikan di HP).
- Format M4A, FLAC, OGG, OPUS di HP (MP3 terbukti di HP; WAV lewat tes otomatis).
- Inggris 3 kali, Indonesia.
- Auto-play dan auto-pause Bluetooth dengan fiturnya menyala, widget dan antrean saat AI bekerja.
- Uji 16 KB di perangkat sungguhan (FU-22; HP uji memakai halaman 4 KB).
- Hash file .lrc fisik sebelum dan sesudah Buat ulang (fitur belum ada).
- Model small untuk bahasa Inggris dan Indonesia: tidak diuji.
- Model small untuk Jepang hanya 2 ulangan (bukan 3); untuk Korea 2 lagu berbeda, bukan ulangan.

## 6. Catatan rilis
- APK rilis masih ditandatangani dengan kunci debug; belum layak dibagikan.
- Pemberitahuan lisensi: lihat NOTICE.md dan assets/licenses (A6-1).

## 7. Pemeriksaan APK rilis akhir (A7, 2026-11-16)
- Build Debug dan Release: Gradle kode keluar 0. Alat: build-tools 36.0.0.
- Versi: versionName 0.8.1, versionCode 11 (belum dinaikkan; keputusan pengguna: naik di akhir Phase 8). minSdk 26, targetSdk 35.
- ABI: hanya arm64-v8a (native-code dan isi lib/: libandroidx.graphics.path.so, libdatastore_shared_counter.so, liblocalify_whisper.so 2.680.128 byte).
- Izin APK rilis: FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK, FOREGROUND_SERVICE_DATA_SYNC, POST_NOTIFICATIONS, WAKE_LOCK, BLUETOOTH_CONNECT, BLUETOOTH (maks SDK 30), ACCESS_NETWORK_STATE, RECEIVE_BOOT_COMPLETED. TIDAK ada INTERNET dan TIDAK ada MANAGE_EXTERNAL_STORAGE. ACCESS_NETWORK_STATE dan RECEIVE_BOOT_COMPLETED tidak ada di manifest sumber; dugaan berasal dari penggabungan pustaka (WorkManager), belum dibuktikan.
- Lisensi: assets/licenses/whisper.cpp-LICENSE.txt (1.078 byte) ada di dalam APK.
- 16 KB statis: zipalign -c -P 16 -v 4 Verification successful; semua segmen LOAD di ketiga .so berperataan 2**14 (16 KB). Uji jalan di perangkat 16 KB tetap belum dilakukan (FU-22).
- Tanda tangan: kunci debug (CN=Android Debug); belum layak dibagikan. Keputusan pengguna: kunci rilis ditunda sampai akan dibagikan.

## 8. Keputusan penutup 8.5 (A8, 2026-11-16)
- Tidak ada remote git, sehingga git push tidak dapat dilakukan; cadangan berupa tag phase8.5-done dan salinan folder lokal.
- Penggabungan ke current_project (cabang spike-8.0, maju 41 commit dari dasar 2353aa2, bisa fast-forward) ditunda sampai setelah 8.7. current_project punya perubahan belum di-commit (gradle/wrapper/gradle-wrapper.properties dan app/schemas/ belum terlacak) yang harus diamankan saat penggabungan.
- Urutan berikutnya: model small, 8.6 (tampilan lirik), 8.7 (romanisasi), tindak lanjut (D).

## 9. Model small (C3 dan C4, 2026-11-16)

Build rilis, ponsel sedang mengisi daya, Bluetooth tersambung, mulai dingin tiap uji. Waktu dan RTF ujung ke ujung (termasuk muat model, dekode, simpan).

| Uji | Lagu | Waktu | RTF | Memori puncak | Suhu maks |
|---|---|---|---|---|---|
| JP-S1 (small) | Jepang, 228 dtk | 162,2 dtk | 0,711 | 784 MB | 39,5 °C |
| JP-S3 (small, ulangan kedua) | Jepang yang sama | 174,0 dtk | 0,763 | 808 MB | 40,7 °C |
| KR-S1 (small) | Korea A, 216 dtk | 210,2 dtk | 0,973 | 830 MB | 40,5 °C |
| KR-S2 (small) | Korea B, 240 dtk (lagu berbeda, bukan ulangan) | 208,6 dtk | 0,869 | 812 MB | 40,7 °C |
| Base, Jepang (3 ulangan) | Jepang, 228 dtk | 84,9 / 100,8 / 87,2 dtk | 0,372 / 0,442 / 0,382 | 522 sampai 536 MB | maks 42,4 °C |
| Base, Korea (3 ulangan) | Korea A, 216 dtk | 77,3 / 74,7 / 87,5 dtk | 0,358 / 0,346 / 0,405 | 504 sampai 509 MB | maks 40,1 °C |

- Small sekitar 1,9 kali lebih lambat dari base untuk Jepang dan sekitar 2,4 sampai 2,6 kali untuk Korea, dengan memori sekitar 250 sampai 330 MB lebih besar. Status termal 0 dan tidak ada proses mati.
- Mutu: Jepang lebih baik dengan small; Korea tetap berantakan pada dua lagu berbeda (penilaian pengguna, tanpa CER).
- Batas bukti: Jepang hanya 2 ulangan (JP-S2 tidak dijalankan, ulangan kedua berlabel JP-S3); Korea 2 lagu berbeda; Inggris dan Indonesia tidak diuji dengan small.
- Keputusan C4: base tetap model bawaan. Small menjadi pilihan opsional (tier Standar): lebih akurat untuk Jepang, sekitar 1,9 kali lebih lambat, Korea tidak membaik.
- Urutan berikutnya: tahap optimasi kecepatan (FU-11, FU-28, FU-29; perlu proposal dan persetujuan), 8.6 (tampilan lirik, termasuk geser waktu untuk semua lirik), 8.7 (romanisasi), tindak lanjut (D).

## 10. Waktu per kata dan Karaoke (8.8, 2026-11-16)
Build debug (uji tampilan) dan rilis (uji kecepatan token), HP Infinix X6815D, Android 13, model base.

**Waktu per token dari Whisper (FU-16).** `token_timestamps` dinyalakan; token teks dibaca lewat JNI (satuan 10 ms). Satu lagu Jepang 228,77 dtk, 3 ulangan, mulai dingin pada build rilis:

| Ulangan | Waktu inferensi (`whisper_full`) | Segmen | Token | Tidak naik | Berdurasi nol |
|---|---|---|---|---|---|
| 1 | 79,9 dtk | 28 | 553 | 0 | 95 |
| 2 | 102,3 dtk | 28 | 553 | 0 | 95 |
| 3 | 107,1 dtk | 28 | 553 | 0 | 95 |

- Langkah decode sama pada ketiga ulangan (5.759); waktu CPU naik 498 s, 628 s, 670 s: dugaan panas, belum dibuktikan.
- Dampak `token_timestamps` pada kecepatan TIDAK terisolasi: pembanding sebelumnya (84,9 / 100,8 / 87,2 dtk) berupa waktu ujung ke ujung, sedangkan tabel di atas waktu inferensi saja, dan belum ada ukur A/B dengan fitur mati pada kondisi yang sama.
- Sekitar 17% token berdurasi nol (95 dari 553): waktu per token berupa perkiraan whisper.cpp (fitur eksperimental).
- Waktu per kata disusun dari token oleh `LyricsWords` dan divalidasi (urutan waktu, rentang segmen, kecocokan teks); bila janggal baris tetap memakai waktu per baris. Disimpan sebagai LRC diperluas dengan `timingQuality = ESTIMATED`. Lirik lama tidak berubah sampai dibuat ulang.

**Mode Karaoke (FU-32).** Dua mode (Biasa, Karaoke) memakai data lirik yang sama; tile Karaoke di menu lirik. Karaoke dari waktu per kata sungguhan (AI atau `.lrc` enhanced), atau perkiraan dari waktu baris (`EstimatedWords`, tanpa AI) untuk `.lrc` biasa. Saat Romaji menyala, sorotan tetap per kata lewat `RomajiWords` (waktu kata dipetakan ke romaji utuh; semula per baris, diubah setelah temuan pengguna pada uji build rilis 0.9.0).
- Diuji pengguna di HP: Karaoke perkiraan untuk `.lrc` biasa, lolos setelah pembobotan diperhalus (awal: "agak kurang akurat", tidak rata).
- Karaoke dari waktu per kata AI: dikonfirmasi lolos oleh pengguna pada build rilis 0.9.0 di HP (2026-11-16). Kualitas per kata tetap perkiraan (sekitar 17% token berdurasi nol di lagu uji).

## 11. Romaji dan kamus kanji lengkap opsional (8.7 dan FU-37, 2026-11-16)
**Romaji (8.7).** `Romanizer` (hangul RR, kana Hepburn), kamus kanji kecil buatan sendiri (`KanjiReadings`, sekitar 20 KB: 206 kata, 375 kanji), tile Romaji di menu lirik. Uji pengguna di HP: lolos.

**Kamus kanji lengkap opsional (FU-37).** Kuromoji (`kuromoji-core:0.9.0`, Apache-2.0, sekitar 97 KB; APK rilis +20,7 KB sebelum dipakai kode) dengan kamus ipadic dari jar yang diimpor pengguna lewat Pengaturan > Romaji (tidak dibundel, tanpa INTERNET). Jar acuan `kuromoji-ipadic-0.9.0.jar`: 13.343.016 byte, SHA-256 `24909fd751c0b439f7af5131b080eb65bc85062f0c4977ca4a71c76abe74e0b6`.
- Mutu (prototipe komputer dan 33 baris lagu uji): hampir semua bacaan kanji benar; satu salah (二人, ditimpa kamus kecil). Pemecahan kata dan jenis kata memberi spasi dan partikel "wa"/"wo". Uji pengguna di HP: impor berhasil, Romaji dengan kamus lengkap lolos dan hasilnya lebih baik dari kamus kecil.
- Memori di HP (build debug, `dumpsys meminfo`): Beranda tanpa kamus dimuat Java heap 23,1 MB, native 74,8 MB, PSS total 230,5 MB; tampilan lirik dengan Romaji dan kamus termuat Java heap 62,4 MB, native 42,6 MB, PSS total 277,6 MB. Selisih Java heap sekitar 39 MB sesuai perkiraan prototipe (35 MB); selisih PSS total sekitar 47 MB sudah termasuk tampilan lirik dan pemutaran, jadi biaya kamus sendiri berorde 35 sampai 40 MB (perkiraan, kondisi pembanding tidak identik).
- Waktu muat pertama: perkiraan pengguna sekitar 2 detik; tidak diukur otomatis.
- Pengukuran A/B awal (Romaji mati lalu menyala) tidak membedakan karena pengaturan Romaji tersimpan dari uji sebelumnya, sehingga kamus sudah termuat pada kondisi A.
- Build rilis (R8) 0.9.0 dengan kamus terpasang diuji pengguna di HP: lolos (2026-11-16).
