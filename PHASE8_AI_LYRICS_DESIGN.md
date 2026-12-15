# PHASE 8 — AI LYRICS GENERATOR: EVALUASI MODEL & DESAIN TEKNIS

Status: **Keputusan desain D-P8-1..6 DISETUJUI pengguna (2026-11-14, §13). Itu BUKAN persetujuan implementasi/Spike 8.0 dijalankan. Tidak ada kode Phase 8 yang ditulis.** Amandemen **D-R15.1–15.3 (P8-1/3/5) DISETUJUI** dan sudah dimasukkan ke desain ini (ditandai **[D-R15.x]**); keputusan D-R lain: lihat `DECISIONS.md`.
Baseline source: v0.8.1 (tidak berubah). Tanggal: 2026-11-14.
> **Amandemen disetujui (2026-11-14, `DECISIONS.md` D-R15.1–15.3):** [D-R15.1] `lyrics_jobs` → `ai_jobs` generik (lirik + subtitle); [D-R15.2] baris "Restore" pada tabel §6.3; [D-R15.3] model di luar auto-backup (`noBackupFilesDir`). Teks lama yang digantikan dicatat sebagai *(semula: …)*. Perangkat uji Spike: Infinix X6815D, Android 13, RAM fisik 8 GB (D-R2; satu perangkat, SoC/ABI [U]).

Dasar: `LYRICS_AUDIT.md` (bagian 4 disetujui pengguna dengan 8 ketentuan wajib, lihat §1), `SCANNER_DESIGN.md` (urutan migrasi).

Konvensi bukti: **[T]** = terukur/tercantum di sumber yang saya baca; **[U]** = TIDAK terukur / belum diverifikasi — harus dibuktikan lewat prototipe di perangkat sebelum dijadikan klaim. Tidak ada janji akurasi sempurna.

---

## 1. Ketentuan wajib (dari persetujuan pengguna) → bagaimana desain memenuhinya

| # | Ketentuan | Pemenuhan |
|---|---|---|
| 1 | Semua lirik lama tetap kompatibel | Migrasi aditif; `lrcText` tetap kanonik; parser lama tetap membaca teks baru (tag kata dibuang oleh parser lama). Lirik lama mendapat `origin='FILE'` (lihat §6.2) |
| 2 | Bedakan FILE / MANUAL_IMPORT / AI_GENERATED / USER_EDITED | Kolom `origin` |
| 3–4 | USER_EDITED terlindungi; impor ulang & AI tak boleh menimpa tanpa persetujuan | Aturan tulis terpusat di repository (§6.3); cadangan `backupLrcText` agar dapat dibatalkan |
| 5 | Timing per kata bertahan saat simpan/baca/edit | Format LRC diperluas `<mm:ss.xx>` + `LrcParser`/`LrcSerializer` round-trip + uji (§6.1) |
| 6 | Tetap pakai tabel & repository lirik yang ada | `lyrics` + `LyricsRepository` diperluas; tidak ada tabel lirik kedua |
| 7 | Hapus model AI ≠ hapus lirik | Model disimpan di `noBackupFilesDir/models/` **[D-R15.3]** (semula `filesDir/models/`), tanpa FK ke `lyrics`; hanya file model yang dihapus |
| 8 | Migrasi aditif & aman | Hanya `ALTER TABLE ADD COLUMN` (+ default) dan `CREATE TABLE`; tanpa DROP/rename |

---

## 2. Evaluasi kandidat model & runtime offline

### 2.1 Fakta akurasi lirik dari nyanyian (ALT) — dasar keputusan
- **[T]** Whisper besar pada campuran vokal+musik: sekitar 25–45% WER (Jam-ALT); Whisper-large dengan petunjuk bahasa ≈ 28–36%. Pipeline open terbaik yang saya temukan ≈ 20%; sistem komersial ≈ 16%. Artinya **hasil model besar sekalipun masih banyak kata salah**.
- **[T]** large-v2 lebih baik dari large-v3 untuk lirik dengan petunjuk bahasa (27.9% vs 32.6% WER, Jam-ALT).
- **[T]** Satu titik data model kecil: whisper-small zero-shot pada kumpulan nyanyian vokal-terisolasi 37.5% WER (proyek komunitas, bukan benchmark baku) → **model kecil jauh di bawah 30%-an**. Tiny/base: **[U]** tidak ada angka nyanyian yang saya temukan; harus diperkirakan lebih buruk.
- **[T]** Bahasa sumber daya rendah sangat buruk: Whisper-medium zero-shot lagu Yunani 92% WER. **Bahasa Indonesia: [U]** tidak ada data ALT; Whisper mendukung "id" untuk ucapan, kualitas pada nyanyian harus diuji.
- **[T]** Pemisahan vokal sebelum ASR tidak selalu membantu (HTDemucs vs pemisah internal komersial: 37.5 vs 32.4 WER pada Whisper-large-v2 → kualitas pemisah sangat memengaruhi); pada musik klasik kesalahan lebih dipengaruhi gaya menyanyi daripada iringan.
- **[T]** Perilaku Whisper pada lagu: halusinasi/loop pada intro-instrumental, backing vocal & vokal non-leksikal sering dihapus. Mitigasi wajib: `no_context` (setara `condition_on_previous_text=False`), petunjuk bahasa eksplisit, filter no-speech, deteksi pengulangan.
- **Kesimpulan jujur:** hasil AI adalah **draf yang perlu dikoreksi**, bukan lirik akhir. Editor manual (§8) bukan opsional.

### 2.2 Tabel kandidat

| Kandidat | Ukuran (disk) | RAM puncak | Bahasa | Lisensi | Timing kata | Android | Putusan |
|---|---|---|---|---|---|---|---|
| Whisper **tiny** (39M) | ≈75 MB [T] | ≈<0.5 GB [U] | ±99 | MIT | DTW token | via whisper.cpp | **Tidak direkomendasikan** untuk nyanyian (terlalu lemah) — hanya untuk uji alur |
| Whisper **base** (74M) | ≈142 MB [T] | [U] | ±99 | MIT | DTW token | ya | Tier "Hemat" (kualitas rendah; peringatan di UI) |
| Whisper **small** (244M) | ≈465 MB (fp16) [T]; versi terkuantisasi lebih kecil [U] | ≈1–1.5 GB [U] | ±99 | MIT | DTW token | ya, perangkat menengah+ | **Tier standar yang diusulkan** |
| Whisper **medium** (769M) | ≈1.5 GB fp16 [U] | beberapa GB [U] | ±99 | MIT | DTW | hanya flagship | Opsional tingkat lanjut (ditunda) |
| Whisper **large-v3-turbo** (809M, decoder 4 lapis) | file ≈1.6 GB [T] | int8 ≈1.5 GB (diukur di GPU/faster-whisper) [T]; di ponsel [U] | ±99 | MIT | DTW | flagship saja | Opsional "Kualitas tinggi" (RAM ≥ 8 GB, ditunda ke setelah prototipe) |
| Whisper large-v3 / v2 (1.55B) | ≈3 GB [T] | puncak LiteRT int8 5.6 GB [T] | ±99 | MIT (kartu HF v3: Apache-2.0 – diverifikasi sumber berbeda) | DTW | tidak realistis di ponsel | **Ditolak** |
| **SenseVoice-Small** (234M, non-autoregresif, sangat cepat) | ≈240 MB int8 [T] | [U] | zh/yue/en/ja/ko — **tanpa Indonesia** | **Tidak konsisten antar sumber**: "FunASR Model License v1.1" (kartu model resmi) vs "MIT" (situs pihak ketiga) → **[U]** | tidak dijamin | via sherpa-onnx | **Ditolak untuk sekarang**: tanpa bahasa Indonesia + lisensi belum jelas **[P-21 2026-11-15: dikeluarkan dari kandidat saat ini — risiko lisensi bobot (FunASR v1.1, non-OSI) dan tanpa Indonesia; §2.2A]** |
| **Moonshine** (27M/62M) | ≈190/400 MB [T] | rendah | Inggris: MIT; non-Inggris: *Community License* (gratis < US$1 jt omzet; sumber lain menyebut non-komersial) | campuran | tidak ada timing kata bawaan [U] | ONNX | **Ditolak**: Inggris saja yang bebas lisensi; tidak ada Indonesia |
| Parakeet (Inggris, 600M) | besar | tinggi | Inggris | CC-BY-4.0 | – | – | Ditolak (Inggris saja, berat) |
| Canary | – | – | – | **CC-BY-NC** | – | – | **Ditolak (non-komersial)** |
| Whisper turunan CrisperWhisper | – | – | Inggris/Jerman | **non-komersial** | bagus | – | Ditolak |
| Whisper fine-tune lirik (LoRA dll.) | – | – | satu bahasa | beragam | – | – | Ditunda (butuh data & lisensi sendiri) |

### 2.2A Tabel kandidat Spike 8.0 — hasil riset P-21 (2026-11-15) — **PROPOSAL DISETUJUI UNTUK SPIKE; BUKAN KEPUTUSAN FINAL MODEL**

Disetujui pengguna 2026-11-15 (`DECISIONS.md` §2J) sebagai **kandidat Spike 8.0**. Tidak ada model yang dinyatakan final atau lolos pengujian. Ukuran/RAM dari README/sumber sekunder = **[T]/[U]**; ukuran byte, SHA-256 penuh, lisensi artefak, dan sumber unduhan **diverifikasi saat Spike diizinkan mulai** (K6). Dukungan bahasa = dukungan ASR **ucapan**, **bukan** bukti kualitas lirik nyanyian.

| ID | Model | Tier | Bahasa (ucapan) | Format | Ukuran (perkiraan, belum diverifikasi) | Lisensi model | Lisensi engine | SHA-256 | Status |
|---|---|---|---|---|---|---|---|---|---|
| H1 | Whisper base multilingual, q5_1 | Hemat | multibahasa (mencakup ID/EN/JA/KO) | GGML (whisper.cpp) | ≈57 MiB q5_1 (≈142 MiB fp16) [T] | MIT | MIT (whisper.cpp) | BELUM TERSEDIA (fragmen parsial dari riset P-21 **tidak dipakai** sebagai hash; hash penuh artefak persis diverifikasi saat Spike — `P22_TECHNICAL_PROPOSAL.md` §3.4A) | **Kandidat Spike (disetujui)** |
| S1 | Whisper small multilingual, q5_1 | Standar | multibahasa | GGML (whisper.cpp) | ≈181 MiB q5_1 (≈466 MiB fp16) [T] | MIT | MIT (whisper.cpp) | BELUM TERSEDIA | **Kandidat Spike (disetujui)** |
| S2 | Whisper large-v3-turbo (kuantisasi) | Turbo | multibahasa | GGML | [U] | MIT | MIT | BELUM TERSEDIA | **Ditunda** sampai hasil Spike (D-P8-3) |
| X1 | Whisper-ONNX int8 via sherpa-onnx (model setara H1/S1) | Pembanding | multibahasa | ONNX (encoder+decoder) | [U] | MIT (bobot Whisper) | Apache-2.0 (kode sherpa-onnx) | BELUM TERSEDIA | **Pembanding OPSIONAL** (bukan syarat kelulusan Spike) |
| X2 | SenseVoice | — | zh/en/ja/ko/yue (**tanpa Indonesia**) | ONNX | [U] | FunASR Model Open Source License v1.1 (non-OSI) | Apache-2.0 / kode MIT | BELUM TERSEDIA | **Dikeluarkan dari kandidat saat ini** |
| X4 | Dolphin small (DataoceanAI) | — | 40 bahasa Timur termasuk Indonesia | format resmi PyTorch | [U] | Apache-2.0 (menurut kartu model) | Apache-2.0 (kode resmi) | BELUM TERSEDIA | **Ditunda** sampai jalur Android dan runtime resmi terverifikasi |

Catatan: (1) H1/S1 hanya kandidat — keputusan model final menunggu hasil Spike dan persetujuan pengguna. (2) Tidak ada bukti dari sumber resmi bahwa kandidat mana pun akurat untuk lirik nyanyian; kualitas hanya diukur lewat protokol §11A (nyanyian ID tidak tercakup). (3) Hash di README whisper.cpp berpanjang 40 hex dan **tidak** dianggap SHA-256. (4) Laporan riset lengkap: `P21_MODEL_CANDIDATES_REPORT.md` (dokumen riset terpisah, bukan bagian paket source).

### 2.3 Runtime (mesin inferensi)

| Opsi | Lisensi | Catatan | Putusan |
|---|---|---|---|
| **whisper.cpp** (JNI/NDK, ggml, kuantisasi q5/q8) | MIT | Menyediakan token timestamp (DTW), `no_context`, petunjuk bahasa, kuantisasi; referensi Android ada. Perlu NDK + CMake di proyek | **Kandidat utama** |
| **sherpa-onnx** (AAR/ONNX Runtime) | Apache-2.0 (model terpisah) | Dilaporkan jauh lebih cepat daripada whisper.cpp di Android pada benchmark pihak ketiga [T]; dukungan timestamp kata untuk Whisper **[U]** | **Kandidat pembanding** — diuji di spike **[P-21 2026-11-15: pembanding OPSIONAL, bukan syarat kelulusan Spike; §2.2A]** |
| LiteRT/ExecuTorch (Arm int8) | Apache-2.0 | Paket siap pakai berukuran/ber-RAM besar (Base puncak ≈486 MB [T]); ekosistem pengembangan lebih berat | Tidak dipilih (dokumentasikan saja) |

**Keputusan arsitektur:** antarmuka `LyricsRecognizer` (domain) dengan satu implementasi terpilih; pilihan whisper.cpp vs sherpa-onnx diputuskan setelah **Spike 8.0** (§11) berdasarkan pengukuran nyata (RTF, RAM puncak, suhu, kualitas timestamp pada lagu uji pengguna).

### 2.4 Pemisahan vokal (opsional, bawaan MATI)
- HTDemucs: kode MIT. **Peringatan lisensi bobot [T]:** ada diskusi publik bahwa bobot pralatih mungkin "untuk riset" mengikuti ketentuan dataset MusDB, sementara kartu model menulis MIT → **perlu verifikasi hukum sebelum didistribusikan**; jangan dibundel.
- Ukuran: ONNX fp32 316 MB, fp16-penyimpanan 166 MB, GGUF F16 81 MB / Q4_K 38 MB [T]. Kecepatan: CPU M4 Pro RTF ≈0.20 (±22 dtk untuk lagu 3 menit) [T]; **ponsel: [U]** — diperkirakan jauh lebih lambat, harus diukur.
- Spleeter (MIT, kualitas vokal lebih rendah: SDR 6.9 vs 9.2 dB [T]).
- Putusan: **tidak masuk Phase 8 awal.** Dievaluasi di Spike 8.0; jika bermanfaat dan lisensi bersih → Phase 8.x opsional "Pisahkan vokal dulu (lebih lambat)".

### 2.5 Timing per kata
- Whisper token timestamp berbasis cross-attention + DTW [T]; presisi bisa menyimpang **±100–400 ms** antar model/konfigurasi [T] — cukup untuk karaoke kasar, tidak presisi frame.
- Forced alignment multibahasa (MMS wav2vec2): bobot **CC-BY-NC (non-komersial)** [T] → **ditolak**. Alternatif berlisensi bebas (wav2vec2 Inggris Apache-2.0) hanya Inggris.
- Putusan: timing kata dari Whisper DTW; jika kualitas buruk (diukur Spike 8.0), fallback ke **timing per baris** (segmen) dan distribusi kata proporsional (ditandai `wordTimingQuality=ESTIMATED`). Fitur tambahan opsional: **"Selaraskan teks yang sudah ada"** (pengguna menempel teks, AI hanya menyelaraskan — jauh lebih akurat daripada transkripsi; tanpa model tambahan).

---

## 3. Rekomendasi model & distribusi

1. **Tier model** (pengguna memilih; aplikasi merekomendasikan menurut RAM via `ActivityManager.MemoryInfo`):
   - *Hemat*: Whisper base terkuantisasi (peringatan: akurasi nyanyian rendah).
   - *Standar (default disarankan)*: Whisper small terkuantisasi.
   - *Kualitas tinggi (opsional, ditunda)*: large-v3-turbo terkuantisasi, hanya bila RAM total memadai dan lulus Spike 8.0.
2. Model **tidak** di APK; disimpan di penyimpanan privat aplikasi **di luar auto-backup**: `noBackupFilesDir/models/<id>/` **[D-R15.3]** (semula `filesDir`); **tidak** masuk Android Auto Backup maupun Backup Localify buatan pengguna (K-AA/P-24 disetujui 2026-11-15, `DECISIONS.md` §2G); setelah Restore, pengguna mengimpor ulang lewat SAF (*semula: tetap dapat dimasukkan ke Backup buatan pengguna sesuai D-R12, bentuk penyimpanan terbuka, P-6*); diverifikasi SHA-256; dapat dihapus sendiri. **[P-25 disetujui 2026-11-15, `DECISIONS.md` §2I: Backup boleh menyimpan metadata referensi model (ID, versi, format, SHA-256), BUKAN file/salinan model; setelah Restore tanpa model UI menampilkan "Model belum terpasang"; lirik/timestamp tetap dapat dibaca/diedit; impor ulang via SAF. Bentuk teknis = P-26, belum diputuskan.]**
3. **Pengadaan model — D-P8-1 DISETUJUI: Opsi A (impor SAF, tanpa INTERNET). Opsi B tidak dipakai; teks B di bawah hanya riwayat opsi.**
   - **Opsi A (default, tanpa INTERNET):** pengguna memilih file model hasil unduhan sendiri lewat SAF; aplikasi memvalidasi (header, ukuran, SHA-256 dibandingkan daftar resmi yang disematkan di aplikasi).
   - **Opsi B (unduh satu kali dari dalam aplikasi):** menambah izin `INTERNET` dipakai **hanya** oleh `ModelDownloader` (HTTPS ke host tetap, dimulai pengguna, tampilkan ukuran, bisa batal/lanjut, checksum). Menyalahi aturan "tanpa INTERNET" kecuali disetujui eksplisit & didokumentasikan.
   - Keputusan pengguna: **hanya A**. Rekomendasi awal saya (riwayat): **A dulu, B hanya jika Anda setuju** (spesifikasi Phase 8 meminta "diunduh satu kali"; B yang paling sesuai UX, A paling sesuai prinsip offline-total).

---

## 4. Arsitektur modul

```
domain/lyrics/
  LrcParser.kt            (ADA — diperluas: words)
  LrcSerializer.kt        (BARU — LyricsDocument -> teks LRC diperluas)
  LyricsOrigin.kt         (BARU — enum FILE/MANUAL_IMPORT/AI_GENERATED/USER_EDITED)
  LyricsRecognizer.kt     (BARU — antarmuka: transcribe(pcm, lang, options): Flow<progress>/result)
domain/repository/        LyricsRepository (ADA — diperluas)
data/repository/          LocalLyricsRepository (ADA — diperluas, satu-satunya penulis tabel lyrics)
feature/lyrics/           (BARU)
  LyricsEditorScreen/ViewModel   (Manual Lyrics Editor)
  AiLyricsSettings (bagian Settings), ModelManagerScreen
feature/player/LyricsPanel.kt    (ADA — diperluas: mode karaoke)
ai/lyrics/                (BARU, terisolasi)
  AudioDecoder            MediaExtractor+MediaCodec -> PCM 16 kHz mono (stream per jendela)
  LyricsPipeline          decode -> (opsional VAD/separator) -> recognizer -> pasca-proses -> LRC
  WhisperRecognizer       implementasi terpilih (JNI / sherpa-onnx)
  ModelManager            daftar model, instal (impor SAF saja; D-P8-1 = A), verifikasi, hapus
  LyricsJobScheduler      antrean + WorkManager + foreground service
  PostProcessor           filter halusinasi/pengulangan, segmentasi baris, pembulatan timestamp
```
Aturan: modul `ai/` **tidak menyentuh DAO**; ia hanya memanggil `LyricsRepository.saveAiGenerated(...)`. Tidak ada player/engine baru; pratinjau karaoke memakai `PlayerManager` yang sama.

---

## 5. Pipeline pemrosesan satu lagu

1. **Prasyarat:** AI aktif di Pengaturan; model terpasang; lagu tidak berstatus USER_EDITED/ada lirik valid (kecuali pengguna memilih "Buat ulang" + konfirmasi); ruang kosong ≥ batas (lihat §7).
2. **Decode:** `MediaExtractor` + `MediaCodec` → PCM 16-bit mono 16 kHz, diproses **per potongan** (tidak memuat seluruh lagu ke RAM). Format yang tak bisa didecode → job `FAILED` dengan alasan.
3. **(Opsional, belum di Phase 8 awal)** pemisahan vokal.
4. **Segmentasi:** jendela ≈30 dtk dengan tumpang-tindih kecil; deteksi diam/VAD (bawaan runtime bila ada **[U]**; jika tidak, ambang energi sederhana) agar intro/instrumental tidak diproses sebagai ucapan.
5. **Rekognisi:** Whisper dengan: petunjuk bahasa **eksplisit** (default dari pilihan pengguna per lagu/global; deteksi otomatis hanya sebagai opsi terpisah karena rentan salah pada nyanyian), `no_context=true`, suhu 0 + fallback terbatas, token timestamp aktif.
6. **Pasca-proses:** buang segmen berulang >3× berturut-turut, segmen dengan no-speech tinggi, dan frasa halusinasi umum; bentuk baris dari segmen; hitung timing kata (DTW) → `WordTiming`; tandai kualitas (`ACCURATE`/`ESTIMATED`).
7. **Simpan:** `LyricsRepository.saveAiGenerated(songId, document, meta)` → baris `lyrics` dengan `origin=AI_GENERATED` (aturan §6.3). Job → `DONE`.
8. **Idempotensi:** lagu yang sudah punya hasil valid **tidak diproses ulang** (dicek lewat `lyrics` + `ai_jobs` **[D-R15.1]**; semula `lyrics_jobs`), kecuali "Buat ulang" eksplisit.

---

## 6. Data

### 6.1 Format teks (kanonik di `lrcText`) — LRC diperluas
```
[ti:Judul][ar:Artis]               <- tag header dipertahankan apa adanya (tidak hilang saat simpan)
[00:12.30]<00:12.30>Hello <00:12.80>dark <00:13.20>world
```
- Parser lama (`LrcParser` sekarang) membuang `<..>` sehingga **lirik baru tetap terbaca oleh logika lama**; parser baru menyimpan `words`.
- `LyricLine(timeMs, text, words: List<WordTiming>? = null)`, `WordTiming(startMs, endMs?, text)`; akhir kata = awal kata berikutnya atau akhir baris bila `endMs` tidak ada.
- `LyricsDocument` mendapat `header: Map<String,String>` dan `offsetMs` (`[offset:]`) supaya serialisasi round-trip **tidak kehilangan** tag (kekurangan L6 pada audit).
- Uji wajib: `parse(serialize(parse(x))) == parse(x)` termasuk timing kata, CRLF, BOM, tag offset, baris tanpa timestamp (tidak tersinkron).

### 6.2 Skema Room — v1 → **v2** (aditif)
`ALTER TABLE lyrics ADD COLUMN`:

| Kolom | Tipe | Default | Fungsi |
|---|---|---|---|
| `origin` | TEXT NOT NULL | `'FILE'` | FILE / MANUAL_IMPORT / AI_GENERATED / USER_EDITED |
| `language` | TEXT NULL | NULL | kode bahasa (mis. `id`, `en`) |
| `generator` | TEXT NULL | NULL | id model + versi mesin, untuk AI (mis. `whisper-small-q5/<engine>`) |
| `hasWordTiming` | INTEGER NOT NULL | 0 | indeks cepat untuk UI karaoke |
| `timingQuality` | TEXT NULL | NULL | ACCURATE / ESTIMATED |
| `createdAt` | INTEGER NOT NULL | 0 | saat pertama dibuat (0 = tidak diketahui; lirik lama) |
| `backupLrcText` | TEXT NULL | NULL | teks yang digantikan pada penimpaan yang disetujui (untuk Urungkan) |
| `baseOrigin` | TEXT NULL | NULL | asal sebelum diedit (mis. AI_GENERATED) — informasi saja |

`CREATE TABLE ai_jobs` **[D-R15.1]** (semula `lyrics_jobs`): kunci polimorfik `kind` (LYRICS/SUBTITLE) + `mediaType` (SONG/VIDEO) + `mediaId`, **tanpa FK ke `songs`** (id polimorfik) — pembersihan job yatim dilakukan di repository saat media dihapus; `status` QUEUED/RUNNING/DONE/FAILED/CANCELLED, `modelId`, `language`, `progress` 0–100, `attempts`, `error` NULL, `queuedAt`, `finishedAt` NULL). Hapus lagu → job ikut terhapus; hapus model → job/lirik tidak terhapus.

**Pemetaan lirik lama:** semua baris yang ada → `origin='FILE'`. Catatan jujur: pada v1 impor manual dan file `.lrc` sidecar sama-sama menyimpan `sourceUri`, sehingga **tidak bisa dibedakan** untuk data lama; keduanya sudah dilindungi dari penimpaan oleh pemindaian karena `sourceUri` berbeda. Tidak ada kehilangan data. Baris baru dari impor manual diberi `MANUAL_IMPORT`.

**Urutan migrasi:** Phase 8 = **v2**; Universal Scanner (Phase 9.0, `folder_rules` + kolom media) = **v3**; Library Video (Phase 9.1) = **v4**; baseline v0.8.1 = v1 (disinkronkan dengan `SCANNER_DESIGN.md` §7). Prasyarat teknis: `app/schemas/.../1.json` dari pengguna (D6, belum diterima) → uji migrasi 1→2 dengan `MigrationTestHelper`. Tanpa `fallbackToDestructiveMigration`.

Pengaturan AI (aktif/nonaktif, model aktif, bahasa default, hanya-saat-mengisi-daya, batas suhu, lanjutkan-otomatis-saat-idle) → **`app_settings` yang sudah ada** (`SettingKeys`), tanpa tabel baru.

### 6.3 Aturan penulisan terpusat (satu pintu: `LocalLyricsRepository`)
| Penulis | Baris belum ada | Baris FILE / MANUAL_IMPORT | Baris AI_GENERATED | Baris USER_EDITED |
|---|---|---|---|---|
| Pemindaian `.lrc` (`syncLyrics`) | tulis (FILE) | seperti sekarang (sumber sama & lebih baru) | **menggantikan** AI (file nyata lebih tepercaya) → `backupLrcText` diisi | **TIDAK menimpa** |
| Impor manual | tulis (MANUAL_IMPORT) | tulis | tulis, `backupLrcText` diisi | **butuh konfirmasi pengguna** di UI; setelah setuju `backupLrcText` diisi |
| Hasil AI | tulis (AI_GENERATED) | **tidak menimpa** (lirik nyata dihormati) kecuali "Buat ulang" disetujui | boleh (job eksplisit/ulang) | **tidak pernah otomatis**; hanya via "Buat ulang" + konfirmasi di awal job |
| Editor manual | USER_EDITED | USER_EDITED (`baseOrigin` diisi) | USER_EDITED | USER_EDITED |
| **Restore backup** **[D-R15.2]** (Phase 10.6) | tulis (asal dari backup) | boleh mengisi bila kosong; tidak menimpa tanpa konfirmasi | boleh menggantikan AI (cadangan `backupLrcText`) | **tidak menimpa tanpa konfirmasi eksplisit**; setelah setuju `backupLrcText` diisi |
Perubahan `syncLyrics` minimal: panggil metode repository berbasis aturan di atas (bukan DAO langsung); perilaku lama untuk FILE/MANUAL_IMPORT tidak berubah. Uji unit untuk **setiap sel tabel**.

### 6.4 API repository (perluasan, antarmuka tetap kompatibel)
`observe(songId)` (ada) · `observeEntry(songId)` (dokumen + origin/meta) · `importFromUri` (ada; kini beri `MANUAL_IMPORT` + aturan) · `saveEdited(songId, doc)` · `saveAiGenerated(songId, doc, meta): WriteResult(Written|SkippedProtected)` · `restoreBackup(songId)` · `delete(songId)` · `observeSongIdsWithLyrics()`/hitung (untuk badge & Pustaka) · `exportLrc(songId, uri)` (tulis ke lokasi pilihan pengguna via SAF; tidak menulis ke folder musik tanpa persetujuan).

---

## 7. Penjadwalan & perlindungan perangkat
- **Mode:** (a) *sesuai permintaan* (tombol "Buat lirik" pada lagu / pilih beberapa lagu → antrean), (b) *bertahap saat idle* (opsional, mati secara default): hanya mengerjakan lagu yang **dipilih pengguna** untuk antrean; **tidak** memproses seluruh perpustakaan otomatis.
- **Eksekusi:** satu job pada satu waktu; `WorkManager` (dependensi baru, diperlukan) untuk antrean tahan-restart + **foreground service** bertipe yang dideklarasikan (Android 14+) *[P-22 2026-11-15, PROPOSAL belum disetujui: FGS disediakan WorkManager (`SystemForegroundService`), bukan service kustom; **revisi R1:** satu tipe `dataSync` (`mediaProcessing` ditunda); Worker tidak dijamin mulai segera → penjaga mulai FGS, job tetap `QUEUED` bila FGS ditolak; batas 6 jam/24 jam (API 35); mode idle ditahan sampai ada checkpoint — `P22_TECHNICAL_PROPOSAL.md` §4.5, C2–C4]* dengan notifikasi progres & Batal; dapat dijeda/dilanjutkan; job `RUNNING` yang terputus kembali `QUEUED`.
- **Pelindung:** baterai rendah / hemat daya → jeda; opsi "hanya saat mengisi daya"; suhu `PowerManager.getCurrentThermalStatus()` (API 29+) ≥ MODERATE → jeda & lanjut saat dingin (API <29: hanya batas baterai/charging); ruang bebas kurang dari model+margin → tolak; RAM total di bawah ambang tier → tier tidak ditawarkan; utas inferensi dibatasi (mis. cores−1) dan prioritas rendah agar **pemutaran musik tidak tersendat** (uji regresi playback wajib); pembatalan bersih tanpa meninggalkan lirik setengah jadi (tulis hanya saat selesai).
- Pengaturan: saklar AI, model aktif, bahasa default, charging-only, jeda suhu.

---

## 8. UI
- **Now Playing:** `LyricsPanel` diperluas (bukan panel baru): sorotan kata dengan `words`, mode **karaoke** layar penuh; lencana asal (File/Impor/AI/Diedit) + peringatan "Dibuat AI, mungkin tidak akurat"; aksi "Buat lirik (AI)" bila belum ada lirik & model terpasang; "Edit".
- **Manual Lyrics Editor (baru):** edit teks per baris; atur timestamp baris (±, ketuk-untuk-menandai saat lagu diputar, geser nilai); edit/susun ulang timing kata (mode "tap" per kata); gabung/pisah baris; simpan sebagai USER_EDITED; Urungkan ke `backupLrcText`; ekspor `.lrc`. Memakai `LrcParser/LrcSerializer` yang sama.
- **Pengaturan → Lirik AI:** saklar, daftar model (ukuran, lisensi, status, instal/hapus), bahasa, syarat pemrosesan, antrean/progres, tombol hapus model (dengan penjelasan "lirik tersimpan tidak ikut terhapus").
- Tidak ada tombol palsu: tombol AI disembunyikan/dinonaktifkan dengan alasan bila model belum terpasang.

---

## 9. Build & kompatibilitas Android
- **Pustaka native:** belum ada saat ini. **Kompatibilitas ukuran halaman 16 KB dipertahankan sebagai target teknis** (D-P8-4; Android 15+ dapat berjalan dengan page size 16 KB). Ini **bukan** kewajiban distribusi: kewajiban Google Play tidak berlaku karena D-R1 = sideload APK. Target: semua `.so` selaras 16 KB (AGP ≥ 8.5.1 sudah ada pada 8.7.3; NDK r28+ default 16 KB, NDK r27 perlu flag `-Wl,-z,max-page-size=16384`). Verifikasi pada APK release (`zipalign -P 16` / pemeriksaan ELF) dimasukkan ke `scripts/verify_apk.ps1`. **Dua jenis pemeriksaan yang berbeda:** (a) **pemeriksaan statis** APK/ELF (penyelarasan segmen LOAD, `zipalign -P 16`) — hanya membuktikan penyelarasan berkas, tidak membuktikan perilaku aplikasi; (b) **pengujian runtime** pada lingkungan Android 15+ dengan page size 16 KB (emulator atau perangkat 16 KB) — satu-satunya yang membuktikan kompatibilitas runtime. Perangkat uji Android 13 tidak dapat melakukan (b). **Belum ada validasi 16 KB jenis apa pun**; status keselarasan whisper.cpp/ONNX Runtime/sherpa-onnx: **[U]** — dicek di Spike 8.0 sesuai metode yang kelak diputuskan (`DECISIONS.md` P-4, masih terbuka).
- `abiFilters`: `arm64-v8a` (+ `x86_64` hanya build debug emulator bila perlu) untuk menekan ukuran APK; perangkat 32-bit (armeabi-v7a) tidak dijanjikan — AI dinonaktifkan di sana. *[P-22 R1: asumsi "tetap terpasang" hanya benar bila ABI lain tetap berisi library (stub); `abiFilters arm64-v8a` saja dapat memblokir instalasi di perangkat 32-bit-only dan x86/x86_64 (dokumentasi sekunder, belum diuji). Rekomendasi T9 = Opsi B (semua ABI baseline, engine hanya arm64); arm64-only butuh keputusan eksplisit — `P22_TECHNICAL_PROPOSAL.md` §6.3/C1]*
- minSdk 26 tetap; fitur AI memeriksa kemampuan runtime (ABI, RAM) dan menyembunyikan dirinya bila tidak memenuhi.
- Dependensi baru (diusulkan, perlu persetujuan saat implementasi): `androidx.work:work-runtime-ktx`; mesin native (whisper.cpp sebagai submodul/sumber via CMake **atau** sherpa-onnx AAR). **Tanpa `INTERNET`** (D-P8-1 = Opsi A; menambah INTERNET kelak butuh persetujuan eksplisit baru). Bersyarat sesuai D-P8-4 (arm64-v8a, ukuran APK, performa, 16 KB).
- Penghapusan lirik/jaringan: tidak ada telemetri.

## 10. Risiko
| Risiko | Mitigasi |
|---|---|
| Akurasi nyanyian rendah (terutama model kecil, bahasa Indonesia) | Peringatan UI, editor, tier model, tidak ada janji akurasi; ukur sendiri di Spike 8.0 |
| RAM/suhu/baterai | Satu job, tier berdasar RAM, jeda termal/baterai, uji pada ≥2 perangkat |
| Halusinasi/pengulangan | `no_context`, filter pasca-proses, ambang no-speech |
| Lisensi model/pemisah tidak jelas | Hanya model lisensi jelas (Whisper MIT); SenseVoice/HTDemucs ditahan sampai terverifikasi |
| 16 KB page size / ukuran APK | Verifikasi di CI/skrip, ABI tunggal |
| Penimpaan lirik pengguna | Aturan §6.3 terpusat + uji per sel + cadangan |
| Migrasi gagal | Aditif, uji `MigrationTestHelper`, butuh `1.json` |
| INTERNET | Opsi A DISETUJUI (D-P8-1); tanpa INTERNET; izin baru butuh persetujuan baru |

## 11. Rincian subtask & komit (setelah persetujuan)
- **8.0 Spike (tanpa mengubah baseline rilis; cabang terpisah):** prototipe Whisper base/small via whisper.cpp **dan** sherpa-onnx *[P-21 2026-11-15: sherpa-onnx = pembanding OPSIONAL, bukan syarat kelulusan; kandidat model = H1/S1, §2.2A; teks asli dipertahankan]* pada perangkat nyata dengan ≥10 lagu uji pengguna (**empat bahasa wajib: ID, EN, JP, KR — lihat §13 D-P8-2**): ukur RTF, RAM puncak, suhu/baterai, WER kasar, kualitas timing kata, keselarasan 16 KB, ukuran AAR/.so → **keputusan runtime & tier model** (laporan `PHASE8_SPIKE_REPORT.md`). Pengguna perlu menyediakan lagu uji & hasil di perangkatnya (saya tidak dapat menjalankan Android di sini). **[Diamandemen terbatas 2026-11-15 (K1/K2; `DECISIONS.md` §2F-1): "≥10 lagu uji pengguna", "empat bahasa wajib", "WER kasar" dan "kualitas timing kata" pada lagu pengguna TIDAK diwajibkan untuk benchmark Spike; evaluasi dengan lagu pengguna dilakukan pada pengujian akhir. Sisanya (mesin, RTF, RAM puncak, suhu/baterai, 16 KB, ukuran) tetap.]** **[Protokol benchmark P-19 DISETUJUI: §11A dan `DECISIONS.md` §2H-D; Spike belum dimulai.]**
- **8.1 Fondasi data:** migrasi v2 + `origin` + aturan repository + `LrcSerializer` + parser kata + uji unit (parser/serializer/aturan/migrasi). Tanpa AI.
- **8.2 Editor manual + karaoke Panel:** editor, ekspor, lencana, karaoke (bisa dipakai tanpa AI untuk lirik manual/file ber-timing kata). **[Dilengkapi 2026-11-16 (FU-31): subtugas 8.2 juga mencakup "Ganti dari file" (impor lirik dari file ketika lagu sudah punya lirik, dengan konfirmasi untuk lirik hasil editan dan cadangan teks lama; commit 0becdfe). Filter pemilih file diputuskan tetap `*/*` karena `.lrc` tidak punya tipe MIME standar; isi file divalidasi setelah dipilih.]**
- **8.3 Model manager + pengaturan:** instal/hapus/verifikasi (hanya impor SAF sesuai D-P8-1 = A); model di `noBackupFilesDir` [D-R15.3]; tabel `ai_jobs` dibuat di 8.1 [D-R15.1].
- **8.4 Mesin AI + pipeline + job scheduler + notifikasi** (integrasi runtime terpilih).
- **8.5 Penyempurnaan & uji:** regresi playback/MediaSession/Bluetooth, uji perangkat (RAM/suhu), dokumentasi, Debug+Release, ZIP patch+full.
Setiap subtask: build Debug/Release, uji relevan, dokumen diperbarui; **tidak mengklaim AI berhasil sebelum diuji nyata di perangkat**.

## 11A. Protokol benchmark Spike 8.0 (P-19) — DISETUJUI pengguna 2026-11-15 (A1–A9; `DECISIONS.md` §2H-D)

> **Status:** protokol ini **DISETUJUI seluruhnya oleh pengguna (A1–A9, 2026-11-15)** dengan penyesuaian: **CSD ditunda** sampai lisensi primer terverifikasi; rekaman pribadi tidak wajib; ≥3 ulangan per skenario dengan semua hasil dicatat; estimasi karakter bukan timestamp kata akurat; RAM/RTF **BELUM DINILAI** sampai data awal ada dan batas disetujui pengguna. Teks yang masih berlabel **[USUL]** di bawah adalah riwayat usulan dan kini berlaku sebagai **disetujui**, kecuali bila bertentangan dengan penyesuaian tersebut (penyesuaian yang berlaku — `DECISIONS.md` §2H-D). **Tegas: ucapan tidak membuktikan kemampuan transkripsi nyanyian; nyanyian Indonesia TIDAK tercakup; tanpa CSD, nyanyian KR/EN juga tidak tercakup di Spike.** **Tidak ada pengukuran yang sudah dilakukan.** Spike 8.0 **belum dimulai**; tidak ada dependency/konfigurasi/model/audio yang ditambahkan atau diunduh. Label: **[T]** = fakta dari sumber (dicek lewat pencarian web sekunder; harus diverifikasi ulang di halaman primer saat audio diperoleh) · **[U]** = tidak diketahui/harus diuji.

### 11A.1 Sumber audio uji yang sah (tanpa mengunduh apa pun sekarang)
Prinsip **[disetujui, A9]:** (1) audio uji **tidak** dimasukkan ke APK, repo Git, Patch ZIP, atau Full Source ZIP; (2) audio sampai ke perangkat lewat penyalinan manual pengguna (konsisten K6/D-P8-1: tanpa INTERNET); (3) setiap berkas dicatat di *manifes audio uji* (nama berkas, sumber, versi, lisensi, atribusi, SHA-256, durasi, format, bahasa); (4) lagu komersial tidak dipakai sebagai aset repo; (5) lisensi diverifikasi di halaman primer **saat berkas diperoleh**, bukan dari catatan ini.

| Sumber | Isi | Lisensi **[T]** | Peran dalam Spike | Batas penggunaan / catatan |
|---|---|---|---|---|
| **Sintetis buatan sendiri** (nada, sapuan frekuensi, hening, derau, klip panjang hasil penyambungan) | Sinyal uji | Tanpa lisensi pihak ketiga (dibuat sendiri) | Dekoder/format/durasi panjang/stabilitas/RAM-vs-durasi | Tidak menguji kualitas bahasa. Bila disambung dari klip bersumber lain, lisensi sumber berlaku |
| **Mozilla Common Voice** | Ucapan dibaca; ada `id`, `ja`, `ko`, `en` | **CC0** (domain publik) | Verifikasi bahasa tingkat teknis (ucapan); uji dekoder MP3 (rilis berformat MP3) | Ucapan ≠ nyanyian. Dataset kini dihosting di Mozilla Data Collective; periksa lisensi per rilis. Rilis besar → ambil subset |
| **Google FLEURS** | Ucapan dibaca + transkrip acuan; ada `id_id`, `ja_jp`, `ko_kr`, `en` | **CC BY 4.0** | Verifikasi bahasa (ada teks acuan → dapat dibandingkan informatif) | Wajib atribusi. Ucapan ≠ nyanyian |
| **PJS** (korpus nyanyian Jepang berimbang-fonem) | 100 lagu pendek, 48 kHz, ±0,26 GB | **CC BY-SA 4.0** | Satu-satunya kandidat **nyanyian JP** berlisensi jelas yang saya temukan | ShareAlike: turunan (mis. hasil re-encode) tidak boleh disebarkan di luar syarat yang sama; pakai hanya internal. Wajib atribusi |
| **CSD — Children's Song Dataset (KAIST)** | 50 lagu KR + 50 EN, penyanyi tunggal, WAV 44,1 kHz, 200 rekaman, ada anotasi lirik berwaktu | **TIDAK KONSISTEN antar-sumber:** abstrak ISMIR menyebut **CC BY 4.0**; satu agregator menyebut **CC BY-NC-SA 4.0** | **DITUNDA (A1)** — semula kandidat nyanyian KR/EN | **Wajib dicek pada rekaman Zenodo primer sebelum dipakai;** jangan diasumsikan. Peringatan: waktu fonem pada CSD diturunkan algoritma berbasis aturan sehingga tidak akurat (sumber SingStyle111) → bukan acuan sinkronisasi presisi |
| **JamendoLyrics MultiLang** | 80 lagu, berwaktu per kata | Lisensi **per lagu** (kolom `license_type`) | **Tidak disarankan untuk Spike** | Bahasa hanya en/fr/de/es: **tidak ada JP/KR/ID** |
| **SingStyle111** | Nyanyian studio multibahasa | CC BY 4.0 | Tidak disarankan | Bahasa en/zh/it (tidak melayani JP/KR/ID) |
| **Rekaman suara sendiri oleh pengguna** | Nyanyian/ucapan buatan pengguna | Hak milik pengguna | **Tidak wajib untuk Spike (A2 disetujui)** | Lagu/rekaman pribadi dipakai pada pengujian akhir setelah aplikasi siap (K1) |

**Celah yang diakui:** belum ada sumber nyanyian **Indonesia** berlisensi jelas yang saya verifikasi → ID diverifikasi hanya lewat **ucapan** (Common Voice/FLEURS) dan statusnya dilaporkan sebagai "ucapan, bukan nyanyian" **[U]**. Cakupan format (MP3, FLAC, WAV, M4A/AAC, OGG, OPUS) dibuat dengan **meng-encode ulang** klip berlisensi (turunan mewarisi lisensi sumber) atau memakai sinyal sintetis; format yang tidak tersedia ditulis **"TIDAK DIUJI"**.

### 11A.2 Metode ukur per metrik
Aturan umum **[disetujui, A3/A4]:** satu perangkat acuan (K3: X6815D, Android 13, Dimensity 920, `arm64-v8a`); rilis/ *debuggable=false* untuk angka resmi; setiap uji **proses baru (cold)** dan dicatat pula ulangan (warm); layar menyala/daya/suhu awal/aplikasi latar dicatat; **nilai mentah selalu dilaporkan** (bukan hanya ringkasan); **minimal 3 ulangan per skenario, setiap hasil dicatat** (A3 disetujui; **bukan** ambang kelulusan); sel tanpa pengukuran = **TIDAK DIUJI**, tidak pernah disimpulkan.

| Metrik | Cara ukur | Keterbatasan yang dicatat |
|---|---|---|
| **RAM puncak** | (a) `VmHWM` dari `/proc/<pid>/status` dibaca setelah uji pada proses yang baru dimulai (batas atas RSS tanpa celah sampling); (b) PSS/native heap dari `dumpsys meminfo <paket>` / `ActivityManager.getProcessMemoryInfo` dicuplik berkala selama uji (interval dicatat); (c) `MemAvailable` perangkat sebelum/sesudah. Pisahkan: sebelum model dimuat, setelah dimuat, puncak inferensi, setelah selesai | RSS dapat menghitung halaman *mmap* model; PSS dan RSS dilaporkan **terpisah** dan tidak disamakan. Cuplikan berkala bisa melewatkan lonjakan (itulah fungsi `VmHWM`). Mereset HWM tanpa restart proses **[U]** → gunakan proses baru. RAM bebas 1.711 MiB di K3 hanya potret sesaat, bukan acuan |
| **Waktu pemrosesan** | `SystemClock.elapsedRealtimeNanos()` dipisah: muat model · decode→PCM 16 kHz mono · inferensi · total uji dari klik sampai teks tersimpan; durasi audio dicatat | Termasuk/tidak termasuk I/O SAF dicatat; cold vs warm dibedakan |
| **RTF** | **RTF = waktu proses ÷ durasi audio** (dihitung terpisah: *inferensi saja* dan *ujung-ke-ujung*). RTF < 1 = lebih cepat dari waktu nyata | Dihitung per klip dan per kombinasi (mesin × model × bahasa); tidak ada angka acuan sebelum pengukuran (K2) |
| **Stabilitas** | Urutan baku: (1) beberapa uji berurutan **tanpa** restart proses (pantau kenaikan RAM antarulangan = indikasi kebocoran); (2) klip terpanjang yang tersedia; (3) aplikasi ke latar / layar mati saat job berjalan; (4) pembatalan job; (5) proses dibunuh lalu dilanjutkan oleh WorkManager (K5); (6) berkas rusak / terpotong / nol-byte → job `FAILED` dengan alasan, bukan crash. Catat: crash, ANR, kematian proses (`ApplicationExitInfo`, API 30+; perangkat API 33 OK), log `lmkd`, status termal (`PowerManager.getCurrentThermalStatus()`, API 29+ — **[U]** perilaku di API 26–28 tidak diuji), suhu baterai & persen baterai awal/akhir | Satu perangkat; kondisi termal dan latar memengaruhi hasil; tidak ada klaim untuk perangkat lain |
| **Kompatibilitas** | Matriks per berkas: dekode berhasil (`MediaExtractor`/`MediaCodec`) ya/tidak + laju sampel + kanal + kedalaman bit; pemuatan library native di `arm64-v8a`; integritas model (SHA-256, K6) setelah impor SAF; pemeriksaan **statis** ELF/APK untuk 16 KB (K4) dilaporkan **terpisah** dari uji runtime (P-20; tidak mungkin pada Android 13); **offline:** manifes gabungan tidak memuat `INTERNET` + uji mode pesawat | Dekode ya/tidak ≠ kualitas; keberhasilan satu perangkat ≠ semua perangkat (K-A/D-R2). Dukungan format tidak diasumsikan dari ekstensi |
| **Pemuatan model** | Waktu, ΔRAM, keberhasilan; model hilang/rusak/salah format → galat terkendali | — |

### 11A.3 Wajib di Spike vs ditunda ke pengujian akhir
| Item | Spike 8.0 | Pengujian akhir (aplikasi siap diuji fungsional) |
|---|---|---|
| Offline (tanpa `INTERNET`, mode pesawat) | **Wajib** (K2) | Regresi |
| Kompatibilitas format/ABI/library; pemuatan model; SHA-256 | **Wajib** (K2, K6) | Regresi |
| Pemrosesan audio, RAM puncak, waktu, RTF | **Wajib** (K2) pada audio uji §11A.1 | Ukur ulang pada lagu pengguna |
| Stabilitas (urutan §11A.2) | **Wajib** (K2) | Diperluas ke alur UI nyata |
| Verifikasi dukungan bahasa tingkat teknis (L1+L2, §11A.4) | **Wajib** (K2) | — |
| Pengukuran informatif terhadap teks acuan (L3) | **Opsional dan informatif** (A5 disetujui; tanpa ambang) | — |
| Dukungan unit timestamp: kemampuan & validitas struktural | **Wajib dilaporkan** (A6 disetujui) | — |
| **Kualitas** transkripsi/sinkronisasi pada lagu pribadi | **Tidak diwajibkan** (K1) | **JP & KR prioritas;** EN/ID tanpa benchmark akurasi pribadi (K1c) |
| Suhu/baterai | Dicatat sebagai data (bukan syarat) | Pengamatan penggunaan nyata |
| Uji runtime 16 KB | Ditunda: perlu perangkat/emulator konkret (P-20) | — |
| Pemisahan vokal, tier Turbo, Android 14/15, perangkat lain | Di luar Spike | Sesuai D-P8-3 / D-R2 |

### 11A.4 Verifikasi dukungan bahasa JP/KR tanpa skor akurasi pada lagu pribadi
Tiga tingkat; **L1 dan L2 mencukupi K2 "verifikasi dukungan bahasa"**; L3 opsional dan informatif.
- **L1 — Klaim dukungan resmi (dokumen):** catat daftar bahasa dan sumbernya (kartu model/dokumentasi resmi, versi). Ini klaim vendor, **bukan hasil uji**.
- **L2 — Uji teknis pada ucapan berlisensi (Common Voice/FLEURS):** mesin dijalankan dengan petunjuk bahasa `ja`, `ko`, `id`, `en`; **objektif tanpa data acuan:** keluaran tidak kosong, dominan aksara yang diharapkan (kana/kanji untuk JP, hangul untuk KR, Latin untuk ID/EN; diperiksa per blok Unicode), UTF-8 utuh saat disimpan dan dibaca ulang lewat repositori lirik Phase 5 (tanpa tabel/repositori baru), tidak ada karakter pengganti `�`. Ini membuktikan **jalur pemrosesan** bekerja untuk bahasa itu, **bukan** bahwa nyanyian dikenali.
- **L3 — Perbandingan informatif dengan teks acuan publik (opsional):** FLEURS (ucapan) dan PJS (nyanyian JP); CSD ditunda sampai lisensi primer terverifikasi (A1). Metrik **CER** (error karakter) untuk JP/KR karena JP tanpa spasi, **WER** untuk ID/EN. Hasil dilaporkan sebagai angka mentah **tanpa ambang LULUS** sebelum pengukuran awal (K2); tidak dianggap prediksi kualitas pada lagu pribadi.
- Bahasa Indonesia pada nyanyian tetap **[U]**; Spike hanya dapat melaporkan status ucapan.
- Deteksi bahasa otomatis vs petunjuk bahasa: dicatat sebagai data informatif bila mesin mendukung.

### 11A.5 Unit timestamp JP/KR — opsi dan cara pelaporan
Opsi (kemampuan tiap mesin diverifikasi di Spike; **[U]** untuk keduanya sampai dicoba, tidak diasumsikan):
| Unit | Keterangan | Risiko/catatan |
|---|---|---|
| **Baris/segmen** | Unit asli keluaran model; paling mudah | Tidak cukup untuk karaoke per kata |
| **Token** (subkata) | Bila mesin menyediakan waktu per token | Token BPE tingkat-byte dapat memecah satu karakter UTF-8 (JP/KR) ke beberapa token → harus digabung agar tidak muncul karakter rusak |
| **Kata** | KR memakai spasi (satuan *eojeol*, bukan kata linguistik ketat); **JP tidak punya spasi** → definisi "kata" memerlukan analisis morfologis (dependency baru, tidak diizinkan tanpa P-22) | Untuk JP, "kata" **tidak** dilaporkan kecuali ada aturan terdefinisi |
| **Karakter / suku kata (hangul)** | Dapat diturunkan dengan **interpolasi** di dalam rentang token | **Diestimasi, bukan terukur** — wajib berlabel "estimasi" |

**Pelaporan (A6 disetujui; tanpa mengarang kualitas sinkronisasi; estimasi karakter tidak boleh dianggap timestamp kata yang akurat):**
1. Laporkan matriks **kemampuan** per mesin × unit: *didukung langsung / diturunkan (estimasi) / tidak didukung*, dengan bukti keluaran mentah pada klip uji.
2. Tetapkan dan tulis definisi unit yang dipakai untuk JP dan KR (rekomendasi: primitif = **baris + token**; karakter = turunan berlabel estimasi; "kata" JP tidak dilaporkan tanpa aturan).
3. Laporkan **validitas struktural** (objektif, tanpa acuan): waktu monoton tak-menurun, `akhir ≥ awal`, di dalam durasi audio, cakupan teks, UTF-8 utuh.
4. **Jangan** melaporkan "akurasi/ketepatan sinkronisasi" di Spike. Kualitas sinkronisasi dinilai pada **pengujian akhir** (dengar langsung oleh pengguna/koreksi manual) atau, bila ada anotasi waktu tepercaya dan berlisensi, sebagai angka informatif berlabel keterbatasan (anotasi CSD tidak presisi — lihat §11A.1).
5. Catatan D-P8-2 "[U] unit timestamp JP/KR ditetapkan dan dilaporkan di laporan spike" **dipertahankan sebagai definisi + kemampuan** (butir 1–3); hanya bagian **kualitas** yang dipindah ke pengujian akhir.

### 11A.6 Kriteria LULUS / LULUS BERSYARAT / GAGAL (objektif; tanpa ambang angka)
**[A7 disetujui]** Penilaian per **sel** (mesin × model × bahasa/format), bukan satu vonis; sel tanpa data = **TIDAK DIUJI**. Prosedur dua tahap sesuai K2: **Tahap 1** ukur dan laporkan nilai mentah; **Tahap 2** pengguna menetapkan batas RAM/kecepatan **berdasarkan data tersebut** (keputusan tersendiri, A7). Sebelum Tahap 2, dimensi RAM/RTF berstatus **"BELUM DINILAI"**, bukan LULUS.

**Gerbang keras (G):** G1 offline (tanpa `INTERNET`, jalan di mode pesawat) · G2 library native termuat di `arm64-v8a` · G3 model dapat diimpor via SAF dan SHA-256 terverifikasi · G4 format yang diklaim terdekode ke PCM · G5 inferensi selesai dan menghasilkan teks tersimpan tanpa crash untuk bahasa yang diklaim · G6 tidak ada crash/ANR/kematian proses pada urutan stabilitas §11A.2 · G7 lisensi mesin dan model terdokumentasi dan tidak menghalangi distribusi (P-21) · G8 pemeriksaan statis 16 KB lolos (K4) · G9 UTF-8 utuh sampai repositori lirik.

| Kelas | Syarat |
|---|---|
| **LULUS** | Semua G terpenuhi **dan** nilai terukur berada dalam batas yang sudah disetujui pengguna (Tahap 2) **dan** tidak ada cacat kritis terbuka |
| **LULUS BERSYARAT** | Semua G terpenuhi (atau kegagalan non-kritis dengan mitigasi tertulis) **tetapi** dengan pembatasan eksplisit, mis. hanya sebagian format, hanya tier tertentu, hanya saat tidak ada beban lain, bahasa tertentu "ucapan saja", atau nilai terukur di batas yang hanya tercapai dengan syarat. Setiap syarat ditulis dan **disetujui pengguna** |
| **GAGAL** | Salah satu gerbang keras gagal tanpa mitigasi yang layak (mis. butuh `INTERNET`, library tak termuat, crash/kematian proses yang bisa direproduksi, inferensi tidak selesai, lisensi tidak kompatibel, pemeriksaan 16 KB gagal tanpa perbaikan) **atau** nilai terukur di luar batas yang disetujui tanpa mitigasi |

**RAM dan RTF tetap "BELUM DINILAI" sampai data awal tersedia dan pengguna menyetujui batas.** Klasifikasi PASS / CONDITIONAL PASS / FAIL = LULUS / LULUS BERSYARAT / GAGAL.

Vonis akhir Spike (mesin mana lanjut ke 8.1+, atau kembali ke tinjauan D-P8-4) = **keputusan pengguna**, bukan otomatis.

### 11A.7 Risiko dan keterbatasan protokol
- Satu perangkat kelas menengah (Dimensity 920): hasil tidak berlaku untuk perangkat lain; API 26–29 dan Android 14/15 tidak teruji (D-R2).
- Ucapan ≠ nyanyian (**ditegaskan pengguna: ucapan tidak membuktikan kemampuan transkripsi nyanyian**): skor/keluaran pada FLEURS/Common Voice tidak memprediksi hasil pada lagu; WER nyanyian Whisper tinggi menurut riset (§2.1) dan ID nyanyian **[U]**.
- Lisensi dataset diperiksa dari ringkasan pencarian web (sekunder); **CSD punya sumber yang saling bertentangan**; PJS bersifat ShareAlike.
- Tidak ada sumber nyanyian ID berlisensi jelas yang terverifikasi.
- Metode RAM: RSS vs PSS berbeda; `VmHWM` mensyaratkan proses baru; kenaikan RAM antarulangan hanya indikasi.
- Termal/baterai bergantung kondisi ruang dan latar; API termal minimal 29.
- Uji runtime 16 KB tidak mungkin pada Android 13 (P-20 belum ada perangkat).
- Token byte-level dapat memecah karakter JP/KR; definisi "kata" JP tidak dapat dibuat tanpa analis morfologi.
- Jumlah ulangan kecil → tidak ada klaim statistik; hanya nilai mentah.
- Protokol ini **belum dijalankan**; semua tabel hasil nanti diisi dari pengukuran nyata di `PHASE8_SPIKE_REPORT.md` (belum ada).

## 12. Kriteria penerimaan Phase 8
Migrasi 1→2 mempertahankan semua lirik; round-trip parser/serializer lulus termasuk timing kata; tabel aturan penimpaan lulus per sel; USER_EDITED tak pernah tertimpa otomatis; hapus model tidak menghapus lirik; AI menghasilkan & menyimpan lirik bertimestamp pada ≥1 lagu uji (diuji di perangkat, hasil/WER dilaporkan apa adanya); lagu berhasil tidak diproses ulang; jeda termal/baterai berfungsi; pemutaran tidak terganggu saat job berjalan; Debug+Release berhasil; tidak ada regresi (Bluetooth, MediaSession, notifikasi, widget).

## 13. Keputusan pengguna (sebelum coding) — DISETUJUI 2026-11-14
Keenam keputusan di bawah **disetujui**. Ini persetujuan **desain/arah**, bukan persetujuan implementasi: Spike 8.0 maupun coding Phase 8 baru dimulai setelah instruksi eksplisit terpisah.

- **D-P8-1 — DISETUJUI: Opsi A.** Model diimpor pengguna lewat SAF; **tanpa izin INTERNET**; tidak ada `ModelDownloader`. Aturan offline-total dan larangan INTERNET tanpa persetujuan tetap berlaku. Opsi B (unduh) tidak dipilih.
- **D-P8-2 — DISETUJUI: Spike 8.0** sebagai langkah pertama, prototipe di **cabang terpisah**; pengguna menyediakan lagu uji dan menjalankan pengujian di perangkatnya.
  **Tambahan wajib (persyaratan Spike 8.0):** uji **empat bahasa — Indonesia (ID), Inggris (EN), Jepang (JP), Korea (KR)** dengan **lagu uji nyata dari pengguna**, dievaluasi **per bahasa secara terpisah**:
  1. kualitas transkripsi lirik nyanyian;
  2. ketepatan tulisan/karakter bahasa (aksara Latin, kana/kanji, hangul);
  3. sinkronisasi timestamp per kata dan per baris;
  4. performa: waktu proses (RTF), RAM puncak, suhu.
  Tidak ada klaim dukungan/kualitas bahasa sebelum benar-benar diuji. Catatan: definisi "kata" untuk JP (tanpa spasi) dan unit timestamp untuk JP/KR (kata/token/karakter) **[U]** — ditetapkan dan dilaporkan di laporan spike, bukan diasumsikan. Hasil: `PHASE8_SPIKE_REPORT.md` (belum ada).
  **[DIAMANDEMEN TERBATAS 2026-11-15 oleh K1/K2 — `DECISIONS.md` §2F-1; bukan pembatalan Spike 8.0.]** Dataset lagu pribadi **tidak diwajibkan** untuk benchmark Spike; Spike tetap menguji pipeline audio dengan audio uji yang tersedia/layak dan berfokus pada pemuatan model, pemrosesan audio, kompatibilitas, stabilitas, RAM, waktu proses, RTF, dan verifikasi dukungan bahasa. Evaluasi dengan lagu pilihan pengguna (JP/KR prioritas; EN/ID tanpa benchmark akurasi pribadi) = pengujian akhir setelah aplikasi siap diuji fungsional. Teks di atas dipertahankan sebagai riwayat; bagian yang tidak bertentangan tetap berlaku.
- **D-P8-3 — DISETUJUI:** kandidat tier Hemat (base) + Standar (small). Turbo ditunda sampai hasil Spike 8.0.
- **D-P8-4 — DISETUJUI BERSYARAT:** WorkManager + mesin native. Syarat wajib diuji: kompatibilitas perangkat, **ABI arm64-v8a**, ukuran APK, performa, **dukungan 16 KB**. Bila syarat gagal, keputusan ditinjau ulang; tidak ada dependensi ditambahkan sebelum implementasi disetujui.
- **D-P8-5 — DISETUJUI:** lirik lama dipetakan ke `origin='FILE'` tanpa kehilangan data.
- **D-P8-6 — DISETUJUI (syarat):** `app/schemas/.../1.json` **asli** wajib tersedia sebelum migrasi v1→v2. **Dilarang membuat schema pengganti/perkiraan.** **STATUS (diperbarui 2026-11-15): DIKONFIRMASI pengguna** — `app/schemas/com.localify.app.data.local.LocalifyDatabase/1.json` adalah schema Room v1 acuan migrasi berikutnya (tidak dibuat ulang/diubah/diregenerasi; belum di-commit; tidak ada izin migrasi). Teks semula: "MASIH MENUNGGU dari pengguna." (`DECISIONS.md` §2F-5)

**Pembaruan 2026-11-14 (dikoreksi 22:44):** amandemen P8-1/3/5 = D-R15.1–15.3 **DISETUJUI** dan sudah dimasukkan ke desain (§3, §4, §5, §6.2, §6.3, §11). Keputusan D-R lain: `DECISIONS.md`. Catatan Spike 8.0: perangkat uji Infinix X6815D (Android 13, RAM fisik 8 GB, microSD 128 GB, satu perangkat); hasil tidak digeneralisasi; 16 KB tidak dapat diuji runtime pada Android 13 **[U]** — metode verifikasi masih terbuka (`DECISIONS.md` P-4); D-R1 = sideload APK (tidak mengubah D-P8-4). Ini tetap bukan persetujuan memulai Spike/implementasi.

**Pembaruan Pra-Spike 2026-11-15 — K1–K6 dicatat (rincian dan status: `DECISIONS.md` §2E).** Pengguna menyatakan keputusan: (K1) dataset lagu pribadi ditunda sampai aplikasi siap diuji fungsional; Jepang/Korea prioritas pengujian akhir; Inggris/Indonesia diterima tanpa benchmark akurasi dari dataset pribadi; Spike 8.0 tetap benchmark teknis engine/model. (K2) benchmark teknis (offline, kompatibilitas, pemuatan model, pemrosesan audio, stabilitas, RAM puncak, waktu proses, RTF, verifikasi dukungan bahasa) dengan klasifikasi LULUS / LULUS BERSYARAT / GAGAL; batas RAM/kecepatan ditentukan dari hasil ukur, tidak spekulatif. (K3) perangkat uji: Infinix ZERO 5G 2023 (X6815D), Android 13, Dimensity 920, `arm64-v8a`, RAM terdeteksi 7.566 MiB (RAM bebas 1.711 MiB hanyalah kondisi sesaat). (K4) native library kompatibel 16 KB; pemeriksaan ELF/APK statis dan uji runtime terpisah tidak boleh disamakan. (K5) whisper.cpp kandidat utama, sherpa-onnx pembanding; belum ke produksi sebelum dibandingkan; target `arm64-v8a`; NDK/CMake sesuai engine; WorkManager untuk antrean `ai_jobs` generik; foreground untuk pekerjaan panjang. **K5 = persetujuan desain dan kandidat teknis, BUKAN izin menambah dependency atau mengubah konfigurasi: WorkManager, NDK, CMake, `abiFilters`, native library, dan dependency lain belum boleh ditambahkan sampai ada instruksi implementasi eksplisit; whisper.cpp (utama) dan sherpa-onnx (pembanding) bukan keputusan integrasi produksi (§2F-4).** (K6) model via SAF tanpa INTERNET; sumber/lisensi jelas; catat versi, ukuran, format, SHA-256; verifikasi setelah impor; di `noBackupFilesDir` (utama; lokasi lain hanya bila dikecualikan eksplisit dari Android Auto Backup); model tidak ikut Android Auto Backup; hapus model tidak menghapus lirik (§2F-2).
**Penyelesaian konflik 2026-11-15 (`DECISIONS.md` §2F):** K1/K2 = amendemen **terbatas** D-P8-2 (K-V selesai; penanda amendemen ditambahkan pada D-P8-2 dan §11, teks asli dipertahankan); K6 diselaraskan dengan D-R15.3 (K-Y selesai). **K-AA/P-24 disetujui 2026-11-15 (`DECISIONS.md` §2G):** model AI tidak masuk Android Auto Backup maupun Backup Localify (D-R12 diamandemen terbatas hanya pada frasa model); lirik, timestamp, dan metadata tetap dicadangkan; Restore tidak wajib memulihkan model (impor ulang via SAF); hapus model tidak menghapus lirik/timestamp. **Detail turunan terbuka:** P-25. D-P8-1,3,4,5 tidak diubah; D-P8-6 dikonfirmasi. Pembaruan ini bukan persetujuan memulai Spike 8.0, menambah dependensi, mengunduh model, atau coding.
**Pembaruan P-19 2026-11-15 (`DECISIONS.md` §2H-D) — DISETUJUI A1–A9:** protokol benchmark Spike 8.0 di §11A disetujui (audio: sintetis, Common Voice, FLEURS, PJS; CSD ditunda; ≥3 ulangan; VmHWM/PSS/RTF; verifikasi bahasa L1+L2 wajib, L3 opsional; unit timestamp dilaporkan tanpa klaim kualitas; gerbang G1–G9; RAM/RTF belum dinilai sampai batas disetujui; audio di luar APK/repo/ZIP dengan manifes). Ucapan tidak membuktikan kemampuan transkripsi nyanyian; nyanyian ID tidak tercakup. **P-25 (`DECISIONS.md` §2I) DISETUJUI:** Backup boleh menyimpan metadata referensi model (ID, versi, format, SHA-256), bukan file model; status "Model belum terpasang" setelah Restore tanpa model; lirik/timestamp tetap bisa dibaca/diedit; impor ulang via SAF; K-AA dipertahankan (model tidak masuk Android Auto Backup maupun Backup Localify). Tidak ada dependency, audio, atau model ditambahkan/diunduh; Spike 8.0 belum dimulai.

**Pembaruan P-21 2026-11-15 (`DECISIONS.md` §2J) — DISETUJUI:** H1 (Whisper base multilingual q5_1) dan S1 (Whisper small multilingual q5_1) = **kandidat** Spike 8.0, bukan model final; sherpa-onnx Whisper-ONNX = pembanding **opsional**; SenseVoice dikeluarkan; Dolphin-small ditunda; verifikasi ukuran byte/SHA-256 penuh/lisensi artefak/sumber unduhan dilakukan saat Spike diizinkan mulai. Konsisten dengan D-P8-3 (Hemat base + Standar small; Turbo ditunda), K5, K6, dan §11A (P-19). Tabel: §2.2A. Spike 8.0 belum dimulai; tidak ada model/audio diunduh.

## 14. Sumber riset (ringkas)
Jam-ALT/ALT benchmark & ringkasan Whisper pada nyanyian (arXiv 2311.13987, 2408.06370, 2506.15514, 2506.02339); Schubert Winterreise (NLP4MusA 2024); disertasi Whisper-Yunani (UoA); kartu model SenseVoice/FunASR; README/lisensi Moonshine; CrisperWhisper; kartu model MMS forced-aligner (CC-BY-NC); kartu HTDemucs ONNX/GGUF & diskusi lisensi bobot; whisper-large-v3-turbo (MIT, 809M); Arm LiteRT Whisper; persyaratan 16 KB Google Play. Angka bertanda [U] belum terukur.
