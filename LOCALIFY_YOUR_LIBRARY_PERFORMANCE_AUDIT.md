# LOCALIFY — Audit Akhir dan Optimasi Performa Your Library

Dibuat 2026-11-19, sesudah implementasi tab Media, folder, urutan tab, Filter/Urutkan, menu ⋮, dan lokasi terakhir. Belum di-commit (cabang `mx-player-adaptation`, HEAD `1e2f3d2` + perubahan Your Library).

**Batas bukti:** semua angka di bawah diukur pada **JVM di PC** (`LibraryPerfBenchmarkTest`, 20.000 baris, median 5 kali setelah pemanasan). Itu mengukur biaya komputasi murni, BUKAN waktu di HP (HP biasanya beberapa kali lebih lambat) dan BUKAN kelancaran scroll/animasi. Pengukuran di perangkat belum dilakukan (lihat bagian 8).

## 1–3. Temuan, penyebab, prioritas
| # | Temuan | Penyebab (bukti kode/ukur) | Prioritas | Status |
|---|---|---|---|---|
| F1 | Semua tab (Songs, Favorites, Media + 4 koleksi) dihitung ulang tiap kunci apa pun berubah (ketikan pencarian, filter tab lain, urutan tab lain) | `LibraryScreen` menghitung `songEntries`/`favoriteEntries`/`mediaEntries` dan empat daftar koleksi di tingkat atas dengan `remember` berkunci seluruh peta `filters`/`sorts`. Ukur: filter+urut 20k baris = 4,4 ms (satu tab) vs 12,9 ms (tiga tab) | P1 | **Diperbaiki** |
| F2 | Daftar disusun ulang setiap kali sebuah lagu mulai diputar | `viewModel.playStats` (Flow Room `GROUP BY` atas `play_history`) selalu dilanggan; tiap baris riwayat baru memancarkan peta baru yang menjadi kunci penyusunan ulang tiga daftar | P1 | **Diperbaiki** (alasan logis; biaya Room per emisi tidak diukur) |
| F3 | Penelusuran folder Media: agregat per folder O(F×N) dan, lebih buruk, `insideOf` O(N) dipanggil untuk tiap baris folder tiap penyusunan ulang (status rekomendasi di menu) | `folderRows`/`allowedOf`/`keysOf` memindai seluruh `located` per folder. Ukur 300 folder × 20k berkas: 32,5 ms (lama) vs 9,6 ms (satu lintasan); biaya lama tumbuh dengan jumlah folder | P2 | **Diperbaiki** (`FolderStats`) |
| F4 | Normalisasi lokasi (`VideoTree.locationOf`) untuk semua berkas dilakukan juga di mode "Semua" yang tidak memakainya | `located` dihitung tanpa syarat. Ukur 20k berkas: 16 ms per penyusunan | P2 | **Diperbaiki** (hanya mode Folder) |
| F5 | Antrean pemutaran (`MixedRef`, daftar lagu) dibuat untuk seluruh daftar tiap daftar berubah, padahal hanya dipakai saat sebuah baris diketuk | `MediaEntryList` memakai `remember` untuk `mixedRefs`/`trackList` | P2 | **Diperbaiki** (disusun saat diketuk) |
| F6 | Tab Video: menu ⋮ folder memfilter seluruh video untuk tiap ubin/baris folder tiap disusun | `menuFor` memanggil `available.filter{…}` saat komposisi | P2 | **Diperbaiki** (dicari saat aksi dipilih) |
| F7 | Peta kunci (`"s:"+id`, `"v:"+id`) untuk ribuan item dibuat walau tab yang tampil tidak memakainya | tingkat atas tanpa `lazy` | P3 | **Diperbaiki** (`lazy`, sekali saat dipakai) |
| F8 | `musicVideos` (`inMusicFolders`) dihitung dua kali dengan cara berbeda | duplikasi | P3 | **Diperbaiki** |
| F9 | Ganti nama/Hapus ke Sampah memicu `scanner.rescanAll()` (pindai ulang penuh) | `FileActionsViewModel.onTrashed/onTrashChanged/commitRename` (kode LAMA, bukan bagian Your Library) | P2 | **Belum** (di luar lingkup; rekomendasi di bawah) |
| F10 | `LibraryPrefs.init` membaca SharedPreferences di main thread pada komposisi pertama | `LibraryScreen` | P3 | Dibiarkan (satu berkas kecil, sekali per proses) |
| F11 | Thumbnail video didekode per ubin saat komposisi (`VideoThumbnail`) | kode LAMA yang sama dipakai tab Video; cache berkas thumbnail sudah ada di repositori | P3 | Dibiarkan (kode bersama) |
| F12 | Selama transisi tab (160 ms) dua tab tersusun bersamaan | `AnimatedContent` | P3 | Dibiarkan (hanya item terlihat yang tersusun; data tidak dihitung ganda) |

## Pemeriksaan tanpa temuan (bukti)
- **Tidak ada pindai ulang saat berpindah tab/folder:** `grep -n "scanner\|rescan" app/src/main/java/com/localify/app/feature/library/*.kt` tidak menghasilkan apa pun; semua data berasal dari Flow Room (`observeTracks`, `observeVideos`, …). Penelusuran folder hanya menghitung dari daftar yang sudah ada di memori.
- **Tidak ada query berulang per baris:** menu ⋮, Detail, dan Bagikan memakai data yang sudah ada pada objek `Track`/`VideoItem`; Detail lagu tidak mengakses database.
- **Daftar lazy:** semua daftar memakai `LazyColumn`/`LazyVerticalGrid` dengan `key` stabil (`"s:id"`, `"v:id"`, `"f:volume|jalur"`), jadi hanya item terlihat yang tersusun.
- **Main thread:** pengurutan/filter berjalan di komposisi (murah, 4–17 ms per 20k baris di JVM); tidak ada I/O baru. `MediaShare`/`videoUri` dijalankan di korutin. Pembacaan `moov` dll. tidak disentuh.
- **Kebocoran/ketahanan:** `LibraryBackBridge.mediaUp` dibersihkan di `onDispose`; `ScrollMemory` hanya peta kecil (kunci teks → dua Int); `LaunchedEffect` berkunci lokasi; `LibraryPrefs.setLocation` tidak menulis bila nilai sama (mencegah loop tulis).
- **Konsistensi persistensi:** urutan tab dibersihkan saat dibaca (`parseOrder`: id tak dikenal/duplikat dibuang, tab baru disisipkan), urutan per tab divalidasi per tab (`SortSpec.parse`), lokasi tidak valid jatuh ke akar/induk; filter sengaja tidak disimpan.

## 4–5. Rekomendasi
1. (F9, P2) Ganti `rescanAll()` setelah Ganti nama/Hapus dengan pembaruan inkremental satu berkas (pemindai sudah menyimpan `canonicalKey`). Perlu persetujuan: menyentuh sistem berkas yang sudah stabil.
2. (F11) Bila scroll kisi video berat di HP, simpan `ImageBitmap` thumbnail kecil di `LruCache` per id; ukur dulu.
3. Pengukuran di HP: waktu penyusunan daftar (Trace) dan `dumpsys gfxinfo` saat scroll tab Media berisi >2.000 berkas.

## 6. Optimasi diterapkan dan file yang diubah
- `feature/library/LibraryScreen.kt`: data dihitung di dalam cabang tab yang tampil dengan kunci sempit (F1), statistik putar dilanggan hanya bila urutan aktif memakainya (F2), `lazy` peta kunci (F7), `buildEntries` (satu fungsi biasa), `FolderStats` + `located` hanya di mode Folder (F3, F4), dedup `musicVideos` (F8), `ReportCount`.
- `feature/library/MediaViews.kt`: antrean disusun saat diketuk (F5).
- `feature/video/VideoBrowser.kt`: `idsUnder` malas (F6).
- `domain/library/LibraryQuery.kt`: `FolderStats` (agregat satu lintasan).
- Tes baru: `FolderStatsTest` (3), `LibraryPerfBenchmarkTest` (3). Perilaku tampilan tidak diubah; tidak ada migrasi, permission, atau dependensi baru.

## 7. Hasil
- Build debug berhasil dan terpasang; tes JVM seluruh proyek **927 lulus, 0 gagal** (termasuk kesamaan hasil `FolderStats` dengan pindai per folder).
- Benchmark JVM (median, 20.000 baris): urut Nama 11,7 ms; urut Durasi 9,2 ms; urut Paling sering diputar 12,6 ms; filter durasi+format 6,4 ms; satu tab filter+urut 4,4 ms vs tiga tab 12,9 ms (±2,9×); agregat folder lama 32,5 ms vs baru 9,6 ms (300 folder); normalisasi lokasi 16,3 ms. Angka lain dalam berkas XML hasil tes. Peningkatan di HP tidak diklaim: hanya selisih relatif komputasi yang terukur di JVM.

## 8. Pengujian perangkat yang masih pending
- Kelancaran scroll (list/grid, 5 kepadatan) dengan ribuan berkas; jank saat membuka folder besar.
- Jumlah penyusunan ulang daftar saat memutar lagu (sebelum/sesudah F2) dan penggunaan CPU/baterai.
- Responsivitas menu ⋮, panel Filter, dan dialog Tampilan; transisi tab dan folder; restore lokasi terakhir sesudah aplikasi ditutup.
- Rename/Hapus pada Media: konsistensi daftar (rescan penuh, F9).
- Rotasi layar dan perubahan ukuran; mode immersive; regresi Music/Video Player.
