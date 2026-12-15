# BUILD NOTES

## Expected environment
- JDK 17, Android SDK Platform 35, Android Studio dengan dukungan AGP 8.7.3
- Gradle 8.9+ (AGP 8.7.x). Wrapper BELUM ada di repo.

## Build configuration
AGP 8.7.3, Kotlin 2.0.21 (+ plugin Compose compiler), KSP 2.0.21-1.0.28, Hilt 2.52, Room 2.6.1 (schema diekspor ke `app/schemas/`). Release (sejak 0.8.0): R8 + `isShrinkResources` aktif (`-PnoMinify` untuk diagnosis), signing dari `keystore.properties` atau kunci debug bila tidak ada.

## Build commands
Membuat wrapper (sekali): `gradle wrapper --gradle-version 8.9` (atau buka di Android Studio).
- Debug APK: `./gradlew :app:assembleDebug` -> `app/build/outputs/apk/debug/app-debug.apk`
- Unit test: `./gradlew :app:testDebugUnitTest`
- Release (Phase 7): `./gradlew :app:assembleRelease`

## Build failures (laporan pengguna, build nyata)
- 2026-11-12: `Type.kt:10:32 Argument type mismatch: GenericFontFamily, expected SpanStyle` (positional args pada `TextStyle`). Diperbaiki di patch1 dengan named arguments. Setelah patch: build berhasil (dilaporkan pengguna).

## Build failures (laporan pengguna) — Release, 2026-11-12
- Varian release 0.3.0: `:app:lintVitalAnalyzeRelease` gagal (`AndroidLintWorkAction`, pesan "25.0.4") + "Failed to stop service LintClassLoaderBuildService". Log menunjukkan Gradle 9.6.0. Diagnosis (inferensi, belum dikonfirmasi): "25.0.4" kemungkinan versi JDK 25 yang tidak dikenali lint AGP 8.7.3; Gradle 9.x juga di luar yang didukung AGP 8.7.x (butuh 8.9+, <9).
- Fix sementara 0.4.0: `lint { checkReleaseBuilds = false }`. Fix yang dianjurkan: Gradle JDK 17/21 (Android Studio: Settings > Build Tools > Gradle > Gradle JDK) dan wrapper Gradle 8.9, lalu aktifkan lint lagi.
- Catatan: `assembleRelease` menghasilkan APK UNSIGNED sampai signing dikonfigurasi (Phase 7).

## Build failures (laporan pengguna) — Phase 3, 2026-11-12
- `Could not resolve androidx.media3:media3-exoplayer:1.4.1 ... No cached version ... available for offline mode` (12 task gagal berantai). Penyebab: Gradle **Offline Mode** aktif di mesin pengguna sehingga dependency baru tak bisa diunduh. Bukan bug kode. Fix: matikan Offline Mode (Android Studio > Gradle > Toggle Offline Mode / hapus `--offline` / `org.gradle.offline=true`) dan sync dengan internet. Setelah itu build Phase 3 berhasil (dilaporkan pengguna).
- Catatan: dialog "Ingin mengupdate aplikasi ini?" saat memasang release di atas debug = normal (applicationId sama); release unsigned/berbeda kunci bisa gagal pasang. Opsi: uninstall debug dulu, atau tambah `applicationIdSuffix = ".debug"` (belum dilakukan).

## Dependency issues
Belum ada yang tercatat — resolve dependency belum pernah dijalankan.

## Build failures
Belum ada build yang dijalankan, jadi tidak ada kegagalan terukur.
Temuan analisis statis (bukan hasil build): scaffold V1 tidak memuat plugin Compose compiler yang wajib di Kotlin 2.0 -> diperbaiki di 0.2.0.

## Build fixes
- 0.2.0: menambah `org.jetbrains.kotlin.plugin.compose` (root + app).

## Successful build records
- 2026-11-12 (dilaporkan pengguna, Windows): 0.2.0-patch1 build berhasil, Phase 1 lolos. Perintah/hasil test rinci tidak dilaporkan.
- 0.3.0 (Phase 2) dan 0.4.0 (Phase 3): build debug berhasil menurut pengguna, diuji di perangkat.
- 0.5.0 (Phase 4): build debug berhasil menurut pengguna, "lolos uji".
- 0.6.0 (Phase 5): build debug berhasil menurut pengguna, "lolos uji coba, semua fitur berhasil".
- 0.7.0 (Phase 6): lolos pengujian awal menurut pengguna.
- 0.7.1 (Phase 6 Enhancement) dan 0.7.2 (Widget Fix): uji pengguna "berhasil dan lolos" (2026-11-14) — rincian build tidak dilaporkan.
- 0.8.0 (Phase 7): Gradle Sync gagal (impor `Properties` hilang) -> diperbaiki di fix1.
- **2026-11-14 (dilaporkan pengguna): 0.8.0-fix1 `assembleRelease` BERHASIL** (source identik dengan ZIP `Localify_v0.8.0-fix1_UNVERIFIED_FullSource.zip`; mencakup kode Commit 1 + Commit 2). Debug build juga BERHASIL (pengguna, 2026-11-14). Tes, instalasi/peluncuran APK release: belum dilaporkan.
- 0.8.1 (perbaikan Bluetooth Auto-Play): BELUM dibuild.

## Session 2026-11-12 (sandbox AI)
Environment: JDK 21 tersedia; Gradle, Android SDK, dan akses jaringan TIDAK tersedia. `gradle`/`kotlinc` tidak ada. Satu-satunya validasi: pemeriksaan statis skrip (kurung seimbang, package vs path, import internal terselesaikan kecuali ekstensi `toDomain` yang false-positive).

## Release build information
- 0.8.0-fix1 (versionCode 10): release build berhasil (pengguna, 2026-11-14). R8 aktif. Tanpa `keystore.properties` -> ditandatangani kunci debug (uji saja). Verifikasi APK (A5) belum dijalankan.

## Session Phase 2 (sandbox AI)
Sandbox tetap tanpa Gradle/SDK/jaringan; hanya cek statis (kurung, package). Catatan: scanner memakai API platform (DocumentsContract, MediaMetadataRetriever) sehingga hanya bisa diuji di perangkat/emulator.

## Session Phase 3 (sandbox AI)
Tetap tanpa Gradle/SDK/jaringan; hanya cek statis (kurung, package). Dependensi baru: media3-exoplayer 1.4.1, media3-session 1.4.1 (belum di-resolve).

## Session Phase 4 (sandbox AI)
Tetap tanpa Gradle/SDK/jaringan; hanya cek statis (kurung, package). Tidak ada dependensi baru. Query Room baru (JOIN/HAVING/subquery) baru tervalidasi saat KSP berjalan di mesin pengguna.

## Session Phase 5 (sandbox AI)
Tetap tanpa Gradle/SDK/jaringan; hanya cek statis (kurung, package). Tidak ada dependensi baru. Catatan API: `AudioEffect.setEnabled` mengembalikan Int sehingga dipanggil sebagai fungsi, bukan properti Kotlin.

## Session Phase 6 (sandbox AI)
Tetap tanpa Gradle/SDK/jaringan; hanya cek statis (kurung, package) + validasi XML well-formed untuk resource/manifest. Tanpa dependensi baru. Risiko API: `androidx.media3.session.MediaButtonReceiver` dan `MediaSession.Callback.onPlaybackResumption` (UnstableApi, dibungkus `@OptIn`).

## Session Phase 6 Enhancement (sandbox AI)
Tetap tanpa Gradle/SDK/jaringan/perangkat. Validasi statis: kurung seimbang, package vs path, XML well-formed, ID tiga layout widget identik, hanya kelas RemoteViews yang diizinkan (View polos dihapus). Risiko API: DefaultMediaNotificationProvider/BitmapLoader (UnstableApi, `@OptIn`), `IntentCompat.getParcelableExtra`. Receiver Bluetooth memakai EntryPoint Hilt (bukan @AndroidEntryPoint) untuk menghindari `super.onReceive` abstrak di Kotlin.

## Session Phase 6 Widget Fix (sandbox AI)
Tanpa Gradle/SDK/perangkat: build Debug/Release dan validasi pemutaran TIDAK dijalankan. Hanya inspeksi kode + cek statis. Phase 7 sengaja belum dimulai (aturan urutan dari pengguna).

## Phase 7 — konfigurasi release (sandbox AI, belum dijalankan)
- Perintah: `./gradlew :app:assembleRelease` (R8 + shrinkResources). Diagnosis: `-PnoMinify`.
- Signing: buat keystore (`keytool -genkeypair -v -keystore localify-release.jks -alias localify -keyalg RSA -keysize 2048 -validity 10000`), salin `keystore.properties.example` -> `keystore.properties`. Tanpa file itu, APK rilis memakai kunci debug (uji saja).
- Verifikasi APK: `scripts/verify_apk.ps1` (apksigner, aapt2). Output: `app/build/outputs/apk/release/app-release.apk`.
- Tes instrumented butuh perangkat/emulator: `./gradlew :app:connectedDebugAndroidTest`.
- Lint rilis masih dimatikan (lihat catatan JDK 25 / Gradle 9.6 di atas).
- Validasi statis sesi ini saja: kurung seimbang. Tidak ada build.

## Perbaikan Gradle Sync — "Unresolved reference 'Properties'" (Phase 7, 2026-11-14)
- **Gejala (laporan pengguna):** `app/build.gradle.kts:11:21: Unresolved reference 'Properties'`.
- **Akar masalah:** blok signing yang ditambahkan di Phase 7 Commit 1 (`28f675d`) memakai `Properties()` dan `FileInputStream`, tetapi baris `import java.util.Properties` / `import java.io.FileInputStream` TIDAK pernah tertulis ke file. Penyebab di sisi saya: skrip edit menambahkan impor ke variabel di memori lalu tidak menulisnya ke disk, sedangkan langkah edit berikutnya membaca ulang file dari disk. Validasi saya waktu itu hanya menghitung kurung seimbang, sehingga tidak menangkapnya. Bug ini sudah ada sejak Commit 1 (bukan akibat commit 2/3).
- **Perbaikan:** menambahkan dua `import` di baris 1-2 `app/build.gradle.kts` (sebelum `plugins {}`); isi lain tidak diubah (signing, R8/shrink, ProGuard, dependensi tetap).
- **Validasi yang DIJALANKAN:** isi file dibaca ulang dari disk (impor di baris 1-2), `git diff` hanya menambah 3 baris, pemeriksaan statis semua `*.kts` (setiap pemakaian `Properties`/`FileInputStream`/`File` diimpor), kurung seimbang, dan pemeriksaan impor heuristik pada file Kotlin yang berubah di Phase 7 (tidak ada yang hilang).
- **Validasi yang TIDAK dapat dijalankan (sandbox tanpa Gradle/SDK):** Gradle Sync dan Debug Build — status NOT RUN sampai pengguna menjalankannya.

## Session 0.8.1 — perbaikan Bluetooth Auto-Play (sandbox AI, 2026-11-14)
- Lingkungan: Gradle ada, tetapi Android SDK, jaringan, dan perangkat TIDAK ada -> Debug/Release/tes NOT RUN.
- Validasi yang DIJALANKAN: manifest XML well-formed; kurung kurawal/biasa seimbang pada 3 file Kotlin baru/berubah; signature DAO yang dipanggil (`SettingsDao.get`, `QueueDao.getAll`) diverifikasi suspend; diff source hanya menyentuh file yang tercantum di PATCH_NOTES.
- Izin baru: `android.permission.BLUETOOTH` (maxSdkVersion 30, izin normal). Tidak ada dependensi baru.
- Risiko lint: receiver exported untuk broadcast sistem (lint rilis masih dimatikan).

## Phase 8.5 - catatan build (2026-11-16, build nyata di mesin pengguna)
- Catatan: bagian "Expected environment" dan "Build commands" di atas USANG (JDK 17, Gradle 8.9, "wrapper belum ada"). Build di bawah ini yang nyata.
- JDK: Temurin 21 (`C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot`). JAVA_HOME tidak diset permanen; di jendela PowerShell baru atur `$env:JAVA_HOME` dan `$env:Path` sebelum Gradle. Gradle 9.6.0.
- Hasil A1: BUILD SUCCESSFUL (Debug, kompilasi tes HP, Release); 135 tes JVM lulus; APK debug 28,5 MB. Ukuran rilis resmi dicatat di A7.
- Native: whisper.cpp dibangun hanya untuk arm64-v8a (ABI lain memakai JNI stub); `-Wl,-z,max-page-size=16384`. Uji 16 KB pada perangkat sungguhan belum dilakukan (FU-22).
- Berkas lokal yang tidak boleh di-commit: `app/.cxx/` dan `gradle/gradle-daemon-jvm.properties` (berisi toolchainVersion=25; dibiarkan, build tetap berhasil).
- Uji HP: 56 tes instrumentasi lulus (`connectedDebugAndroidTest`) tanpa mencopot aplikasi. Hasil ukur dan ketahanan: PHASE8_REPORT.md.
## Penutup Phase 8 - build 0.9.0 (kode 12), 2026-11-16 (build nyata di mesin pengguna)
- Lingkungan: JDK Temurin 21 (`C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot`), Gradle 9.6.0, NDK 27.3.13750724, SDK di `H:\Users\Android\Sdk` (build-tools 34/35/36). `JAVA_HOME` tidak diset permanen; atur sebelum Gradle.
- Perintah: `.\gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin`. Hasil: BUILD SUCCESSFUL; 277 tes JVM, 0 gagal, 2 dilewati (uji nyata kamus butuh `LOCALIFY_KUROMOJI_JAR`, contoh: `$env:LOCALIFY_KUROMOJI_JAR="H:\path\kuromoji-ipadic-0.9.0.jar"`).
- Tes Room di HP (tanpa menghapus data aplikasi): pasang APK debug dan APK tes dengan `adb install -r -t`, lalu `adb shell am instrument -w -e class com.localify.app.LocalifyDatabaseTest com.localify.app.test/androidx.test.runner.AndroidJUnitRunner` (30 tes lulus); kelas lain: `AiJobRepositoryTest` (6), `AiJobCleanupTest` (2). Jangan memakai `connectedAndroidTest` pada HP berisi data (mencopot aplikasi menghapus data dan model).
- APK rilis (R8 aktif, ditandatangani KUNCI DEBUG): 5.722.314 byte, SHA-256 `e8dc09868e5799af5f4d2d3c036524c8a9a106b6c3f806a4fe4716b45f3a342f` (build final 2026-11-16 20:01, setelah dua perbaikan uji rilis; menggantikan hash 542eaa85... dari build 19:46). `aapt2 dump badging`: versionCode 12, versionName 0.9.0, native-code arm64-v8a.
- Pemeriksaan 16 KB (statis): `zipalign.exe -c -P 16 -v 4 app-release.apk` -> Verification successful (ketiga `.so` OK); `llvm-objdump.exe -p <so>` -> semua segmen LOAD `align 2**14`. Uji runtime 16 KB tidak dilakukan (FU-22: risiko residual diterima pemilik).
- Native: whisper.cpp hanya arm64-v8a (ABI lain memakai JNI stub), `-Wl,-z,max-page-size=16384`; sejak 8.8 JNI juga membaca waktu per token.
- Dependensi baru sejak 8.5: `kuromoji-core:0.9.0` (APK rilis +20,7 KB sebelum dipakai kode). Kamus ipadic tidak ikut APK.
- Berkas lokal yang tidak boleh di-commit: `app/.cxx/` dan `gradle/gradle-daemon-jvm.properties`.
- Uji pengguna pada APK rilis 0.9.0 di HP (2026-11-16): efek equalizer, Lirik AI, Romaji dengan kamus lengkap, Karaoke dari waktu per kata AI, fade dan ikon putar/jeda, Romaji + Karaoke per kata: lolos. Dua perbaikan setelah uji awal (Karaoke per kata saat Romaji menyala; ikon putar/jeda saat fade) sudah diuji ulang. Hash APK final dicatat saat ZIP akhir dibuat.

## Sesi 2026-11-18 sampai 2026-11-19 — Visualizer, Equalizer, Player Continuity, Immersive, MX Player (build nyata di mesin pengguna)
- Lingkungan: JDK Temurin 21 (`C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot`, `JAVA_HOME` diatur per sesi), Gradle 9.6.0 (`.\gradlew.bat` di PowerShell), SDK `H:\Users\Android\Sdk`, `adb` di `H:\Users\Android\Sdk\platform-tools\adb.exe`, HP Infinix X6815D (Android 13) terhubung. Konfigurasi Gradle dan `app/build.gradle.kts` tidak berubah sejak `590bd5b`.
- Perintah yang dijalankan: `.\gradlew.bat :app:testDebugUnitTest :app:installDebug` (dan `:app:assembleDebug`). Hasil tes JVM (0 gagal, 3 dilewati): 732 (Visualizer dan Equalizer, `590bd5b`), 754 (`8709c00`, penutup Player Continuity), 764 (Immersive 1a), 767 (1c), 784 (`446d646`, audio eksternal dan menu Trek Audio), 791 (`fe7ae63`), 796 (worktree dengan Tahap 4 subtitle yang belum di-commit; `assembleDebug` berhasil, APK debug 27.663.677 byte, 2026-11-19).
- TIDAK dijalankan pada sesi ini: build rilis (R8), tes Room/instrumentasi di HP, lint rilis. Hash APK rilis terakhir tetap yang dicatat untuk 0.9.0 di atas.
- Pemantauan perangkat: `adb logcat -v threadtime` (rekaman ke berkas di folder sementara; kata kunci: `FATAL EXCEPTION`, `Changing focus`, `will setRequestedOrientation`, `AudioTrack`). Log ini menemukan dua bug nyata yang tidak tertangkap tes JVM (lihat di bawah).
- Masalah dan solusi penting:
  - Crash saat masuk PiP (`IllegalArgumentException: maxWidth(-48) must be >= than minWidth(0)` di `ListItem`): `NavHost` tetap disusun di jendela PiP 192x108 dp. Solusi: `NavHost` tidak disusun saat PiP (`LocalifyApp.kt`).
  - Crash pemutaran (`IllegalArgumentException: The source buffer is this buffer` di `VideoAudioFxProcessor.queueInput`): `replaceOutputBuffer(0)` pada `BaseAudioProcessor` mengembalikan `EMPTY_BUFFER` yang bisa sama dengan masukan. Solusi: kembali tanpa memanggilnya bila tidak ada keluaran.
  - Audio eksternal tidak langsung berbunyi atau tidak langsung terlepas: `replaceMediaItem` pada item yang sedang diputar tidak memuat sumber gabungan dengan andal. Solusi: bangun ulang antrean dengan `setMediaItems(daftar, indeks, posisi)` lalu `prepare()`.
  - Navigation bar muncul dan tertinggal saat menu atau dialog dibuka: popup dan dialog adalah jendela terpisah yang mengambil fokus (log WindowManager "Jendela Pop-Up"). Solusi: menu layar penuh di dalam komposisi, penerapan ulang bar saat jendela utama kembali berfokus, dan efek immersive di dialog.
  - Pita abu-abu di area notch setelah `layoutInDisplayCutoutMode = ALWAYS`: dibatalkan (perilaku bawaan dipulihkan).
  - Dialog pemilih berkas menutup sendiri: kontrol layar penuh disembunyikan otomatis karena dialog tidak terdaftar sebagai "menu terbuka". Solusi: tambahkan ke syarat `menuOpen`.
  - Kegagalan kompilasi yang ditemui dan diperbaiki: impor `viewModelScope`/`height`/`ImmersiveBackButton` hilang, `LocalContext.current` di dalam `remember {}`, escape `\N` pada string Kotlin.
- Alat: `adb kill-server` lalu `adb start-server` bila `installDebug` melaporkan "No connected devices" (menghentikan seluruh proses `adb.exe` mematikan server; hentikan hanya proses `adb logcat`). Peringatan git "LF will be replaced by CRLF" normal dan tidak mengubah isi.
- Berkas lokal yang tidak boleh di-commit: `app/.cxx/` dan `gradle/gradle-daemon-jvm.properties`.
