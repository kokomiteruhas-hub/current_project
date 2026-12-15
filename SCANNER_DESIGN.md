# SCANNER_DESIGN — Universal Media Scanner & Folder Rules (desain, BELUM diimplementasi)

- **Status:** audit + desain. Tidak ada perubahan source. Baseline tetap Full Source v0.8.1 (Phase 7).
- **Tanggal audit:** 2026-11-14. Sumber audit: source v0.8.1 (`data/scanner/*`, `LocalScanRepository`, entity/DAO Room v1, manifest) + MASTER_SPEC/HANDOVER.
- **Status keputusan:** D1-D6 DISETUJUI pengguna (2026-11-14), tercatat di bagian 10. Implementasi BELUM dimulai; dijadwalkan sebagai **Phase 9.0** (setelah Phase 8, sebelum Video Library). Ketentuan tambahan: ID lagu lama dan kompatibilitas playlist dipertahankan; data media yang dikecualikan tidak dihapus; Folder Rules mendukung audio/video/semua dan berlaku untuk MediaStore dan SAF.

---

## 1. Audit kemampuan scanner saat ini

| Aspek | Kondisi aktual (v0.8.1) |
|---|---|
| Sumber | **Hanya SAF** (`OpenDocumentTree`). Tidak ada MediaStore, tidak ada izin `READ_MEDIA_*`/`READ_EXTERNAL_STORAGE`. |
| Jenis media | **Audio saja** (`isSupportedAudio`: mp3, flac, wav, m4a, aac, ogg, opus + MIME `audio/*` selain playlist). Video belum ada. |
| Penelusuran | `AudioFileWalker`: rekursif lewat `DocumentsContract`, satu query per folder; juga mengumpulkan `.lrc`. |
| Metadata | `MediaMetadataRetriever` per file (judul, artis, album, album artist, durasi, track, tahun, genre, artwork). Gagal baca -> tetap dicatat memakai nama file (`readable=false`). |
| Incremental | Ya: file dilewati bila `sizeBytes` + `lastModified` sama dan tidak `isMissing`. |
| File hilang | Ya: URI tidak terlihat lagi -> `isMissing=1` (baris, playlist, favorit utuh). Bila walk gagal (izin dicabut) tidak ada yang ditandai hilang. |
| Duplikat | Heuristik hanya untuk baris baru: `title + durationMs + sizeBytes` (`countDuplicates`). |
| Identitas lagu | `songs.id = sha1(uri)`, `uri` UNIQUE. Playlist/favorit/riwayat/antrean merujuk `songs.id`. |
| Folder | Tabel `folders` = akar SAF pilihan pengguna (`treeUri` UNIQUE). `songs.folderId` -> `folders.id` (SET_NULL). |
| Pembaruan otomatis | Tidak ada. Hanya "Pindai ulang" manual dan pemindaian saat folder ditambah. |
| Pengecualian | **Tidak ada** (belum ada blacklist folder/file). |
| Progres/ringkasan | Ada (`ScanState`, `ScanResult`); satu scan pada satu waktu (`ScanCoordinator`). |
| Lirik `.lrc` | Dicocokkan dari hasil walk SAF (folder + nama dasar sama). |
| Skema | Room v1, `exportSchema=true`, belum ada migration. |

**Kekuatan yang dipertahankan:** `ScanCoordinator`/`ScanState`, `MetadataExtractor`, `ArtworkStore`, aturan "jangan REPLACE", kebijakan `isMissing` (tidak menghapus data pengguna), pencocokan LRC, DAO/repository yang ada.

## 2. Gap terhadap kebutuhan

| # | Kebutuhan | Gap |
|---|---|---|
| G1 | Deteksi otomatis semua media di shared storage tanpa pilih folder | Tidak ada MediaStore. |
| G2 | Audio + video satu fondasi | Walker/Repository khusus audio; tidak ada model `MediaKind`. |
| G3 | Hindari duplikat MediaStore vs SAF | Identitas = URI; file yang sama dari dua sumber punya URI berbeda -> dua baris. **Risiko terbesar.** |
| G4 | Deteksi baru/ubah/hapus/pindah dengan refresh otomatis | Hanya manual. Tidak ada `ContentObserver`/pemicu. |
| G5 | Folder Rules (audio/video/semua, subfolder otomatis) | Tidak ada tabel/matcher/UI. |
| G6 | Izin per versi Android | Tidak ada izin media runtime; manifest hanya notifikasi + Bluetooth. |
| G7 | Statistik penyimpanan (jumlah file, total ukuran, lokasi) | Hanya jumlah lagu per folder SAF. |
| G8 | Tampilan "Folders" untuk media MediaStore | `songs.folderId` hanya terisi untuk akar SAF; lagu dari MediaStore tidak punya folder. |
| G9 | Lirik `.lrc` untuk lagu hasil MediaStore | Android 11+ memblokir pembacaan file non-media milik aplikasi lain lewat MediaStore; `.lrc` hanya terbaca lewat SAF. **Pengguna menolak kehilangan kemampuan ini (D5): solusi di bagian 4.4.** |
| G10 | Skema v3 (scanner) + tes migrasi | `app/schemas/1.json` **TIDAK ada di repo/ZIP** (HANDOVER sudah memintanya di-commit) **[temuan historis; 2026-11-15: berkas ada di salinan kerja dan dikonfirmasi sebagai schema v1, belum di-commit — `DECISIONS.md` §2F-5]**. Tanpa file ini tes migrasi v1->v2 (Phase 8) tidak bisa dibuat, dan rantai v2->v3 (scanner) mengikutinya. |
| G11 | Cek codec sebenarnya (bukan hanya ekstensi) | Audio: baru ketahuan saat putar/ekstraksi. Video: belum ada (Phase 9). |

## 3. Arsitektur yang direkomendasikan

Prinsip: **satu mesin pemindai bersama + sumber yang dapat dipasang + penerima (sink) per jenis media.** Library Musik dan Video terpisah di tabel, DAO, repository, dan UI; yang dibagi hanya penemuan, aturan, dan deteksi perubahan.

```
domain/scanner/            (Kotlin murni, bisa diuji JVM)
  MediaKind {AUDIO, VIDEO}
  DiscoveredMedia(kind, source, volume, relativePath, displayName, mime, sizeBytes, modifiedMs,
                  durationMs?, uri, mediaStoreId?)
  CanonicalKey, FolderRule, FolderRuleMatcher, RuleScope
data/scanner/source/
  MediaSource { suspend fun enumerate(kinds, rules): List<DiscoveredMedia> }
  MediaStoreSource           (BARU; query _ID/nama/ukuran/modifikasi/mime/durasi/RELATIVE_PATH/VOLUME_NAME)
  SafTreeSource              (refactor AudioFileWalker; emit AUDIO+VIDEO+LRC; memangkas folder yang dikecualikan)
data/scanner/
  MediaScanEngine            (BARU: kumpulkan sumber -> terapkan aturan -> gabung/dedup -> diff vs DB -> serahkan ke sink)
  MediaSink                  (interface)
  AudioLibrarySink           (logika LocalScanRepository yang ada dipindah apa adanya: metadata, artis/album, artwork, lirik)
  VideoLibrarySink           (Phase 9)
  ScanCoordinator, ScanState (dipertahankan; ScanResult ditambah field video)
```

Aturan integrasi:
- `ScanRepository`/`ScanCoordinator` tetap menjadi pintu masuk UI; Settings dan ViewModel yang ada tidak perlu ditulis ulang.
- Perilaku scan SAF saat ini harus identik setelah refactor (regresi diuji dengan tes yang sudah ada + B1-B3).
- **Metadata tetap dari `MediaMetadataRetriever`** untuk item baru/berubah (sama seperti SAF sekarang), sedangkan MediaStore dipakai sebagai *enumerator* cepat (path, ukuran, modifikasi, mime, durasi). Alasan: nilai tag MediaStore bergantung vendor/indeks (`<unknown>`, genre/album-artist hanya API 30+), sehingga metadata dari dua sumber bisa berbeda untuk file yang sama.
- Video (Phase 9): metadata dasar dari MediaStore (lebar/tinggi/durasi/ukuran); codec/audio track diperiksa malas (`MediaExtractor`) saat dibutuhkan; thumbnail via `loadThumbnail` (API 29+) / fallback.

## 4. Strategi identitas, dedup, dan deteksi perubahan

### 4.1 Canonical key
`canonicalKey = volume(lowercase) + "|" + relativePath(lowercase, "/" terminasi) + displayName(lowercase)`.
- MediaStore: `VOLUME_NAME` + `RELATIVE_PATH` + `DISPLAY_NAME` (API 29+); API 26-28 diturunkan dari kolom `DATA` (dengan membuang prefiks `/storage/emulated/0/` atau `/storage/<uuid>/`).
- SAF (provider `com.android.externalstorage.documents`): document ID berbentuk `<volume>:<path>`, `primary` dipetakan ke `external_primary`/primary, UUID kartu SD diturunkan ke huruf kecil. Provider lain (cloud, USB OTG, Downloads provider) **tidak punya canonical key** (`null`) -> hanya dicocokkan lewat `uri`; ini keterbatasan yang didokumentasikan.
- Android shared storage tidak peka huruf besar-kecil, jadi perbandingan memakai huruf kecil.

### 4.2 Aturan gabung
1. Item dengan `canonicalKey` sama dari MediaStore dan SAF = **satu item logis** (flag `sourceFlags` bit SAF dan/atau MEDIASTORE).
2. Baris lama (SAF) **tidak diubah id maupun `uri`-nya** -> playlist/favorit/riwayat/antrean aman. Baris yang ditemukan MediaStore hanya mendapat `mediaStoreId`, `canonicalKey`, flag.
3. Baris baru yang hanya dari MediaStore: `uri` = URI MediaStore, `id = sha1("ck:" + canonicalKey)`.
4. Urutan pencocokan: canonicalKey -> uri -> heuristik `countDuplicates` (judul+durasi+ukuran; hanya untuk baris baru; salinan file di folder berbeda tetap dianggap duplikat seperti sekarang).
5. **Hilang** = tidak terlihat di *semua* sumber yang memang berhasil dipindai pada run ini. Sumber yang tidak bisa dibaca (izin dicabut, kartu SD tidak terpasang, tree permission hilang) **tidak** menandai apa pun hilang; `isMissing` hanya menjadi 1 bila `sourceFlags` menjadi 0.
6. File dipindah = perilaku sekarang (baris lama `isMissing`, baris baru dibuat). Relink otomatis (judul+durasi+ukuran) adalah peningkatan opsional di masa depan, bukan bagian fondasi ini.

### 4.3 Deteksi perubahan
- Sidik jari item: `size + lastModified` (sama dengan sekarang). Hanya item baru/berubah yang diekstrak metadatanya.
- MediaStore: baca `_ID` seluruh volume (murah) untuk deteksi hapus. API 30+: `MediaStore.getVersion` + `getGeneration` per volume disimpan di `app_settings` (tanpa tabel baru) untuk melewati scan bila tidak ada perubahan; **hash aturan folder** ikut disimpan agar perubahan aturan membatalkan pintasan ini. Versi MediaStore berubah -> scan penuh.
- Refresh otomatis tanpa dependensi baru: `ContentObserver` pada `MediaStore.Audio/Video` saat proses hidup (debounce >= 5 dtk, hanya mengantri scan, tidak scan paralel) + scan saat aplikasi dibuka bila generasi berubah + rescan manual. Opsional lanjutan: `JobScheduler` dengan `addTriggerContentUri` (API 24+, platform, tanpa WorkManager) dengan kendala baterai/idle. INTERNET tetap tidak ada.
- Scan tetap satu pada satu waktu; progres ke `ScanState` seperti sekarang.

### 4.4 Mempertahankan pencocokan `.lrc` otomatis (D5)
Prinsip: **tidak ada kemampuan yang berkurang dibanding v0.8.1** dan **tanpa `MANAGE_EXTERNAL_STORAGE`/izin berlebihan**. Saat ini semua lagu berasal dari folder SAF, jadi semua lagu itu sudah bisa dicocokkan dengan `.lrc`; kemampuan ini hanya berisiko bila folder MediaStore-only tidak punya akses SAF. Alternatif yang dievaluasi:

| Opsi | Cara kerja | Izin | Kelayakan | Rekomendasi |
|---|---|---|---|---|
| **A. Pertahankan SAF untuk lirik** | Folder yang ditambahkan lewat SAF tetap ditelusuri (walker yang sama) untuk `.lrc`, walau medianya sudah dikenal MediaStore. Pencocokan `.lrc` dipindah dari kunci `parentId` ke **kunci kanonik folder + nama dasar** (`volume|relativePath|basename`) sehingga berlaku juga pada baris hasil gabungan MediaStore+SAF; fallback `parentId` untuk provider tanpa kunci kanonik. | SAF (sudah ada) | Pasti bisa; perilaku sekarang identik | **WAJIB (baseline)** |
| **B. Pintasan "Beri akses lirik" per folder** | Settings/panel lirik menampilkan folder-folder perpustakaan yang belum punya akses SAF (turunan `relativePath`) dan memandu pengguna memberi akses lewat `OpenDocumentTree` (dengan `EXTRA_INITIAL_URI`). Karena dedup memakai kunci kanonik, menambah akar SAF untuk folder yang sama **tidak membuat duplikat**. | SAF per folder (pilihan pengguna) | Pasti bisa; Android 11+ menolak akar penyimpanan, `Download`, dan `Android/data` sehingga folder tersebut tidak bisa diberi akses (didokumentasikan) | **Disarankan** |
| **C. Impor `.lrc` massal** | `ACTION_OPEN_DOCUMENT` multi-pilih beberapa `.lrc`, dicocokkan otomatis ke lagu lewat nama dasar (+ judul/artis sebagai cadangan), dengan pratinjau kecocokan sebelum disimpan. Melengkapi impor manual per-lagu yang sudah ada. | Pemilih file (tanpa izin tambahan) | Pasti bisa | **Disarankan** |
| **D. Lirik tersemat pada file audio** (USLT/SYLT ID3, tag Vorbis `LYRICS`) | Dibaca langsung dari URI lagu (MediaStore atau SAF) tanpa izin tambahan. `MediaMetadataRetriever` tidak menyediakannya, jadi perlu pembaca tag minimal (atau dependensi) | Tidak ada | Layak; menambah kode/dependensi; hanya untuk file yang memang bertag lirik | Opsional (evaluasi saat desain Phase 8/9.0) |
| E. Query `MediaStore.Files` untuk `.lrc` | Mencoba membaca `.lrc` yang terindeks | READ_MEDIA/READ_EXTERNAL | **Tidak dapat diandalkan**: Android 10+ menyembunyikan file non-media milik aplikasi lain; sebagian versi mengindeks `.lrc` sebagai subtitle tetapi tidak dijamin | Hanya prototipe uji perangkat; jangan jadi dasar |
| F. Android 8-9 (API 26-28) baca file langsung via path `DATA` | `READ_EXTERNAL_STORAGE` memberi akses file penuh | sudah dimiliki | Berjalan, tetapi jalur kode terpisah | Tidak perlu (A-C sudah mencakup) |
| G. `MANAGE_EXTERNAL_STORAGE` | Akses semua file | berlebihan | **Ditolak** (ketentuan pengguna) | Tidak dipakai |

Keputusan desain: **A (wajib) + B + C**; D dipertimbangkan nanti; E hanya prototipe; F/G tidak dipakai. Hasilnya: lagu dari folder SAF tetap mendapat lirik otomatis seperti sekarang; lagu MediaStore-only mendapat lirik lewat B/C/impor manual, dan Phase 8 (AI Lyrics) menjadi cadangan untuk lagu tanpa `.lrc`.
Aturan lama dipertahankan: lirik dari sumber lain (impor manual/AI/edit pengguna) tidak ditimpa oleh `.lrc` hasil scan.

## 5. Folder Rules (blacklist path)

### 5.1 Model data (tabel baru `folder_rules`)
| Kolom | Arti |
|---|---|
| `id` | PK |
| `volume` | `null` = semua volume; `primary`/UUID huruf kecil = volume tertentu |
| `path` | relatif, huruf kecil, tanpa `..`, selalu diakhiri `/` (contoh `download/`, `music/recordings/`) |
| `scope` | bitmask: `AUDIO=1`, `VIDEO=2`, `ALL=3` |
| `label` | teks tampilan (nama asli sebelum dinormalisasi) |
| `presetKey` | `null` = aturan buatan pengguna; terisi = berasal dari preset (hanya untuk menampilkan status preset) |
| `createdAt` | waktu |
Indeks UNIQUE `(volume, path, scope)`. Hanya **blacklist** (tidak ada whitelist), sehingga tidak ada konflik prioritas: bila ada satu aturan yang cocok untuk jenis media itu, item dikecualikan.

### 5.2 Pencocokan
- Normalisasi path file: huruf kecil, pisahkan `/`, buang segmen kosong/`.`, tolak `..`, akhiri `/`.
- Aturan `P` berlaku untuk file `F` bila `F.volume cocok` dan `F.relativePath` **diawali `P` pada batas segmen** (karena keduanya berakhir `/`: `music/rec/` cocok `music/rec/sub/`, tidak cocok `music/records/`). Subfolder otomatis tercakup.
- `scope` dibandingkan dengan `MediaKind` item; aturan audio-saja tidak menyentuh video di folder yang sama.
- Aturan untuk akar volume (`path=""`) ditolak kecuali konfirmasi eksplisit (mencegah mengecualikan semuanya tanpa sengaja).
- Contoh pengguna: `/Download/` ALL; `/Music/Recordings/` AUDIO; `/Movies/Private/` VIDEO -> ketiganya hanya data (tanpa kode khusus).
- **Satu matcher untuk semua sumber:** MediaStore dan SAF sama-sama menghasilkan `(volume, relativePath)` lalu melewati `FolderRuleMatcher`. SAF juga memangkas folder (tidak turun ke subfolder) bila aturan `ALL`; untuk aturan satu jenis tetap turun.
- Menambah aturan: dari daftar folder yang sudah dikenal (turunan `relativePath` di DB, cocok offline), dari `OpenDocumentTree` (document ID -> volume+path), atau input teks. Menampilkan jumlah item yang akan terdampak sebelum disimpan.

### 5.3 Efek aturan berubah
- **Aturan ditambah:** item yang sudah ada dan cocok ditandai `isExcluded=1` dalam satu transaksi (baris **tidak dihapus**; playlist/favorit/antrean/riwayat utuh). Item baru yang cocok tidak dimasukkan sama sekali (hemat ekstraksi metadata).
- **Aturan dihapus/dipersempit:** item `isExcluded` dibuka lagi bila tidak cocok aturan lain, lalu **scan ulang otomatis** (item yang dulu tidak pernah dimasukkan perlu ditemukan).
- Item yang dikecualikan dan ada di playlist/antrean tampil sebagai "Tidak tersedia (dikecualikan aturan folder)" dan dilewati saat putar, memakai jalur UI `isMissing` yang sudah ada (proyeksi `SongRow.isMissing = isMissing OR isExcluded`).
- Penyaring: semua daftar Library/Search/Home/Smart harus menyaring `isExcluded = 0`. **Dampak: ~15 query di `SongDao` (+ CatalogRows/Discovery yang menurunkannya) perlu disentuh**; ini area regresi utama dan wajib punya tes DAO.

### 5.4 Preset opsional (tidak aktif otomatis — D2)
- **Daftar aturan kosong secara default** pada instalasi baru maupun hasil migrasi (tidak ada baris `folder_rules` yang dibuat otomatis).
- Preset adalah daftar statis di kode; dibuat menjadi baris `folder_rules` hanya saat pengguna mengaktifkannya (satu ketukan, bisa dimatikan lagi). Usulan awal (contoh, path berbeda antar perangkat/vendor sehingga ditampilkan sebagai saran yang dapat diedit): **Download** (`download/`, ALL); **Rekaman suara** (`recordings/`, `music/recordings/`, `voicerecorder/`, `sounds/`; AUDIO); **Media aplikasi chat** (`android/media/com.whatsapp/`, `whatsapp/media/`; ALL).
- Sebelum diaktifkan, UI menampilkan jumlah item yang akan terdampak (dari data yang sudah ada di DB).
- Pengecualian nada dering/notifikasi/alarm lewat flag MediaStore bukan "aturan folder" dan tidak termasuk daftar aturan; ini filter sumber (lihat bagian 6) dan dijelaskan di UI.

### 5.5 Data yang dikecualikan tetap utuh (D3)
Saat item dikecualikan, **tidak ada yang dihapus**: baris `songs`/video, `playlist_songs`, `favorites`, `play_history`, `queue_items`, `lyrics`, artwork, dan metadata tetap ada. Item hanya (1) hilang dari daftar Library/Search/Home/Smart/Radio dan peringkat statistik, dan (2) tampil **"Tidak tersedia (dikecualikan aturan folder)"** di playlist, favorit, dan antrean, serta dilewati saat pemutaran lewat jalur `isMissing` yang sudah ada. Begitu aturan dicabut, item kembali normal dengan semua relasinya.

## 6. Izin & kompatibilitas Android

| Android | MediaStore audio | MediaStore video | Catatan |
|---|---|---|---|
| 8-9 (API 26-28) | `READ_EXTERNAL_STORAGE` | sama | Tidak ada `RELATIVE_PATH`; pakai `DATA` untuk path. |
| 10 (29) | `READ_EXTERNAL_STORAGE` | sama | `RELATIVE_PATH`, `VOLUME_NAME`, `getExternalVolumeNames`; scoped storage. Hindari `requestLegacyExternalStorage`. |
| 11-12L (30-32) | `READ_EXTERNAL_STORAGE` | sama | `getGeneration`, `GENRE`, `ALBUM_ARTIST`; deklarasikan izin dengan `maxSdkVersion=32`. |
| 13 (33) | `READ_MEDIA_AUDIO` | `READ_MEDIA_VIDEO` | `READ_EXTERNAL_STORAGE` tidak berpengaruh. |
| 14+ (34+) | `READ_MEDIA_AUDIO` (semua-atau-tidak) | `READ_MEDIA_VIDEO` atau **akses sebagian** (`READ_MEDIA_VISUAL_USER_SELECTED`) | Pengguna dapat hanya memberi sebagian video -> UI harus mendeteksi dan menjelaskan ("sebagian video terlihat"); audio tidak punya akses sebagian. |

- **Tidak memakai `MANAGE_EXTERNAL_STORAGE`** (tidak perlu, kebijakan Play ketat). Foto Picker tidak relevan untuk audio/video library.
- Izin diminta saat pertama kali fitur "Temukan media otomatis" dinyalakan (bukan saat install), dengan penjelasan; penolakan = fitur mati, SAF tetap berfungsi. Pencabutan izin: scan tidak menandai hilang (aturan 4.2 #5).
- MediaStore: kecualikan `IS_PENDING=1`, `IS_TRASHED=1` (API 30+); default kecualikan `IS_RINGTONE/IS_NOTIFICATION/IS_ALARM`. `.nomedia`: lihat 6.1 (D4, perilaku konsisten SAF dan MediaStore).
- Kartu SD/penyimpanan eksternal: tiap volume dipindai terpisah; volume tidak terpasang = barisnya dibiarkan (bukan hilang).
- `INTERNET` tetap tidak ada. Izin baru hanya: `READ_EXTERNAL_STORAGE` (maks 32), `READ_MEDIA_AUDIO`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED`.
- Playback lewat URI MediaStore berjalan di ExoPlayer/MediaSession yang sama; tidak ada pemutar baru.

### 6.1 `.nomedia` (D4) — perilaku konsisten dan terdokumentasi
- **Aturan tunggal:** folder yang berisi file `.nomedia` dikecualikan **beserta seluruh subfoldernya** untuk audio dan video, di sumber SAF maupun MediaStore (selaras dengan perilaku Android).
- **MediaStore:** dihormati oleh MediaProvider saat mengindeks. Keterbatasan: bila `.nomedia` baru ditambahkan, entri lama bisa tetap ada sampai MediaProvider memindai ulang; Localify tidak dapat membaca `.nomedia` lewat MediaStore. Ini didokumentasikan sebagai keterbatasan, bukan dikompensasi dengan izin tambahan.
- **SAF:** `SafTreeSource` memeriksa daftar anak setiap folder; bila ada `.nomedia`, folder itu dan subtree-nya **dilewati** (tidak ada ekstraksi metadata). Berlaku juga untuk folder akar yang dipilih pengguna; bila akar berisi `.nomedia`, hasil pemindaian ditampilkan sebagai "0 media — folder berisi .nomedia" agar tidak membingungkan.
- Folder yang namanya diawali titik (`.`) diperlakukan sama seperti MediaStore (tersembunyi).
- Transparansi: `ScanResult`/layar Penyimpanan melaporkan jumlah folder yang dilewati karena `.nomedia`. Tidak ada toggle default; bila nanti diminta pengguna, toggle ditambahkan di Phase 10 (bukan sekarang).
- Item yang sudah ada di DB dan kini berada di folder `.nomedia` diperlakukan sebagai tidak terlihat di sumber SAF -> mengikuti aturan "hilang" (`sourceFlags` -> 0 -> `isMissing`), bukan dihapus.
- Tes: fixture folder bertingkat dengan `.nomedia` pada tingkat 1 dan 2 (SAF), serta tes JVM untuk fungsi penentu pemangkasan.

## 7. Database & migrasi (Room v2 -> v3; scanner = v3)

Prasyarat: **`app/schemas/.../1.json` asli dari build Debug pengguna di-commit** sebelum mengubah skema apa pun (G10; juga D-P8-6) — dibutuhkan lebih dulu oleh migrasi Phase 8 (v1->v2); migrasi scanner (v2->v3) dibangun di atas hasilnya. Pengguna menyatakan akan menyediakannya (D6) — **belum diterima per 2026-11-14**. Checkpoint Git/ZIP sebelum migrasi.

**Urutan versi skema (ditetapkan; disinkronkan 2026-11-14 dengan `PHASE8_AI_LYRICS_DESIGN.md` §6.2 dan `ROADMAP_AUDIT.md` §6):** baseline v0.8.1 = **Room v1**; Phase 8 (AI Lyrics) = **v2**; Phase 9.0 Universal Scanner (bagian ini) = **v3**; Phase 9.1 Library Video = **v4**. Semula bagian ini memakai "v2" untuk migrasi scanner dan menyatakan nomor final ditetapkan saat implementasi; penomoran itu digantikan urutan di atas (hanya penomoran; desain migrasi tidak berubah). Setiap migrasi tetap aditif dan diuji sendiri. Tidak ada schema database yang dibuat atau diubah oleh sinkronisasi ini.

Perubahan v3 (scanner; semua aditif; tidak ada tabel/kolom dihapus) — semula ditulis "v2":
- `songs` ADD: `canonicalKey TEXT`, `mediaStoreId INTEGER`, `volumeName TEXT`, `relativePath TEXT`, `isExcluded INTEGER NOT NULL DEFAULT 0`, `sourceFlags INTEGER NOT NULL DEFAULT 1` (baris lama = ditemukan via SAF). Indeks pada `canonicalKey`, `isExcluded`.
- Tabel baru: `folder_rules` (bagian 5.1).
- Phase 9.1 Library Video (**v4**; semula ditulis "v3 atau digabung bila Phase 9 dikerjakan bersamaan" — digantikan penomoran tetap): tabel `videos` (id, uri UNIQUE, canonicalKey, title, durationMs, width, height, sizeBytes, lastModified, dateAdded, isMissing, isExcluded, sourceFlags, lastPositionMs, thumbnailPath, folder referensi) + DAO/repo sendiri. **Tidak dicampur dengan `songs`.** **`lastPositionMs` adalah kolom posisi pemutaran terakhir pada `videos` (D-R17); tidak ada tabel `video_progress`.** Kolom tambahan yang disebut di `ROADMAP_AUDIT.md` V-13 (`playable`, codec) ditetapkan saat 9.1 dirancang; ini daftar dasar. **Status tersembunyi (Vault) bukan kolom `videos`** (D-R18; tabel data pengguna terpisah).
- Backfill (di dalam `Migration`, satu transaksi): isi `canonicalKey/volumeName/relativePath` baris SAF dari document ID `uri` (provider selain externalstorage tetap `NULL`).
- `app_settings` (key-value) dipakai untuk versi/generasi MediaStore dan hash aturan; tanpa tabel tambahan.
- Aturan yang tidak boleh dilanggar: tidak ada `REPLACE` pada songs/albums/artists/playlists/folders; `songs.id` lama tidak berubah; `isMissing` tetap non-destruktif.
- Tes: `MigrationTestHelper` v2->v3 (data lagu/playlist/favorit utuh, backfill benar), `LocalifyDatabaseTest` diperluas (aturan, dedup canonicalKey, penyaring `isExcluded`).

### 7.1 Aturan perlindungan data pengguna (D-R17, D-R18, D-R19; dicatat 2026-11-14)
- **Scanner tidak boleh menimpa data pengguna** saat scan maupun rescan: (a) status tersembunyi (Vault), (b) override metadata Tag Editor, (c) `videos.lastPositionMs`. Data (a) dan (b) tinggal di **tabel terpisah** berkunci identitas kanonik (D-R18) sehingga tidak berada di baris yang ditulis ulang scanner; `lastPositionMs` tetap kolom `videos` (D-R17) dan **wajib dipertahankan** saat baris `videos` diperbarui.
- **Risiko `@Upsert` (`DECISIONS.md` R-2):** pada v0.8.1 `LocalScanRepository` membangun objek `Song` penuh dan memanggil `SongDao.upsert` (`@Upsert`) saat file berubah. Menurut semantik Room, upsert memperbarui semua kolom entitas, sehingga kolom yang tidak diisi scanner kembali ke default. Pola yang sama tidak boleh dipakai untuk kolom milik pengguna pada `videos`. Mekanisme (pembaruan parsial, salin nilai lama, atau pemisahan tabel) ditetapkan saat desain 9.0/9.1; **belum diimplementasi**.
- **Tes regresi wajib (saat implementasi):** rescan file yang berubah tidak mengubah `lastPositionMs`, status tersembunyi, maupun override tag.
- File hilang hanya ditandai `isMissing` (kebijakan lama); data pengguna tidak dihapus karena file hilang atau dikecualikan.
- **Identitas (D-R23–D-R25, D-R29):** data pengguna mengacu identitas media, bukan FK ke `songs.id`/`videos.id`. Pencocokan: fallback F4 tanpa hash isi — (1) `canonicalKey` persis, (2) URI persis, (3) bukti pendukung (ukuran, `lastModified`, durasi, metadata asli). **`canonicalKey` mengidentifikasi lokasi, bukan menjamin isi sama**; kecocokan key bukan bukti mutlak dan tidak dinyatakan aman untuk relink otomatis. Media dengan `canonicalKey` NULL (provider selain externalstorage) ditangani lewat rantai yang sama. Bukti moderat atau ambigu **wajib konfirmasi pengguna** (D-R24). Kandidat Vault yang diduga dipindah **disembunyikan sementara** dari pustaka normal sampai dikonfirmasi; tersedia tampilan verifikasi/relink (D-R25). Batas bukti kuat vs moderat dan ada/tidaknya relink otomatis: **rancangan teknis lanjutan, belum ditetapkan**. Risiko sisa: `DECISIONS.md` R-3, P-16.
- **Relink dan `lastPositionMs` (D-R34):** saat relink media **berhasil dikonfirmasi**, `videos.lastPositionMs` dipindahkan dari baris/identitas lama ke media baru. Tidak dipindahkan untuk kandidat ambigu atau relink yang belum dikonfirmasi; tidak boleh menimpa posisi baru yang lebih mutakhir; bila kedua sisi punya posisi, tidak dipilih sembarangan (aturan konflik = detail teknis lanjutan, P-16). Aturan ini tidak mengubah D-R17 dan tidak melonggarkan perlindungan data pengguna di atas. Scanner sendiri tidak memindahkan posisi (relink adalah tindakan terkonfirmasi, bukan efek rescan).
- **Pending Vault (D-R33):** pencocokan/penerapan pending tidak boleh membuka status tersembunyi; pending Vault dikecualikan dari Backup default (D-R10/D-R12). Klasifikasi pending terkait media tersembunyi: P-17.
- Bentuk tabel (nama, kolom) dan nomor migrasi: rancangan teknis lanjutan; **tidak ditetapkan** di sini.

## 8. Dampak terhadap fitur lama & risiko

| Area | Dampak / risiko | Mitigasi |
|---|---|---|
| Playlist/Favorit/Riwayat/Antrean | Id tidak berubah; item yang dikecualikan tampil "tidak tersedia" | Merge tidak mengubah id; tes regresi |
| Query Library/Search/Home/Smart | Harus menyaring `isExcluded` | Daftar query diaudit; tes DAO per query |
| Pencarian/Statistik/Rekomendasi/Radio | Memakai baris yang sama | Cakupan oleh tes penyaring |
| Playback/MediaSession/Widget | Tidak diubah; URI MediaStore valid di ExoPlayer | Uji B4-B13 pada APK debug+release |
| Lirik `.lrc` | Lagu MediaStore-only tidak bisa membaca `.lrc` otomatis (G9) | Impor manual / tambahkan folder via SAF; didokumentasikan; fondasi lirik Phase 5/8 dipakai ulang |
| Dedup salah | Duplikat atau penggabungan keliru bila canonicalKey keliru | Hanya provider externalstorage; heuristik lama tetap; tes dengan fixture path |
| Performa scan awal | Ribuan file + retriever | Retriever hanya item baru/berubah; chunk 50 seperti sekarang; progres |
| Baterai | Observer/job terlalu sering | Debounce, satu scan sekaligus, job opsional dengan kendala |
| Volume tidak terpasang | Salah menandai hilang | Aturan 4.2 #5 |
| Izin Android 14 sebagian | Pengguna melihat sebagian video | Deteksi + penjelasan UI |
| `ProGuard/R8` | Kelas baru tidak butuh aturan khusus; periksa lagi di release | Uji release |
| Skema v3 | Salah migrasi = kehilangan data | Checkpoint, `1.json`, tes migrasi, tidak ada drop |

## 9. Penempatan dalam roadmap Phase 8-10

| Fase | Pekerjaan scanner | Catatan |
|---|---|---|
| **Phase 8 (AI Lyrics)** — dikerjakan lebih dulu (D1) | **Tidak ada pekerjaan scanner.** Audit Phase 5 berjalan terpisah. AI membaca audio dari `songs.uri` (SAF atau MediaStore, keduanya `content://`). | Pastikan akses audio lewat `ContentResolver`, bukan path file, agar kompatibel dengan dua sumber. |
| **Phase 9.0 (fondasi, setelah Phase 8, sebelum video; D1)** | S1: prasyarat `1.json`; domain scanner + `FolderRuleMatcher` + tes JVM. S2: migrasi v3 (kolom `songs`, `folder_rules`) + penyaring `isExcluded` + tes. S3: refactor `AudioFileWalker` -> `SafTreeSource` + `AudioLibrarySink` **tanpa mengubah perilaku**; regresi. S4: `MediaStoreSource` audio + dedup + izin + UI Settings "Temukan media otomatis" + **pencocokan `.lrc` kanonik (4.4-A)**. S5: UI Folder Rules + preset opsional (5.4) + rescan otomatis + statistik penyimpanan + **"Beri akses lirik" (4.4-B) dan impor `.lrc` massal (4.4-C)** + `.nomedia` konsisten (6.1). | Fondasi ini diperlukan sebelum Video Library. |
| **Phase 9.1+ (video)** | Tabel `videos`, `VideoLibrarySink`, halaman Library Video, thumbnail, posisi terakhir, codec check malas. Memakai fondasi 9.0 tanpa membangun ulang. | Library Musik/Video tetap terpisah. |
| **Phase 10** | Refresh otomatis lanjutan (`JobScheduler`), polishing "Penyimpanan & Pemindaian", **Backup** menyertakan `folder_rules` + pengaturan scanner, **Private Media Vault** menyimpan status tersembunyi di **tabel data pengguna terpisah** (D-R18) dengan jalur penyaring yang sama seperti `isExcluded` (kontrol & arti berbeda: vault = pilihan privasi, aturan = pengecualian pemindaian). | |

Setiap sub-langkah = satu commit dengan build Debug+Release, tes, dan dokumentasi sesuai protokol.

## 10. Keputusan pengguna (disetujui 2026-11-14)

| # | Keputusan | Dampak pada desain |
|---|---|---|
| D1 | Implementasi scanner = **Phase 9.0**, setelah Phase 8, sebelum Video Library | Bagian 9; Phase 8 tidak menyentuh scanner |
| D2 | Blacklist **kosong secara default**; preset opsional (Download, Recordings, dsb.) **tidak aktif otomatis** | 5.4 |
| D3 | Media yang dikecualikan **tetap ada di playlist**, ditampilkan "tidak tersedia"; referensi playlist/favorit/data terkait **tidak dihapus** | 5.3, 5.5 |
| D4 | `.nomedia` **dihormati untuk SAF dan MediaStore**, konsisten dan terdokumentasi | 6.1 |
| D5 | **Pencocokan `.lrc` otomatis tidak boleh hilang**; evaluasi solusi aman tanpa `MANAGE_EXTERNAL_STORAGE`/izin berlebihan | 4.4 (A wajib; B, C disarankan; D opsional; G ditolak) |
| D6 | Pengguna akan menyediakan `app/schemas/1.json` dari build Debug | Prasyarat S1; **status: belum diterima** **[Diperbarui 2026-11-15: `1.json` dikonfirmasi pengguna sebagai schema Room v1 — `DECISIONS.md` §2F-5; belum di-commit]** |

Ketentuan tambahan yang berlaku: ID lagu lama dan kompatibilitas playlist dipertahankan (bagian 4.2); data media yang dikecualikan tidak dihapus (5.5); Folder Rules mendukung audio, video, dan semua media (5.1); aturan berlaku pada MediaStore dan SAF lewat satu `FolderRuleMatcher` (5.2). Dokumen ini hanya desain: **tidak ada implementasi scanner sebelum Phase 8 selesai dan persetujuan eksplisit**.

## 11. Hal yang belum dapat dipastikan (jujur)

- Perilaku vendor (Samsung/Xiaomi, dsb.) terhadap pengindeksan MediaStore, `.nomedia`, dan folder tertentu belum diuji; butuh uji perangkat.
- Apakah `.lrc` terindeks di `MediaStore.Files` pada versi Android tertentu (opsi 4.4-E) belum diketahui; hanya prototipe uji perangkat.
- Folder mana yang menolak pemberian akses SAF (4.4-B) bervariasi per versi/vendor Android.
- Kecocokan canonicalKey pada kartu SD tertentu (format ID volume) perlu diuji pada perangkat nyata.
- Cakupan akses sebagian Android 14 untuk video perlu diuji pada perangkat Android 14+.
- Biaya waktu scan awal untuk koleksi sangat besar belum diukur.
- Tidak ada build/uji yang dijalankan untuk dokumen ini (audit statis saja).

## 12. Catatan sinkronisasi keputusan (2026-11-14, `DECISIONS.md`)
D-R4 = B: **Search global menyertakan video** — hasil video wajib mengecualikan media `isExcluded` (Folder Rules) dan `isHidden` (Vault). D-R2: perangkat uji tunggal Android 13 dengan **microSD 128 GB** → skenario SD card (G) dapat diuji; API 26–32 dan 34–35 tetap "tidak diuji". Keputusan D1–D6 tidak berubah.

**Sinkronisasi penomoran Room (2026-11-14, koreksi C-1):** v1 = baseline v0.8.1; v2 = Phase 8; v3 = Phase 9.0 (§7 di atas); v4 = Phase 9.1 Library Video. Desain migrasi yang disetujui tidak berubah; dokumentasi saja.
**Sinkronisasi (2026-11-14 23:30, D-R17):** posisi putar video = kolom `videos.lastPositionMs`; tabel `video_progress` tidak dibuat. Penyimpanan tema Phase 10 = DataStore (D-R16), bukan Room.
**Sinkronisasi (2026-11-14, setelah C5, D-R33–D-R34):** K-R dan K-S diselesaikan pada tingkat keputusan desain; §7.1 diperbarui (relink dan `lastPositionMs`; pending Vault). Tidak ada schema/migrasi dibuat; v5+ tetap proyeksi.
**Sinkronisasi (2026-11-14, setelah 23:50, D-R23–D-R32):** identitas media dan relink (D-R23–D-R25) di §7.1; scanner tetap tidak boleh menimpa data pengguna; tidak ada schema/migrasi dibuat; v5+ tetap proyeksi; P-12/P-13/P-14 selesai pada tingkat keputusan desain.
**Sinkronisasi (2026-11-14 23:50, D-R18–D-R22):** status tersembunyi dan override tag di tabel pengguna terpisah (bukan kolom); aturan perlindungan data pengguna di §7.1; antrean video tidak dipulihkan (D-R22). Tidak ada schema/migrasi dibuat; v5+ tetap proyeksi.
