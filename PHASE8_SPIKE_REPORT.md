# PHASE8_SPIKE_REPORT — Spike 8.0 (laporan sesi 1, sandbox) — 2026-11-15

**Pembaruan audit akhir (§14, 2026-11-15): inferensi H1 terbukti di perangkat untuk Jepang dan Korea; klasifikasi keseluruhan whisper.cpp + H1 = LULUS BERSYARAT. Status di bawah ini adalah catatan sesi 1 (historis) — rujuk §14 untuk keadaan terkini.**

Status (sesi 1, historis): **SPIKE DIMULAI, BELUM SELESAI.** Source Spike dan uji host selesai; **build NDK/Gradle, APK Debug, dan seluruh uji perangkat BELUM dilakukan** karena sandbox tidak memiliki Android SDK, NDK, Gradle, maupun akses Maven (lihat §2). Tidak ada hasil perangkat yang diklaim. Cabang/salinan: `spike-8.0-native` (salinan `Localify_v0.8.1_Spike8.0`); baseline `current_project` (commit `2353aa2`) tidak diubah.

Legenda: **[BUKTI]** ada log/berkas di `spike_evidence/` atau perintah terulang · **[DOK]** dari sumber resmi/tepercaya · **[BELUM]** tidak dijalankan/tidak terbukti.

## 1. Ringkasan per butir permintaan
| # | Butir | Status | Bukti/Catatan |
|---|---|---|---|
| 1 | Verifikasi ABI APK baseline | **[BELUM] tidak bisa** | Tidak ada APK v0.8.1 di sandbox, dan dependency tidak dapat di-resolve (Maven 403) → isi `lib/` tidak dapat diperiksa. Pemeriksaan disiapkan: `scripts/verify_spike_apk.ps1 -Apk … -BaselineApk …`. **Konsekuensi:** `abiFilters` TIDAK dipasang (semua ABI NDK dibangun) sehingga tidak ada ABI yang dilepas |
| 2 | Kunci tag/commit/SHA-256 whisper.cpp | **SELESAI** (dengan catatan) | §4 |
| 3 | Integrasi native minimum dengan toolchain T1 | **Kode selesai; build NDK [BELUM]** | §5–§6; uji host lulus |
| 4 | Uji satu proses (T7) tanpa mengubah playback | **[BELUM]** (butuh perangkat) | Tidak ada perubahan pada `MusicService`/playback; protokol uji §8 |
| 5 | Kerja hanya di salinan Spike | **Terpenuhi** | baseline tidak diubah (§9) |

## 2. Lingkungan sandbox (fakta yang diperiksa)
- Ada: g++/gcc 13.3, clang, CMake 3.28.3, Ninja, JDK 21 (hanya header JNI dipakai), git (akses GitHub baca).
- **Tidak ada**: Android SDK, NDK, Gradle/wrapper distribusi (services.gradle.org → HTTP 403), Google Maven & Maven Central (403), `dl.google.com` (403), Kotlin compiler, toolchain cross arm64, qemu.
- Akibat: `gradlew assembleDebug`, kompilasi Kotlin, kompilasi NDK/arm64, `zipalign`, `aapt2`, `llvm-objdump`, dan instal APK **tidak dapat dijalankan** di sini.

## 3. ABI baseline dan kebijakan Opsi B (T9)
- **Tidak terverifikasi** isi `lib/` APK v0.8.1. Hipotesis [BELUM terbukti]: dependency transitif Compose/AndroidX bergrafik dapat membawa `.so`; jika ya, aplikasi sudah terikat pada kumpulan ABI tertentu.
- Keputusan Spike (konservatif, tanpa mengubah dukungan): `app/build.gradle.kts` **tanpa `abiFilters`** → AGP membangun semua ABI yang dibangun NDK r27 (armeabi-v7a, arm64-v8a, x86, x86_64). `CMakeLists.txt`: engine hanya bila `ANDROID_ABI == arm64-v8a`; ABI lain = stub (`nativeEngineAvailable()==0`, init/transkripsi → `UNSUPPORTED`).
- **Wajib dijalankan di PC sebelum rilis apa pun:** `.\scripts\verify_spike_apk.ps1 -Apk <spike debug apk> -BaselineApk <apk v0.8.1>` → bandingkan daftar `lib/` dan `native-code` sebelum/sesudah. Bila baseline ternyata hanya subset ABI, `abiFilters` dapat diisi persis dengan subset itu (keputusan teknis kecil, dicatat).
- Perilaku instal pada perangkat 32-bit nyata & emulator x86_64: **[BELUM] tidak diuji** (tidak ada perangkat/emulator di sandbox).

## 4. Penguncian whisper.cpp [BUKTI: `third_party/whisper.cpp/VENDOR_LOCK.md`]
| Butir | Nilai |
|---|---|
| Sumber | github.com/ggml-org/whisper.cpp |
| Rilis | **v1.9.5 — ditandai "Latest" pada halaman rilis resmi (06 Oct)** [DOK]; tag git `v1.9.5` ada (`git ls-remote --tags`); v1.9.4 (11 Sep) sebelumnya |
| Konflik C7 (1.9.3 vs 1.8.6) | **Selesai**: kedua angka usang; sumber resmi kini v1.9.5. (Catatan: P-22 menyebut v1.9.3 sebagai teratas saat riset sebelumnya; tag sekarang sampai v1.9.5) |
| Commit SHA | `d1be6fde11ac6e0407606b4e42fe72d34add8037` (2026-10-06, "whisper : bump version to 1.9.5 (#4102)") |
| Tree SHA | `6fe2755682242a5c01aba65a22b3c0305d747841` |
| SHA-256 arsip | `git archive --format=tar` seluruh commit = `25c41e3350f76e92c636d76d940414c7cc7a33ff1ae4ac6cefb0b27a2680fbd0` (41.697.280 B). **Bukan** hash tarball GitHub (unduhan 403 dari sandbox) — dihitung lokal dari klon |
| SHA-256 subset vendor | `2c8673deffac7fb67c83119d91d9b376d32461d3393d32ad9996a3a30b3d6f10` (1456 berkas, 24.432.640 B; tidak ada berkas dimodifikasi) |
| Lisensi | MIT [BUKTI: `LICENSE`] |
| CMake minimum (diperiksa di tag) | root `CMakeLists.txt`: `3.5`; `ggml/CMakeLists.txt`: `3.14...3.28`; `src/` dan `ggml/src/`: tidak ada `cmake_minimum_required` sendiri. **CMake 3.22.1 (pin) ≥ semuanya** ✔ [BUKTI: grep] |
| Standar | C++17 (root & ggml), C11 (ggml) [BUKTI: grep] |
| Format model | `GGML_FILE_MAGIC = 0x67676d6c`, `GGML_FILE_VERSION = 2` (`ggml/include/ggml.h`) |
| API terverifikasi di `whisper.h` | `whisper_init_from_file_with_params`, `whisper_full(_default_params)`, `whisper_full_params.abort_callback`/`progress_callback`/`n_threads`/`language`/`no_context`/`token_timestamps`, `whisper_full_get_segment_t0/t1/text`, `whisper_context_params.use_gpu/flash_attn` |
Menutup item P-22 §10: minimum CMake di tag terkunci (terukur), nama field `whisper_full_params`, magic GGML.

## 5. Artefak model (P-22 §3.4A) — **NILAI PEMBANDING TERCATAT, BELUM TERVERIFIKASI**
Tidak ada model diunduh (aturan). Nilai di bawah dibaca dari halaman resmi `huggingface.co/ggerganov/whisper.cpp` (hasil pencarian) dan **tidak boleh dianggap terverifikasi** sampai dicocokkan dengan hash lokal berkas yang diuji.
| ID | Berkas | SHA-256 tertulis di halaman resmi (64 heksadesimal) | Ukuran | Status |
|---|---|---|---|---|
| H1 | `ggml-base-q5_1.bin` | `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898` (halaman blob `refs/pr/14`; pointer LFS di commit `d148abaa…` untuk nama lama `ggml-model-whisper-base-q5_1.bin` menulis `oid sha256` sama + `size 59707625`) | "59.7 MB" di halaman; **59.707.625 B hanya dari pointer nama lama** | **Belum terverifikasi untuk berkas `main`**; byte pasti berkas yang diuji belum ada |
| S1 | `ggml-small-q5_1.bin` | `ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb` (blob pada revisi `c521a4b0…`) | "190 MB" (byte pasti tidak tertulis) | **Belum terverifikasi** |
Langkah wajib saat model diunduh pengguna: hitung `certutil -hashfile <berkas> SHA256`, bandingkan dengan tabel **dan** nilai yang ditampilkan `SpikeActivity` saat impor; catat byte dan revisi repo yang diunduh. Lisensi: halaman resmi menandai `license: mit` untuk repositori; **lisensi artefak per berkas belum diperiksa** [BELUM]. Fragmen parsial lama `422f1ae4…8898` sudah dihapus dari tabel desain (sel kini "BELUM TERSEDIA"); nilai penuh di atas hanya dicatat di laporan ini sebagai pembanding, bukan di tabel referensi.

## 6. Integrasi native minimum (kode) dan uji host
Berkas: `app/src/main/cpp/{CMakeLists.txt, localify_whisper_core.{h,cpp}, localify_whisper_jni.cpp}`, `WhisperNative.kt`, debug `SpikeActivity.kt` + `src/debug/AndroidManifest.xml`, `tests_host/`.
- Kontrak: `engine_available`, `engine_info`, `check_header`, `init` (+penjaga), `transcribe` (abort via flag atomik, progres), `cancel`, `free`, segmen. Hanya satu transkripsi aktif per konteks (`BUSY`).
- **Uji host (x86_64, g++ 13.3, CMake 3.28.3) — hasil aktual:**
  - Stub (tanpa engine): 7/7 pemeriksaan lulus [BUKTI `spike_evidence/host_stub_run.log`].
  - Engine whisper.cpp v1.9.5 dikompilasi dan ditautkan tanpa peringatan terbaca (`grep -ci warning` = 0 pada log build) [BUKTI `host_engine_build.log`]; 8/8 pemeriksaan lulus [BUKTI `host_engine_run.log`].
  - Sintaks JNI lolos `g++ -fsyntax-only -Wall -Wextra` dengan header JNI JDK 21.
  - **Yang TIDAK diuji:** inferensi nyata (tidak ada model), kecepatan/RTF/RAM, latensi batal, kompilasi Kotlin, kompilasi NDK/clang untuk arm64/armv7, tautan `-z max-page-size=16384`.
- **Temuan F-1 (penting untuk Phase 8):** whisper.cpp v1.9.5 menerima berkas yang hanya berisi magic GGML benar + isi kosong: mencetak "WARN no tensors loaded from model file - assuming empty model for testing" dan mengembalikan konteks non-null (n_vocab=0). **Init sukses bukan bukti model valid.** Penjaga `whisper_n_vocab() > 0` ditambahkan; validasi model produksi wajib bertumpu pada SHA-256 + ukuran (P-22 §3.4) di atas pemeriksaan init.
- Temuan F-2 (informasi): konfigurasi default ggml memuat `flash attn = 1` pada log init; efek ke kecepatan/RAM di arm64 belum diukur.
- Konfigurasi arm64 ggml memakai `GGML_NATIVE=OFF` (tanpa `-march` perangkat-spesifik); dampak performa belum diukur.
- **Kode Kotlin belum pernah dikompilasi** (tidak ada kompiler). Risiko salah ketik/API ada; akan muncul pada `assembleDebug` di PC.

## 7. Yang harus dijalankan di PC (urutan)
1. Pasang NDK `27.3.13750724` dan CMake `3.22.1` (SDK Manager). Buka salinan Spike; `gradlew :app:assembleDebug` (JDK 17/21, Gradle sesuai wrapper baseline 9.6.0). Catat log lengkap di `BUILD_NOTES.md`. Jika gagal, kirim log — jangan menandai lulus.
2. `.\scripts\verify_spike_apk.ps1 -Apk app\build\outputs\apk\debug\app-debug.apk -BaselineApk <apk v0.8.1>`: harapan (belum terbukti): `lib/` memuat isi baseline (jika ada) + `liblocalify_whisper.so` pada tiap ABI; tanpa INTERNET; zipalign 16 KB OK; LOAD align `2**14` (arm64).
3. Pasang APK di X6815D; buka ikon **Localify Spike 8.0**; "Info engine": harapan `ABI=arm64-v8a`, `engine tersedia=1`, info CPU (NEON/dotprod/i8mm…) → **catat fitur CPU nyata**.
4. Unduh sendiri `ggml-base-q5_1.bin` (dan `small`); hitung SHA-256 dengan `certutil`; impor lewat SAF; cocokkan.
5. Siapkan WAV 16 kHz mono PCM16 (ffmpeg); jalankan §8 dan protokol P-19 (§11A DECISIONS/PHASE8 desain). Simpan `files/spike_log.txt` (via Device Explorer/adb) sebagai bukti.

## 8. Protokol uji satu proses (T7) — manual
Putar musik dari Localify (playback utama) → buka Spike → muat model → transkripsi lagu panjang. Catat: apakah audio putus/terhenti; waktu muat model; `VmHWM/PSS` sebelum-muat/setelah-muat/setelah-transkripsi; kill proses (OOM) bila terjadi; latensi dari tombol Batal ke "CANCELLED" (ulang ≥3×); ulangi bila layar mati. Hasil → bagian ini diisi pada sesi berikutnya. Saat ini: **[BELUM] tidak diuji**.

## 9. Integritas baseline
Direktori `current_project` (baseline) tidak ditulis selama Spike. Perubahan seluruhnya di `Localify_v0.8.1_Spike8.0`. File non-dokumen baseline yang dimodifikasi di salinan Spike: hanya `app/build.gradle.kts` dan `app/proguard-rules.pro`; `AndroidManifest.xml` utama **tidak** diubah.

## 10. Keterbatasan dan risiko terbuka
Build/APK tidak ada; ABI baseline tidak diketahui; Kotlin tidak terkompilasi; tidak ada uji arm64/NDK; tidak ada model → tidak ada data RTF/RAM/kualitas; WorkManager/FGS tidak termasuk Spike (8.4); uji API 34/35 tidak mungkin di X6815D; hash model berstatus pembanding; tidak ada runtime 16 KB (P-20).

## 11. Rekomendasi langkah berikutnya
1. Jalankan §7 di PC dan kirim log `assembleDebug` + keluaran `verify_spike_apk.ps1` + `spike_log.txt`. 2. Saya memperbaiki galat kompilasi (Kotlin/CMake) yang muncul. 3. Setelah build Debug sukses dan model terverifikasi, lanjut G1–G9 (P-19) dan isi laporan ini dengan data nyata. Keputusan model final/engine final tetap pada Anda setelah data ada.

---
## 12. Sesi 2 (2026-11-15) — "MUAT GAGAL: KODE_513919664" di X6815D: akar masalah dan perbaikan

**Status: akar masalah teridentifikasi dan diperbaiki di source; perbaikan BELUM terbukti di perangkat** (APK tidak dapat dibangun di sandbox). Masalah baru boleh dinyatakan selesai setelah H1 termuat **dan** menjalankan inferensi di X6815D.

### 12.1 Jalur pemuatan (ditelusuri)
UI tombol "3. Muat model" → `SpikeActivity.loadModel()` → `WhisperNative.nativeCheckHeader(path)` → `WhisperNative.nativeInit(path)` → JNI `nativeInit` → `lw::init` → `whisper_init_from_file_with_params` (+ penjaga `n_vocab`) → pointer `lw::Ctx*` dikembalikan sebagai `jlong`.

### 12.2 Akar masalah B-1 (bug kode Spike sesi 1 — bukan model, RAM, format, atau whisper.cpp)
- Sesi 1 menumpangkan dua arti pada nilai balik `nativeInit`: "pointer (>0) atau kode galat negatif", dan Kotlin menguji `h > 0L`; bila tidak, mencetak `codeName(h.toInt())` → `KODE_<n>`.
- Di Android 11+ arm64 pointer heap diberi tag pada byte teratas (Tagged Pointers; umumnya `0xb4…`) → sebagai `jlong` bertanda nilainya **negatif**. Muat yang **berhasil** dicap gagal; `KODE_…` = 32 bit bawah pointer.
- Arti kode: kode sah hanya `0` s.d. `-8` (`lw::Code`). Nilai lain apa pun (`KODE_513919664`, dan kode berbeda pada percobaan lain) = potongan alamat pointer, bukan galat.
- Bukti dari log perangkat (`spike_evidence/s2_device_log_BEFORE_fix_user_report.txt`): (a) 513919664 = `0x1EA1CAB0`, kelipatan 16 (ciri alamat malloc), di luar rentang kode; (b) kode berubah antar percobaan; (c) native PSS 14.818 → 115.922 kB padahal semua jalur gagal native membebaskan konteks → model benar-benar termuat; (d) 421 ms = muat penuh.
- Bukti host: uji JNI membuktikan aritmetika (`0xb40000781ea1cab0L < 0`, `toInt() == 513919664`). **Belum terbukti langsung:** nilai tag di X6815D — akan terlihat pada baris `MUAT OK … handle=0x… (sebagai Long: NEGATIF)` setelah perbaikan.
- Dampak ikutan: handle dibuang → **bocor ±100 MB native per percobaan** sampai proses mati (menjelaskan kenaikan PSS). Bukan kebocoran di whisper.cpp.

### 12.3 Yang diperiksa dan TIDAK ditemukan bermasalah (sebatas bukti yang ada)
| Hal | Hasil |
|---|---|
| Path/akses berkas | `cek header: OK` di perangkat = berkas terbuka dan terbaca dari `noBackupFilesDir`; diagnostik baru mencetak path/ukuran/`canRead` |
| Format/kuantisasi H1 vs v1.9.5 | Tidak ada bukti masalah: memori naik sesuai muat penuh. **Belum terbukti positif** sampai log native perangkat menampilkan parameter model dan inferensi berjalan |
| Parameter muat | `whisper_context_default_params()` + `use_gpu=false`; tidak diubah |
| ABI/alignment | Library termuat dan engine=1 di arm64-v8a; 16 KB tidak relevan di perangkat 4 KB ini (P-20 tetap terbuka) |
| RAM | Bukan penyebab; namun kebocoran B-1 dapat memicu tekanan memori bila tombol ditekan berulang |

### 12.4 Perubahan (hanya berkas Spike)
1. `nativeInit`: `0` = gagal, selain 0 = handle; tidak ada lagi kode galat pada nilai balik. Kotlin: semua uji `> 0L`/`<= 0L` → `!= 0L`/`== 0L`.
2. Diagnostik: `whisper_log_set` menangkap log asli whisper.cpp/ggml ke buffer (ekor 16 KB) + logcat tag `LocalifyWhisper`; `nativeLastError()`, `nativeLastLog()`, `nativeClearLog()`; layar uji mencetak log native setelah muat dan saat transkripsi gagal, plus handle heksadesimal.
3. Lifecycle: `onDestroy` kini membatalkan **dan membebaskan** konteks (sebelumnya hanya membatalkan); `try/catch` C++ di `init`/`whisper_full` agar exception tidak menembus JNI; jalur gagal selalu `whisper_free`.
4. Pencegahan crash berikutnya (ditemukan saat audit, belum pernah terpicu): teks segmen kini lewat `byte[]` UTF-8 (`nativeSegTextUtf8`) — `NewStringUTF` dapat abort pada karakter 4-byte/UTF-8 terpotong.

### 12.5 Uji yang benar-benar dijalankan (host x86_64) — `spike_evidence/s2_*`
- Inti: stub 7/7, engine 9/9.
- **JNI asli di JVM host** (`-Xcheck:jni`, cermin Java `tests_host/jni`): 8/8 lulus — berkas hilang/magic salah/model kosong → handle 0 + kode benar; log asli whisper.cpp tertangkap ("no tensors loaded…"); 300× init gagal: RSS +1.760 kB (tiap init mengalokasi ±40 MB → tidak bocor); model uji vocab-only dari repo whisper.cpp (`models/for-tests-ggml-base.bin`, bukan H1) → handle ≠ 0; 100 siklus muat/bebas: RSS +200 kB.
- Catatan F-1b: berkas vocab-only itu lolos penjaga `n_vocab > 0` → penjaga bukan validasi model; SHA-256 + ukuran tetap wajib.

### 12.6 Belum dapat dilakukan di sini
Build APK Debug (tanpa SDK/NDK/Gradle); kompilasi Kotlin (perubahan `SpikeActivity`/`WhisperNative.kt` belum pernah dikompilasi); muat H1; inferensi; perilaku pointer ber-tag nyata; kebocoran di perangkat.

### 12.7 Verifikasi di perangkat (kriteria selesai)
Build `assembleDebug` dari source s2 → **matikan paksa aplikasi lama** (membuang ±100 MB/percobaan yang bocor) → pasang → Muat. Harapan: `MUAT OK … handle=0x… (sebagai Long: NEGATIF)` + log native berisi parameter model (`n_vocab = 51865`, `type … (base)`, `ftype`, dst.). Lalu pilih WAV → Transkripsi → harus keluar segmen. Muat→Bebaskan beberapa kali: native PSS harus kembali mendekati awal. Kirim `spike_log.txt`. Jika tetap gagal, log native kini memuat pesan asli whisper.cpp.


## 13. Sesi 3 (2026-11-15) — inferensi H1 "diam": investigasi, log progres, pemilih bahasa/thread

**Status: instrumentasi + pemilih ditambahkan dan diuji di host; AKAR PENYEBAB KELAMBANAN DI PERANGKAT BELUM TERBUKTI.** Yang ada baru bukti dari source + hipotesis yang dapat diuji dengan log baru. Inferensi H1 belum terbukti berhasil.

### 13.1 Fakta dari source/log (bukan dugaan)
| Pertanyaan | Temuan |
|---|---|
| Mengapa tidak ada log setelah `TRANSKRIPSI mulai`? | `nativeTranscribe` blocking di thread kerja; `progress_cb` (sesi 2) hanya menyimpan angka atomik; tidak ada thread/log yang membacanya. Whisper hanya memanggil callback progres sekali per jendela ±30 s, dan `print_*` dimatikan. Jadi "diam" = **tidak ada instrumentasi**, bukan bukti macet. |
| `lang=id` dari mana? | Hardcode pada tombol `"5. Transkripsi (id)"` → `transcribe("id")` di `SpikeActivity`. Bukan default engine, bukan auto-deteksi. Model diperintahkan memakai Indonesia pada audio Jepang. |
| `threads=7` dari mana? | `availableProcessors() - 1` di `SpikeActivity`; tidak ada pemilihan. Dimensity 920 = 2×Cortex-A78 + 6×Cortex-A55 (heterogen). |
| Audio 278 s diproses benar? | Pemuat WAV mengisi `FloatArray` 16 kHz penuh (278,29 s → 4.452.640 sampel; terlihat di log WAV OK). JNI meneruskan seluruh array (`GetFloatArrayElements`, `JNI_ABORT`). Tidak ada pemotongan di kode Spike; whisper.cpp membagi per jendela 30 s. |
| Deadlock? | Tidak ada bukti dan tidak ada jalur kunci yang bertumpuk: `transcribe` hanya memegang flag atomik; mutex log hanya dipegang sebentar saat append. Pembacaan statistik dari thread lain tidak mengambil kunci whisper. |
| Flag CPU native | Build memakai `GGML_NATIVE=OFF` tanpa `GGML_CPU_ARM_ARCH`/`ALL_VARIANTS` → `ggml/src/ggml-cpu/CMakeLists.txt` hanya menambahkan `-mfp16-format=ieee`; tidak ada `-march` → clang NDK memakai baseline armv8-a **tanpa dotprod/fp16/i8mm**. Dimensity 920 mendukung ARMv8.2 (dotprod, fp16), jadi kernel kuantisasi kemungkinan jauh lebih lambat dari potensi. **Belum terukur**; `engine_info()` (tombol 1) akan menampilkan fitur CPU yang dikompilasi. |
| Pembatalan | `abort_cb` membaca flag atomik dan dipanggil whisper/ggml selama komputasi; diuji di host (§13.4). Latensi batal nyata di perangkat belum diukur. |
| Resource native | `free_ctx` membebaskan konteks; run kedua diblok `BUSY`; flag `running` selalu dilepas; try/catch di sekitar `whisper_full`. Diuji di host: setelah batal, run ulang berjalan; 100 siklus muat/bebas tanpa pertumbuhan RSS berarti. |

### 13.2 Hipotesis kelambatan (urut kemungkinan; SEMUA belum terbukti — log baru dirancang untuk membedakannya)
1. **Bahasa salah (`id` pada audio Jepang):** model dipaksa ke Indonesia → keluaran sampah/berulang → `logprob`/`entropy` buruk → **fallback suhu** (hingga 5 percobaan decode ulang per jendela). Terlihat di `fallbacks = N p` pada `whisper_print_timings` dan `langkah-decode` yang melonjak.
2. **Kernel baseline armv8-a** (tabel di atas) → encode per jendela jauh lebih lama. Terlihat di `encode time` per jendela dan selang antar baris `encoder jendela #N`.
3. **7 thread pada 2 big + 6 little:** thread yang jatuh ke core A55 memperlambat sinkronisasi barrier. Terlihat dari `core-eq` (CPU/wall) yang jauh di bawah 7 dan dari perbandingan 4 vs 7 thread. Tidak boleh disimpulkan tanpa pengukuran.
4. Model besar untuk perangkat ini (H1): hanya relevan bila 1–3 dikesampingkan.

### 13.3 Perubahan (hanya berkas Spike)
- **Native (`localify_whisper_core.cpp/.h`, JNI, `WhisperNative.kt`):** callback murah — `encoder_begin` (hitung jendela + log), `progress` (log, nilai dijepit 0..100), `new_segment` (log segmen/waktu audio), `logits_filter` (hanya `atomic++` per langkah decode, tanpa log/kunci); log `whisper_full MULAI/SELESAI` (bahasa, threads, durasi, wall, CPU proses & `core-eq`, jendela, langkah-decode, segmen, bahasa terpakai, RSS); `whisper_print_timings` (sample/encode/decode/batchd/prompt + **jumlah fallback**) lewat log callback; `whisper_reset_timings` sebelum run; validasi kode bahasa (`BAD_ARG` + log bila tak dikenal, tidak jatuh diam-diam); fungsi baru `nativeRunStats(handle)` (satu baris statistik, aman dari thread lain). Semua ke buffer `nativeLastLog` + logcat `LocalifyWhisper`.
- **`SpikeActivity` (debug):** pemilih **bahasa** (id / ja / ko / en / auto) dan **threads** (default lama, 1,2,3,4,6); **heartbeat tiap 5 s** selama transkripsi: `elapsed`, `cpu`, `prog`, `jendela`, `langkah-decode`, `segmen`, `sejak-callback`, CPU proses (/proc), memori; log native ditampilkan otomatis setelah run (berhasil maupun gagal); heartbeat dihentikan di `finally`. Dua tombol lama (id/auto) diganti satu tombol "5. Transkripsi" yang memakai pilihan.
- **Default TIDAK diubah diam-diam:** pilihan awal tetap bahasa `id` dan threads = cores−1 (perilaku lama), kini terlihat di label dan log. **Rekomendasi (butuh keputusan Anda):** untuk audio Jepang pilih `ja` (atau `auto`); untuk produksi Phase 8 bahasa harus berasal dari pilihan pengguna/deteksi, bukan hardcode.
- **Tidak diubah:** model H1, flag build/CMake, jumlah thread default, dependency, manifest, source Phase 1–7. Perubahan flag ARM hanya **usulan** (13.6).

### 13.4 Uji yang benar-benar dijalankan (host x86_64; `spike_evidence/s3_*`)
- Inti stub 7/7; inti engine 21/21 (model uji vocab-only, **bukan H1**): bahasa tak dikenal → `BAD_ARG`; log MULAI/SELESAI; `run_stats` saat berjalan (`running=1`, `core-eq≈1,9` dengan 2 thread); run kedua → `BUSY`; batal dari thread lain → `CANCELLED` (latensi 1161 ms pada encoder host); run ulang setelah batal → OK.
- JNI asli di JVM (`-Xcheck:jni`): 13/13 — termasuk `nativeRunStats` dari thread lain, batal, bahasa tak dikenal; RSS stabil.
- `g++ -fsyntax-only -Wall -Wextra` inti (mode stub) dan JNI: bersih.
- **Catatan jujur:** model uji tidak punya tensor → keluaran sampah; progres mentah whisper sempat 1507% pada tes itu (nilai dari posisi seek sampah) — itu sebabnya nilai kini dijepit. Tes ini membuktikan **jalur kode/logging/pembatalan**, bukan kecepatan atau akurasi inferensi.

### 13.5 Belum dapat dilakukan di sini
Build APK Debug (tanpa SDK/NDK/Gradle); kompilasi Kotlin (`SpikeActivity.kt`, `WhisperNative.kt` diubah dan **belum pernah dikompilasi** — tinjau manual saja); inferensi H1; pengukuran kecepatan/CPU/suhu di X6815D; latensi batal nyata; pengaruh 4 vs 7 thread; pengaruh bahasa.

### 13.6 Prosedur uji di perangkat (kriteria)
1. Bangun APK dari source s3; matikan paksa aplikasi lama; pasang; Info engine (catat baris CPU), Muat H1, pilih WAV 278 s.
2. **Uji A (pembanding bahasa):** bahasa `ja`, threads default → baca heartbeat: apakah `langkah-decode`/`segmen` bertambah; catat `fallbacks` dan `encode time` pada log akhir. Ulangi dengan `id` hanya bila perlu pembanding (boleh dibatalkan setelah 60 s).
3. **Uji B (threads):** `ja` dengan 4 thread vs default; bandingkan wall dan `core-eq`.
4. Bila encode per jendela tetap sangat lambat pada `ja`: evaluasi flag `GGML_CPU_ARM_ARCH`/varian runtime sebagai **proposal terpisah** (risiko SIGILL pada perangkat armv8.0; P-22 melarang `-march` spesifik perangkat tanpa deteksi runtime) — tidak dilakukan di sesi ini.
5. Kirim: log Spike (`filesDir/spike_log.txt`), logcat `LocalifyWhisper`, hasil segmen. Sebuah inferensi baru boleh disebut berhasil bila log menunjukkan `whisper_full SELESAI rc=0` dengan segmen berisi teks.


## 14. Audit akhir Spike 8.0 (2026-11-15) — berdasarkan hasil perangkat yang dilaporkan pengguna
Hanya dokumentasi: tidak ada source diubah, Phase 8 tidak dimulai, tidak ada pengujian ulang diminta. Sumber data: `spike_evidence/s3_device_results_user_report.txt` (laporan pengguna, **bukan log mentah**; log asli ada di perangkat).

### 14.1 Data perangkat (apa adanya) dan catatan pembacaan
| # | Sel | Hasil | Waktu | RSS | Segmen |
|---|---|---|---|---|---|
| 1 | whisper.cpp v1.9.5 × H1 (base-q5_1) × `ja`, 7 thread | inferensi selesai | 1.319 detik | 572 MB | 43 |
| 2 | idem × `ja`, 4 thread | inferensi selesai | 1.797 detik | 503 MB | 43 |
| 3 | idem × `ko`, 7 thread | inferensi selesai | 1.844 detik | 575 MB | 90 |

Catatan pembacaan (tidak mengubah status PASS inferensi):
- **Satuan waktu:** "1.319 detik" saya baca dengan pemisah ribuan Indonesia = **1319 s (±22 mnt)**. Bila harfiah 1,319 s, RTF = 0,005 (200× waktu nyata) — tidak masuk akal untuk base-q5_1 di CPU ini dan bertentangan dengan pengamatan sesi 3 ("diam"). Angka ms pada baris `TRANSKRIPSI selesai` di log menjadi penentu; ini pemeriksaan pembacaan, bukan uji ulang.
- **Durasi audio:** hanya klip Jepang 278,29 s yang tercatat di sesi sebelumnya; **diasumsikan klip yang sama** untuk #1–#2. Durasi klip Korea **tidak dilaporkan**. Dengan asumsi itu: RTF inferensi (waktu ÷ durasi) ≈ **4,74** (#1), **6,46** (#2); #3 tidak dapat dihitung. RTF > 1 = lebih lambat dari waktu nyata. Angka ini **informatif** (A7: RAM/RTF BELUM DINILAI).
- 7 thread lebih cepat dari 4 thread sebesar ×1,36 (1797/1319) pada **satu sampel tiap sel**: tidak menyimpulkan thread optimal. RSS lebih besar pada 7 thread (572 vs 503 MB).
- 43 segmen identik pada 4 dan 7 thread hanya menunjukkan jumlah sama; **isi teks tidak dilaporkan** sehingga kesamaan/kualitas teks tidak dapat dinilai. 90 segmen pada Korea **tidak dapat ditafsirkan** (durasi dan isi tidak diketahui; bisa baris halus, bisa pengulangan).
- RSS (bukan `VmHWM`/PSS sesuai A4) dan tanpa pemisahan sebelum/sesudah muat; satu urutan RSS 572→503→575 MB tidak menunjukkan pertumbuhan, tetapi urutan konfigurasi dan apakah satu proses tidak dilaporkan → **bukan bukti bebas kebocoran**.

### 14.2 Audit per gerbang (G1–G9, §11A.6) dan kriteria terkait
Legenda: **PASS** = terbukti oleh data/artefak yang ada · **CONDITIONAL PASS** = terbukti sebagian, syarat tertulis · **FAIL** = gagal · **BELUM DIUJI** = tidak ada bukti.
| Gerbang | Status | Dasar bukti | Catatan/batasan |
|---|---|---|---|
| G1 offline | **CONDITIONAL PASS** | Manifest utama dan debug tanpa `INTERNET` (diperiksa dari source); tidak ada kode jaringan; model via SAF (K6) | Manifest **gabungan** APK (dependency) dan uji mode pesawat **tidak dilaporkan** → BELUM DIUJI (dicakup `verify_spike_apk.ps1` bagian izin) |
| G2 library native termuat di `arm64-v8a` | **PASS** | Model H1 termuat, inferensi jalan di X6815D | Hanya 1 perangkat (K3) |
| G3 impor SAF + SHA-256 | **CONDITIONAL PASS** | Impor SAF dan muat H1 berhasil (model utuh terbaca) | **Perbandingan SHA-256** dengan nilai acuan (§5, `422f1ae4…8898`) **tidak dilaporkan** → integritas BELUM TERVERIFIKASI; aplikasi tidak membandingkan otomatis |
| G4 format → PCM | **CONDITIONAL PASS** | WAV PCM16 16 kHz mono terbaca (loader Spike) | Hanya WAV; MP3/FLAC/M4A/OGG/OPUS **BELUM DIUJI** (tidak ada jalur MediaCodec di Spike; jalur ini bagian Phase 8) → klaim format dibatasi ke WAV |
| G5 inferensi selesai tanpa crash per bahasa | **PASS** untuk `ja` dan `ko`; **BELUM DIUJI** untuk `id`, `en` | Data §14.1 (#1–#3) | n = 2 konfigurasi (ja), 1 (ko); A3 minta ≥3 ulangan per skenario → **tidak terpenuhi**. "Teks tersimpan" tidak berlaku di Spike (tanpa repositori) → lihat G9 |
| G6 stabilitas (urutan §11A.2) | **CONDITIONAL PASS** (sebagian) | 3 run selesai tanpa crash/ANR yang dilaporkan | Tidak ada bukti: ulangan tanpa restart terukur, klip terpanjang selain 278 s, latar/layar mati, **latensi batal** (tombol ada; angka tidak dilaporkan), proses dibunuh (butuh WorkManager = Phase 8), berkas rusak. BELUM DIUJI |
| G7 lisensi | **CONDITIONAL PASS** | whisper.cpp MIT (`LICENSE` ter-vendor, `VENDOR_LOCK.md`); halaman resmi model menandai MIT [DOK, sekunder] | Lisensi **artefak** H1 dan sumber unduhan belum diverifikasi primer (sisa P-21) |
| G8 16 KB statis | **BELUM DIUJI (pada artefak)** | Konfigurasi ada: NDK r27d + `-Wl,-z,max-page-size=16384` di `CMakeLists.txt`; AGP 8.7.3 (`.so` tak terkompresi) [DOK P-22 §3] | Hasil `zipalign -c -P 16` dan `llvm-objdump -p … LOAD` (align 2**14) pada APK/`.so` nyata **tidak dilaporkan**. Konfigurasi ≠ bukti. Skrip siap: `scripts/verify_spike_apk.ps1` |
| G9 UTF-8 sampai repositori lirik | **BELUM DIUJI** | Jalur JNI aman-UTF-8 (`byte[]`) diuji di host; teks JP/KR tampil di log Spike (tidak dilaporkan rusak) | Repositori lirik Phase 5 tidak dipakai di Spike (T10) → verifikasi menjadi gerbang penerimaan Phase 8 |
| K4 runtime 16 KB | **BELUM DIUJI — tak dapat diuji** | Android 13 tidak mendukung mode 16 KB | P-20 tetap terbuka; dipisahkan dari statis sesuai K4. Bukan kegagalan |
| P-22 T9 (ABI baseline) | **BELUM DIUJI** | `abiFilters` tidak dipakai (Opsi B) | Isi `lib/` APK baseline v0.8.1 vs Spike belum dilaporkan |
| P-22 T7 (satu proses) | **PASS (terbatas)** | Inferensi di proses utama, tidak ada crash dilaporkan | Dampak pada playback bersamaan **tidak diuji** (tidak ada pemutaran saat inferensi) |
| P-22 T1/T2 (toolchain, whisper.cpp) | **PASS** | APK Debug terbangun oleh pengguna, library termuat, engine=1, whisper.cpp v1.9.5 terkunci | Build **Release** untuk Spike tidak dilaporkan; angka dari build debug (A3 minta non-debuggable untuk angka resmi) |
| P-19 A3 ≥3 ulangan | **BELUM TERPENUHI** | n=1 per sel | |
| P-19 A5 L1/L2 | **L1 PASS (dokumen); L2 BELUM DIUJI** | L1 §11A.4; L2 butuh pemeriksaan aksara/`�` pada teks | Segmen ada, isi tidak dilaporkan |
| P-19 A7 RAM/RTF | **BELUM DINILAI** (sengaja) | Data mentah §14.1 | Menunggu batas dari pengguna (Tahap 2) |
| P-19 A9 manifes audio | **BELUM DIUJI/TIDAK ADA** | Sumber, lisensi, SHA-256 audio uji tidak tercatat | Klip diduga milik pengguna (bukan sumber A1); sah sebagai uji teknis, **bukan** uji kualitas (K1) |
| P-19 A6 unit timestamp | **BELUM DIUJI** | `token_timestamps=false`; hanya timestamp segmen | Tidak ada klaim per-kata/karakter |

### 14.3 Keterbatasan kualitas transkripsi dan jumlah sampel
- **Kualitas transkripsi tidak dinilai.** Tidak ada teks acuan, tidak ada CER/WER (L3 opsional), isi segmen tidak dilaporkan. "PASS" = inferensi selesai dan menghasilkan segmen — **bukan** teks benar. Pada audio berbahasa lain dari pilihan, whisper dapat menghasilkan keluaran meyakinkan namun salah; segmen banyak ≠ akurat.
- **Ucapan ≠ nyanyian** (Penegasan A7): bila klip adalah lagu, hasil tidak mewakili kualitas lirik; bila ucapan, tidak membuktikan nyanyian. Jenis klip tidak dilaporkan.
- **Sampel:** 3 run, 1 perangkat, 1 model (H1), 1 mesin, 2 bahasa (ja, ko), 1 klip per bahasa, tanpa ulangan, build debug. Tidak ada statistik; perbedaan 4 vs 7 thread tidak dapat digeneralisasi. Bahasa `id`/`en`, model S1 (small), sherpa-onnx, format non-WAV: tidak diuji.
- Nyanyian Indonesia tetap **[U]** (R-5); tidak ada klaim.

### 14.4 Klasifikasi per sel (A7: per sel, bukan satu vonis)
| Sel | Klasifikasi |
|---|---|
| whisper.cpp × H1 × ja (WAV 16 kHz mono) | **CONDITIONAL PASS** |
| whisper.cpp × H1 × ko (WAV 16 kHz mono) | **CONDITIONAL PASS** |
| whisper.cpp × H1 × id / en | **BELUM DIUJI** |
| whisper.cpp × S1 (small) | **BELUM DIUJI** (Phase 8 / opsional) |
| sherpa-onnx (pembanding, opsional) | **BELUM DIUJI** |
| Format selain WAV (MP3/FLAC/M4A/OGG/OPUS) | **BELUM DIUJI** |
| 16 KB runtime | **BELUM DIUJI (tak dapat diuji di Android 13; P-20)** |
Tidak ada sel **FAIL**. Tidak ada sel **PASS** penuh karena LULUS mensyaratkan batas RAM/RTF yang disetujui (Tahap 2) dan semua gerbang terpenuhi.
**Syarat tertulis LULUS BERSYARAT (butuh persetujuan pengguna):** (1) hanya `ja`/`ko`, hanya WAV 16 kHz mono PCM16, hanya H1, hanya arm64-v8a/X6815D; (2) kualitas teks dan nyanyian tidak diklaim; (3) kecepatan: RTF ≈ 4,7–6,5 pada sampel (≥ waktu nyata ×4) berarti **analisis hanya sebagai pekerjaan latar/antrean**, bukan interaktif; (4) integritas model dan G8 menunggu hasil pemeriksaan di bawah.

### 14.5 Bukti kompatibilitas 16 KB yang tersedia
- **Ada (konfigurasi, bukan bukti):** `ndkVersion 27.3.13750724` (r27d), CMake 3.22.1; `target_link_options(... -Wl,-z,max-page-size=16384)` di blok `if (ANDROID)` yang berlaku untuk semua ABI (termasuk stub); `useLegacyPackaging` tidak diaktifkan → AGP 8.7.3 menyimpan `.so` tak terkompresi dan selaras (dokumen resmi Android, P-22 §3 [DOK]); whisper.cpp ter-link **statis** ke satu `liblocalify_whisper.so`, sehingga satu berkas perlu diperiksa untuk kode kita.
- **Tidak ada:** keluaran `zipalign -c -P 16 -v 4` dan `llvm-objdump -p | grep LOAD` dari build nyata; pemeriksaan `.so` dependency lain (baseline) di APK; uji runtime 16 KB. Satu-satunya pemeriksaan di sandbox adalah kompilasi **host x86_64** (tanpa flag Android) — **tidak** bukti 16 KB.
- Kesimpulan: **statis = BELUM TERBUKTI pada artefak; runtime = tak dapat diuji (P-20)**. Hasil statis tidak boleh disamakan dengan runtime (K4).

### 14.6 Kesimpulan: kelayakan lanjut ke Phase 8
**Layak dilanjutkan secara teknis (dengan status LULUS BERSYARAT).** Terbukti di perangkat nyata: whisper.cpp v1.9.5 + H1 termuat, berjalan offline dalam satu proses, menyelesaikan inferensi untuk Jepang dan Korea tanpa crash. Arsitektur T1/T7/T9 tidak bertentangan dengan data.
**Blocker yang benar-benar masih ada (hanya yang tertutup oleh bukti yang belum ada, bukan pengujian ulang):**
1. **G8 + ABI baseline + izin gabungan (satu langkah):** jalankan `.\scripts\verify_spike_apk.ps1 -Apk <apk spike> -BaselineApk <apk v0.8.1>` dan serahkan keluarannya (zipalign 16 KB, LOAD align 2**14, daftar `lib/`, izin). Belum ada hasilnya; ini gerbang keras G8 dan menutup T9.
2. **G3:** bandingkan SHA-256 dan ukuran yang sudah dicetak `SpikeActivity` saat impor H1 dengan nilai acuan §5 (`422f1ae4…8898`; ukuran 59.707.625 B bila berkas yang sama) dan laporkan cocok/tidak. Log impor sudah ada; tidak perlu impor ulang.
3. **Keputusan pengguna (bukan pengujian):** (a) setujui/tolak syarat LULUS BERSYARAT §14.4; (b) tetapkan batas RAM/RTF (A7 Tahap 2) atau tunda eksplisit — tanpa ini RAM/RTF tetap BELUM DINILAI dan tidak ada LULUS penuh; (c) setujui bahwa G4 (format non-WAV), G6 sisa (latar, batal, berkas rusak, kill/pemulihan) dan G9 (UTF-8 ke repositori Phase 5) menjadi **gerbang penerimaan Phase 8**, bukan Spike (T10 menempatkan integrasi repositori dan WorkManager di Phase 8).
**Bukan blocker (dicatat sebagai keterbatasan):** runtime 16 KB (P-20, mustahil di Android 13); kualitas transkripsi/nyanyian (K1: pengujian akhir); `id`/`en`, S1, sherpa-onnx; flag CPU arm64 (`GGML_CPU_ARM_ARCH`) — RTF ≈ 4,7 mungkin dapat diperbaiki tetapi itu optimasi Phase 8 yang butuh proposal dengan deteksi runtime (P-22 melarang `-march` spesifik perangkat); penyebab RTF belum diisolasi (bahasa benar sudah dipakai pada data ini; sisa hipotesis: flag baseline, thread heterogen — belum terukur).
Phase 8 **belum dimulai** dan tidak boleh dimulai sebelum pengguna menyetujui butir 3.


## 15. Prasyarat Phase 8 (2026-11-15, setelah D1–D4) — hasil pemeriksaan APK dan SHA-256 H1
Catatan historis §1–§14 tidak diubah. Keputusan D1–D4: `DECISIONS.md` §2L. Pelacak: `PHASE8_FOLLOWUPS.md`.

### 15.1 Pemeriksaan APK (`scripts/verify_spike_apk.ps1`) — **TIDAK DAPAT DIJALANKAN DI SINI; TIDAK ADA HASIL**
| Butir | Status | Alasan/bukti |
|---|---|---|
| APK Spike | **TIDAK TERSEDIA** | Tidak ada berkas `.apk` di sandbox (pencarian seluruh sistem: kosong). Folder unggahan hanya berisi arsip sumber (`current_project*.rar`, `Localify_v0.8.0-fix1_UNVERIFIED_FullSource.zip`) dan dua lampiran teks instruksi; APK Debug Spike dibangun pengguna di PC dan tidak pernah dikirim |
| APK baseline v0.8.1 | **TIDAK TERSEDIA** | Idem |
| Alat | **TIDAK TERSEDIA** | Tidak ada PowerShell, `aapt2`, `zipalign`; hanya `llvm-objdump` sistem ada (bukan NDK r27d), sehingga tidak ada yang bisa dijalankan tanpa APK |
| Alignment zip 16 KB | **BELUM DIUJI** | — |
| ELF LOAD align | **BELUM DIUJI** | — |
| Daftar ABI/`lib/` Spike vs baseline | **BELUM DIUJI** | — |
| Izin gabungan APK | **BELUM DIUJI** | Hanya diketahui dari source: manifest utama dan debug tanpa `INTERNET` |
Tidak ada angka atau PASS yang diklaim. Skrip ditinjau (baca saja, tidak diubah): menampilkan `lib/` baseline dan Spike, `native-code`, izin (`aapt2 dump permissions`), `zipalign -c -P 16 -v 4`, dan segmen `LOAD` ELF. Default `-BuildTools` 35.0.0 dan `-Ndk` 27.3.13750724 bergantung pada `ANDROID_HOME`; di PC sesuaikan bila versi build-tools berbeda.
**Cara menutup (satu perintah, bukan tes ulang perangkat):** `.\scripts\verify_spike_apk.ps1 -Apk app\build\outputs\apk\debug\app-debug.apk -BaselineApk <apk v0.8.1>` lalu kirim keluarannya (atau berkas APK) → FU-01/02/03.

### 15.2 Verifikasi SHA-256 dan ukuran H1 — **TIDAK DAPAT DICOCOKKAN: log impor tidak tersedia di sandbox**
- Nilai acuan: ukuran **59.707.625 B**; SHA-256 `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898` (§5; sumber halaman resmi; **belum terverifikasi**).
- Log yang ada di sandbox: `spike_evidence/s2_device_log_BEFORE_fix_user_report.txt` (331 B) hanya memuat info engine, `MUAT GAGAL`, dan PSS — **tanpa baris `IMPOR OK`**; laporan hasil perangkat (§14.1) juga tidak memuat ukuran/hash. Berkas model dan `spike_log.txt` asli ada di perangkat pengguna dan tidak diterima.
- Hasil: **BELUM TERVERIFIKASI** (bukan cocok, bukan tidak cocok). Tidak ada hash dihitung ulang karena berkas model tidak ada di sandbox (dan tidak boleh diunduh).
- **Cara menutup tanpa impor ulang:** salin baris `IMPOR OK: <byte> byte, SHA-256=<hex> …` dari log yang sudah ada (layar atau `filesDir/spike_log.txt`) → FU-04. Cocok bila byte = 59707625 dan hex identik; selain itu catat selisih dan jangan klaim H1 resmi.

### 15.3 Dokumentasi yang dibuat/diubah (tanpa perubahan source)
`DECISIONS.md` (§2L, D1–D4) · `PHASE8_FOLLOWUPS.md` (BARU: 27 butir terlacak, FU-01..FU-29 tanpa FU-05 dan FU-19 yang tidak dipakai) · `PHASE8_SPIKE_REPORT.md` (§15) · `MASTER_SPEC.md` (§ status Spike/Phase 8) · `HANDOVER.md` · `CHANGELOG.md` · `BUILD_NOTES.md` · `PATCH_NOTES.md`.

### 15.4 Blocker tersisa dan kesiapan
- **Blocker P0 aktif:** FU-01 (16 KB statis), FU-02 (ABI baseline), FU-03 (izin gabungan, statis), FU-04 (SHA-256/ukuran H1). Semuanya hanya menunggu **keluaran/berkas yang sudah ada di PC pengguna**, bukan tes perangkat baru.
- **Bukan blocker prasyarat (terlacak sebagai gerbang penerimaan/penundaan):** FU-06/07/08 (D3), FU-12 (D2), FU-20 (K1), FU-22 (P-20).
- **Status kesiapan Phase 8: BELUM SIAP.** Alasan: G8 dan G3 adalah gerbang keras yang belum punya bukti, serta T9 belum diverifikasi; ditambah Phase 8 tetap menunggu persetujuan eksplisit pengguna untuk mulai coding. Begitu FU-01..FU-04 punya bukti lulus (atau kegagalan dengan mitigasi), status dapat berubah menjadi SIAP tanpa pekerjaan lain.


## 16. Audit klasifikasi FU (Pilihan B — sangat ketat), 2026-11-15 14:26 WIB
Hanya dokumentasi. Hasil lengkap: `PHASE8_FOLLOWUPS.md` §D. Ringkas: 27 FU → **8 PRE-CODING BLOCKER** (FU-01, 02, 03, 04, 10, 17, 23, 25), **14 IMPLEMENTATION GATE**, **4 DEFERRED**, **1 BLOCKED** (FU-22); **DONE = 0** (tidak ada keluaran APK maupun log impor yang diterima). §15.4 ("blocker P0 = FU-01..FU-04") **diperluas** oleh klasifikasi ini (ditambah FU-10, 17, 23, 25); teks §15 dibiarkan sebagai riwayat. Status kesiapan tetap **BELUM SIAP CODING**.


## 17. Koreksi audit (2026-11-15 14:34 WIB) — FU-17, FU-25, status SIAP/DIIZINKAN CODING
Hanya dokumentasi. Rincian: `PHASE8_FOLLOWUPS.md` §E. (1) **FU-17 DONE**: whisper.cpp = MIT (halaman repo primer + `LICENSE` ter-vendor); model H1 `ggml-base-q5_1.bin` = MIT (halaman Hugging Face primer; bobot asal OpenAI = MIT menurut README primer); pointer LFS primer: **59.707.625 B**, SHA-256 `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898` — cocok dengan nilai acuan §5, sehingga §5 ("BELUM TERVERIFIKASI") kini berarti: nilai acuan terverifikasi primer, **berkas pengguna belum dicocokkan (FU-04)**. Batasan: teks LICENSE OpenAI tidak terbaca (di luar allowlist), metadata kartu HF tanpa bidang `license`. (2) **FU-25** tetap OPEN: pemeriksaan APK tidak membuktikan asal source; dibutuhkan rantai hash source→build→APK + penanda biner/runtime (§E.1). (3) **SIAP CODING = TIDAK; DIIZINKAN CODING = TIDAK.** (4) **P-22 hanya lingkup Spike 8.0.** (5) **FU-22 BLOCKED**; runtime 16 KB BELUM DIUJI. §15.4/§16 tetap sebagai riwayat; blocker kini 7 (FU-17 keluar). FU-30 (pemberitahuan lisensi MIT di APK) ditambahkan sebagai IMPLEMENTATION GATE.
