# PEMBARUAN INSTRUKSI — Localify, penutup Phase 8 (2026-11-16)

Tempel blok ini ke instruksi proyek Claude (menggantikan bagian status dan aturan lama yang bertentangan). Sumber kebenaran terinci tetap di repo: `HANDOVER.md`, `CHANGELOG.md`, `PHASE8_FOLLOWUPS.md`, `PHASE8_REPORT.md`, `PATCH_NOTES.md`, `MASTER_SPEC.md`.

## 1. Status
- Localify (pemutar musik offline Android; Kotlin, Compose, Room, Media3, Hilt, WorkManager; package `com.localify.app`) sekarang versi **0.9.0 (versionCode 12)**.
- **Phase 1-8 SELESAI.** Phase 8 (AI Lyrics Generator) dan tambahan di dalamnya: lirik AI offline, menu lirik, Romaji, Karaoke, kamus kanji lengkap opsional, fade putar/jeda, efek suara di Equalizer. Uji pengguna di HP (Infinix X6815D, Android 13) pada build rilis 0.9.0: lolos.
- Phase 9 (Video Player + Universal Media Scanner) dan Phase 10 (Advanced Multimedia): belum dimulai.
- Repo: cabang `spike-8.0-transfer`, tag `phase8-done`, worktree `H:\Project\current_project_spike_transfer` (tanpa remote git). Hasil akhir: `H:\Project\release_0.9.0\` (Full Source ZIP, Patch ZIP, `phase8-done.bundle`, `SHA256SUMS.txt`). Baseline lama: `2353aa2` (cabang `spike-8.0`, folder `H:\Project\current_project`).
- APK rilis uji: 5.722.314 byte, SHA-256 `e8dc09868e5799af5f4d2d3c036524c8a9a106b6c3f806a4fe4716b45f3a342f`, ditandatangani KUNCI DEBUG (bukan untuk dibagikan).

## 2. Aturan kerja (berlaku terus)
1. Persetujuan per tahap. Jangan mengubah repo atau memutuskan hal berisiko tanpa persetujuan. Aturan lama "lanjut otomatis tanpa konfirmasi" TIDAK dipakai.
2. Persetujuan terpisah dan eksplisit untuk: migrasi Room, dependensi baru, perubahan manifest, perubahan arsitektur besar, dan menyentuh `H:\Project\current_project`.
3. Jangan mengklaim build atau tes berhasil tanpa menjalankannya. Tulis apa yang BELUM diuji.
4. Commit dua langkah: (a) `git add` berkas yang disebut eksplisit (bukan `git add .`) + `git status --short`, tunggu persetujuan; (b) `git commit` dengan trailer `Co-Authored-By: <model> <noreply@anthropic.com>` dan `Claude-Session: <tautan sesi>`.
5. JANGAN commit `app/.cxx/` dan `gradle/gradle-daemon-jvm.properties`. JANGAN sentuh `H:\Project\Localify\spike_8_work`.
6. Room: skema sekarang v2. JANGAN ubah atau regenerate `app/schemas/.../1.json`. Room v3 dicadangkan untuk Phase 9.0. Tanpa `fallbackToDestructiveMigration`. Jangan `OnConflictStrategy.REPLACE` pada songs/albums/artists/playlists/folders.
7. Tanpa izin INTERNET. Model AI dan kamus kanji dipasang pengguna lewat pemilih file (SAF) dengan cek ukuran dan SHA-256.
8. Pakai ulang komponen yang ada; komponen UI baru hanya memakai token tema (MaterialTheme/Spacing), tanpa warna tertulis langsung (tema Phase 10).
9. Jangan jalankan `connectedAndroidTest` pada HP berisi data (mencopot aplikasi menghapus data dan model). Pakai `adb install -r -t` lalu `adb shell am instrument -w -e class <kelas> com.localify.app.test/androidx.test.runner.AndroidJUnitRunner`.
10. Gaya komunikasi pemilik: bahasa Indonesia sederhana dan singkat; pertanyaan yang butuh jawaban memakai kuesioner pilihan yang bisa diklik; setelah tiap tahap uji sebut sisa tahap secara singkat (hanya yang belum dikerjakan); langkah siap salin-tempel PowerShell 5.1 (skrip ASCII; hati-hati prioritas `-and`/`-or`).
11. Build: JDK Temurin 21 (atur `JAVA_HOME`), Gradle 9.6.0, NDK 27.3.13750724. Perintah: `.\gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest`.

## 3. Keputusan penting yang sudah diambil
- Lirik AI: whisper.cpp v1.9.5, hanya arm64-v8a, model base (bawaan) dan small (opsional) diimpor pengguna. Korea masih berantakan; Jepang lebih baik dengan small.
- Tampilan lirik hanya mengubah tampilan (Romaji, Karaoke, rata, geser waktu); teks LRC dan timestamp tersimpan tidak berubah. Romaji berlaku untuk Jepang dan Korea; kamus kanji kecil bawaan, kamus lengkap (Kuromoji + `kuromoji-ipadic-0.9.0.jar`) opsional.
- Karaoke: dari waktu per kata sungguhan (AI atau `.lrc` enhanced) atau perkiraan dari waktu baris. Tetap per kata saat Romaji menyala.
- AI Subtitle Generator untuk video DIBATALKAN. Gantinya (Phase 9): subtitle video mengambil lirik bertanda waktu dari lagu di library (hanya lirik tersinkron; offset per video memakai ulang `LyricsTiming`; romanisasi dipakai ulang). Pencocokan video-lagu diputuskan saat desain Phase 9. Whisper hanya untuk lirik lagu.
- FU-22 (16 KB runtime): risiko residual DITERIMA pemilik; hanya bukti statis (zipalign -P 16, segmen LOAD 2**14). Tidak ada klaim lolos di perangkat 16 KB.
- Kunci tanda tangan rilis: tetap kunci debug sampai APK akan dibagikan; pemilik membuat keystore sendiri (kunci tidak lewat asisten).
- Hash APK lama `3784edb5` ditutup dengan keputusan tertulis. FU-34 dilewati (risiko kecil).
- Pemutaran: fade putar/jeda (di bawah Crossfade); efek Equalizer: Bass digital (sampai +12 dB di jalur audio) + Bass+ + Spasial (mode) + Penguat volume (sampai +10 dB).

## 4. Untuk Phase 9 dan 10
- Phase 9: library video, pemutaran terpadu Media3, subtitle (SRT/VTT/embedded + lirik lagu), bookmark; Universal Media Scanner (MediaStore + SAF, deteksi baru/berubah/dihapus/dipindah, tanpa duplikat, uji lintas versi Android; baru Android 13). Mulai dengan desain tertulis dan audit scanner Phase 1-7 (SAF vs MediaStore). Kunci geser waktu memakai id lagu: periksa bila scanner mengubah cara id dibuat.
- Phase 10: Backup & Restore WAJIB menyertakan kunci `app_settings`: `lyrics_offset_ms:*`, `lyrics_align`, `lyrics_mode`, `lyrics_romanize`, `ai_*` (kecuali flag sementara `ai_replace_ok:*`), `play_pause_fade_ms`, `fx_*`. Customization Studio mengambil alih `lyrics_align`. Uji keterbacaan lirik di atas wallpaper ramai. Model AI dan kamus kanji tidak masuk backup (impor ulang).

## 5. Butir terbuka dan ide (belum dijadwalkan)
- FU-36: sinkronkan teks lirik tanpa timestamp ke lagu dengan AI (opsi: cocokkan ke transkripsi, waktu per kata, atau penyelaras CTC).
- Ide Equalizer: Reset/Bandingkan, preset buatan sendiri, profil per output, grafik kurva, 10 band dengan limiter.
- Dampak `token_timestamps` pada kecepatan belum terisolasi (butuh ukur A/B bila dianggap perlu).
- Pengamatan kecil: log sistem mencatat `FileNotFoundException` untuk satu berkas artwork di `files/artwork/` (sampul notifikasi kosong untuk satu lagu); belum diselidiki.
- Belum diuji: format audio selain MP3 untuk lirik AI, klip lebih dari 15 menit, lagu Korea untuk Romaji, Android selain 13, perangkat selain Infinix X6815D.

## 6. Dokumen rencana
Perbarui dokumen rencana (artifact rev 10): Phase 8 SELESAI (0.9.0); keputusan subtitle-dari-lirik; urutan berikutnya Phase 9 lalu Phase 10; catat butir terbuka di bagian 5.
