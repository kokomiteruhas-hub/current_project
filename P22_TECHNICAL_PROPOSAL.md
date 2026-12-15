# P-22 — Proposal Kebutuhan Teknis Implementasi Phase 8 (AI Lyrics)

Versi baseline: Localify v0.8.1 (Room v1) · Tanggal: 2026-11-15 · **Revisi R1 (2026-11-15, revisi terbatas hasil audit proposal)** · Status: **PROPOSAL — MENUNGGU PERSETUJUAN PENGGUNA**
Sifat dokumen: proposal dan audit **saja**. Tidak ada source, manifest, Gradle, database, schema, dependency, NDK, CMake, atau library native yang diubah/ditambah. Tidak ada model/audio diunduh. Spike 8.0 belum dimulai. **Persetujuan desain sebelumnya (K5, D-P8-4) bukan izin implementasi** (§2F-4, P-22); izin baru hanya berlaku bila pengguna menyetujui paket di §1 secara eksplisit.

Legenda bukti: **[S]** diperiksa langsung di source/docs proyek · **[T]** dari sumber resmi/tepercaya yang ditemukan sesi ini (URL di §11) · **[U]** belum terverifikasi/perkiraan — wajib diverifikasi sebelum diandalkan.

**Ringkasan Revisi R1 (hanya empat area; sisanya tidak diubah):** (1) §4.5 ditulis ulang — tidak lagi mengasumsikan Worker langsung jalan saat aplikasi terlihat; ada penjaga mulai, batas Android 12–15, penolakan/timeout/pembatalan/pemulihan, dan pemisahan fakta resmi vs butuh uji; (2) §6.3/T9 — audit dampak `abiFilters` + perbandingan opsi ABI; (3) §3.4/§3.4A — hash model wajib dari artefak persis yang diuji, diverifikasi saat Spike, tanpa hash parsial/perkiraan; (4) §3.1–3.2/§4.1/§4.6/§7 — status bukti toolchain (NDK ↔ AGP/Gradle, CMake minimum, WorkManager ↔ compileSdk 35) dengan prosedur verifikasi §3.2A; rekomendasi NDK utama diubah dari r29 ke **r27d** (alasan di §3.2). Tabel akhir T1–T10: §12. Tidak ada perubahan pada K1–K6, P-19, P-21, P-24, P-25, D-P8-1..6.

Keputusan yang dipertahankan tanpa perubahan: K1–K6, K-AA/P-24 (§2G), P-19 (§2H-D/§11A), P-21 (§2J), P-25 (§2I), D-P8-1..6, D-R15.1–15.3. Proposal ini tidak mengubah satupun.

---

## 1. Paket persetujuan (satu kali, untuk seluruh kebutuhan teknis) — versi R1

| ID | Butir yang diminta disetujui | Rekomendasi (R1) | Berlaku untuk |
|---|---|---|---|
| **T1** | Toolchain native: NDK, CMake (SDK-managed), `externalNativeBuild`, `ndkVersion` eksplisit | **NDK r27d (27.3.13750724) utama** (LTS; satu garis versi dengan NDK default AGP 8.7 = 27.0.12077973 [T]); **r29 hanya percobaan kedua** di Spike; CMake 3.22.1 (SDK Manager); flag 16 KB eksplisit untuk r27. **Kompatibilitas belum terbukti** sampai build nyata (§3.2A) | Spike 8.0 (cabang terpisah) lalu Phase 8 |
| **T2** | Source **whisper.cpp** (MIT) terkunci pada satu tag + commit SHA | **Setuju**; tag dipilih dan dikunci saat Spike diizinkan mulai (§3.1; sumber versi masih bertentangan) | Spike → Phase 8 |
| **T3** | Dependency `androidx.work:work-runtime-ktx` | **2.10.5** (kompilasi SDK 35 terdokumentasi untuk garis 2.10 [T]); 2.11.x **tidak dipakai** sampai syarat compileSdk terbukti (§4.1) | Phase 8 (bukan Spike) |
| **T4** | `hilt-work` + `hilt-compiler` | **Tidak ditambahkan (default).** Worker mengambil dependensi lewat Hilt EntryPoint; tanpa `Configuration.Provider` (§4.6) | Phase 8 |
| **T5** | Perubahan manifest | Minimal: izin `FOREGROUND_SERVICE_DATA_SYNC`; `SystemForegroundService` bertipe **`dataSync`** (merge); satu receiver internal non-exported untuk aksi Batal. **Tanpa** `mediaProcessing`, **tanpa** menghapus inisialisasi WorkManager (§4.5.4, §4.6) | Phase 8 |
| **T6** | Migrasi Room v1→v2 (kolom `lyrics` aditif + tabel `ai_jobs`) — izin **eksekusi** di subtask 8.1 | **Setuju** (desain D-P8-5/D-R15.1 tidak berubah) | Phase 8.1 |
| **T7** | Inferensi **satu proses** (proses utama); `:ai` hanya bila Spike menunjukkan crash/OOM native | **Setuju** (§3.6) | Spike → Phase 8 |
| **T8** | Mode eksekusi v1 = **sesuai permintaan dengan penjaga mulai FGS** (§4.5); idle/terjadwal ditahan sampai ada checkpoint | **Setuju**; jalur alternatif (expedited / FGS kustom) hanya dipakai bila uji menunjukkan jalur utama tidak andal (§4.5.5) | Phase 8.4 |
| **T9** | Kebijakan ABI | **Opsi B: pertahankan semua ABI yang kini bisa memasang aplikasi; engine AI hanya di arm64-v8a; ABI lain berisi stub JNI** (§6.3). Arm64-only (opsi A) **mengubah dukungan perangkat** → hanya dengan keputusan eksplisit Anda | Spike → Phase 8 |
| **T10** | Pemisahan Spike 8.0 vs Phase 8 | **Setuju**: Spike hanya T1, T2, T7, kebijakan ABI (T9) dan kode uji di cabang terpisah; T3–T6, T8 baru di Phase 8 (§8) | — |

Saran: menyetujui T1, T2, T5, T6, T7, T8, T10 + memilih T9 + menyetujui default T3/T4 menutup seluruh izin teknis P-22. Instruksi memulai Spike 8.0 tetap **terpisah** (P-10/P-22). Tabel penutup (rekomendasi final, risiko tersisa, keputusan yang benar-benar butuh Anda): **§12**.

---

## 2. Audit baseline source (fakta [S])

| Aspek | Kondisi aktual v0.8.1 |
|---|---|
| Toolchain | AGP 8.7.3, Kotlin 2.0.21, KSP 2.0.21-1.0.28, Hilt 2.52, Gradle wrapper 8.9, JDK 17 (compile) |
| SDK | `compileSdk=35`, `targetSdk=35`, **`minSdk=26`**, versionCode 11 |
| Native | **Tidak ada** (`externalNativeBuild`, `ndkVersion`, `abiFilters`, `.so`: tidak ada) |
| WorkManager / hilt-work | **Tidak ada**; `LocalifyApplication` hanya `@HiltAndroidApp` (belum `Configuration.Provider`) |
| Playback | satu `ExoPlayer.Builder` di `MusicService` (`MediaSessionService`, `foregroundServiceType="mediaPlayback"`); UI via `MediaController` (`PlayerManager`) |
| Izin manifest | `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`, `WAKE_LOCK`, `BLUETOOTH_CONNECT`, `BLUETOOTH` (≤30); **tanpa `INTERNET`** |
| Backup | `android:allowBackup="true"`, tanpa `dataExtractionRules`/`fullBackupContent` |
| Room | `LocalifyDatabase` **version = 1**, `exportSchema=true`; `app/schemas/.../1.json` ada (belum di-commit) |
| Lirik | entity `lyrics(songId PK, lrcText, sourceUri, updatedAt)` — **belum** ada `origin/language/backupLrcText/...`; `LyricsRepository` hanya `observe` + `importFromUri` |
| Penulis lirik | **`LocalScanRepository.syncLyrics` menulis langsung via `LyricsDao`** (bukan lewat `LocalLyricsRepository`) |
| R8 | release `isMinifyEnabled` aktif; `proguard-rules.pro` hanya menjaga `MusicService`, receiver, widget (belum ada aturan JNI) |
| Skrip verifikasi | `scripts/verify_apk.ps1` (tanda tangan, badging, izin); **belum** ada pemeriksaan ELF/zipalign 16 KB |

Catatan: build/Gradle/NDK **tidak dapat diverifikasi di sandbox** ini; seluruh klaim build di bawah adalah rencana, bukan hasil.

---

## 3. whisper.cpp

### 3.1 Versi/revisi
- Lisensi mesin: **MIT** (whisper.cpp & ggml terintegrasi di repo yang sama) [T]. ggml **di-vendor** di dalam whisper.cpp → bukan dependency terpisah.
- Rilis: halaman rilis resmi GitHub menampilkan **v1.9.3** teratas [T]; sumber pihak ketiga mencantumkan **1.8.6 (3 Jun 2026)** sebagai rilis terbaru [T, sekunder]. **Konflik antar sumber — TIDAK diselesaikan di proposal ini.** Sumber resmi (halaman rilis + `git ls-remote --tags`) menang atas sumber pihak ketiga; hasilnya dicatat saat Spike mulai.
- **Rekomendasi:** saat Spike diizinkan mulai, kunci ke **satu tag rilis stabil** yang diverifikasi di sumber resmi; catat **tag + commit SHA penuh + SHA-256 arsip** di `BUILD_NOTES.md`; jangan memakai `master`. Pembaruan engine = patch terpisah dengan regresi uji.
- Catatan dari changelog resmi: rilis baru menyertakan perbaikan deteksi fitur aarch64 (HWCAP fallback) di ggml [T] — relevan untuk `SIGILL` antar-SoC; **verifikasi pada tag terpilih** [U].

### 3.2 NDK, CMake, compiler, konfigurasi arm64-v8a (R1: status bukti dipisah)
| Butir | Rekomendasi | Terbukti dokumen [T] | Belum terbukti [U] |
|---|---|---|---|
| NDK utama | **r27d (27.3.13750724)** — LTS | Rilis stabil terbaru NDK = r29 (29.0.14206865); LTS = r27d; r28c tidak lagi dipelihara | r27d ↔ AGP 8.7.3 build nyata |
| NDK percobaan kedua | r29 (29.0.14206865) | r28+ menyelaraskan 16 KB secara default | **r29 ↔ AGP 8.7.3 + Gradle 8.9**: catatan rilis AGP 8.7 hanya menyebut NDK **default 27.0.12077973**, API maks 35, Gradle minimum 8.9, Build Tools 34.0.0; **tidak ada** pernyataan dukungan/larangan untuk r28/r29. Maka r29 diperlakukan **tidak terbukti** |
| Mengapa r27d, bukan r29 | Garis versi sama dengan NDK default AGP 8.7 → variabel tak dikenal paling sedikit; LTS | AGP 8.7 default NDK = r27.0.x | Tidak ada bukti r29 bermasalah — hanya tidak ada bukti ia diuji dengan AGP 8.7 |
| 16 KB (K4) di r27 | flag eksplisit `-Wl,-z,max-page-size=16384` (atau `ANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON`) | r27 membutuhkan flag; r28+ default; AGP ≥ 8.5.1 menyelaraskan `.so` tak terkompresi di APK | efektivitas flag diverifikasi statik (§6.2); runtime = P-20 |
| CMake (SDK) | pin **3.22.1** via `externalNativeBuild.cmake.version` | toolchain file NDK butuh CMake ≥ 3.10; `cmake_minimum_required(VERSION 3.5)` di `CMakeLists.txt` root whisper.cpp pada **1.7.6** dan **1.8.3** (sumber sekunder: mirror HF & sumber Debian) | minimum di **tag yang akan dikunci** (root **dan** `ggml/CMakeLists.txt`/`ggml/src/CMakeLists.txt`) **belum diperiksa**; jangan menganggap 3.5 berlaku untuk ggml |
| Standar C++ | C++17 | `CMAKE_CXX_STANDARD 17` terlihat pada 1.7.6/1.8.3 (sekunder) | pada tag terkunci; compiler NDK r27d (clang) membangun tag itu tanpa error |
| ABI | lihat §6.3/T9 | — | — |
| Opsi CMake whisper.cpp | `-DGGML_OPENMP=OFF`, `-DGGML_LLAMAFILE=OFF`, tanpa backend GPU, `-DWHISPER_BUILD_EXAMPLES/TESTS=OFF`, `CMAKE_BUILD_TYPE=Release`, `-DANDROID_STL=c++_static` bila satu `.so` | contoh komunitas | final ditentukan saat build nyata |
| **Larangan -march perangkat-spesifik** | Jangan `-march=armv8.7a`/`+i8mm` ala contoh Pixel 8; `+dotprod+fp16` hanya setelah fitur CPU X6815D diperiksa **dan** ada deteksi runtime — kalau tidak, risiko `SIGILL` di SoC lain | contoh Arm memakai flag spesifik | — |
| Packaging | `useLegacyPackaging` **tidak** diaktifkan (AGP 8.7.3: `.so` tak terkompresi + selaras 16 KB) | [T] | diverifikasi dengan `zipalign -c -P 16 -v 4` |

#### 3.2A Prosedur verifikasi toolchain saat Spike dimulai (di PC pengguna; hasil dicatat jujur di `BUILD_NOTES.md`)
1. `gradlew --version` (harus Gradle 8.9, JDK 17); `sdkmanager --list_installed` (NDK, CMake, Build Tools).
2. Pasang NDK r27d + CMake 3.22.1; set `ndkVersion`; `gradlew :app:assembleDebug` **lalu** `assembleRelease` → catat log. Ulangi dengan r29 **sebagai percobaan terpisah** (jangan campur hasil).
3. Pada tag whisper.cpp terkunci: `grep -rn "cmake_minimum_required" CMakeLists.txt src/CMakeLists.txt ggml/CMakeLists.txt ggml/src/CMakeLists.txt` dan `grep -rn "CMAKE_CXX_STANDARD"`; bandingkan dengan CMake 3.22.1. Catat nilai **persis**.
4. Statik 16 KB: `zipalign -c -P 16 -v 4 app-release.apk`; `llvm-objdump -p libXXX.so | grep LOAD` (align `2**14`).
5. Status akhir hanya salah satu: **TERBUKTI (build + pemeriksaan lulus, log dicatat)** · **TIDAK LULUS (dengan galat)** · **TIDAK DIUJI**. Kata "kompatibel" tidak ditulis di dokumen sebelum status TERBUKTI.

### 3.3 Integrasi JNI/native dengan Android
- Lokasi (usulan): `app/src/main/cpp/` — `CMakeLists.txt`, `third_party/whisper.cpp` (submodul terkunci), `localify_whisper_jni.cpp` (JNI tipis buatan sendiri; **bukan** menyalin modul contoh whisper.android).
- Kotlin: `ai/lyrics/native/WhisperNative` (hanya deklarasi `external`), `WhisperContext` (pembungkus `Closeable` pemegang pointer), `WhisperRecognizer : LyricsRecognizer` (domain). Tidak ada Kotlin lain yang menyentuh JNI.
- API JNI minimal: `nativeInit(modelPath): Long` · `nativeTranscribe(ctx, pcmFloat, lang, params, callbackProgress): String/segments` · `nativeCancel(ctx)` · `nativeFree(ctx)`. Format hasil: segmen (mulai/akhir ms, teks UTF-8, token+timestamp bila diminta) agar `PostProcessor` tidak bergantung C++.
- Parameter inferensi yang harus dapat diatur dari Kotlin: bahasa (`id/en/ja/ko/auto`), jumlah thread, `no_context`, timestamp token/DTW, suhu/fallback, ambang no-speech. **Nama field persisnya diverifikasi di header `whisper.h` pada tag terpilih** [U] (jangan diasumsikan dari ingatan).
- **R8:** tambahkan aturan keep untuk kelas JNI (`-keep class ...WhisperNative { native <methods>; }`) agar rilis tidak merusak binding [S: aturan saat ini tidak ada].
- Pemuatan: `System.loadLibrary` terlindung `try/catch (UnsatisfiedLinkError)`; ABI ≠ arm64 → fitur AI dinonaktifkan dengan alasan (sesuai desain §9), bukan crash.
- Hanya satu `WhisperContext` aktif; akses diserialisasi dengan mutex (tidak ada panggilan `nativeTranscribe` paralel).

### 3.4 Memuat model GGML hasil impor SAF
1. Pengguna memilih berkas lewat SAF (`OpenDocument`); **tanpa** izin penyimpanan luas, **tanpa** `INTERNET` (K6/D-P8-1).
2. `ModelImporter` menyalin stream ke `noBackupFilesDir/models/<id>/model.bin.part` sambil menghitung **SHA-256 pada satu lintasan baca**; cek ruang bebas (ukuran + margin) **sebelum** menyalin.
3. Bandingkan SHA-256 (64 heksadesimal penuh) dengan **tabel referensi yang disematkan**. Tabel **kosong sampai §3.4A selesai**; satu baris = satu artefak persis (nama berkas + kuantisasi + ukuran byte + SHA-256). Selama kosong, `ModelImporter` produksi **tidak ada** (hanya prototipe Spike yang menghitung & melaporkan hash). Cocok → rename atomik ke `model.bin` + simpan metadata (id, versi, format, ukuran, SHA-256, tanggal). Tidak cocok → hapus `.part`, status `HASH_MISMATCH`, tidak ada model terpasang.
4. Pemeriksaan header/magic GGML sebelum memuat [U: nilai magic dan versi format diverifikasi pada tag terpilih]; gagal → `INCOMPATIBLE` (bukan `CORRUPT`) bila SHA cocok tetapi mesin menolak (mis. versi format/kuantisasi tak didukung engine terkunci).
5. Muat dengan inisialisasi dari berkas (`nativeInit(path)`); **tidak** memuat langsung dari URI SAF (menyalahi K6 dan `noBackupFilesDir`). Perilaku memori (mmap vs salin penuh ke RAM) pada engine terkunci: **BELUM TERVERIFIKASI** — diukur di Spike (VmHWM/PSS, P-19).
6. Pemeriksaan ulang SHA-256 penuh hanya pada impor atau tombol "Verifikasi"; pada setiap pemuatan cukup ukuran + penanda selesai-impor (hemat I/O & baterai).
7. Status model per tabel: `NOT_INSTALLED / IMPORTING / READY / HASH_MISMATCH / INCOMPATIBLE / MISSING_FILE / CORRUPT`. Metadata referensi untuk Backup = P-26 (di luar proposal ini).
8. Penyimpanan `noBackupFilesDir` otomatis **dikecualikan dari Auto Backup** (pengecualian bawaan platform untuk `getNoBackupFilesDir()`) [T] → memenuhi K-AA tanpa mengubah manifest; `allowBackup="true"` tetap tanpa aturan tambahan.

#### 3.4A Verifikasi artefak model — wajib saat Spike diizinkan mulai (R1)
Aturan: **hash melekat pada artefak persis yang diuji** (varian + kuantisasi). Tidak ada hash parsial, hash perkiraan, hash varian lain, atau nilai dari README yang panjangnya bukan 64 heksadesimal (README whisper.cpp memuat nilai 40 heksadesimal = panjang SHA-1; **tidak** diperlakukan sebagai SHA-256). Fragmen parsial yang pernah terlihat saat riset P-21 **tidak dipakai** dan dihapus dari tabel desain (lihat §9, C9).

| Langkah | Isi | Bukti yang dicatat |
|---|---|---|
| 1 | Tetapkan artefak persis untuk H1 dan S1 (nama berkas, kuantisasi q5_1, bahasa: multilingual) dari **halaman resmi** repositori model yang dirujuk dokumentasi whisper.cpp | URL halaman resmi + tanggal akses |
| 2 | Ukuran **byte** persis (bukan "≈ MiB") | angka byte dari sumber resmi **dan** dari berkas unduhan; harus sama |
| 3 | Lisensi artefak (bukan hanya lisensi mesin) | teks lisensi + sumbernya |
| 4 | SHA-256 penuh: (a) nilai yang dipublikasikan sumber resmi bila ada, (b) **dihitung lokal** dari berkas yang diunduh pengguna (`certutil -hashfile <berkas> SHA256` di Windows / `sha256sum`) | dua nilai 64 heksadesimal; **keduanya harus identik**; bila sumber resmi tidak menerbitkan SHA-256, hanya nilai (b) yang dicatat dan diberi label "dihitung lokal, tanpa nilai pembanding resmi" |
| 5 | Verifikasi **varian yang sama** dipakai pada seluruh uji Spike | nama berkas + hash di `PHASE8_SPIKE_REPORT.md` |
| 6 | Hanya setelah 1–5 lengkap, baris masuk tabel referensi | tabel desain §2.2A diisi; kolom SHA-256 sebelumnya tertulis "BELUM TERSEDIA" |
Sumber unduhan tidak dikerjakan di sini (tidak ada unduhan di sesi ini; D-P8-1: aplikasi tanpa `INTERNET`).

### 3.5 Pembatalan, memori, pelepasan resource
- **Pembatalan kooperatif:** Kotlin menyetel flag atomik; callback abort/progres native membacanya dan menghentikan `whisper_full`. Granularitas pembatalan (per-segmen vs per-langkah encoder) **belum diketahui** [U] — **latensi batal diukur di Spike** (harus tercatat; tidak boleh diklaim cepat).
- **Aturan hidup-mati:** `nativeFree` hanya dipanggil setelah `nativeTranscribe` benar-benar kembali (state machine `IDLE/RUNNING/CANCELLING/CLOSED` + mutex) → mencegah use-after-free.
- **Memori:** konteks model dimuat **hanya selama job** dan dibebaskan di akhir antrean (atau setelah timeout idle pendek); PCM diproses **per jendela** (dekode streaming dari `MediaExtractor/MediaCodec`, 16 kHz mono float), bukan seluruh lagu sekaligus; `ActivityManager.MemoryInfo.lowMemory`/`onTrimMemory` memicu penjedaan job, bukan crash. Ukuran jendela/tumpang-tindih = parameter Spike [U].
- **Utas:** pekerja inferensi berprioritas rendah; jumlah thread dibatasi (default usulan cores−1, **ditentukan dari data Spike**, bukan asumsi); pemutaran harus tetap lancar (regresi playback wajib, §6.4).
- **Pelepasan:** `WhisperContext.close()` idempoten; dipanggil di `finally` Worker, di `onStopped`, dan saat model dihapus pengguna; hapus model **menolak** bila job RUNNING (tunggu/batalkan dulu).

### 3.6 Proses tunggal vs proses `:ai`
- Risiko inti: crash native (SIGSEGV/OOM kill) di proses utama ikut mematikan **pemutaran**. Opsi `android:process=":ai"` mengisolasi, tetapi menambah kompleksitas (Hilt/Room lintas proses, `work-multiprocess`, multi-instance invalidation).
- **Rekomendasi (T7):** mulai **satu proses**; Spike menguji stabilitas (urutan baku §11A.2). Jika ditemukan crash/OOM native yang menyentuh playback → ajukan proposal terpisah untuk `:ai`. Tidak ada perubahan arsitektur tanpa bukti.

---

## 4. WorkManager dan `ai_jobs`

### 4.1 Dependency & versi (R1: status bukti)
| Butir | Terbukti dokumen [T] | Belum terbukti [U] |
|---|---|---|
| `work-runtime-ktx` **2.10.5** (rekomendasi) | Garis 2.10.0 "dikompilasi dengan SDK 35 dan berisi perubahan kompatibilitas SDK 35"; 2.10.5 (24 Sep 2025) memuat perbaikan crash "Re-initializing SystemForegroundService" untuk dua worker foreground yang beririsan; 2.10.0 memperbaiki ANR timeout FGS bertipe `dataSync`/short service di API 34–35 | bahwa 2.10.5 lolos `checkAarMetadata` pada AGP 8.7.3 + compileSdk 35 → dibuktikan dengan build nyata (§4.1A) |
| **2.11.2** (stabil terbaru, 25 Mar 2026; minSdk 23 — aman untuk minSdk 26) | catatan rilis hanya menyebut minSdk 21→23, API `setRemoteSessionTimeoutMillis`, dan perbaikan bug | **syarat `compileSdk` 2.11.x TIDAK tertulis di catatan rilis yang ditemukan**; AGP 8.7 mendukung API maks 35 → bila 2.11.x butuh compileSdk 36, memaksa upgrade AGP. **Tidak dipakai** sampai terbukti |
| 2.12.x | muncul sebagai beta/RC (satu sumber menulis stabil — bertentangan) | tidak dipakai |
| Alternatif terhadap compileSdk 35 | satu-satunya yang terdokumentasi kompatibel = **garis 2.10.x (2.10.5 terbaru)**; garis lebih lama (2.9.x) tidak memuat perbaikan FGS beririsan → tidak direkomendasikan | — |
| `androidx.startup` | transitif; tidak dideklarasikan manual | — |
| `hilt-work` | **Tidak ditambahkan (default, T4).** Pengganti nol-dependency: Worker mengambil dependensi lewat Hilt `EntryPoint` (`EntryPointAccessors.fromApplication`) di `doWork()` | versi `hilt-work` yang selaras dengan Hilt 2.52/`hilt-navigation-compose 1.2.0` **tidak diverifikasi** — tidak perlu karena tidak dipakai; bila kelak dibutuhkan → proposal terpisah |

#### 4.1A Verifikasi WorkManager saat Phase 8.4 dimulai (bukan Spike)
Tambahkan hanya `work-runtime-ktx:2.10.5`; jalankan `gradlew :app:checkDebugAarMetadata :app:assembleDebug :app:assembleRelease`; catat hasil. Bila gagal karena `minCompileSdk`, **jangan** menaikkan compileSdk/AGP otomatis — laporkan dan minta keputusan. Status "kompatibel" hanya setelah log build dicatat.

### 4.2 Satu antrean saja (tidak ada antrean AI kedua)
- **Sumber kebenaran antrean = tabel `ai_jobs`** (D-R15.1; LYRICS dan SUBTITLE berbagi tabel yang sama). WorkManager **bukan** antrean domain kedua: hanya **pelari** (executor) tunggal.
- **Satu `AiJobRunnerWorker` unik** (`enqueueUniqueWork("ai_jobs_runner", KEEP, …)`): dalam `doWork()` ia **mengklaim job QUEUED berikutnya dari DB** → memproses → menandai → mengulang sampai kosong. Menambah job = menyisipkan baris DB lalu `kick()` (idempoten). Tidak ada `WorkRequest` per lagu, tidak ada daftar rantai kedua.
- `kind=SUBTITLE` (Phase 9) memakai pelari yang **sama**; hanya `Recognizer`/pipeline yang dipilih per `kind` — tidak ada Worker kedua.
- Urutan: FIFO per `queuedAt`; satu job pada satu waktu (desain §7).

### 4.3 Struktur Worker
```
ai/lyrics/work/
  AiJobRunnerWorker (CoroutineWorker)  — klaim → jalankan → tandai; setForeground; onStopped
  AiJobRepository                      — claimNext(), markDone/Failed/Cancelled, recoverInterrupted(), observe()
  AiJobScheduler                       — kick(), cancel(jobId), cancelAll(), pause/resume (flag)
  AiJobNotifier                        — channel "ai_jobs" (importance LOW), progres, aksi Batal
  LyricsPipeline / PostProcessor       — dari desain §4/§5 (tidak diubah)
```
- `ai/` tetap **tidak menyentuh DAO langsung**; hanya `AiJobRepository` (milik modul AI) dan `LyricsRepository.saveAiGenerated(...)`.
- Status job: `QUEUED → RUNNING → DONE | FAILED | CANCELLED` (sesuai skema desain). Tidak ada kolom baru yang diusulkan di proposal ini (heartbeat tidak perlu — lihat 4.5).

### 4.4 Retry, pembatalan, pemulihan
| Kasus | Perlakuan |
|---|---|
| Sistem menghentikan worker (baterai, limit waktu, FGS timeout, proses dibunuh) | job kembali `QUEUED` (lihat §4.5.3); **`attempts` naik pada setiap klaim** (bukan hanya galat) sehingga lagu panjang yang selalu terputus berhenti di `FAILED` kode `INTERRUPTED_REPEATEDLY` setelah batas (usulan 3) — tanpa checkpoint, tanpa batas ini akan mengulang dari awal tanpa akhir. Pengguna dapat menekan "Coba lagi" (reset `attempts`) |
| Galat transien (mis. RAM rendah, termal) | jeda, kembali `QUEUED`, backoff eksponensial; batas `attempts` (usulan 3) lalu `FAILED` |
| Galat permanen (model hilang/korup/tak kompatibel, berkas audio hilang, codec tak didukung) | `FAILED` + kode galat tersimpan di `error`; tidak di-retry otomatis |
| Batal oleh pengguna | flag batal → native berhenti → `CANCELLED`; **tidak ada lirik setengah jadi** (tulis hanya saat selesai, desain §7) |
| Proses aplikasi dibunuh | WorkManager menjadwal ulang pelari; **sebelum** `setForeground` (agar tetap terjadi bila FGS ditolak) pelari baru mengubah semua `RUNNING` → `QUEUED` (aman karena pelari bersifat unik) |
| Idempotensi | lagu dengan hasil valid dilewati kecuali "Buat ulang" eksplisit (desain §5 butir 8) |
- Pemblokir pengguna: saklar AI mati → pelari tidak dijalankan; job tetap tersimpan.

### 4.5 Mekanisme memulai dan menjalankan pekerjaan panjang (FGS + WorkManager) — DITULIS ULANG di R1

#### 4.5.1 Asumsi yang dicabut
Proposal awal mengasumsikan: "pengguna menekan tombol → aplikasi terlihat → pelari langsung jalan → `setForeground` diizinkan". **Asumsi itu dicabut.** `enqueue` hanya menjadwalkan; kapan `doWork()` benar-benar mulai tidak dijamin (antrean eksekutor, restart proses, Doze/battery saver/pembatasan OEM, kuota). Bila `doWork()` mulai setelah pengguna meninggalkan aplikasi, `setForeground` dapat ditolak.

#### 4.5.2 Batas Android 12–15 (fakta resmi [T] vs bisa diuji di X6815D)
| API | Fakta resmi [T] | Konsekuensi desain | Diuji di X6815D (API 33)? |
|---|---|---|---|
| ≤ 30 | Pembatasan mulai-dari-latar belum berlaku | — | tidak (perangkat API 33) |
| 31–33 | Aplikasi tidak boleh memulai FGS dari latar kecuali pengecualian tertentu; pelanggaran → `ForegroundServiceStartNotAllowedException`. FGS buatan WorkManager tunduk pada aturan yang sama | `setForeground` harus dianggap bisa gagal | **ya (API 33)** |
| 34 | Tipe FGS wajib dideklarasikan di manifest dan diberikan lewat `ForegroundInfo`; izin per tipe | manifest + izin (T5) | tidak |
| 35 (target ≥ 35) | FGS `dataSync` dan `mediaProcessing`: total **6 jam per 24 jam**; saat habis sistem memanggil `Service.onTimeout`; bila layanan tidak berhenti → ANR. `onTimeout` tidak ada di Android ≤ 14. WorkManager 2.10.0 memperbaiki ANR timeout `dataSync` di API 34–35 | runner harus berhenti rapi dan job kembali `QUEUED` | tidak |
Daftar persis pengecualian "boleh mulai dari latar" (mis. aksi pengguna pada notifikasi) ada di halaman resmi FGS; **dibaca ulang saat 8.4 dimulai** — tidak disalin dari ingatan.

#### 4.5.3 Alur (R1)
1. **Tap "Buat lirik"** (aplikasi terlihat) → `AiJobRepository.enqueue` (baris `QUEUED`) → `AiJobScheduler.kick()` = `enqueueUniqueWork("ai_jobs_runner", KEEP, OneTimeWorkRequest tanpa constraint)`.
2. **`doWork()` langkah pertama:** (a) pulihkan `RUNNING → QUEUED` (aman: pelari unik); (b) `setForeground(ForegroundInfo(..., tipe dataSync))` dibungkus `try/catch` (`ForegroundServiceStartNotAllowedException`, `SecurityException`, `IllegalStateException`).
   - **Berhasil** → klaim job FIFO → proses → ulangi sampai kosong; sebelum kembali, cek ulang DB (mengurangi balapan "FGS lama sedang berhenti, kick baru masuk" — skenario yang diperbaiki di 2.10.5 [T], tetap diuji).
   - **Ditolak** → **inferensi TIDAK dijalankan tanpa FGS** (tanpa FGS worker biasa dibatasi waktu ±10 menit dan proses mudah dibunuh [T, sekunder]); job tetap `QUEUED`; tampil notifikasi **biasa** "Lirik AI menunggu — buka Localify untuk melanjutkan"; `Result.success()` (tidak ada retry otomatis ke latar). Pengguna membuka aplikasi dan menekan Mulai lagi (tindakan pengguna).
3. **Boot/restart proses:** WorkManager menjadwal ulang pekerjaan tertunda → kemungkinan besar dimulai di latar → alur "Ditolak" di atas; **tidak ada auto-resume tersembunyi**. Ini disengaja dan didokumentasikan sebagai batas v1.
4. **Aksi Batal di notifikasi:** receiver internal non-exported → `AiJobScheduler.cancel(jobId)` (flag batal → native berhenti → `CANCELLED`). Alasan tidak memakai `createCancelPendingIntent`: ia membatalkan **seluruh pelari** dan tidak membedakan "batal pengguna" dari "dihentikan sistem" tanpa API stop-reason [U].

| Kejadian | Perlakuan | Dasar |
|---|---|---|
| FGS ditolak saat mulai | alur "Ditolak" (langkah 2); job tetap `QUEUED` | pengecualian & exception [T]; frekuensi nyata di perangkat [U] |
| Timeout 6 jam/24 jam (API 35) | worker dihentikan; `RUNNING → QUEUED`; notifikasi "dijeda: batas sistem"; runner mencatat waktu FGS kumulatif (DataStore) dan menjeda **sebelum** batas (nilai ambang [U]); lanjut hanya lewat tindakan pengguna | batas & `onTimeout` [T]; perilaku `dataSync` di WorkManager 2.10.5 pada API 35 [U — tidak bisa diuji di X6815D] |
| Worker dihentikan sistem | `finally`: native cancel + `close()`; `RUNNING → QUEUED`; `attempts` sudah naik saat klaim (§4.4) | desain; API stop-reason [U] |
| Batal pengguna | langkah 4 | desain |
| Proses dibunuh / force-stop | WorkManager menjadwal ulang (force-stop menghapus jadwal — pengguna harus membuka aplikasi); pemulihan di langkah 2(a) | perilaku force-stop [U — uji] |
| Notifikasi ditolak pengguna (`POST_NOTIFICATIONS`) | FGS tetap berjalan namun senyap; Pengaturan menampilkan peringatan | [T] umum; diuji di 8.4 |

#### 4.5.4 Tipe FGS (keputusan R1)
- **Default: satu tipe `dataSync` untuk semua API ≥ 29** (izin `FOREGROUND_SERVICE_DATA_SYNC`; `SystemForegroundService` dideklarasikan `foregroundServiceType="dataSync"` dengan `tools:node="merge"`). Satu tipe menghapus ketidakpastian "tipe ganda `dataSync|mediaProcessing` pada OS < 15 dan hasil merge manifest".
- **`mediaProcessing` (API 35) ditunda**: tidak dapat diuji di X6815D (API 33); batas 6 jam/24 jam sama dengan `dataSync`; manfaat semantik saja. Dicatat sebagai opsi masa depan setelah ada perangkat/emulator API 35 dan keputusan Anda.
- Hasil merge manifest diverifikasi dengan `aapt2 dump xmltree`/`dump badging` (bukan diasumsikan).

#### 4.5.5 Jalur alternatif (tidak dipakai sebagai default)
| Jalur | Isi | Kelebihan | Kekurangan/syarat |
|---|---|---|---|
| A (default) | WorkManager unik + `setForeground` terjaga (di atas) | satu mekanisme; sesuai K5 | mulai tidak dijamin; ditangani oleh alur "Ditolak" |
| B | `setExpedited(RUN_AS_NON_EXPEDITED_WORK_REQUEST)` + `getForegroundInfo` | mulai lebih cepat di API 12+ | kuota eksekusi; dirancang untuk tugas **singkat** [T, sekunder]; kemampuan dijadwalkan dari latar [U]; tidak dipilih tanpa data uji |
| C | FGS kustom `AiJobService` dimulai langsung dari UI saat aplikasi terlihat | mulai deterministik; kontrol penuh `onTimeout` | menambah service kustom di luar K5 (WorkManager) → **butuh keputusan Anda**; hanya diajukan bila uji A gagal |
**Kriteria pivot A → C (disepakati dulu, diukur di 8.4):** latensi enqueue→`doWork` di X6815D (≥ 10 percobaan) dan kasus "pindah ke latar sebelum worker mulai" sering menggagalkan mulai.

#### 4.5.6 Fakta vs butuh uji (ringkas)
- **Sudah terdokumentasi [T]:** batas mulai-dari-latar API 31+; tipe FGS wajib API 34+; batas 6 jam/24 jam & `onTimeout` API 35; FGS WorkManager tunduk aturan yang sama; perbaikan 2.10.0/2.10.5.
- **Butuh uji (8.4, X6815D/API 33 kecuali disebut):** U-F1 latensi enqueue→`doWork`; U-F2 tap lalu langsung ke latar; U-F3 kill proses di tengah job; U-F4 reboot dengan job `QUEUED`; U-F5 Doze/penghemat baterai/pembatasan latar HiOS; U-F6 balapan kick saat FGS berhenti; U-F7 latensi batal; U-F8 **API 34/35** (`onTimeout`, batas 6 jam) — hanya bisa diuji di perangkat/emulator API 34/35 dengan worker uji tanpa native; hasil dilaporkan terpisah dan **tidak** diklaim lulus bila tidak dijalankan.
- Pelindung perangkat (desain §7): baterai rendah, ruang bebas, RAM tier, suhu (`getCurrentThermalStatus` API 29+). Opsi hanya-saat-mengisi = constraint mode terjadwal (ditahan).

### 4.6 Inisialisasi WorkManager dan Hilt (R1)
- **Default:** inisialisasi otomatis bawaan WorkManager **dipertahankan**; `LocalifyApplication` **tidak** menjadi `Configuration.Provider`; Worker mengambil dependensi lewat Hilt `EntryPoint` di `doWork()`. Hasil: tidak ada `hilt-work`, tidak ada penghapusan `InitializationProvider`, perubahan manifest `<application>` lebih sedikit.
- **Risiko yang diterima/diukur:** inisialisasi otomatis dapat menambah biaya cold start dan WorkManager mereschedule pekerjaan tertunda saat proses mulai. Diukur di 8.4 (cold start sebelum/sesudah, ≥ 5 percobaan); **hanya bila terukur merugikan**, beralih ke inisialisasi malas (`Configuration.Provider` + `WorkerFactory` buatan sendiri, tetap tanpa `hilt-work`) sebagai perubahan terpisah.
- Pekerjaan tertunda yang dimulai di latar saat start proses ditangani alur §4.5.3 (FGS ditolak → job tetap `QUEUED`), jadi tidak memicu kerja tersembunyi.

---

## 5. Integrasi aplikasi

### 5.1 Titik integrasi & pemisahan
| Komponen | Perlakuan | Alasan |
|---|---|---|
| `MusicService`, `PlayerManager`, `MediaSession`, `ExoPlayer` | **Tidak diubah.** Tidak ada ExoPlayer kedua; AI **tidak** memakai `MediaController` | Satu sumber playback (spesifikasi Phase 1–7) |
| Dekode audio | `MediaExtractor`+`MediaCodec` (bukan ExoPlayer) dari `songs.uri` | Tidak menyentuh playback; satu jalur dekode juga dipakai Phase 9 (subtitle) |
| Akses berkas | URI `songs.uri` (MediaStore/SAF; izin persisten dari scanner). Berkas hilang/izin dicabut → `FAILED` (galat permanen) | K6, scanner |
| Penulisan lirik | **Hanya** `LyricsRepository.saveAiGenerated(songId, doc, meta)` | Desain §4/§6.3 |
| `LocalScanRepository.syncLyrics` | **Temuan [S]:** menulis langsung via `LyricsDao` → harus dialihkan ke metode repository berbasis aturan (desain §6.3) di **subtask 8.1** | Bila tidak, AI/USER_EDITED bisa tertimpa |
| UI | `LyricsPanel`, `LyricsViewModel` mengamati `observe(songId)` (Flow) → hasil AI muncul tanpa jalur baru | Reuse |
| Pengaturan | Bagian "Lirik AI" di `feature/settings` (saklar, model, antrean) | Desain §8 |

### 5.2 Aturan penyimpanan hasil (ringkas; sumber: desain §6.3 — tidak diubah)
- AI menulis `origin='AI_GENERATED'` + `language` + metadata model; **tidak menimpa** FILE/MANUAL_IMPORT kecuali "Buat ulang" disetujui; **tidak pernah menimpa `USER_EDITED` otomatis**; `backupLrcText` diisi bila menggantikan AI/edit.
- Timestamp: format kanonik LRC diperluas di `lrcText` (desain §6.1): baris + kata bila ada; unit JP/KR mengikuti §11A.5 (tanpa klaim kualitas).
- Pemindaian `.lrc` menggantikan AI (file nyata lebih tepercaya); tidak menyentuh USER_EDITED.
- Uji unit untuk **setiap sel tabel** §6.3 (wajib).

### 5.3 Backup & Restore
- Lirik, timestamp, `origin`, `language`, metadata ikut data pengguna; **model tidak** (K-AA/P-24). Metadata referensi model di Backup: **P-25 disetujui; bentuk teknis = P-26 (tidak dikerjakan di sini)**.
- Setelah Restore tanpa model: UI "Model belum terpasang"; lirik tetap dibaca/diedit; impor ulang via SAF (P-25). Restore ke baris `USER_EDITED` butuh konfirmasi (D-R15.2).
- Auto Backup: model terjaga di luar karena lokasi `noBackupFilesDir` [T]; database tidak berubah kebijakan.

### 5.4 Model hilang / rusak / tidak kompatibel
| Kondisi | Deteksi | Perilaku |
|---|---|---|
| Berkas model hilang | cek keberadaan saat job dan saat membuka Pengaturan | `MISSING_FILE`; tombol AI dinonaktifkan dengan alasan; job `QUEUED` ditahan (bukan `FAILED`) sampai model dipasang |
| SHA/ukuran tak cocok | saat impor / "Verifikasi" | `HASH_MISMATCH`; tidak dipasang; berkas `.part` dihapus |
| Rusak (gagal init padahal SHA cocok) | `nativeInit` gagal | `INCOMPATIBLE`/`CORRUPT` dibedakan; model **tidak** dihapus otomatis |
| Tidak kompatibel (versi engine) | init menolak format | pesan jelas; saran: impor model yang sesuai daftar yang didukung |
| Hapus model | aksi pengguna | menolak bila job RUNNING; **lirik/timestamp/job tidak ikut terhapus** (D-P8-1/K6) |
| Perangkat tidak didukung (ABI/RAM) | cek runtime | fitur disembunyikan dengan alasan; tidak ada tombol palsu |

---

## 6. Kompatibilitas dan risiko

### 6.1 Android minimum & versi
- `minSdk 26` **tetap**; fitur AI memeriksa ABI/RAM saat runtime. WorkManager 2.10.x/2.11.x kompatibel (2.11 minSdk 23) [T].
- API-gated: termal (API 29+), tipe FGS wajib (API 34+), batas 6 jam/24 jam `dataSync` (API 35). `mediaProcessing` (API 35) ditunda (§4.5.4). Perangkat uji K3: Android 13/API 33 → **jalur Android 14/15 tidak bisa diuji di perangkat itu** (§11A.3: di luar Spike).

### 6.2 arm64-v8a & 16 KB (K4)
- Statik: `zipalign -c -P 16 -v 4 <apk>` dan pemeriksaan segmen LOAD ELF (`llvm-objdump -p | grep LOAD`, align `2**14`) / `check_elf_alignment.sh` [T]; tambahkan ke `scripts/verify_apk.ps1` (subtask 8.4/8.5; skrip PowerShell Windows — pemeriksaan ELF membutuhkan alat NDK `llvm-objdump` atau skrip bash [U]).
- Runtime 16 KB: **tidak bisa** pada X6815D/Android 13 → **P-20 (tidak dikerjakan di sini)**. Kode JNI/C++ tidak boleh mengasumsikan `PAGE_SIZE=4096` [T].
- Gerbang G2/G8 §11A.6 tetap berlaku.

### 6.3 Dampak ABI, APK/AAB — DITULIS ULANG di R1

**Fakta [T, sekunder]:** bila APK memuat library native tetapi **tidak ada** yang cocok dengan ABI perangkat, instalasi gagal dengan `INSTALL_FAILED_NO_MATCHING_ABIS`; perangkat 32-bit-only (daftar ABI hanya `armeabi-v7a`) ada nyata di lapangan, dan APK hanya-arm64 tidak terpasang di sana. APK **tanpa** library native tidak terkena pemeriksaan ini. Perilaku pasti pada perangkat 32-bit nyata **tidak diuji** di sini.

**Kondisi baseline [S/U]:** source Localify tidak punya kode native sendiri [S]. **Belum diperiksa [U]** apakah APK rilis v0.8.1 sudah memuat `lib/<abi>/*.so` dari dependency transitif (mis. komponen Compose/AndroidX bergrafik) — jika ya, aplikasi saat ini sudah terikat pada kumpulan ABI tertentu dan `abiFilters arm64-v8a` **pasti** menghapus ABI lain. Pemeriksaan: `unzip -l app-release.apk | findstr "lib/"` dan `aapt2 dump badging app-release.apk | findstr native-code`. **Hasil pemeriksaan ini wajib dicatat sebelum T9 diputuskan final.**

**Dampak `abiFilters arm64-v8a`:** mengecualikan dari instalasi (a) perangkat 32-bit-only, (b) emulator/Chromebook x86/x86_64 (termasuk emulator yang mungkin dipakai uji Compose UI Phase 7). Itu **perubahan dukungan perangkat yang ada** (minSdk 26 tidak memfilter ABI) — tidak boleh terjadi tanpa keputusan eksplisit.

| Opsi | Isi | Kelebihan | Kekurangan / risiko | Dukungan perangkat yang ada |
|---|---|---|---|---|
| **A. arm64-only** | `abiFilters += arm64-v8a` | APK paling kecil; build tercepat; sederhana | memblokir instal di 32-bit-only dan x86/x86_64 | **berkurang** |
| **B. Semua ABI yang kini terpasang; engine hanya arm64** *(rekomendasi)* | `abiFilters` = ABI baseline (hasil pemeriksaan di atas; umumnya `arm64-v8a`, `armeabi-v7a`, `x86_64`); `CMakeLists.txt` membangun whisper.cpp **hanya** untuk `arm64-v8a`; ABI lain membangun JNI **stub** (`nativeIsSupported()=false`, tanpa engine) | instal tetap bisa di semua perangkat yang kini bisa; fitur AI dinonaktifkan dengan alasan di ABI lain (sesuai desain §9); ukuran tambahan kecil | dua jalur CMake yang harus dirawat; stub di ABI non-arm64 **tidak dapat diuji di perangkat 32-bit nyata** (hanya emulator bila ada); perlu uji `aapt2 dump badging` dan instal di emulator x86_64 | **tidak berubah** |
| C. Engine penuh di arm64 + armeabi-v7a | dua build engine | AI mungkin jalan di 32-bit | ukuran ±2×; build 32-bit ggml belum diverifikasi; RAM/kecepatan 32-bit tidak layak diasumsikan; tidak ada perangkat uji | tidak berubah, biaya tinggi |
| D. Varian APK (ABI splits / flavor `ai` dan `lite`) | beberapa APK per ABI atau dua flavor | APK `lite` tanpa native terpasang di mana saja | distribusi sideload (D-R1) jadi rumit: banyak berkas, `versionCode` per varian, pengguna harus memilih; risiko salah pasang; tidak ada manfaat dibanding B | tidak berubah, beban distribusi |

**Rekomendasi (paling menjaga kompatibilitas): Opsi B**, dengan syarat: (1) pemeriksaan baseline di atas selesai, (2) `abiFilters` diisi persis dengan ABI yang ada di APK baseline, (3) badging dibandingkan sebelum/sesudah. Opsi A hanya bila Anda **memutuskan secara eksplisit** meninggalkan perangkat 32-bit/x86. Sebelum keputusan T9, **tidak ada `abiFilters` yang boleh ditambahkan** (bahkan di cabang Spike pun, jangan melepas ABI lain tanpa mencatat dampaknya).

- Sinkronisasi dengan desain §9: kalimat "perangkat 32-bit — AI dinonaktifkan di sana" tetap benar **hanya** pada Opsi B (aplikasi tetap terpasang). Pada Opsi A kalimat itu salah (konflik C1).
- Ukuran: `.so` whisper.cpp+ggml arm64 → **tidak ada angka bersumber (BELUM TERVERIFIKASI)**; diukur di Spike. Stub ABI lain kecil. Model **tidak** di APK. Mode sideload APK (D-R1); AAB tidak dikejar.
- 16 KB pada library 32-bit: **belum diverifikasi** apakah persyaratan berlaku; stub 32-bit tetap diperiksa dengan `zipalign -P 16` bila alat melaporkannya.
- Dampak build: waktu build bertambah (CMake); `.so` tidak masuk repo.

### 6.4 RAM / kinerja
- Kebutuhan RAM per model: **tidak ada sumber resmi tepercaya yang saya temukan** (README Python Whisper menyebut VRAM, bukan whisper.cpp). **Tidak diperkirakan di sini**; diukur di Spike (P-19: VmHWM/PSS, batas RAM/RTF belum dinilai — A7).
- Risiko termal/baterai pada lagu panjang: mitigasi §4.5; terukur di Spike.

### 6.5 Risiko build & regresi Phase 1–7
| Risiko | Mitigasi |
|---|---|
| Build Debug/Release pecah (NDK/CMake, KSP/Hilt, WorkManager) | cabang terpisah; perubahan Gradle dibuat satu-satu; build Debug+Release dicatat jujur di `BUILD_NOTES.md`; **tidak dapat diverifikasi di sandbox** |
| R8 merusak JNI/Worker | aturan keep JNI; uji **Release** (bukan hanya Debug) |
| Manifest merge (FGS types, provider WorkManager) | uji `aapt2 dump badging`/`verify_apk.ps1` + instal nyata |
| Regresi playback/MediaSession/Bluetooth/widget | tidak mengubah `MusicService`; regresi playback sesuai daftar uji; hati-hati prioritas thread |
| Startup lambat (inisialisasi WorkManager/native) | inisialisasi malas; tidak memuat `.so` saat start |
| Room v2 | `MigrationTestHelper` dengan `1.json` asli (D-P8-6); tidak ada `fallbackToDestructiveMigration` |
| Ukuran/kompleksitas | proses tunggal dulu; `:ai` hanya bila perlu |

---

## 7. Daftar dependency

| # | Nama | Versi | Fungsi | Lisensi | Sumber resmi | Ukuran perkiraan | Kebutuhan | Status |
|---|---|---|---|---|---|---|---|---|
| 1 | Android NDK | **r27d (27.3.13750724) utama**; r29 (29.0.14206865) percobaan kedua | Kompilasi C/C++ | Android SDK License (alat) | developer.android.com/ndk | unduhan ±0,7–0,8 GB di PC (hanya build) [T: ukuran paket 714–834 MB] | **Wajib** | versi tersedia terverifikasi; **kompatibilitas AGP 8.7.3 belum terbukti** (§3.2A) |
| 2 | CMake (SDK Manager) | **3.22.1** (pin) | Build native | BSD-3 | SDK Manager | — | **Wajib** | minimum whisper.cpp di tag terkunci **[U]** (bukti sekunder: 3.5 di root 1.7.6/1.8.3; ggml belum diperiksa) |
| 3 | whisper.cpp (+ggml vendored) | tag rilis dikunci saat Spike (§3.1) | Mesin inferensi | **MIT** | github.com/ggml-org/whisper.cpp | `.so` arm64 **[U]**; kode sumber ±puluhan MB | **Wajib** (Spike & Phase 8) | tag **belum dikunci**; konflik sumber |
| 4 | `androidx.work:work-runtime-ktx` | **2.10.5** (2.11.x tidak dipakai) | Pelari antrean + FGS | Apache-2.0 | developer.android.com/jetpack/androidx/releases/work | ±1–2 MB di APK **[U]** | **Wajib** untuk Phase 8 (K5) | garis 2.10 terdokumentasi dikompilasi SDK 35; lolos `checkAarMetadata` **belum terbukti** (§4.1A) |
| 5 | `androidx.hilt:hilt-work` + `hilt-compiler` | — | `@HiltWorker` | Apache-2.0 | developer.android.com/jetpack/androidx/releases/hilt | — | **TIDAK diusulkan** (T4: pakai Hilt EntryPoint, nol dependency) | tidak ada versi diusulkan |
| 6 | `androidx.startup:startup-runtime` | transitif | Inisialisasi | Apache-2.0 | AndroidX | kecil | transitif (otomatis) | — |
| 7 | sherpa-onnx Whisper-ONNX (AAR/ONNX Runtime) | — | Pembanding | Apache-2.0 (kode) / MIT (bobot Whisper) | github.com/k2-fsa/sherpa-onnx | besar **[U]** | **Opsional** (pembanding; §2J poin 2) | **tidak diusulkan sekarang**; butuh proposal terpisah bila dipilih |
| — | Tanpa dependency baru | — | MediaExtractor/MediaCodec, `MessageDigest` SHA-256, SAF, Room, DataStore, Coroutines, Hilt, Media3 (sudah ada) | — | — | — | — | sudah ada di proyek |

Tidak diusulkan: `INTERNET`, library unduh, library model (ML Kit/TFLite/LiteRT/ExecuTorch), library audio pihak ketiga, SenseVoice (§2J), Dolphin (ditunda).

---

## 8. Urutan implementasi (Spike 8.0 dipisahkan dari Phase 8)

### A. Spike 8.0 — **hanya setelah instruksi eksplisit "mulai Spike 8.0"** (cabang terpisah; tidak mengubah baseline rilis)
1. **Persiapan environment (PC pengguna):** instal NDK r27d + CMake 3.22.1 via SDK Manager (r29 hanya percobaan kedua); jalankan **§3.2A** dan **pemeriksaan ABI baseline §6.3**; catat versi dan hasil di `BUILD_NOTES.md`; pastikan JDK 17 + Gradle 8.9 (sudah ada). *Perubahan: tidak ada di repo.*
2. Kunci whisper.cpp pada tag + commit SHA (T2); catat hash arsip.
3. Verifikasi artefak model persis (H1, S1) sesuai **§3.4A**: sumber resmi, lisensi, ukuran byte, kuantisasi, SHA-256 penuh (resmi + hitung lokal, harus sama) — pengguna mengunduh sendiri (tanpa INTERNET di aplikasi). Tanpa langkah ini model tidak boleh dipakai uji.
4. Build native minimal (`externalNativeBuild`; `abiFilters` **sesuai keputusan T9**, §6.3 — tidak melepas ABI lain tanpa mencatat dampak) + JNI uji (init, transkripsi, batal, free) — **kode uji di cabang spike, bukan produksi**.
5. Impor model via SAF + SHA-256 (prototipe `ModelImporter`) + uji G3.
6. Jalankan protokol §11A (audio sintetis/Common Voice/FLEURS/PJS; ≥3 ulangan; VmHWM/PSS/RTF/stabilitas; G1–G9).
7. Periksa statik 16 KB (G8); catat P-20 bila runtime belum bisa.
8. Tulis `PHASE8_SPIKE_REPORT.md` (data nyata, apa adanya); **keputusan model final/engine final ada di tangan pengguna** setelah laporan.

### B. Phase 8 (setelah Spike dilaporkan **dan** persetujuan implementasi — urutan sesuai desain §11)
- **8.0b Persiapan produksi:** T1/T2 dipindah dari cabang spike ke baseline rilis (hanya bila Spike lulus/lulus bersyarat); `ndkVersion`, CMake, `abiFilters` sesuai keputusan T9, aturan R8.
- **8.1 Fondasi data:** migrasi v2 (`lyrics` aditif + `ai_jobs`), `LrcSerializer`, parser kata, aturan §6.3, **alihkan `syncLyrics` ke repository**, uji unit + `MigrationTestHelper`. Tanpa AI.
- **8.2 Editor manual + karaoke.**
- **8.3 Model manager + pengaturan:** impor SAF, verifikasi, status, hapus.
- **8.4 Mesin AI + pipeline + pelari:** native produksi (`WhisperRecognizer`), `AudioDecoder`, `LyricsPipeline`, WorkManager (T3/T5; T4 = tanpa dependency tambahan), `AiJobRunnerWorker`, penjaga mulai FGS + uji U-F1..U-F8 (§4.5.6), notifikasi/FGS, batal/pulih; (8.4b opsional) mode idle + checkpoint.
- **8.5 Penyempurnaan & uji:** regresi playback/MediaSession/Bluetooth/widget, Debug+Release, `verify_apk.ps1` + pemeriksaan 16 KB, uji nyata di X6815D, dokumentasi, ZIP.
Setiap subtask: build Debug+Release, uji relevan, dokumen diperbarui; **tidak mengklaim AI berhasil sebelum diuji nyata**.

---

## 9. Konflik/temuan terhadap dokumen & source yang ada

| ID | Temuan | Dampak | Usulan (butuh persetujuan) |
|---|---|---|---|
| C1 | Desain §9: "perangkat 32-bit — AI dinonaktifkan" mengasumsikan app tetap terpasang, padahal `abiFilters arm64-v8a` dapat memblokir instalasi (dokumentasi sekunder; belum diuji di perangkat) | Dapat mengecualikan perangkat (dan emulator x86) | T9: Opsi B (§6.3) mempertahankan dukungan; Opsi A hanya dengan keputusan eksplisit |
| C2 | Desain §7 menyebut "WorkManager + foreground service" seolah dua komponen; WorkManager sudah menyediakan FGS (`SystemForegroundService`) | Menghindari service kustom tambahan | Selaraskan teks §7 (referensi ditambahkan; tidak mengubah keputusan) |
| C3 | Desain §7 menyebut "tipe yang dideklarasikan (Android 14+)" tanpa menetapkan tipe; Android 15 membatasi `dataSync`/`mediaProcessing` 6 jam/24 jam | Perlu tipe & penanganan timeout | T5/§4.5: **`dataSync` saja** (R1); `mediaProcessing` ditunda |
| C4 | Desain §7 mode idle (b) tidak ada mekanisme resume; FGS tak boleh dimulai dari latar; **mulai Worker tidak dijamin segera** (R1) | Job terjadwal/terputus bisa mengulang dari awal | T8: tahan mode idle sampai ada checkpoint; penjaga mulai + batas `attempts` (§4.4, §4.5.3) |
| C5 | `syncLyrics` menulis via `LyricsDao` langsung (§2 [S]) | Melewati aturan penulisan | Dialihkan di 8.1 (sudah di desain §6.3) |
| C6 | `allowBackup="true"` tanpa aturan; model aman karena `noBackupFilesDir` | Tidak ada konflik K-AA | Tidak ada perubahan; dicatat |
| C7 | Versi whisper.cpp: sumber resmi (v1.9.3) vs pihak ketiga (1.8.6) bertentangan | Pin versi belum bisa | Diverifikasi saat Spike |
| C8 | Kata "Whisper `small` ≈1–1,5 GB RAM [U]" di desain §2.2 tidak bersumber untuk whisper.cpp | Risiko salah ekspektasi | Tetap [U]; ukur di Spike |
| C9 | `PHASE8_AI_LYRICS_DESIGN.md` §2.2A baris H1 memuat **fragmen hash parsial** (`422f1ae4…8898`) dari riset P-21 | Fragmen bisa disalahpahami sebagai hash; melanggar aturan "tanpa hash parsial" | Fragmen **dihapus** dari tabel (diganti "BELUM TERSEDIA; diverifikasi saat Spike — §3.4A"); keputusan P-21 (poin 5) tidak berubah |
| C10 | Rekomendasi NDK awal proposal (r29 utama) tidak punya bukti kompatibilitas dengan AGP 8.7.3 (AGP 8.7 default NDK = r27.0.x) | Risiko build yang tidak perlu | R1: **r27d utama**, r29 percobaan kedua (T1) |
Tidak ada konflik dengan K1–K6, K-AA/P-24, P-19, P-21, P-25, D-P8-1..6 — semuanya dipertahankan.

---

## 10. Belum terverifikasi (tidak diasumsikan) — daftar R1
- **Toolchain:** r27d ↔ AGP 8.7.3 + Gradle 8.9 (build nyata); r29 ↔ AGP 8.7.3 (tidak ada pernyataan dokumentasi); minimum CMake di tag terkunci (root **dan** ggml); standar C++ di tag terkunci; clang NDK membangun tag tanpa error.
- **whisper.cpp:** tag/commit final (konflik 1.9.3 vs 1.8.6); nama field `whisper_full_params`/context params; magic/versi GGML; perilaku mmap; ukuran `.so`; RAM/RTF/latensi batal.
- **Model:** nama berkas persis, ukuran byte, kuantisasi, lisensi artefak, SHA-256 penuh H1 dan S1 (§3.4A).
- **WorkManager:** lolos `checkAarMetadata` 2.10.5 pada AGP 8.7.3/compileSdk 35; syarat compileSdk 2.11.x; API stop-reason.
- **FGS:** U-F1..U-F8 (§4.5.6); perilaku `dataSync` WorkManager pada API 34/35 (tidak bisa diuji di X6815D); pembatasan/kuota expedited; daftar pengecualian mulai-dari-latar (dibaca ulang saat 8.4).
- **ABI:** isi `lib/` APK baseline v0.8.1; perilaku instal pada perangkat 32-bit nyata (hanya dokumentasi sekunder); persyaratan 16 KB pada library 32-bit.
- Lain: ketersediaan alat ELF pada alur Windows; kualitas lirik nyanyian semua kandidat; dampak inisialisasi WorkManager ke cold start.

## 11. Sumber (resmi/tepercaya yang ditemukan sesi ini)
- WorkManager rilis: https://developer.android.com/jetpack/androidx/releases/work
- FGS timeout (Android 15): https://developer.android.com/develop/background-work/services/fgs/timeout
- Tipe FGS Android 15 (`mediaProcessing`): https://developer.android.com/about/versions/15/changes/foreground-service-types
- Troubleshooting FGS (batasan mulai dari latar; perbaikan WorkManager 2.10.5): https://developer.android.com/develop/background-work/services/fgs/troubleshooting
- Worker jangka panjang & tipe FGS: https://developer.android.com/guide/background/persistent/how-to/long-running
- Konfigurasi WorkManager kustom: https://developer.android.com/guide/background/persistent/configuration/custom-configuration
- 16 KB: https://developer.android.com/guide/practices/page-sizes · https://developer.android.com/16kb-page-size
- NDK: https://developer.android.com/ndk/downloads · https://developer.android.com/ndk/downloads/revision_history
- Auto Backup (`getNoBackupFilesDir()` dikecualikan): https://developer.android.com/training/backup/autosyncapi
- whisper.cpp: https://github.com/ggml-org/whisper.cpp/releases (rilis) — lisensi MIT
- AGP 8.7.0 (API maks 35; NDK default 27.0.12077973; Gradle min 8.9): https://developer.android.com/build/releases/agp-8-7-0-release-notes
- whisper.cpp `CMakeLists.txt` (sekunder): https://sources.debian.org/src/whisper.cpp/1.8.3%2Bdfsg-2/CMakeLists.txt · https://huggingface.co/spaces/Xenobd/whisper.cpp/blob/main/CMakeLists.txt (v1.7.6)
- WorkManager 2.11.x (minSdk 23; belum ada info compileSdk): https://developer.android.com/jetpack/androidx/releases/work
- FGS troubleshooting (mulai dari latar; WorkManager tunduk aturan sama): https://developer.android.com/develop/background-work/services/fgs/troubleshooting · https://developer.android.com/guide/background/index
- `INSTALL_FAILED_NO_MATCHING_ABIS` (sekunder): https://codemia.io/knowledge-hub/path/install_failed_no_matching_abis_when_install_apk · https://bugnet.io/blog/how-to-fix-install-failed-no-matching-abis-when-installing-android-game-builds
- Laporan P-21: `P21_MODEL_CANDIDATES_REPORT.md` (dokumen riset terpisah)

---

## 12. Tabel penutup T1–T10 (R1)

| ID | Rekomendasi final | Risiko tersisa | Perlu keputusan Anda? |
|---|---|---|---|
| **T1** Toolchain native | NDK **r27d** utama (r29 percobaan kedua), CMake 3.22.1, `ndkVersion` eksplisit, flag 16 KB eksplisit; prosedur §3.2A | Kompatibilitas dengan AGP 8.7.3/Gradle 8.9 **belum terbukti** sampai build nyata; minimum CMake ggml di tag terkunci belum diperiksa | **Ya — hanya persetujuan** (instal di PC saat Spike dimulai) |
| **T2** whisper.cpp | Kunci satu tag + commit SHA dari sumber resmi saat Spike | Sumber versi bertentangan (1.9.3 vs 1.8.6); field/format di tag belum diperiksa | Persetujuan saja |
| **T3** WorkManager | **2.10.5**; 2.11.x tidak dipakai | Lolos `checkAarMetadata` belum dibuktikan; syarat compileSdk 2.11.x tidak diketahui | Persetujuan saja |
| **T4** hilt-work | **Tidak ditambahkan**; Hilt EntryPoint di Worker; init bawaan dipertahankan | Biaya cold start init otomatis belum diukur | Tidak ada |
| **T5** Manifest | `FOREGROUND_SERVICE_DATA_SYNC`; `SystemForegroundService` tipe `dataSync` (merge); receiver Batal non-exported; tanpa `mediaProcessing`; tanpa mengubah initializer | Hasil merge manifest belum diverifikasi; perilaku `dataSync` API 34/35 tidak bisa diuji di X6815D | Persetujuan saja |
| **T6** Room v1→v2 | Sesuai desain (aditif + `ai_jobs`); `MigrationTestHelper` dengan `1.json` | Hanya risiko implementasi biasa | Persetujuan saja |
| **T7** Satu proses | Proses utama; `:ai` hanya jika Spike menunjukkan crash/OOM native | Crash native dapat mematikan pemutaran | Persetujuan saja |
| **T8** Mode eksekusi | On-demand dengan **penjaga mulai FGS** (§4.5), batas `attempts`, tanpa auto-resume tersembunyi; idle ditahan; jalur B/C hanya bila uji U-F1..U-F8 gagal | Mulai tidak dijamin saat berpindah ke latar; boot/restart memerlukan pengguna membuka aplikasi; API 34/35 tak teruji | Persetujuan saja; **Jalur C (FGS kustom) hanya diputuskan bila uji A gagal** |
| **T9** ABI | **Opsi B** (semua ABI baseline; engine hanya arm64; stub lain), setelah pemeriksaan `lib/` baseline | Stub non-arm64 tak teruji di perangkat 32-bit nyata; ukuran/kerumitan CMake naik | **YA — satu-satunya keputusan yang benar-benar butuh Anda:** B (rekomendasi) atau A (arm64-only, meninggalkan 32-bit/x86) |
| **T10** Pemisahan | Spike = T1, T2, T7, T9 + kode uji di cabang; Phase 8 = T3–T6, T8 | Spike tak menguji WorkManager/FGS; itu baru di 8.4 | Persetujuan saja |

Keputusan yang **sungguh** masih membutuhkan Anda: **T9** (kebijakan ABI) dan persetujuan eksplisit memulai Spike 8.0 (terpisah). Semua butir lain adalah persetujuan atas rekomendasi di atas. Tidak ada izin implementasi diberikan oleh dokumen ini.
