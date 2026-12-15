# Validasi Perangkat — Your Library (2026-11-19)

Status: **belum di-commit, belum ada Full Source ZIP, F9 belum diimplementasi** (menunggu persetujuan).
Legenda: **[PERANGKAT]** = direproduksi di HP; **[KODE]** = hanya dari pembacaan kode; **[BELUM]** = tidak diperoleh.

## 1. Hasil perangkat
| Area | Hasil | Sumber |
|---|---|---|
| Scroll Media/Video, ribuan berkas | Build **release**: janky ≤ 1,35 %. Build **debug**: janky 44,55 % (p95 77 ms) karena biaya komposisi Compose di debug (baris video ≈ 3,6 ms), bukan regresi logika. Kesimpulan performa dipakai dari release. | [PERANGKAT] |
| Recompute/recomposition saat scroll | 0 recomposition list, 0 `buildEntries`, 0 emisi daftar video saat scroll | [PERANGKAT] (instrumentasi sementara, sudah dibuang) |
| Rename | Berkas di penyimpanan berganti nama, daftar ikut berubah, tanpa duplikat | [PERANGKAT] |
| Delete (Hapus ke Sampah) | Dialog konfirmasi dalam aplikasi muncul; berkas pindah ke `.trash-storage` (MediaStore), hilang dari jalur asal, baris hilang dari Media | [PERANGKAT] |
| Regresi Music Player | MEDIA_PLAY → state 3 (playing), NEXT → 3, PAUSE → 2 (paused); tanpa FATAL/ExoPlaybackException | [PERANGKAT] |
| Regresi Video Player | Video terbuka, dekoder `c2.*` dibuat, tanpa exception, Back kembali ke Library | [PERANGKAT] |
| Rotasi | Library terkunci portrait → lanskap tidak bisa dicapai dari Library | [PERANGKAT] |
| Kembali ke Library setelah app ditutup (restore tab/folder), CPU/RAM/baterai saat lagu diputar, kecepatan menu ⋮/Filter/Sort/Tampilan | **Angka tidak tercatat di sesi ini** — jangan dianggap lolos; ulangi bila ingin dicantumkan | [BELUM] |
| Latensi tap→tampil | Tidak terukur lewat uiautomator | [BELUM] |
| Hitungan recompute saat lagu berganti (sort NAME vs LAST_PLAYED) | Belum diinstrumentasi ulang | [BELUM] |

Pembersihan: file uji `zzlib_*` sudah tidak ada di penyimpanan; `git grep` penanda instrumentasi (DIAGNOSTIK SEMENTARA, AB-UJI, LibPerf, LibTime, LibSampler, localify_diag) kosong; APK release diganti **debug bersih** (`installDebug` sukses, app terbuka tanpa FATAL); rotasi sistem dikembalikan.

### 1b. Ulang bagian [BELUM] (build **debug**, bukan release — angka CPU/jank lebih buruk dari release)
| Area | Hasil | Sumber |
|---|---|---|
| Restore tab terakhir | Tab Folders dipilih → force-stop → buka ulang → Library membuka Folders | [PERANGKAT] |
| Restore folder terakhir | Masuk ke satu folder → force-stop → buka ulang → judul sama dengan di dalam folder; Back sekali → kembali ke akar | [PERANGKAT] |
| Menu Filter / Tampilan / Urutkan / ⋮ Opsi lagu | Semua terbuka. Selama pembukaan: 3–7 frame janky (6,3–12,1 %), p95 36–77 ms, p99 maks 200 ms (Filter). Waktu tap→tampil **tidak dapat dipisahkan** dari overhead uiautomator (~2,2–2,4 dtk terukur total) | [PERANGKAT] terbatas |
| CPU proses app | Lagu diputar, layar Library diam, 30 dtk: **13,0 %** dari 1 inti; dijeda layar nyala: 0,2 %; main layar mati: 11,5 % | [PERANGKAT] debug |
| RAM (PSS) | 266 MB di awal → 230 MB di akhir (30 dtk, tidak naik) | [PERANGKAT] |
| Baterai | 83 % → 83 % dalam 30 dtk; **terlalu singkat untuk menyimpulkan drain** | [BELUM] |
| Baris audio basi `zzlib_test_a` | Setelah app dibuka ulang + install debug, **tidak lagi tampil** di Songs maupun Media (0 baris, tanpa label). Temuan 2.1 berlaku hanya pada jendela sebelum rescan berikutnya | [PERANGKAT] |
| Layar Sampah untuk berkas uji | Tidak diuji (berkas dihapus manual) | [BELUM] |

Catatan: CPU 11–13 % saat memutar lagu adalah milik pemutaran (juga saat layar mati, jadi bukan dari Library UI), tapi tanpa baseline sebelum perubahan Library dan di build debug, jadi **belum bisa dinilai sebagai regresi atau tidak**.

## 2. Temuan baru
1. **(Terlihat sementara; hilang setelah rescan berikutnya, lihat 1b)** **Baris lagu basi tidak bertanda di tab Media.** Berkas audio yang dihapus di luar aplikasi (`zzlib_test_a`) tetap tampil di tab Media tanpa label "tidak tersedia" (hanya video yang disaring `!isMissing`, LibraryScreen.kt:163). Tab Songs memakai proyeksi `isMissing` di `SONG_BASE`; perilakunya untuk baris itu **tidak sempat diverifikasi di perangkat**. Baris uji ini masih ada di DB perangkat (bisa dibersihkan lewat rescan/Hapus data).
2. **Catatan Sampah aplikasi** untuk berkas uji: file di `.trash-storage` saya hapus manual lewat adb, jadi catatan di layar Sampah mungkin menjadi yatim. Perilaku layar Sampah pada kasus ini **tidak diuji**.
3. **Jank di debug** bukan cacat produk; jangan ukur performa dari debug.
4. Kemungkinan laten: `VideoThumbnailStore` → `updateThumbnailPath` memicu re-emisi penuh `observeVideos` yang dipetakan di Main (tidak teramati saat scroll). [KODE]

## 3. Audit F9 (hanya baca; tidak ada perubahan kode)
**Alur sekarang** (`feature/files/FileActions.kt`):
- Delete: `onTrashed` → simpan `TrashRecords` → `markMissing(ids)` (instan) → `scanner.rescanAll()`.
- Restore/hapus permanen dari Sampah: `onTrashChanged` → hapus catatan → `rescanAll()`.
- Rename: `commitRename` (satu transaksi: `applyRename` di tempat — id tetap — + `rekey*` subtitle, pref subtitle, bookmark, tautan video-lagu, subtitle kedua) → `rescanAll()`.
- `rescanAll()` = pindai SEMUA folder SAF + `scanDevice()` (MediaStore), juga dipanggil dari `FolderRulesViewModel` dan Settings.

**Yang sudah beres tanpa rescan:** `markMissing` dan `applyRename` sudah memperbarui UI seketika; rescan hanya rekonsiliasi. Data pengguna (riwayat, favorit, playlist, antrean) menempel ke id yang tetap.

**Risiko / temuan [KODE]:**
- `ScanCoordinator.launchScan` **diam-diam membuang** permintaan bila pemindaian sedang aktif (`if (job?.isActive == true) return`). Rename/Delete saat scan berjalan → rekonsiliasi tidak terjadi (bergantung pada `markMissing`/`applyRename` saja; sumber basi bisa bertahan sampai scan berikutnya). Risiko ini ada **sekarang**, terlepas dari F9.
- Rescan penuh pada ribuan berkas mahal (baterai/IO) hanya untuk satu berkas.
- Baris dari SAF vs MediaStore: URI dokumen SAF berubah saat rename (`newSafUri`), URI `content://media` tetap; kunci kanonik (volume+path) berubah → semua tabel berkunci-kanonik harus ikut `rekey` (sudah, tapi daftar tabel harus dijaga bila ada tabel baru).
- Folder SAF read-only: rename/trash memakai baris MediaStore berkas itu (`findMediaStoreId`); bila tidak ditemukan → `UNSUPPORTED`/tanpa catatan Sampah.

**Strategi invalidasi aman bila F9 disetujui (usulan):**
1. Ganti rescan penuh dengan sinkron **satu berkas**: ambil ulang baris MediaStore berdasarkan id/path baru lalu `upsert` lewat sink yang sama (`AudioLibrarySink`/`VideoLibrarySink`, jalur planner yang sama) agar aturan merge tetap satu.
2. Tetap pertahankan `markMissing`/`applyRename` instan; hanya buang pemicu `rescanAll()`.
3. **Fallback:** bila sinkron satu berkas gagal/tidak menemukan baris, jadwalkan rescan penuh (dengan antrean "dirty" agar permintaan tidak hilang saat scan aktif — perbaiki perilaku `launchScan` sekaligus).
4. Setelah update: invalidasi hanya cache turunan yang berkunci path (thumbnail video, metadata/sampul), bukan semuanya.
5. Uji: JVM untuk planner + uji perangkat Rename/Delete/Restore pada SAF dan MediaStore.

## 3b. F9 — DIIMPLEMENTASI (disetujui pengguna)
Perubahan (3 file): `data/scanner/ScanCoordinator.kt`, `feature/files/FileActions.kt`, `feature/files/TrashScreen.kt`.
- **Delete (`onTrashed`)**: tanpa `rescanAll()`; baris sudah `markMissing` per id. Rescan penuh hanya bila ada item yang tak bisa dibuang lewat Sampah (`unsupportedCount > 0`).
- **Rename (`commitRename`)**: tanpa `rescanAll()`; baris diubah di tempat. Fallback rescan penuh bila URI di DB setelah transaksi tidak sama dengan URI baru.
- **Sampah**: hapus permanen tanpa rescan (baris sudah hilang); **Pulihkan tetap rescan penuh** (baris perlu dihidupkan lagi). `onTrashChanged(file, deleted)`.
- **`ScanCoordinator`**: `rescanAll()` yang tiba saat scan aktif kini dicatat (`pendingRescan`) dan dijalankan sekali setelah scan aktif selesai — sebelumnya dibuang diam-diam.
- Bukan "sinkron satu berkas" lewat sink: terbukti tak perlu, karena DB sudah konsisten setelah `markMissing`/`applyRename` (URI SAF yang berubah ikut diperbarui sehingga scan berikutnya tak melihat perbedaan). Rescan penuh dipertahankan hanya sebagai fallback/Pulihkan.

Verifikasi:
- JVM `:app:testDebugUnitTest` lulus; `installDebug` sukses. [build/JVM]
- Perangkat (debug): berkas uji video 14 kB. **Rename** → penyimpanan `zzlib_f9b.mp4`, UI 1 baris tanpa duplikat. **Delete** → hilang dari jalur asal, ada di `.trash-storage`, baris hilang dari Media. **Hapus permanen** dari layar Sampah → berkas dan catatan hilang, tanpa crash (0 FATAL), tak ada sisa `zzlib*` di penyimpanan. [PERANGKAT]
- **Pulihkan diuji di perangkat (debug, setelah F9):** berkas uji `zzlib_pl.mp4` dibuang lewat ⋮ → baris hilang dari Media, berkas di `.trash-storage`; layar Sampah → Pulihkan → berkas kembali ke jalur asal, baris muncul lagi di Media (1 baris, tanpa duplikat), 0 FATAL. Berkas uji lalu saya hapus lewat adb (baris DB-nya hilang saat rescan berikutnya). [PERANGKAT]
- **Tidak diverifikasi di perangkat:** skenario Rename/Delete saat scan sedang berjalan (jalur `pendingRescan`, hanya dari kode); bahwa rescan memang tidak berjalan (log tidak menunjukkan, bukti dari kode).
- Catatan Sampah yatim `zzlib_test_v2` (berkas dihapus manual lewat adb sebelumnya) **tampil di layar Sampah**; penghapusannya tidak saya lakukan (ditolak izin) — bisa dihapus manual lewat tombol Hapus di Sampah. Ini konfirmasi temuan 2.2.

## 4. Rekomendasi
- Setujui/tolak F9 (usulan di atas); perbaikan `launchScan` yang membuang permintaan layak dikerjakan walau F9 ditolak.
- Putuskan apakah baris audio hilang di tab Media perlu label "tidak tersedia" atau disaring.
- Bila ingin angka CPU/RAM/baterai & restore dicantumkan resmi, jalankan ulang bagian [BELUM] (saya bisa lakukan di HP).
