# PHASE8_FOLLOWUPS — pelacak tindak lanjut Spike 8.0 → Phase 8 (D4)

> Pembaruan 2026-11-16: untuk butir yang disebut di bagian "Pembaruan status 8.5" (akhir berkas), status di bagian itu MENGGANTIKAN status di tabel-tabel di bawah ini.

Dibuat 2026-11-15. Sumber: `PHASE8_SPIKE_REPORT.md` §14.1–§14.6 dan §15; keputusan D1–D4 (`DECISIONS.md` §2L). **Aturan:** item hanya boleh ditutup (DONE) dengan **bukti aktual** (log/keluaran/berkas) yang dicatat di kolom Bukti; jangan dihapus. Status: **OPEN** (belum ada bukti) · **IN-PROGRESS** · **DONE** (bukti ada) · **DEFERRED** (ditunda oleh keputusan tertulis) · **BLOCKED** (menunggu hal di luar kendali). Prioritas: **P0** = blocker prasyarat Phase 8 · **P1** = gerbang penerimaan/wajib selama Phase 8 · **P2** = tindak lanjut/risiko.

## A. Blocker prasyarat Phase 8 (P0)
| ID | Temuan (sumber) | Status | Kriteria penyelesaian | Pengujian penerimaan | Bukti |
|---|---|---|---|---|---|
| FU-01 | G8: pemeriksaan statis 16 KB pada artefak belum ada (§14.2, §14.5) | **OPEN** | `zipalign -c -P 16 -v 4` lolos untuk semua `lib/**/*.so`; `llvm-objdump -p` segmen LOAD `align 2**14` pada `liblocalify_whisper.so` arm64-v8a | Jalankan `scripts/verify_spike_apk.ps1 -Apk <spike> -BaselineApk <v0.8.1>`; tempel keluaran ke `BUILD_NOTES.md` | — (APK tidak ada di sandbox, §15.1) |
| FU-02 | T9: isi `lib/`/ABI APK baseline v0.8.1 vs Spike belum dibandingkan (§14.2) | **OPEN** | Daftar `lib/` + `native-code` kedua APK tercatat; konfirmasi tidak ada ABI baseline yang hilang pada Spike; putuskan `abiFilters` hanya bila baseline subset | Skrip yang sama (FU-01) | — |
| FU-03 | G1: izin gabungan APK (dependency) belum diperiksa; uji mode pesawat belum dilaporkan (§14.2) | **OPEN** | `aapt2 dump permissions` tanpa `INTERNET`; (P1) satu run inferensi dalam mode pesawat berhasil | Skrip FU-01 (statis); uji manual mode pesawat (runtime) | — |
| FU-04 | G3: SHA-256/ukuran H1 belum dicocokkan (§14.2) | **OPEN** | Ukuran = 59.707.625 B **dan** SHA-256 = `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898` tercatat cocok pada baris `IMPOR OK` di log yang sudah ada | Baca baris `IMPOR OK: <byte> byte, SHA-256=…` dari `filesDir/spike_log.txt` (log impor sudah ada di perangkat; **tanpa impor ulang**) | — (log impor tidak tersedia di sandbox, §15.2) |

## B. Gerbang penerimaan Phase 8 (D3) dan pengukuran (P1)
| ID | Temuan | Status | Kriteria penyelesaian | Pengujian penerimaan | Bukti |
|---|---|---|---|---|---|
| FU-06 | **G4** format non-WAV (MP3, FLAC, M4A/AAC, OGG, OPUS) belum diuji; Spike hanya WAV | **OPEN** (gerbang Phase 8, D3) | Tiap format yang diklaim terdekode ke PCM 16 kHz mono via jalur Media3/MediaCodec dan menghasilkan inferensi; format gagal dilaporkan "TIDAK DIDUKUNG" | Matriks per berkas (§11A.2 Kompatibilitas) di X6815D | — |
| FU-07 | **G6 sisa**: latensi batal; latar/layar mati; klip terpanjang; berkas rusak/terpotong/nol-byte; kill + pemulihan WorkManager; ulangan tanpa restart (pertumbuhan RAM) | **OPEN** (gerbang Phase 8, D3) | Tidak ada crash/ANR/kematian proses pada urutan §11A.2 (1–6); batal tercatat (ms); berkas rusak → job `FAILED` beralasan | Urutan baku §11A.2 pada build rilis; log `ApplicationExitInfo` | — |
| FU-08 | **G9** UTF-8 JP/KR sampai repositori lirik Phase 5 (tanpa tabel/repositori baru) | **OPEN** (gerbang Phase 8, D3) | Teks JP/KR disimpan lewat Lyrics Repository Phase 5 dan dibaca ulang identik; tanpa `�` | Uji instrumented/manual: simpan → tutup proses → baca → bandingkan byte | — |
| FU-09 | G5 sel belum diuji: `id`, `en` (ucapan); **A3 ≥3 ulangan/skenario belum terpenuhi** (n=1–2) | **OPEN** | Tiap sel diklaim punya ≥3 hasil mentah dicatat | Protokol §11A.2; semua hasil dicatat | — |
| FU-10 | **L2** isi JP/KR belum dinilai (aksara dominan kana/kanji/hangul, UTF-8 utuh, tanpa `�`) | **OPEN** | Pemeriksaan blok Unicode atas keluaran ja/ko yang ada atau berikutnya tercatat | Skrip/inspeksi atas log segmen (teks sudah ada di `spike_log.txt`; **bukan tes ulang**) | — |
| FU-11 | **Performa**: RTF ≈ 4,7 (ja, 7 thread) – 6,5 (ja, 4 thread) pada asumsi klip 278,29 s (§14.1); penyebab belum diisolasi (flag arm64 baseline `GGML_NATIVE=OFF`, thread heterogen) | **OPEN** | Proposal terpisah (disetujui dulu) untuk varian CPU dengan **deteksi runtime** (P-22 melarang `-march` perangkat-spesifik); sebelum/sesudah diukur dengan A3/A4; perbaikan atau alasan tertulis tak dilakukan | Bandingkan RTF/RSS sebelum–sesudah pada klip & thread sama | — |
| FU-12 | **Pengukuran RAM/RTF** (A4: `VmHWM`, PSS, waktu per tahap) pada build rilis non-debuggable; batas **ditunda (D2)** | **DEFERRED** (D2: sampai ada hasil ukur Phase 8) | Data mentah ≥3 ulangan/skenario tercatat; lalu pengguna menetapkan batas (keputusan terpisah) | §11A.2 metrik RAM/waktu/RTF | — |
| FU-13 | T7: dampak inferensi pada playback bersamaan belum diuji (§14.2) | **OPEN** | Pemutaran musik + inferensi bersamaan tanpa glitch/ANR/lmkd; jika gagal → proposal `:ai` (T7) | Uji manual pada build Phase 8 | — |
| FU-14 | Angka resmi harus dari build **rilis** non-debuggable (A3); Spike hanya debug | **OPEN** | Ukuran FU-12 diambil dari build rilis | — | — |
| FU-15 | Sel belum diuji: model small (S1; tier Standar D-P8-3), sherpa-onnx (opsional) | **OPEN** | S1: G2–G5 + RAM/RTF mentah sebelum tier Standar ditawarkan; sherpa-onnx opsional | Protokol §11A | — |
| FU-16 | A6: kemampuan/unit timestamp (`token_timestamps=false` di Spike) belum dilaporkan | **OPEN** | Laporan kemampuan + unit + validitas struktural; tanpa klaim per-kata/karakter akurat | §11A.5 | — |
| FU-17 | G7: lisensi **artefak** H1 dan sumber unduhan belum diverifikasi primer (sisa P-21) | **DONE** 2026-11-15 (semula OPEN; bukti: §E.2) | Lisensi, sumber, revisi tercatat dari halaman primer | Catatan di laporan/`DECISIONS` | — |
| FU-18 | Persyaratan model dari temuan F-1: init whisper menerima model kosong ber-magic benar | **OPEN** (syarat desain Phase 8) | Phase 8 memvalidasi model dengan SHA-256 + ukuran sebelum dipakai; kasus berkas kosong → galat terkendali | Uji unit validasi model | Uji host s2/s3 membuktikan penjaga `n_vocab>0` saja (bukan pengganti) |

## C. Keterbatasan, risiko, dan penundaan (P2)
| ID | Temuan | Status | Kriteria penyelesaian | Pengujian | Bukti |
|---|---|---|---|---|---|
| FU-20 | **Kualitas transkripsi JP/KR** tidak dinilai (tanpa teks acuan/CER; isi segmen tak dilaporkan); 90 segmen Korea tak dapat ditafsirkan (§14.3) | **DEFERRED** (K1: pengujian akhir dengan lagu pilihan pengguna) | Penilaian pada lagu pilihan pengguna setelah aplikasi siap diuji fungsional; L3 CER/WER opsional | Pengujian akhir (definisi "siap" masih terbuka, P-19) | — |
| FU-21 | Ucapan ≠ nyanyian; jenis klip uji tidak tercatat; nyanyian Indonesia [U] (R-5) | **OPEN** (risiko tercatat) | Tidak ada klaim nyanyian; jenis klip dicatat pada pengujian berikutnya | — | — |
| FU-22 | **16 KB runtime** tidak dapat diuji di Android 13 (K4, P-20) | **BLOCKED** (perlu perangkat/emulator 16 KB) | Satu uji runtime pada emulator/perangkat 16 KB tercatat, atau keterbatasan diterima tertulis | Terpisah dari FU-01 (statis ≠ runtime) | — |
| FU-23 | Satuan waktu "1.319 detik" ambigu (1.319 s vs 1,319 s) dan durasi klip Korea tak tercatat (§14.1) | **OPEN** | Konfirmasi dari baris `TRANSKRIPSI selesai … ms` yang sudah ada; durasi klip Korea tercatat | Baca log yang ada (bukan tes ulang) | — |
| FU-24 | Manifes audio uji (A9: sumber, lisensi, SHA-256) tidak ada; klip bukan sumber A1 | **OPEN** | Manifes dibuat untuk audio yang dipakai sebagai bukti resmi; audio tetap di luar APK/repo/ZIP | — | — |
| FU-25 | Kode Kotlin s3 tidak dikompilasi di sandbox; build APK s3 diketahui hanya tidak langsung (pengguna melaporkan uji 4 vs 7 thread) | **OPEN** (kriteria DIPERBAIKI: §E.1) | Log build `assembleDebug` s3 (atau catatan pengguna) tercatat di `BUILD_NOTES.md` | — | Laporan perangkat §14.1 (tidak langsung) |
| FU-26 | Risiko ABI lain: stub JNI di armeabi-v7a/x86/x86_64 belum diuji pada perangkat/emulator | **OPEN** | `nativeEngineAvailable()==0` dan UI menyatakan "tidak didukung" pada ABI stub, tanpa crash | Emulator x86_64 / perangkat 32-bit bila tersedia | — |
| FU-27 | Hanya satu perangkat (X6815D), satu model (H1), tanpa statistik (R-5) | **OPEN** (risiko diterima, K3) | Dicatat pada setiap klaim; tidak digeneralisasi | — | — |
| FU-28 | F-2: `flash attn=1` default ggml memengaruhi kecepatan/RAM — belum diukur | **OPEN** | Dampak diukur atau dicatat tak berpengaruh, bagian dari FU-11 | — | — |
| FU-29 | Optimasi/keputusan perilaku Phase 8 dari temuan sesi 3: bahasa harus dari pilihan pengguna/deteksi (bukan hardcode); default thread belum dioptimalkan | **OPEN** (syarat desain Phase 8) | UI Phase 8 memakai bahasa pilihan/deteksi; jumlah thread diputuskan dari hasil FU-11 | — | §13 laporan |

*Nomor FU-05 dan FU-19 sengaja tidak dipakai (27 butir).*
*Ringkasan status SEBELUM audit klasifikasi (2026-11-15): DONE 0 · OPEN 24 · DEFERRED 2 (FU-12, FU-20) · BLOCKED 1 (FU-22). Blocker P0 aktif: FU-01..FU-04.*


---
# D. AUDIT DAN KLASIFIKASI — "Pilihan B: SANGAT KETAT" (2026-11-15 14:26 WIB; hanya audit, tanpa coding)
Pilihan B dicatat sesuai pesan pengguna ("SANGAT KETAT"); teks opsi A/B tidak ada di dokumen proyek, jadi yang diterapkan adalah definisi empat kelas pada pesan tersebut. ID, riwayat, alasan, dan **status tabel A–C di atas tidak diubah**; bagian ini hanya menambah klasifikasi. **Tidak ada FU yang DONE**: belum ada keluaran APK, log impor, atau bukti lain yang diterima. Tidak ada keputusan yang sudah disetujui diubah.

Definisi: **PRE-CODING BLOCKER (PCB)** wajib selesai (bukti) sebelum coding Phase 8 · **IMPLEMENTATION GATE (IG)** baru bisa diselesaikan setelah implementasi terkait ada, wajib PASS sebelum Phase 8 dinyatakan selesai · **DEFERRED (DEF)** ditunda sesuai keputusan pengguna · **BLOCKED (BLK)** belum bisa diuji karena perangkat/lingkungan; wajib mitigasi tertulis + persetujuan pengguna.

## D.1 Tabel klasifikasi FU-01 … FU-29 (27 butir; FU-05 dan FU-19 tidak dipakai)
| ID | Ringkas | Kelas | Status | Dasar penempatan |
|---|---|---|---|---|
| FU-01 | G8 16 KB statis pada APK/`.so` | **PCB** | OPEN | Gerbang keras G8; bukti artefak nol |
| FU-02 | ABI baseline vs Spike (T9) | **PCB** | OPEN | T9 menentukan `abiFilters`/dukungan perangkat sebelum kode native bertambah |
| FU-03 | G1: izin gabungan APK (statis) | **PCB** (bagian statis); bagian runtime mode pesawat = **IG** | OPEN | Cek statis murah dan satu skrip dengan FU-01; runtime butuh alur inferensi Phase 8 |
| FU-04 | G3: ukuran + SHA-256 H1 | **PCB** | OPEN | Gerbang keras G3; integritas model (K6, F-1) |
| FU-06 | G4 format non-WAV | **IG** | OPEN | D3; butuh jalur dekode Phase 8 |
| FU-07 | G6 sisa (batal, latar, klip panjang, berkas rusak, kill, ulangan) | **IG** | OPEN | D3; butuh job/Worker Phase 8 |
| FU-08 | G9 UTF-8 → repositori lirik Phase 5 | **IG** | OPEN | D3; butuh integrasi repositori |
| FU-09 | Sel `id`/`en` + ≥3 ulangan/skenario (A3) | **IG** | OPEN | Diukur pada build Phase 8 (D2) |
| FU-10 | L2 isi JP/KR (aksara, UTF-8, tanpa `�`) | **PCB** | OPEN | A5: L2 wajib untuk "verifikasi bahasa"; dapat ditutup dari log yang **sudah ada** (bukan tes ulang) |
| FU-11 | Performa: RTF ≈ 4,7–6,5; flag arm64/thread | **IG** | OPEN | Perubahan build butuh proposal+persetujuan; diukur A3/A4. Penyelesaian = perbaikan terukur **atau** penerimaan tertulis RTF sebagai batasan desain (job latar saja) |
| FU-12 | Pengukuran RAM/RTF; **batas** | **DEF** | DEFERRED | D2 (batas ditunda). Pengukurannya sendiri dijamin FU-09/FU-14 (IG) |
| FU-13 | T7: inferensi + playback bersamaan | **IG** | OPEN | Butuh fitur Phase 8 berjalan |
| FU-14 | Angka dari build rilis non-debuggable | **IG** | OPEN | Syarat A3 untuk angka resmi |
| FU-15 | S1 (small) = **IG** (sebelum tier Standar); sherpa-onnx = **DEF** (opsional, P-21) | **IG** / DEF | OPEN | D-P8-3; sherpa-onnx dinyatakan opsional |
| FU-16 | A6 kemampuan/unit timestamp | **IG** | OPEN | `token_timestamps` dipakai saat implementasi |
| FU-17 | G7 lisensi artefak H1 + sumber | **PCB** | **DONE** 2026-11-15 (semula OPEN; §E.2) | Gerbang keras G7; hanya riset dokumen primer, tanpa tindakan pengguna |
| FU-18 | Validasi model SHA-256+ukuran (F-1) | **IG** | OPEN | Syarat desain; diuji setelah kode ada |
| FU-20 | Kualitas JP/KR (lagu pilihan pengguna) | **DEF** | DEFERRED | K1 (pengujian akhir) |
| FU-21 | Ucapan ≠ nyanyian; ID nyanyian [U] | **DEF** | OPEN (risiko tercatat) | Keterbatasan mengikuti FU-20/R-5; mitigasi: label pada setiap klaim |
| FU-22 | 16 KB **runtime** | **BLK** | BLOCKED | Android 13/X6815D tak bisa; lihat D.4 |
| FU-23 | Satuan waktu ambigu + durasi klip Korea | **PCB** | OPEN | Mengunci dasar semua angka RTF di laporan; ditutup dari log yang ada |
| FU-24 | Manifes audio uji (A9) | **IG** | OPEN | Wajib bagi audio yang dipakai sebagai bukti penerimaan Phase 8 |
| FU-25 | Bukti build APK s3 (kompilasi Kotlin) | **PCB** | OPEN (kriteria DIPERBAIKI: §E.1) | Menjamin APK yang diperiksa FU-01 berasal dari source s3; satu pernyataan pengguna |
| FU-26 | Perilaku stub ABI (armeabi-v7a/x86/x86_64) | **IG** | OPEN | UI Phase 8 harus menolak dengan jelas; dapat diuji di emulator x86_64 |
| FU-27 | Satu perangkat/model, tanpa statistik | **DEF** | OPEN (risiko diterima) | K3 (satu perangkat); label pada klaim |
| FU-28 | F-2 flash-attn dampak | **IG** | OPEN | Diukur bersama FU-11 |
| FU-29 | Bahasa dari pilihan/deteksi; thread dari data | **IG** | OPEN | Syarat desain; diuji pada UI Phase 8 |
**Rekap:** PCB 8 (FU-01, 02, 03, 04, 10, 17, 23, 25) · IG 14 (FU-06, 07, 08, 09, 11, 13, 14, 15, 16, 18, 24, 26, 28, 29; plus bagian runtime FU-03) · DEF 4 (FU-12, 20, 21, 27; plus bagian sherpa FU-15) · BLK 1 (FU-22). 8+14+4+1 = 27. **DONE: 0.**

## D.2 PRE-CODING BLOCKER — rincian
| ID | Bukti yang kurang | Langkah minimal | Tindakan pengguna? | Kriteria PASS objektif |
|---|---|---|---|---|
| **FU-01** | Keluaran `zipalign`/`llvm-objdump` pada APK nyata; **APK tidak ada di sandbox** | Jalankan `verify_spike_apk.ps1` pada APK Spike (s3); kirim keluaran (atau APK) | **Ya** (satu perintah di PC; skrip sudah ada) | `zipalign -c -P 16 -v 4` melapor `Verification succesful` dan semua entri `lib/**/*.so` `OK`; `llvm-objdump -p` pada setiap `.so` arm64-v8a: semua segmen `LOAD` `align 2**14`; keluaran mentah dilampirkan di `BUILD_NOTES.md`. FAIL bila satu `.so` bukan 2**14 atau zipalign gagal |
| **FU-02** | Daftar `lib/` dan `native-code` APK baseline vs Spike | Skrip yang sama dengan `-BaselineApk <v0.8.1>` | **Ya** (APK v0.8.1 + keluaran yang sama dengan FU-01) | Himpunan ABI baseline ⊆ himpunan ABI Spike (tidak ada ABI hilang); jika baseline membawa `.so` pihak ketiga, tiap `.so` itu juga lolos FU-01. Keputusan `abiFilters` tercatat (tetap tanpa filter bila baseline = semua ABI NDK) |
| **FU-03 (statis)** | Izin **gabungan** dari `aapt2 dump permissions` | Skrip yang sama | **Ya** (keluaran yang sama) | Keluaran izin tidak memuat `android.permission.INTERNET`; daftar izin lain dicatat dan sama dengan baseline kecuali tambahan yang dijelaskan |
| **FU-04** | Baris `IMPOR OK` (byte + SHA-256); **log impor tidak ada di sandbox** | Salin baris itu dari layar/`filesDir/spike_log.txt` (log sudah ada; **tanpa impor ulang**) | **Ya** (menyalin satu baris) | `byte` = **59707625** **dan** SHA-256 = `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898` (huruf kecil, 64 heks). Beda satu pun = FAIL: H1 tidak boleh disebut berkas resmi; catat nilai aktual. **Catatan:** nilai acuan itu sendiri berasal dari halaman resmi lewat pencarian (belum terverifikasi primer; terkait FU-17) — kecocokan membuktikan berkas sama dengan nilai acuan, bukan keaslian di luar itu |
| **FU-10** | Isi segmen ja/ko untuk pemeriksaan L2 | Kirim `spike_log.txt` yang sudah ada (memuat segmen) — **tanpa tes ulang** | **Ya** (berkas log yang sama dengan FU-04/FU-23) | Teks tidak kosong; dominan aksara yang diharapkan (ja: kana/kanji; ko: hangul) per blok Unicode; 0 karakter `U+FFFD`; UTF-8 valid. Bukan penilaian akurasi |
| **FU-17** [SELESAI: §E.2] | Lisensi **artefak** H1 + sumber/revisi dari halaman primer | Baca halaman model resmi (model card/LICENSE) dan catat lisensi, sumber, revisi | **Tidak** (riset dokumen oleh saya setelah disetujui) | Lisensi artefak tertulis dengan URL primer dan tidak menghalangi distribusi sideload; tercatat di `DECISIONS`/laporan. FAIL bila lisensi tidak jelas/membatasi |
| **FU-23** | Baris `TRANSKRIPSI selesai: … dalam N ms` untuk 3 run; durasi klip Korea | Baca dari log yang sama (FU-10) | **Ya** (berkas log yang sama) | Waktu dalam ms untuk ketiga run tercatat; satuan dikonfirmasi (1319 s vs 1,319 s); durasi klip Korea tercatat; RTF dihitung ulang di laporan |
| **FU-25** [LANGKAH & KRITERIA DI BAWAH DIGANTI OLEH §E.1] | Pernyataan sumber APK yang diuji | Pengguna menyatakan APK dibangun dari `Localify_v0.8.1_Spike8.0-s3_FullSource.zip` (commit `5fa7024`) atau lebih baru + SHA-256 APK | **Ya** (satu kalimat; hash APK dari `Get-FileHash`) | Source asal APK = s3 dan `assembleDebug` sukses; hash APK dicatat bersama keluaran FU-01 |
**Satu paket bukti menutup semua PCB yang butuh pengguna:** (1) keluaran `verify_spike_apk.ps1` (FU-01/02/03/25), (2) berkas `filesDir/spike_log.txt` yang sudah ada (FU-04/10/23). FU-17 saya kerjakan sendiri setelah disetujui. Tidak ada tes perangkat baru.

## D.3 IMPLEMENTATION GATE — daftar dan kriteria penerimaan
| ID | Setelah apa baru bisa | Kriteria PASS sebelum Phase 8 dinyatakan selesai |
|---|---|---|
| FU-03 (runtime) | Alur inferensi Phase 8 | Satu transkripsi lengkap dalam mode pesawat berhasil |
| FU-06 | Jalur dekode Media3/MediaCodec | Tiap format yang diklaim → PCM 16 kHz mono → inferensi; sisanya ditandai "tidak didukung" |
| FU-07 | Job/Worker, pembatalan, pemulihan | Urutan §11A.2 (1–6) tanpa crash/ANR/kematian proses; latensi batal tercatat (ms) |
| FU-08 | Penyimpanan via Lyrics Repository Phase 5 | JP/KR simpan→tutup proses→baca = byte identik, tanpa `�` |
| FU-09 | Build Phase 8 | ≥3 ulangan/sel (ja, ko, id, en), semua hasil mentah dicatat |
| FU-11 / FU-28 | Proposal build disetujui; build Phase 8 | RTF/RSS sebelum–sesudah pada klip dan thread sama, **atau** penerimaan tertulis pengguna atas RTF sebagai batasan (job latar) |
| FU-13 | Pemutaran + job AI | Musik + inferensi bersamaan tanpa glitch/ANR/lmkd; bila gagal → proposal `:ai` (T7) |
| FU-14 | Build rilis non-debuggable | Semua angka resmi (FU-12 data) dari build rilis |
| FU-15 (S1) | Model small tersedia di jalur impor | G2–G5 + RAM/RTF mentah sebelum tier Standar ditawarkan |
| FU-16 | `token_timestamps` dipakai | Kemampuan + unit + validitas struktural tercatat; tanpa klaim per-kata/karakter |
| FU-18 | Validator model | Berkas kosong/ber-magic-saja/ukuran/hash salah → galat terkendali, tanpa crash (uji unit) |
| FU-24 | Audio uji bukti penerimaan dipilih | Manifes (sumber, lisensi, SHA-256, durasi, bahasa); audio di luar APK/repo/ZIP |
| FU-26 | UI Phase 8 pada ABI stub | `nativeEngineAvailable()==0` → pesan jelas, tanpa crash (emulator x86_64/perangkat 32-bit) |
| FU-29 | UI pilihan bahasa | Bahasa dari pilihan/deteksi, tidak hardcode; thread default berdasar FU-11 |

## D.4 DEFERRED dan BLOCKED — mitigasi
| ID | Alasan | Mitigasi tertulis | Persetujuan |
|---|---|---|---|
| FU-12 | D2: batas RAM/RTF ditunda sampai ada hasil ukur Phase 8 | Data mentah wajib dikumpulkan (FU-09/FU-14); RAM/RTF tetap "BELUM DINILAI"; **tidak ada LULUS penuh sebelum batas disetujui** | Sudah (D2) |
| FU-20 | K1: kualitas pada lagu pilihan pengguna di pengujian akhir | Tidak ada klaim kualitas/akurasi JP/KR sebelum itu; UI/dokumen menyebut "belum diuji kualitasnya" | Sudah (K1) |
| FU-21 | Ucapan ≠ nyanyian; nyanyian ID [U] (R-5) | Setiap hasil dilabeli jenis audio; tidak ada klaim nyanyian ID | Sudah (A1, Penegasan A7) |
| FU-27 | K3: satu perangkat; satu model | Klaim dibatasi "X6815D, H1"; tidak digeneralisasi | Sudah (K3) |
| FU-15 (sherpa-onnx) | P-21: opsional | Tidak diuji; tidak masuk Phase 8 | Sudah (P-21) |
| **FU-22 (BLK)** | Android 13 tidak dapat menjalankan mode 16 KB (K4, P-20) | Lihat di bawah | **BELUM** — usulan ini butuh persetujuan pengguna |

**FU-22 — mitigasi yang dapat diterima bila emulator/perangkat 16 KB belum tersedia (USULAN, belum disetujui):**
1. **Statis dahulu, dan tidak pernah ditulis sebagai runtime:** FU-01 PASS pada semua `.so` (zipalign `-P 16`, LOAD `2**14`). Status FU-22 tetap BLOCKED; laporan memakai frasa "statis lolos, runtime belum diuji".
2. **Audit kode (tanpa mengubahnya sekarang):** kode Localify tidak mengasumsikan `PAGE_SIZE=4096` (kode JNI/core ditinjau: tidak ada `sysconf`/`PAGE_SIZE`); vendor whisper.cpp/ggml dicatat sebagai pihak yang memetakan model dan perlu ditinjau pemakaian ukuran halaman/`mmap` — dilakukan di Phase 8, hasil tertulis.
3. **Pembatasan klaim:** dokumen dan UI hanya menyatakan kompatibilitas 16 KB "statis"; tidak ada klaim "lolos pada perangkat 16 KB".
4. **Penutup bila tersedia:** satu uji runtime pada perangkat arm64 16 KB (opsi pengembang 16 KB) atau emulator **arm64** 16 KB. Catatan penting: engine hanya ada di `arm64-v8a` (T9); emulator **x86_64** 16 KB hanya memuat stub JNI sehingga **tidak** membuktikan engine — paling banyak membuktikan stub/aplikasi lain.
5. **Konteks risiko:** distribusi sideload pada perangkat 4 KB (D-R1/K3); risiko 16 KB berlaku bila aplikasi dipasang pada perangkat 16 KB. Risiko ini diterima hanya bila pengguna menyetujui butir 1–4 secara tertulis; sampai itu FU-22 tetap BLOCKED dan Phase 8 tidak boleh dinyatakan "selesai" tanpa persetujuan tersebut atau uji runtime.

## D.5 Rekomendasi kriteria resmi "PHASE 8 SIAP CODING" (USULAN — butuh persetujuan pengguna)
Phase 8 dinyatakan **SIAP CODING** hanya bila **semua** terpenuhi dengan bukti tercatat:
- **SC-1:** FU-01, FU-02, FU-03 (statis) = DONE dengan keluaran skrip terlampir di `BUILD_NOTES.md`, memenuhi kriteria PASS D.2 (atau kegagalan dengan mitigasi tertulis yang disetujui).
- **SC-2:** FU-04 = DONE: byte dan SHA-256 H1 cocok (atau selisih dicatat dan keputusan pengguna dibuat).
- **SC-3:** FU-10 dan FU-23 = DONE dari `spike_log.txt` yang ada; angka RTF di laporan dikoreksi bila perlu.
- **SC-4:** FU-17 = DONE (lisensi artefak H1 dari sumber primer). **[DONE 2026-11-15, §E.2.]**
- **SC-5:** FU-25 = DONE (APK diuji berasal dari source s3 yang tercatat). **[DIKOREKSI di §E.4: SC-5 mensyaratkan rantai provenance §E.1, bukan sekadar pernyataan.]**
- **SC-6:** Usulan mitigasi FU-22 (D.4) **disetujui tertulis** oleh pengguna (FU-22 tetap BLOCKED, tetapi dengan mitigasi sah).
- **SC-7:** Tidak ada PCB baru; semua IG tercatat dengan kriteria; DEF/BLK punya mitigasi dan persetujuan; tidak ada FU berstatus DONE tanpa bukti.
- **SC-8:** Dokumen sinkron (`DECISIONS`, `MASTER_SPEC`, `HANDOVER`, laporan, pelacak) dan Full Source baseline tercatat.
- **SC-9:** **Persetujuan eksplisit pengguna** memulai coding Phase 8, termasuk instruksi implementasi eksplisit P-22 (WorkManager, Room v2/migrasi, manifest/FGS) — tanpa itu semuanya tetap dilarang. **[DIKOREKSI di §E.4: P-22 hanya mengizinkan lingkup Spike; lihat §E.3–E.4.]**
Phase 8 dinyatakan **SELESAI** hanya bila semua IG = DONE/PASS, FU-22 punya uji runtime atau penerimaan tertulis, dan FU-12 (batas RAM/RTF) telah diputuskan pengguna atau penundaan lanjutan disetujui.

## D.6 Audit konsistensi dokumen (2026-11-15 14:26 WIB)
- Pelacak vs `PHASE8_SPIKE_REPORT.md` §14.1–§14.6/§15: seluruh butir §14.2 dan §14.3 punya FU (G1→03, G3→04, G4→06, G5→09/10, G6→07, G7→17, G8→01, G9→08, T9→02, T7→13, A3→09, A5→10, A6→16, A7→12, A9→24, kualitas→20, ucapan/nyanyian→21, sampel→27, 16 KB runtime→22, satuan waktu→23, kompilasi s3→25). Tidak ditemukan butir §14 tanpa FU.
- `DECISIONS.md`: §2L (D1–D4) konsisten dengan klasifikasi; P-20 (16 KB runtime) dan P-19 sisa tetap terbuka dan selaras dengan FU-22/FU-12. P-22 baris "instruksi implementasi eksplisit" masih terbuka → masuk SC-9. P-23/P-26 tidak terkait langsung dengan FU dan tidak diubah.
- Pernyataan **historis** yang kini usang tetapi sengaja tidak diubah (riwayat): `DECISIONS.md` §2H-D/§2J ("Spike belum dijalankan/dimulai"), `HANDOVER.md` baris sesi 1 ("Terbukti host 7/8"). Status terkini ada di blok "STATUS PRASYARAT" `HANDOVER.md`, `MASTER_SPEC.md` (bagian status) dan laporan §14–§15.
- `MASTER_SPEC.md`/`HANDOVER.md`: menyebut "P0 FU-01..FU-04"; klasifikasi baru memperluas PCB menjadi 8 butir (tambahan FU-10, 17, 23, 25) — disinkronkan di bagian status kedua dokumen.
- Tidak ada kontradiksi yang mengubah keputusan; tidak ada keputusan diubah.


---
# E. KOREKSI 2026-11-15 14:34 WIB (lanjutan audit Pilihan B) — tanpa mengubah source

## E.1 FU-25 — bukti provenance build (menggantikan kriteria D.2 untuk FU-25)
**Koreksi:** keluaran `verify_spike_apk.ps1` hanya menjelaskan isi APK; ia **tidak** membuktikan APK itu berasal dari source s3. FU-25 baru DONE bila rantai bukti berikut lengkap (semua dicatat di `BUILD_NOTES.md`; tanpa tes perangkat baru):
| Mata rantai | Bukti yang diminta | Kriteria PASS objektif | Siapa/cara |
|---|---|---|---|
| **P1 Identitas source** | SHA-256 tiap berkas kunci pada **pohon kerja yang dibangun** (`Get-FileHash -Algorithm SHA256 <berkas>`), dibandingkan dengan `spike_evidence/s3_source_manifest.sha256` (7 berkas; dihitung dari commit `5fa7024`, source tidak berubah sesudahnya — `git diff 5fa7024 HEAD -- app tests_host scripts` kosong). Alternatif: SHA-256 ZIP yang diekstrak: `Localify_v0.8.1_Spike8.0-s3_FullSource.zip` = `2dc75be69156f3b3b4f5aa361458372983498538b49d5034dd48431815f36935` (ZIP "final-docs"/"fu-audit" memuat source yang sama tetapi hash ZIP-nya berbeda) | **Ketujuh** hash berkas identik dengan manifes (atau hash ZIP identik). Beda satu pun = pohon bukan s3 → FAIL | Pengguna (PowerShell) |
| **P2 Proses build** | Keluaran/ log `gradlew :app:assembleDebug` (baris `BUILD SUCCESSFUL`, tanggal-waktu, JDK, `ndkVersion`/NDK terpakai 27.3.13750724, CMake 3.22.1) dari **pohon yang sama** (bukan build lama); lokasi `app/build/outputs/apk/debug/app-debug.apk` + `output-metadata.json` | Build sukses dan selesai **setelah** P1 diambil; NDK = 27.3.13750724; tidak ada pesan galat CMake/Kotlin | Pengguna (salin log/ekor log) |
| **P3 Identitas APK** | `Get-FileHash app-debug.apk` (SHA-256) tepat setelah build; **hash yang sama** dipakai pada `verify_spike_apk.ps1` (FU-01/02/03) | Hash APK pada P3 = hash APK yang diperiksa skrip | Pengguna |
| **P4 Penanda biner** (mengikat isi APK ke source s3) | Dalam APK yang sama: `lib/arm64-v8a/liblocalify_whisper.so` memuat string `whisper_full MULAI` dan `encoder jendela` (hanya ada di s3: `localify_whisper_core.cpp` baris `logf_`); `classes*.dex` memuat string `default lama (cores-1)` (hanya s3: `SpikeActivity.kt`). Contoh: ekstrak APK lalu `Select-String -Path <berkas> -Pattern "whisper_full MULAI" -SimpleMatch -Encoding Default` | Ketiga string ditemukan. (Tidak ada pada s2/s1; penanda ini tidak membuktikan **seluruh** isi source, hanya versinya) | Pengguna |
| **P5 APK terpasang = APK terbangun** | Hash APK terpasang di perangkat: `adb shell pm path com.localify.app` lalu `adb pull <base.apk>` + `Get-FileHash` (atau `adb shell sha256sum <path>`) **atau** `adb shell dumpsys package com.localify.app` (`lastUpdateTime`/`versionName`) | Hash terpasang = hash P3 (kuat). Bila `adb` tidak dipakai → bukti **lebih lemah** dan harus dinyatakan: gunakan P6 | Pengguna (opsional-kuat) |
| **P6 Penanda runtime pada log yang sudah ada** | `spike_log.txt` memuat string yang hanya dicetak oleh s3: `TRANSKRIPSI mulai: … (cores=…, dipilih/default lama)`, baris `HB +…s | running=…`, dan `[localify] whisper_full MULAI/SELESAI` | Ketiganya ada pada run JP/KR 7 & 4 thread → hasil perangkat berasal dari kode s3 (tidak dari s2) | Pengguna (berkas yang sama dengan FU-04/10/23) |
**Kesimpulan yang dibolehkan:** FU-25 DONE bila P1+P2+P3+P4 PASS **dan** (P5 PASS **atau** P6 PASS). Tanpa P5 saya tulis "APK terpasang terbukti s3 hanya lewat penanda runtime", bukan "hash terpasang cocok". Yang **tidak** dapat dibuktikan: build reproducible bit-per-bit dari ZIP (Gradle/AGP menyertakan metadata waktu); karenanya dipakai rantai hash + penanda, bukan klaim identitas biner dengan source. Pernyataan lisan "dibangun dari s3" **saja** tidak cukup.
**Status FU-25: OPEN** (tidak ada bukti P1–P6 yang diterima).

## E.2 FU-17 — lisensi engine dan model H1 (SELESAI dengan bukti primer; dibaca 2026-11-15)
| Butir | Temuan | Sumber primer | Bukti |
|---|---|---|---|
| Engine: whisper.cpp | **MIT**; repo menampilkan lisensi MIT dan berkas `LICENSE` | https://github.com/ggml-org/whisper.cpp (halaman repo) | Lisensi MIT tampil di halaman; **dan** berkas `LICENSE` ter-vendor (`third_party/whisper.cpp/LICENSE`, "MIT License — Copyright (c) 2023-2026 The ggml authors", SHA-256 berkas `94f29bbe…010d`) pada tag terkunci v1.9.5 (`VENDOR_LOCK.md`) |
| Engine: versi | v1.9.5 (commit terkunci di `VENDOR_LOCK.md`) | idem | Penguncian sesi 1 |
| Model H1: berkas | `ggml-base-q5_1.bin` = Whisper **base** (multibahasa), kuantisasi q5_1, format GGML | https://huggingface.co/ggerganov/whisper.cpp/blob/main/ggml-base-q5_1.bin | Halaman berkas: "License: mit", ukuran "59.7 MB" |
| Model H1: lisensi (artefak ggml) | **MIT** (label "License: mit" pada halaman repo model dan halaman berkas) | https://huggingface.co/ggerganov/whisper.cpp | Label terlihat pada halaman terender; **catatan:** metadata YAML kartu model tidak memuat bidang `license` dan kartu tidak memuat teks lisensi (dibaca lewat WebFetch; label MIT hanya pada halaman terender) |
| Model H1: lisensi (bobot asal OpenAI) | Kode **dan bobot** Whisper dirilis di bawah **MIT** | https://github.com/openai/whisper (README: "Whisper's code and model weights are released under the MIT License") | README repo OpenAI (dibaca lewat hasil pencarian atas halaman primer). Berkas `LICENSE` OpenAI tidak dapat diambil (URL di luar allowlist sesi) → **pemegang hak cipta/tahun lisensi OpenAI TIDAK diverifikasi** |
| Model H1: ukuran byte | **59.707.625 B** | https://huggingface.co/ggerganov/whisper.cpp/raw/main/ggml-base-q5_1.bin (pointer Git-LFS: `size 59707625`) | Pointer LFS terbaca langsung |
| Model H1: SHA-256 acuan | `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898` | idem (pointer LFS `oid sha256:…`) **dan** halaman berkas | **Dua halaman primer sependapat dan cocok persis dengan nilai acuan §5** → status nilai acuan naik dari "tercatat dari pencarian" menjadi **terbaca dari sumber primer** (revisi: `main` pada 2026-11-15; halaman menampilkan "commit terbaru" `f281eb45af861ab5e5297d23694b7d46e090c02c` yang merupakan commit terakhir repo, **bukan** terbukti revisi khusus berkas) |
**Kesimpulan FU-17 (G7):** lisensi engine **MIT** dan lisensi model **MIT** terdokumentasi dari sumber primer; tidak ditemukan pembatasan yang menghalangi distribusi sideload. Syarat MIT (menyertakan pemberitahuan hak cipta + teks lisensi pada salinan/porsi substansial yang didistribusikan) berlaku untuk **kode whisper.cpp yang dikirim di APK**; model **tidak** dikirim di APK (impor SAF, K6) sehingga kewajiban itu berlaku bila model didistribusikan. Konsekuensi diteruskan ke **FU-30** (baru, di bawah). **FU-17 = DONE** untuk gerbang G7 pada tingkat dokumentasi primer; batasan: (a) bukan nasihat hukum; (b) teks LICENSE OpenAI dan pemegang hak ciptanya belum dibaca langsung; (c) **tidak** membuktikan berkas pengguna = berkas ini (itu FU-04).
**Efek ke FU-04:** nilai acuan kini bersumber primer; FU-04 **tetap OPEN** karena berkas yang diimpor pengguna belum dicocokkan.

**FU-30 (BARU, 2026-11-15)** — Pemberitahuan lisensi pihak ketiga: APK Phase 8 wajib menyertakan teks MIT whisper.cpp (dan, bila model didistribusikan/dibundel, MIT OpenAI Whisper) pada layar/berkas lisensi. Alasan: syarat MIT dari FU-17. Kelas **IMPLEMENTATION GATE**; Status OPEN. PASS: teks lisensi + atribusi terlihat di aplikasi dan ada di APK rilis (diperiksa lewat inspeksi APK/UI). Total FU kini 28 (FU-01..FU-30, tanpa FU-05 dan FU-19).

## E.3 FU-22 — tetap **BLOCKED**; mitigasi = USULAN (tidak disetujui)
Status: **BLOCKED**. Runtime 16 KB: **BELUM DIUJI** (bukan PASS; pemeriksaan statis tidak menggantikan runtime — K4). Mitigasi pada D.4 (butir 1–5) tetap berstatus **USULAN — belum disetujui pengguna**; tidak ada persetujuan yang dicatat dan tidak ada klaim runtime. Kelengkapan usulan (menambah D.4):
1. **Bukti statis wajib** (FU-01) pada semua `.so` APK Spike dan rilis Phase 8 (zipalign `-P 16`, LOAD `2**14`), disimpan mentah.
2. **Audit kode:** tinjau penggunaan ukuran halaman/`mmap`/`mprotect`/alignment di kode Localify native dan di whisper.cpp/ggml terkunci (v1.9.5); hasil tertulis di laporan; tidak ada perubahan source tanpa persetujuan.
3. **Pembatasan klaim** pada dokumen/UI: "kompatibilitas 16 KB: statis diperiksa; runtime belum diuji".
4. **Opsi uji runtime (penutup):** (a) perangkat arm64 yang mendukung mode 16 KB (opsi pengembang) — membuktikan engine; (b) emulator Android dengan image 16 KB **arm64** — membuktikan engine; (c) emulator x86_64 16 KB — hanya stub JNI/aplikasi, **tidak** membuktikan engine (T9: engine hanya arm64-v8a). Hanya (a)/(b) dapat mengubah FU-22 ke DONE; ketersediaan perangkat/emulator tersebut belum diketahui.
5. **Pelacakan:** FU-22 dibawa sampai penutupan Phase 8; Phase 8 tidak boleh dinyatakan selesai tanpa uji runtime (a/b) **atau** penerimaan tertulis pengguna atas risiko residual.
6. **Konteks risiko:** perangkat uji Android 13 ber-halaman 4 KB; distribusi sideload (D-R1). Risiko ada bila APK dipasang pada perangkat 16 KB. Tidak ada klaim bahwa risiko ini dapat diabaikan.
**Persetujuan pengguna atas usulan ini: BELUM ADA.**

## E.4 Dua status terpisah dan koreksi referensi P-22 (menggantikan SC-9 dan frasa "SIAP CODING" yang tercampur)
**Definisi:**
- **SIAP CODING** (kesiapan teknis/bukti): **seluruh PRE-CODING BLOCKER = DONE dengan bukti, ATAU memiliki mitigasi yang disetujui pengguna secara tertulis.** Ditetapkan oleh pemeriksaan bukti; tidak memberi izin apa pun.
- **DIIZINKAN CODING** (otorisasi): **hanya setelah pengguna memberi persetujuan eksplisit** memulai coding Phase 8 (menyebut subtask yang diizinkan). SIAP CODING adalah syarat perlu, bukan pengganti.
- Urutan: SIAP CODING → (laporan) → persetujuan eksplisit → DIIZINKAN CODING. Tidak boleh coding bila salah satu belum terpenuhi.
**Status saat ini (2026-11-15 14:34 WIB):** SIAP CODING = **TIDAK** · DIIZINKAN CODING = **TIDAK**.

**Koreksi referensi P-22:** P-22 R1 (disetujui penuh, §2K) mengizinkan **hanya lingkup Spike 8.0** (T1, T2, T7, kebijakan ABI T9, kode uji di cabang terpisah; T10) dan **bukan** otomatis implementasi WorkManager, migrasi Room v2, perubahan manifest produksi, atau dependensi Phase 8. `DECISIONS.md` §2K butir 4 menyatakan izin Spike bukan izin implementasi Phase 8 dan menunggu laporan Spike + persetujuan terpisah. Item T3–T6 dan T8 disetujui sebagai **desain/rekomendasi** dan bertanda "Phase 8" pada proposal; eksekusinya mengikuti **keputusan Phase 8 yang berlaku** (D-P8-1..6, §2L D1–D4) dan persetujuan eksplisit. Karena teks T6 pada P-22 menyebut "izin eksekusi di subtask 8.1" sementara §2K.4 mensyaratkan persetujuan terpisah, **yang lebih ketat (§2K.4) dipakai**; pengguna perlu mengonfirmasi cakupan izin implementasi (subtask mana, dan apakah WorkManager 2.10.5, Room v1→v2, manifest FGS `dataSync` termasuk) pada persetujuan DIIZINKAN CODING — ini **belum** diputuskan dan tidak diasumsikan.

**Kriteria resmi revisi (usulan, menggantikan D.5 SC-5/SC-9):**
- **SIAP CODING** bila: SC-1 (FU-01/02/03 statis lulus, keluaran tercatat), SC-2 (FU-04 cocok), SC-3 (FU-10 & FU-23 dari log), **SC-4 (FU-17 DONE — terpenuhi 2026-11-15)**, **SC-5 (FU-25 DONE lewat rantai E.1)**, SC-6 (mitigasi FU-22 disetujui tertulis atau uji runtime dilakukan), SC-7 (tidak ada PCB baru; semua IG/DEF/BLK terdokumentasi), SC-8 (dokumen sinkron).
- **DIIZINKAN CODING** bila: SIAP CODING **dan** SC-9′ = persetujuan eksplisit pengguna yang menyebut lingkup (subtask Phase 8 dan item T3–T8 yang boleh dieksekusi: dependensi, migrasi Room, manifest/FGS). Tanpa SC-9′ semuanya tetap dilarang.

## E.5 PRE-CODING BLOCKER yang tersisa (setelah koreksi ini): 7
| ID | Status | Catatan perubahan |
|---|---|---|
| FU-01 | OPEN | Tidak berubah |
| FU-02 | OPEN | Tidak berubah |
| FU-03 (statis) | OPEN | Tidak berubah |
| FU-04 | OPEN | Nilai acuan kini primer (E.2); berkas pengguna belum dicocokkan |
| FU-10 | OPEN | Tidak berubah |
| FU-23 | OPEN | Tidak berubah |
| FU-25 | OPEN | Kriteria diperkuat: rantai provenance P1–P6 (E.1) |
**FU-17: DONE** (keluar dari daftar). Klasifikasi FU lain tidak diubah; satu penambahan: FU-30 (IG, alasan: syarat MIT). Rekap: PCB 8 (1 DONE, 7 OPEN) · IG 15 · DEF 4 · BLK 1.
**Paket bukti pengguna yang kini diperlukan (tanpa tes perangkat baru):** (1) hash berkas kunci/ZIP + log `assembleDebug` + hash APK + keluaran `verify_spike_apk.ps1` (+ penanda biner E.1-P4; opsional hash APK terpasang) → FU-01/02/03/25; (2) `spike_log.txt` yang sudah ada → FU-04/10/23 dan penanda runtime FU-25-P6.

## Catatan bukti - 2026-11-15 (Spike 8.0, perangkat Infinix X6815D, Android 13)

Build: Debug Spike (whisper.cpp 1.9.5-dev, CPU NEON=1, ARM_FMA=1). Build Release tidak memuat Whisper.

FU-02 (ABI): ABI perangkat arm64-v8a, armeabi-v7a, armeabi. Cocok dengan baseline. Bukti: log info perangkat.

FU-04 (hash model di HP):
- H1 ggml-base-q5_1.bin: SHA-256 422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898, 59707625 byte. Cocok dengan dokumen. Dimuat OK (type=2 base).
- S1 ggml-small-q5_1.bin: SHA-256 ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb, 190085487 byte. Cocok dengan dokumen. Dimuat OK (type=3 small).
- Catatan: nilai H1 di dokumen belum diverifikasi untuk berkas branch main (lihat PHASE8_SPIKE_REPORT section 5).

Uji transkripsi (audio OP3, 21,35 detik, bahasa ja, threads 7, build Debug):
- H1 uji 1: selesai 209660 ms, RTF 9,820, puncak memori sekitar 458 MB. Teks 3 segmen, tidak koheren.
- H1 uji 2 (file sama): selesai 149156 ms, RTF 6,986, puncak memori sekitar 463 MB. Teks identik dengan uji 1.
- S1: tidak ada segmen setelah 313 detik (progres 0%, encoder belum selesai), puncak memori sekitar 603 MB. Uji dihentikan atas persetujuan pengguna.

Kesimpulan sementara: kecepatan dan kualitas teks belum memadai untuk lirik pada build Debug ini. Angka Debug belum resmi; angka resmi memerlukan pengukuran pada build Release. Keputusan kembali ke H1 sudah diambil pengguna.

FU-01 dan FU-03: bukti tercatat, status akhir ditentukan pengguna.
FU-22 (alignment 16 KB saat runtime): BLOCKED, belum diuji di Android 13.

## Penutupan Spike 8.0 - 2026-11-15

Status: LULUS BERSYARAT (keputusan pengguna).

Syarat yang tetap terbuka:
- Pengukuran resmi RAM dan kecepatan ditunda ke rencana Phase 8. Build pengukuran khusus belum dibuat.
- FU-22 (alignment 16 KB saat runtime): BLOCKED, belum diuji di Android 13.
- FU-10 dan FU-23: bukti Korea (lang=ko, H1, audio 267,49 detik, RTF 6,895, sekitar 31 menit) tercatat dari log lama tanpa tanggal. Bukti Jepang dari hari ini juga tercatat. Status akhir mengikuti keputusan pengguna.
- FU-25 (asal APK 3784edb5): asal diterima dari pernyataan pengguna. Hash berbeda dari build Release worktree (4d3606c5... vs 9879a892...), belum dijelaskan. File tidak memuat Whisper dan tidak memuat info git.

Phase 8 produksi: belum diizinkan. Memerlukan persetujuan eksplisit terpisah.

## FU-25 - Asal APK Release - 2026-11-15

Status: SANGAT MIRIP, sumber sama. Selisih kecil belum dijelaskan.

Perbandingan:
- APK uji: 3784edb5-app-release.apk, SHA-256 4d3606c5...dbd9
- APK rebuild dari worktree: db29143b-app-release.apk, SHA-256 7930bb22...04dc4
- Keduanya: 685 entri dengan nama dan urutan yang sama, tanpa Whisper.
- Selisih: version-control-info.textproto (pesan info git), baseline.prof (1 byte), classes.dex (98 byte, termasuk checksum dan tanda tangan dex sekitar 24 byte).
- Build ulang dari sumber yang sama tidak menghasilkan hash identik, jadi hash tidak bisa dipakai membuktikan asal.
- Pernyataan pengguna: sumber sama dengan paket spike transfer.

Yang belum dijelaskan: 74 byte berbeda di classes.dex. Tidak mengubah kesimpulan sumber sama, tapi belum dianalisis isinya.

### FU-31 - Impor lirik dari file saat lagu sudah punya lirik (TERBUKA, dicatat 2026-11-15; semula tertulis FU-26, nomornya bentrok dengan FU-26 risiko ABI stub)
Ditemukan saat uji editor lirik (Phase 8 langkah 8.2b) di HP X6815D.
- Tombol "Pilih file LRC" hanya muncul bila lagu belum punya lirik. Setelah ada lirik, hanya tombol "Edit lirik" yang tersisa, sehingga lirik tidak bisa diganti dari file lewat layar pemutar.
- importFromUri belum menerapkan aturan penulisan 6.3 untuk lirik USER_EDITED (butuh konfirmasi pengguna; cadangan backupLrcText diisi). Saat ini tidak terjangkau karena tombolnya tersembunyi; wajib dikerjakan bersamaan bila opsi "Ganti dari file" ditambahkan.
- Pemilih file memakai filter semua jenis file (*/*) karena file .lrc tidak punya tipe MIME standar. Isi file sudah divalidasi setelah dipilih. Alternatif filter text/* dan application/octet-stream dapat menyembunyikan sebagian file .lrc di beberapa HP. Keputusan filter belum diambil.
- Belum tercantum eksplisit di daftar subtugas 8.2 pada PHASE8_AI_LYRICS_DESIGN.md; perlu dimasukkan ke perencanaan.

### Pembaruan FU-31 (2026-11-15) - sebagian SELESAI
- Poin 1 (tombol impor hilang bila lirik sudah ada): SELESAI. Tombol "Ganti dari file" muncul bila lagu sudah punya lirik (Phase 8 langkah 8.2e, commit 0becdfe).
- Poin 2 (importFromUri belum melindungi USER_EDITED): SELESAI. importWithRules menerapkan aturan 6.3: USER_EDITED butuh konfirmasi, lirik AI dan hasil editan yang disetujui disimpan ke backupLrcText. Tiga tes importWithRules lulus; dicoba di HP X6815D.
- Poin 3 (filter jenis file pada pemilih, saat ini */*): TETAP TERBUKA, belum ada keputusan.
- Poin 4 (belum tercantum di subtugas 8.2): TETAP TERBUKA, perlu dimasukkan ke perencanaan.

### FU-32 - Karaoke (sorotan per kata) ditunda sampai AI selesai (TERBUKA, dicatat 2026-11-15)
Keputusan pengguna 2026-11-15: karaoke dikerjakan setelah mesin AI (Phase 8.4). Alasan: waktu per kata baru tersedia dari lirik AI atau file khusus, sehingga sekarang tidak ada data untuk diuji.

### FU-33 - Tombol Urungkan (SELESAI 2026-11-16: tile Urungkan di menu lirik, commit 5bdf0ea dan ba73ead; tes Room lulus di HP; batas: tautan sourceUri tidak dipulihkan setelah Urungkan) (semula: belum ada, dicatat 2026-11-15)
Teks lirik yang digantikan sudah disimpan di backupLrcText (lirik AI dan hasil editan yang disetujui diganti). Antarmuka untuk mengembalikannya (restoreBackup, rancangan 6.4) belum dibuat. Perlu dikerjakan sebelum fitur ini dianggap lengkap.


## Pembaruan status 8.5 - 2026-11-16 (APK rilis, HP Infinix X6815D, Android 13)
Sumber bukti dan angka mentah: PHASE8_REPORT.md. Bagian ini menggantikan status lama untuk butir yang disebut.

| Butir | Status baru | Bukti dan batas |
|---|---|---|
| FU-01 | TERBUKTI statis (A7) | APK rilis: zipalign -c -P 16 -v 4 Verification successful; semua segmen LOAD pada libandroidx.graphics.path.so, libdatastore_shared_counter.so, dan liblocalify_whisper.so berperataan 2**14 (16 KB). Ini bukti statis, bukan uji jalan di perangkat 16 KB (FU-22) |
| FU-03 | Runtime: LOLOS dengan catatan. Statis: TERBUKTI (A7) | PESAWAT-JP selesai 80,5 dtk dan lirik muncul (keterangan pengguna; status mode pesawat tidak direkam skrip). Manifest sumber tidak memuat izin INTERNET; izin gabungan APK rilis (aapt2) tidak memuat INTERNET maupun MANAGE_EXTERNAL_STORAGE; izin tambahan ACCESS_NETWORK_STATE dan RECEIVE_BOOT_COMPLETED datang dari penggabungan pustaka (dugaan WorkManager, belum dibuktikan) |
| FU-04 | TERBUKTI lewat jalur impor | ModelInstaller hanya memasang bila ukuran (59.707.625 B) dan SHA-256 cocok dengan katalog, dan model terpasang di HP lewat jalur itu. Ini inferensi dari kode, bukan pencocokan hash manual |
| FU-06 | SEBAGIAN | MP3 terbukti di HP; WAV lewat tes otomatis. M4A, FLAC, OGG, OPUS: TIDAK DIUJI (dilewati atas permintaan pengguna) |
| FU-07 | SEBAGIAN LOLOS | Batal dari notifikasi (10,9 dtk, lirik lama utuh; latensi batal mesin 189 ms), layar mati, berkas rusak (galat jelas, aplikasi tetap hidup), mati paksa (diulang dari awal, selesai; lihat FU-34), 4 putaran berturut-turut (memori setelah selesai datar 262 sampai 308 MB). Klip lebih dari 15 menit: TIDAK DIUJI |
| FU-09 | SEBAGIAN | ja 3 ulangan, ko 3 ulangan, en 1 ulangan, id TIDAK DIUJI |
| FU-11 | Perbaikan terukur | RTF ujung ke ujung 0,35 sampai 0,44 (Spike: 4,7 sampai 6,5, klip berbeda). Penyebab perbaikan belum diisolasi per faktor |
| FU-12 | Data terkumpul | Ambang PASS/CONDITIONAL PASS belum ditetapkan (aturan K2); keputusan ambang menunggu pengguna |
| FU-13 | LOLOS | MUSIC: AI selesai normal 85,9 dtk sambil musik lewat Bluetooth, suara mulus (keterangan pengguna). Auto-play Bluetooth dengan fitur menyala: TIDAK DIUJI |
| FU-14 | Terpenuhi untuk data A4 | Diukur pada APK rilis (masih kunci debug) |
| FU-20 | DEFERRED, ada temuan | Korea dengan model base: lirik berupa teks pengisi walau bahasa dipaksa Korea. Model small dibandingkan setelah 8.5 |
| FU-30 | SELESAI dan terverifikasi di APK rilis (A7) | NOTICE.md dan assets/licenses/whisper.cpp-LICENSE.txt (salinan identik, hash dicek). Terverifikasi di APK rilis: assets/licenses/whisper.cpp-LICENSE.txt, 1.078 byte |
| FU-08, FU-16, FU-22, FU-26 | Tidak berubah | FU-08: belum ada tes UTF-8 JP/KR. FU-22: BLOCKED (HP uji berhalaman 4 KB) |

### FU-34 - Jeda setelah aplikasi dimatikan paksa (TERBUKA, dicatat 2026-11-16)
Saat aplikasi dimatikan paksa di tengah pekerjaan AI lalu dibuka lagi, pekerjaan diulang dari awal (bukan dilanjutkan) dan selesai, tetapi ada jeda diam sekitar 2 menit sebelum mulai lagi. Kode memulihkan pekerjaan terputus lewat recoverInterrupted (LyricsQueueRunner) dan tidak ada penundaan buatan; satu-satunya jeda di kode adalah backoff WorkManager 5 menit untuk ulang-coba. Penyebab jeda belum dibuktikan (dugaan: penjadwal Android). Tidak menghalangi 8.5.

### FU-35 - Pembersihan catatan ai_jobs (TERBUKA, dicatat 2026-11-16)
Catatan pekerjaan lama tidak dibersihkan otomatis; hanya deleteForSong yang menghapus per lagu. Dampak kecil (satu baris teks pendek per ketukan). Belum diperiksa: apakah deleteForSong dipanggil saat lagu dihapus dari perpustakaan.

## Pembaruan status C (model small, 2026-11-16)
| ID | Status | Catatan |
|---|---|---|
| FU-09 | SEBAGIAN | Small: Jepang 2 ulangan, Korea 2 lagu berbeda; `en` dan `id` tidak diuji. Rincian: PHASE8_REPORT.md bagian 9 |
| FU-15 (S1) | SEBAGIAN | RAM/RTF mentah small tercatat; small ditawarkan sebagai pilihan opsional (tier Standar) dengan keterangan "lebih akurat untuk Jepang, sekitar 1,9 kali lebih lambat, Korea tidak membaik" |
| FU-20 | DEFERRED, ada temuan | Korea tetap berantakan dengan small pada dua lagu berbeda; Jepang lebih baik menurut pengguna; tanpa CER |
| FU-11, FU-28, FU-29 | Dijadwalkan | Optimasi kecepatan jadi tahap terpisah setelah C4; tiap perubahan butuh proposal, persetujuan, dan ukur sebelum-sesudah dengan lagu Jepang 228 dtk |

## Catatan tambahan 2026-11-16 (nomor FU diberikan saat tahap D)

- Tahap 8.8: waktu per kata (FU-16, token_timestamps saat ini mati) dan mode Karaoke (FU-32); perlu ukur ulang kecepatan.
- Ikon kiri Now Playing (album <-> lirik): dikerjakan bersama gelombang 3 tahap 8.6.
- Gelombang 3 tahap 8.6: "Buat ulang" aman (B7; cek dulu apakah perlu migrasi, minta persetujuan terpisah) dan Urungkan (FU-33).
- Subtitle video dari lirik lagu (Phase 9): hanya lirik bertanda waktu yang bisa dipakai; geser waktu per video memakai LyricsTiming; pencocokan video dengan lagu (otomatis atau manual) diputuskan saat desain Phase 9; hubungan video-lagu mungkin butuh tabel atau kolom baru (migrasi Room v3, butuh persetujuan terpisah); ekspor SRT/VTT dari lirik; romanisasi 8.7 dipakai ulang untuk subtitle.
- Phase 10 (backup): sertakan kunci lyrics_offset_ms:* dan lyrics_align.
- Phase 9: kunci geser waktu memakai id lagu; periksa bila scanner mengubah cara id dibuat. Audit scanner (SAF vs kewajiban MediaStore) dan uji lintas versi Android (baru Android 13).
- Phase 10: uji keterbacaan teks lirik di atas wallpaper ramai.
- Hash APK 3784edb5... belum dijelaskan; kunci tanda tangan rilis masih kunci debug (ditunda).
- Romanisasi (8.7) dibuat sebagai fungsi murni di lapisan domain agar bisa dipakai subtitle video.

### FU-36 - Sinkronkan teks lirik tanpa timestamp ke lagu dengan AI (TERBUKA, dicatat 2026-11-16)
Permintaan pengguna: AI dapat menyinkronkan file teks berisi lirik (belum ada timestamp) ke lagu. Kondisi saat ini: teks tanpa timestamp dapat diimpor (LrcParser menandai isSynced = false, tampil tanpa sorotan baris), tetapi AI hanya mentranskripsi dari audio; belum ada penyelarasan teks pengguna.
Opsi, urut dari paling realistis:
1. Cocokkan baris teks pengguna ke segmen transkripsi Whisper berdasar kemiripan teks, waktu dipinjam dari segmen. Tanpa model atau dependensi baru. Lemah bila transkripsi buruk (mis. Korea). Baris tanpa pasangan: ditebak di antara dua baris yang cocok atau ditandai untuk diatur dengan geser waktu.
2. Sama seperti 1 tetapi memakai waktu per kata dari 8.8 (token_timestamps menyala): pencocokan per kata, cocok dengan mode Karaoke. Bergantung pada 8.8.
3. Penyelaras paksa sungguhan (CTC): paling tepat tetapi butuh model dan mesin baru di luar whisper.cpp (dependensi baru, ukuran model, kerja native). Hanya bila 1-2 kurang.
Usulan: mulai dari 1, tingkatkan dengan 2 setelah 8.8. Letak UI: tombol di grup Sinkronisasi menu lirik untuk lirik tanpa timestamp. Hasil berupa perkiraan. Butuh persetujuan terpisah sebelum dikerjakan; belum dijadwalkan.

### FU-37 - Kamus kanji lengkap opsional, diimpor pengguna seperti model AI (TERBUKA, dicatat 2026-11-16)
Gagasan pengguna: kamus kanji lengkap dipisah dari aplikasi (tidak dibundel, seperti model AI), sedangkan kamus kecil buatan sendiri (KanjiReadings, sekitar 20 KB, 206 kata dan 375 kanji) tetap menjadi bawaan.
Rancangan awal: KanjiReader sudah berupa antarmuka; tambah pembungkus "pakai kamus lengkap bila terpasang, selain itu pakai bawaan". Berkas diimpor lewat SAF ke noBackupFilesDir dengan cek ukuran dan hash (menggunakan ulang mekanisme ModelInstaller/katalog). APK tidak membesar dan izin INTERNET tidak ditambah. UI: bagian di Pengaturan dekat Lirik AI.
Belum diverifikasi: (1) mesin pemecah kata (mis. kuromoji) tetap sebuah dependensi baru walau kecil; apakah kamusnya dapat dipisah dari kode dan dibaca dari berkas belum diperiksa; (2) sumber dan format berkas kamus; (3) lisensi kamus dan kode (dicantumkan di layar Lisensi); (4) ukuran, waktu muat, dan memori diukur di HP.
Butuh persetujuan terpisah (dependensi baru, mekanisme impor, UI). Belum dijadwalkan; dipertimbangkan setelah 8.8 dengan melihat hasil romanisasi kamus kecil.

## Pembaruan status 8.7, 8.8, FU-37 - 2026-11-16
| ID | Status | Bukti dan batas |
|---|---|---|
| FU-16 | SELESAI sebagian (kemampuan dilaporkan) | Waktu per token Whisper berjalan: 553 token per lagu Jepang 228 dtk, 0 tidak naik, 95 berdurasi nol (17%); satuan 10 ms. Tetap perkiraan; tidak ada klaim akurasi per kata. Rincian: PHASE8_REPORT.md bagian 10 |
| FU-32 | SELESAI (Karaoke) dengan batas | Mode Karaoke dari waktu per kata sungguhan atau perkiraan dari waktu baris. Diuji pengguna: perkiraan lolos; Karaoke dari waktu per kata AI dikonfirmasi lolos oleh pengguna pada build rilis 0.9.0 (2026-11-16) |
| FU-37 | SELESAI | Kamus kanji lengkap opsional (Kuromoji + jar ipadic impor). Uji pengguna di HP lolos, hasil lebih baik dari kamus kecil; memori sekitar 35 sampai 40 MB (perkiraan). Belum diuji: build rilis dengan kamus terpasang |
| FU-28/FU-11 | Dampak token_timestamps | Tidak terisolasi; butuh ukur A/B (token mati vs hidup) bila dianggap perlu |

## Pembaruan tahap D - 2026-11-16
| Butir | Status | Bukti dan batas |
|---|---|---|
| FU-31 poin 3 (filter pemilih) | KEPUTUSAN: tetap `*/*` | `.lrc` tidak punya tipe MIME standar; `text/*` dan `application/octet-stream` dapat menyembunyikan sebagian file `.lrc` di beberapa HP. Isi file divalidasi setelah dipilih |
| FU-31 poin 4 (subtugas 8.2) | SELESAI | "Ganti dari file" dicantumkan di `PHASE8_AI_LYRICS_DESIGN.md` bagian subtugas 8.2 |
| FU-35 (pembersihan `ai_jobs`) | SELESAI | `AiJobDao.deleteFinishedBefore` (hanya DONE/FAILED/CANCELLED yang selesai lebih dari 30 hari lalu), dipanggil `LyricsWorker`; tes Room lulus di HP (commit a0ffec6). `deleteForSong` tetap tanpa pemanggil karena lagu tidak pernah dihapus dari database (hanya `isMissing`); dicadangkan untuk Phase 9 |
| Konstanta `ORIGIN_AI` ganda | SELESAI | `LyricsOrigin.AI_GENERATED` satu sumber (commit cb9b660); tes JVM dan 30 tes Room lulus di HP |
| UI "hanya saat mengisi daya" / "jeda saat panas" | SELESAI | Dua saklar di Pengaturan > Lirik AI, dibaca `LyricsWorker` (commit 6bdfc65). Diuji pengguna di HP: lolos |
| Peringatan RAM model small | SELESAI (logika), tampilan tidak teramati | `RamAdvice` ambang 4 GiB terlapor, 7 tes JVM (commit 779d0ec). HP uji berRAM 7,4 GB sehingga peringatan tidak muncul di sana; ponsel 4 GB nominal ikut diperingatkan karena Android melapor di bawah nominal |
| FU-01 (16 KB, statis) | TERBUKTI ulang pada APK rilis terbaru | `zipalign -c -P 16 -v 4`: Verification successful; ketiga `.so` OK; semua segmen LOAD berperataan 2**14 (`llvm-objdump`, NDK 27.3.13750724); hanya arm64-v8a. Bukti statis, bukan uji jalan |
| FU-22 (16 KB, runtime) | TETAP BLOCKED | HP uji berhalaman 4 KB; emulator di SDK hanya image x86_64 (API 37) yang hanya memuat stub JNI karena engine hanya ada di arm64-v8a. Butuh perangkat arm64 mode 16 KB atau penerimaan risiko tertulis dari pengguna |

## Keputusan penutup Phase 8 - 2026-11-16 (jawaban pemilik proyek)
| Butir | Keputusan |
|---|---|
| FU-22 (16 KB runtime) | Risiko residual DITERIMA pemilik. Dasar: bukti statis lengkap (zipalign -P 16 dan LOAD 2**14 pada semua `.so` APK rilis, arm64-v8a saja); uji jalan butuh perangkat arm64 mode 16 KB yang tidak tersedia (HP uji 4 KB, emulator SDK hanya x86_64). Batas: distribusi sideload ke perangkat 4 KB; tidak ada klaim "lolos pada perangkat 16 KB". Bila kelak perangkat 16 KB tersedia, satu uji runtime menutup butir ini |
| Versi | 0.9.0 (kode 12), diterapkan di `app/build.gradle.kts` |
| Hash APK `3784edb5` (FU-25) | DITUTUP dengan keputusan tertulis: tidak dapat dibuktikan secara teknis (74 byte `classes.dex` berbeda, sumber sama menurut pernyataan pemilik) |
| Kunci tanda tangan rilis | Tetap kunci debug sampai APK akan dibagikan; pemilik membuat keystore sendiri, kunci tidak melewati asisten |
| FU-34 (jeda setelah mati paksa) | Dilewati; dicatat sebagai risiko kecil (penyebab belum dibuktikan, dugaan penjadwal Android; tidak menghalangi) |
| "Temuan E1 dan koreksi angka laporan" | Tidak ditemukan rujukannya di repo; tidak ada koreksi diminta. Optimasi kecepatan E1 sudah ditutup sebelumnya (percepatan 11-13% tidak sebanding) |
