# PATCH_NOTES — v0.9.0 (Penutup Phase 8: AI Lyrics Generator)

- **Patch version:** 0.9.0 (versionCode 12)
- **Base Full Source:** v0.8.1 = baseline git `2353aa2` ("baseline: Localify pre-Spike 8.0"). Patch ini berisi semua berkas yang BARU atau BERUBAH sejak baseline itu; tidak ada berkas yang dihapus.
- **Objective:** Phase 8 selesai: lirik AI offline (whisper.cpp) dengan model yang dipasang pengguna; tampilan lirik baru (menu, geser waktu, rata, Romaji, Karaoke); kamus kanji lengkap opsional; fade putar/jeda; efek suara di Equalizer; tindak lanjut tahap D.
- **Status:** DIBANGUN DAN DIUJI pengguna di HP (Infinix X6815D, Android 13), build rilis 0.9.0 lolos (2026-11-16). Tes JVM: 277, 0 gagal, 2 dilewati (uji nyata kamus butuh `LOCALIFY_KUROMOJI_JAR`). Tes Room di HP lulus (30 + 6 + 2).
- **APK rilis (uji, ditandatangani KUNCI DEBUG; BUKAN untuk dibagikan):** 5.722.314 byte, SHA-256 `e8dc09868e5799af5f4d2d3c036524c8a9a106b6c3f806a4fe4716b45f3a342f` (build 2026-11-16 20:01). APK tidak termasuk dalam ZIP.

## Added (ringkas; daftar berkas lengkap: isi Patch ZIP atau `git diff --name-status 2353aa2 HEAD`)
- **Native AI:** `app/src/main/cpp/` (inti JNI `localify_whisper_*`, CMake, whisper.cpp v1.9.5 ter-vendor di `third_party/whisper.cpp` dengan `VENDOR_LOCK.md`), hanya arm64-v8a.
- **Domain/data AI:** `domain/ai/*`, `data/ai/*` (model, pipeline, antrean, worker, notifikasi, penyusun kata dari token), `data/kanji/*`, `domain/lyrics/{LrcSerializer,Romanizer,KanjiReadings,KanjiReader,MorphKanjiReader,MorphTokenizer,KanjiDictionaryCatalog,RomajiWords,LyricsDisplay,LyricsOrigin}.kt`, `domain/playback/*`.
- **Pemutaran:** `playback/{FadingPlayer,VolumeMixer,DigitalBassProcessor}.kt`.
- **UI:** `feature/player/LyricsMenuSheet.kt`, `feature/settings/{AiLyricsSection,AiLyricsSettingsViewModel,KanjiDictionarySection,KanjiDictionarySettingsViewModel}.kt`.
- **Tes:** `app/src/test/**` (JVM), `app/src/androidTest/**` (Room: `LocalifyDatabaseTest`, `AiJobRepositoryTest`, `AiJobCleanupTest`).
- **Lisensi dan dokumen:** `NOTICE.md`, `app/src/main/assets/licenses/{whisper.cpp-LICENSE,kuromoji-LICENSE,kuromoji-NOTICE}.txt`, `PHASE8_*.md`, `DECISIONS.md`, `SCANNER_DESIGN.md`, `ROADMAP_AUDIT.md`, `scripts/verify_*`, `tests_host/`, `spike_evidence/`.
- **Skema:** `app/schemas/` (Room v2). Jangan ubah atau regenerate `1.json`.

## Modified (31 berkas)
`BUILD_NOTES.md`, `CHANGELOG.md`, `HANDOVER.md`, `MASTER_SPEC.md`, `app/build.gradle.kts` (versi 0.9.0/12; NDK/CMake arm64-v8a; WorkManager 2.9.1; `kuromoji-core:0.9.0`), `app/proguard-rules.pro`, `AndroidManifest.xml` (izin `FOREGROUND_SERVICE_DATA_SYNC` dan layanan latar WorkManager `dataSync`), `LocalifyDatabase.kt` (Room v2), `Lyrics.kt` (entity dan model), `SettingKeys.kt`, `LibraryEntityDaos.kt`, `LocalLyricsRepository.kt`, `LocalScanRepository.kt`, `LocalStatsAndSettingsRepositories.kt`, `DatabaseModule.kt`, `RepositoryModule.kt`, `LrcParser.kt`, `Equalizer.kt`, `AdvancedRepositories.kt`, `EqualizerScreen.kt`, `EqualizerViewModel.kt`, `LyricsPanel.kt`, `LyricsViewModel.kt`, `NowPlayingScreen.kt`, `SettingsScreen.kt`, `SettingsViewModel.kt`, `EqualizerManager.kt`, `FadeController.kt`, `MusicService.kt`, `LocalifyDatabaseTest.kt`.

## Removed
Tidak ada.

## Compatibility notes
- **Room v1 -> v2** (tabel `ai_jobs`, kolom asal lirik) lewat Migration; tanpa `fallbackToDestructiveMigration`. Room v3 dicadangkan untuk Phase 9.0.
- **Tanpa izin INTERNET.** Model Whisper dan kamus kanji dipasang pengguna lewat pemilih file (SAF) dan diperiksa ukuran + SHA-256. Izin baru: `FOREGROUND_SERVICE_DATA_SYNC` (layanan latar pembuatan lirik).
- **Dependensi baru:** `kuromoji-core:0.9.0` (Apache-2.0, sekitar 97 KB; kamus ipadic TIDAK dibundel) dan WorkManager 2.9.1. Native: whisper.cpp v1.9.5 (MIT), hanya arm64-v8a (ABI lain memakai JNI stub); `-Wl,-z,max-page-size=16384`.
- **16 KB:** bukti statis (zipalign `-P 16` dan segmen LOAD 2**14) lolos; uji runtime tidak dilakukan, risiko residual DITERIMA pemilik (FU-22).
- Pengaturan baru disimpan di `app_settings` (tanpa migrasi): `lyrics_*`, `ai_*`, `play_pause_fade_ms`, `fx_*`.
- Rilis ditandatangani kunci debug sampai APK akan dibagikan; kunci rilis dibuat pemilik (`keystore.properties`, lihat `keystore.properties.example`).

## Installation
Gunakan Full Source v0.9.0 (disarankan) atau ekstrak Patch ZIP di root source baseline `2353aa2` (menimpa berkas yang sama). Build: JDK 21, Gradle wrapper proyek, NDK 27.3.13750724; atur `JAVA_HOME` lalu `.\gradlew :app:assembleRelease`. Pasang ke HP dengan `adb install -r` (data dan model tetap). Rincian: BUILD_NOTES.md.

## Known limits
Kualitas lirik Korea berantakan; waktu per kata Whisper berupa perkiraan; Romaji dengan kamus kecil terbatas; hanya diuji di Android 13 dan satu perangkat; format audio selain MP3 dan klip lebih dari 15 menit belum diuji untuk lirik AI. Daftar lengkap: HANDOVER.md bagian 13 dan PHASE8_FOLLOWUPS.md.
