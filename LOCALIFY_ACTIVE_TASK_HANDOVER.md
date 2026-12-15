# LOCALIFY — Serah Terima Tugas Aktif (Video Player: seek, decoder, optimasi)

Diperbarui 2026-11-19 (dibuat baru; berkas ini belum ada sebelumnya di repositori). Dokumen ini ringkasan status tugas aktif; riwayat penuh ada di `CHANGELOG.md`, `HANDOVER.md`, `TEST_PLAN.md`, dan memori sesi. Belum di-commit.

## 1. Kondisi source
- Cabang `mx-player-adaptation`, HEAD `4ef74c1`, 16+ commit di depan `phase9` (`8709c00`, bisa fast-forward; belum digabung; tanpa push).
- Commit sesi ini: `14812f2` (decoder HW/SW, canSeek, CLOSEST_SYNC), `b10a57c` (MfraSeekingExtractor), `b2b9c5e` (perbaikan delay 200 ms: buffer AudioTrack 1x), `abf441a` (Sampah), `87a0919` (ganti nama), `4ef74c1` (subtitle kedua).
- **Belum di-commit (jangan hilang):** durasi tepat peta mfra; label header "SW (dipilih)"; `SeekPolicy`/`SkipMath`/`SeekHints` + `FadingPlayer.beforeSeek` + wiring `MusicService`; teks saklar "Seek presisi"; **eksperimen koreksi SeekMap** (`ShiftedSeekMap.kt`, `MfraIndex.editShiftUs`, `MfraSeekingExtractor.shiftedForEditList`, tes `MfraIndexEditShiftTest`, `ShiftedSeekMapTest`); pembaruan `CHANGELOG.md`/`HANDOVER.md`/`TEST_PLAN.md`; tiga dokumen studi baru (di bawah).
- Tidak ada instrumen diagnostik tersisa di source maupun build terpasang (diverifikasi `git grep`).
- Untuk membatalkan eksperimen SeekMap saja: kembalikan `MfraIndex.kt`, `MfraSeekingExtractor.kt`, `MfraIndexTest.kt` dari salinan `scratchpad/rollback_exp/` (bila masih ada) dan hapus `ShiftedSeekMap.kt` + `ShiftedSeekMapTest.kt`.

## 2. Hasil studi optimasi (tugas ini)
Dokumen (di akar proyek, persisten, belum di-commit):
- `LOCALIFY_VIDEO_PLAYER_TECHNICAL_REFERENCE.md` — temuan teknis Media3, mpv, VLC, MX Player, MediaCodec; sumber, versi, perbandingan, hal tak terverifikasi.
- `LOCALIFY_VIDEO_OPTIMIZATION_ROADMAP.md` — peluang P0/P1/P2, dipisah antara yang bisa dilakukan sekarang (Media3 1.4.1) dan yang butuh upgrade/arsitektur.

Ringkasan:
- **Akar masalah delay seek maju terbukti (DLBunny):** waktu `sidx` memakai garis waktu presentasi setelah edit list dua entri, sedangkan PTS sampel di Media3 1.4.1 tidak digeser; seek dalam buffer memilih keyframe segmen sebelumnya dan mendekode ~148 frame. Koreksi `SeekMap` (eksperimen) menurunkan HW 424 → 66 ms dan SW 1227 → 65 ms, tanpa regresi pada seek mundur dan dua berkas kontrol.
- **Teknik paling menjanjikan:** A1 (koreksi SeekMap permanen), A2 (kebijakan seek per kasus); setelah itu evaluasi A4/A5. Di luar 1.4.1: mode scrubbing (Media3 ≥1.8) dan pengurangan dekode pra-gulung (≥1.5/1.6/1.12) — butuh upgrade dan persetujuan.
- **Tidak terverifikasi:** internal MX Player, artikel Reddit (403), ISO 14496-12 primer, bagian akhir release notes, opsi mpv/VLC tertentu, dampak upgrade terhadap kode kustom.

## 3. Keputusan yang menunggu pemilik proyek
1. Commit pekerjaan yang belum di-commit (termasuk A1/A2) atau tidak.
2. Perluasan uji eksperimen SeekMap (berkas lain, `media_rate`, mfra) sebelum permanen.
3. Fallback seek untuk fMP4 tanpa sidx/mfra (A3).
4. Upgrade Media3 (U1–U5): setuju atau tidak.
5. Jalur ganti nama langsung via "Akses semua berkas" (belum teruji), penggabungan ke `phase9`.

## 4. Aturan kerja pemilik (ringkas)
Bahasa Indonesia singkat; pertanyaan lewat kuesioner klik; commit hanya atas perintah eksplisit (bukan kata "lolos"); jangan klaim hasil uji HP yang belum dilakukan; pertahankan satu ExoPlayer/MusicService/MediaSession, buffer AudioTrack 1x, tanpa INTERNET/permission/dependency baru; instrumen diagnostik sementara harus dicabut dan diverifikasi.

## 5. Validasi lanjutan eksperimen SeekMap (2026-11-19) — belum ada keputusan permanen
Perangkat Infinix X6815D (Android 13). Hanya struktur metadata yang dipindai pada pustaka pribadi; tidak ada nama berkas pribadi dicatat. Instrumen sementara sudah dicabut (`git grep` 0 hasil), berkas uji `zz_val_*` dihapus dari HP, build bersih terpasang, 871 tes JVM lulus (0 gagal).

| # | Item | Hasil | Bukti |
|---|---|---|---|
| 1 | H.264 fMP4+sidx dua entri | NOT TESTED | tidak ada sampel di HP (hanya DLBunny HEVC berpola ini) |
| 2 | `media_rate` ≠ 1 | PASS (aman, tidak relevan) | Media3 1.4.1 menolak berkas (`Unsupported media rate`, `AtomParsers.parseEdts`) sebelum peta digeser; tes JVM: pelindung rate mengabaikan koreksi |
| 3 | Jumlah entri lain / pola tak didukung | PASS (tes JVM) | 0, 1, 3+ entri, entri pertama bukan kosong, delta di luar 1–500 ms → delta 0 |
| 4 | mfra + dua entri | NOT TESTED | 104 berkas mfra di HP tanpa elst; jalur mfra tidak dikoreksi |
| 5 | Konsistensi antar segmen/posisi | PASS (DLBunny) | seek maju n=11, skip 148→0 pada semua |
| 6 | Sinkron A/V setelah seek | CONDITIONAL | berkas beraudio tertanam (varian pendek): median 56 ms sama g0/g1 (maks 75/72); DLBunny asli tidak memuat trek audio di kepala berkasnya (proksi), sampel pendek |
| 7 | Maju/mundur/bilah/ketuk dua kali/berulang | PASS (DLBunny, varian) | maju 464→76 ms, mundur 86→81, bilah 77→92; pratinjau saat geser: NOT TESTED |
| 8 | HW dan SW | CONDITIONAL | HW diuji ulang; SW diuji pada sesi sebelumnya (1227→65 ms) sebelum pelindung rate (perubahan parse saja), tidak diulang |

Uji sintetis (DLBunny ditambal, hanya kepala moov; HW):
- delta benar (87 ms): skip 148→0.
- `dlebih` (delta 254 ms, kelebihan 167 ms): maju 402→71 ms, tetapi skip 5 di kedua arah (mundur 66→74 ms; 5 bingkai dekode ekstra). Terbatas, tanpa kerusakan.
- `dkecil` (delta 54 ms, kurang 33 ms): tanpa manfaat (skip 149, 404→405 ms), tanpa efek buruk.
- `audio2e` (beraudio, delta 54 ms): maju 220→78 ms, skip 59→1.
- Satu outlier sinkron (selisih −175952 ms) = berkas habis lalu memulai ulang saat uji, bukan galat sinkron.

Batas aman: koreksi hanya bila tepat dua entri (kosong lalu media_time ≥ 0), rate 1.0 keduanya, delta 1–500 ms. Selisih nyata kecil (±33 ms di bawah atau ~167 ms di atas) tidak merusak; manfaat penuh hanya bila delta ≈ nyata. Cadangan tanpa koreksi: jalur asli Media3 (delta 0).

Risiko tersisa: tidak ada bukti H.264 dan mfra+dua entri; sinkron A/V pada berkas panjang beraudio tertanam belum diukur; pratinjau dan lifecycle Music↔Video tidak diuji otomatis; SW tidak diulang setelah pelindung rate. Rekomendasi: tetap eksperimen sampai ada sampel H.264/mfra, atau jadikan permanen bersyarat hanya untuk pola terbukti. Menunggu persetujuan pemilik; tidak ada commit.

## 6. Audit akhir koreksi SeekMap (2026-11-19) — siap permanen bersyarat, belum di-commit
Keadaan: cabang `mx-player-adaptation`, HEAD `4ef74c1`, worktree = pekerjaan lama belum di-commit + perubahan audit di bawah (tidak ada reset/clean).

Hasil audit kode (`MfraIndex.editShiftUs`, `ShiftedSeekMap`, `MfraSeekingExtractor.shiftedForEditList`):
1. Pola: tepat dua entri; entri 1 `media_time = -1`, entri 2 `>= 0` — terverifikasi (v0 dan v1). 2. `media_rate` = 0x00010000 pada kedua entri — terverifikasi. 3. Rumus `media_time/mdhd_timescale − empty_duration/mvhd_timescale` (µs, pembagian Long setelah ×1_000_000) — benar. 4. Delta dipakai hanya bila 1..500.000 µs. 5. Pola lain, data invalid (`runCatching`), delta di luar batas, rate ≠ 1 → peta asli Media3 (delta 0). 6. Hanya waktu titik seek yang digeser; posisi byte, durasi, PTS sampel, audio, subtitle tidak disentuh. 7. Temuan dan perbaikan: (a) **overflow** pada `ticks × 1_000_000` untuk edit list v1 bernilai sangat besar bisa kebetulan menghasilkan delta valid → ditambah batas `MAX_EDIT_TICKS` (9e12); (b) **boundary awal berkas**: query < delta sebelumnya dijawab dengan waktu titik = delta (seek ke 0 bisa mendarat di +delta) → kini diteruskan ke peta asli (waktu 0 tetap 0); (c) parameter `enabled` (hook A/B sementara) dihapus dari `ShiftedSeekMap`. 8. Metadata `moov` dibaca sekali per pembukaan sumber (saat `seekMap()` dipanggil), bukan per seek; hasil digeser disimpan di objek peta.

Pola didukung: fMP4 + `sidx`, trek video pertama dengan edit list dua entri (kosong + media_time ≥ 0), rate 1,0, delta 1–500 ms. Fallback tanpa koreksi: semua pola lain, `moov` tak terbaca/di luar batas, galat apa pun. mfra: tidak dikoreksi. Berkas rate ≠ 1 ditolak Media3 1.4.1 sendiri.

Belum teruji (NOT TESTED): H.264 fMP4+sidx dua entri; mfra dua entri; sinkron A/V berkas panjang beraudio tertanam; pratinjau saat geser; Music↔Video/lifecycle/antrean pasca-audit; SW setelah pelindung rate. **Audit ini tidak mengulang uji di perangkat**; bukti perangkat = §5. Perubahan audit hanya diuji JVM + build.

Pengujian: 874 tes JVM lulus (0 gagal); `EditShift` 8, `ShiftedSeekMap` 7, `SeekPolicy` 11; `assembleDebug` berhasil. Build bersih bebas instrumen (`git grep` 0). Catatan: build terpasang di HP dibuat sebelum perubahan audit ini (perubahan hanya batas overflow, boundary awal, hapus hook).

File berubah pada audit: `ShiftedSeekMap.kt`, `MfraIndex.kt`, `ShiftedSeekMapTest.kt`, `MfraIndexTest.kt`, dokumen ini. Risiko tersisa: lihat NOT TESTED di atas; delta salah ±: kurang → tanpa manfaat, lebih → ≤5 frame dekode ekstra.
Rekomendasi: siap dipermanenkan **bersyarat** (pola terbukti saja, fallback otomatis). Menunggu persetujuan; tidak ada commit.
