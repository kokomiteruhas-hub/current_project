# EXTERNAL_AUDIO_DESIGN — Menambah audio dari penyimpanan ke video (rancangan)

Status: RANCANGAN. Tidak ada source yang diubah. Menunggu persetujuan eksplisit sebelum implementasi.
Konteks: ikon audio di layar penuh video sekarang memuat pilihan trek dan saklar "Nonaktifkan audio" (sudah ada, belum di-commit). Permintaan baru: menambah berkas audio lain dari penyimpanan (ala MX Player) sebagai trek audio tambahan video.

## 1. Fakta source
- `MusicService` memegang satu `ExoPlayer` (`DefaultRenderersFactory` kustom dengan sink audio berisi bass digital, surround virtual, dan tap spektrum) dan `MediaSession` dengan `SessionCallback`; `PlayerManager` berbicara lewat `MediaController`.
- Item video dibuat di `MediaItemMapper.kt` (`MediaItem.Builder().setMediaId(...).setUri(uri)`); item diselesaikan ulang di `MusicService` (`SessionCallback`, sekitar baris 273) dari `requestMetadata.mediaUri` atau `localConfiguration.uri`. Tidak ada `MediaSource.Factory` kustom.
- Media3 1.4.1 mendukung subtitle eksternal lewat `MediaItem`, tetapi **tidak** ada konfigurasi audio eksternal di `MediaItem`.
- Antrean video tidak dipersistenkan (aturan `VideoPlaybackRules`); pilihan per video disimpan di `app_settings` (kunci per `videoId`, seperti offset subtitle).
- Tidak ada permission `INTERNET`; berkas dipilih lewat pemilih dokumen sistem (tanpa permission baru).

## 2. Opsi teknis

| Opsi | Cara | Kelebihan | Kekurangan |
|---|---|---|---|
| A (rekomendasi) | `MediaSource.Factory` pembungkus di `MusicService`: untuk item video yang membawa URI audio eksternal (di `MediaItem.RequestMetadata.extras`), bangun `MergingMediaSource(sumberVideo, ProgressiveMediaSource(audioEksternal))`. Trek audio eksternal muncul sebagai grup trek audio tambahan, dipilih lewat `selectAudioTrack` yang sudah ada | satu ExoPlayer; seluruh audio melewati sink yang sama sehingga Equalizer, bass, dan Visualizer berlaku sama; DSP tidak disentuh | mengubah `MusicService` (komponen dilindungi) sehingga perlu persetujuan; sedikit gangguan saat item diganti |
| B | Item diganti dari klien (`PlayerManager.replaceMediaItem`) dengan URI saja | tidak menyentuh `MusicService` | tidak mungkin menggabung dua sumber tanpa pabrik sumber; tidak layak |
| C | Pemutar kedua khusus audio | tanpa mengubah sumber | **dilarang** (satu ExoPlayer); sinkronisasi dan audio focus rumit |

## 3. Rancangan opsi A (usulan)
1. **UI:** menu ikon audio mendapat baris "Tambah audio dari penyimpanan…" (pemilih dokumen `OpenDocument`, `audio/*`, izin persisten lewat `takePersistableUriPermission`). Trek eksternal tampil di daftar trek dengan label nama berkas dan tanda "eksternal"; ada "Hapus audio eksternal".
2. **State:** `VideoExternalAudio` (data kecil: URI, nama) disimpan per video di `app_settings` (kunci baru `video_ext_audio:<videoId>`, tidak ada kunci lama diubah). Dipulihkan saat video dimulai.
3. **Jalur media:** `PlayerManager` mengganti item video yang sedang diputar dengan item yang membawa `requestMetadata.extras` berisi URI; posisi dan status putar dipertahankan (`replaceMediaItem` lalu seek ke posisi sebelumnya). `MusicService` memakai `MediaSource.Factory` pembungkus yang membaca extras itu. Item tanpa extras tidak berubah (jalur musik dan video biasa tidak terdampak).
4. **Pemilihan trek:** setelah item siap, trek eksternal dipilih otomatis lewat `TrackSelectionOverride` (pola `selectAudioTrack`).
5. **Penyelarasan (delay audio):** versi pertama tanpa offset (ExoPlayer tidak punya offset per trek). Bila video dan audio berbeda panjang atau tidak sinkron, ditandai sebagai keterbatasan.

## 4. Risiko dan mitigasi
| Risiko | Mitigasi |
|---|---|
| Perubahan `MusicService` memengaruhi musik/antrean/MediaSession | Pabrik hanya aktif untuk item dengan extras khusus; jalur lain delegasi ke `DefaultMediaSourceFactory`; tes JVM untuk pemetaan extras; uji perangkat musik dan video biasa |
| Gangguan sesaat saat item diganti (rebuffer) | Pertahankan posisi; tampilkan pembaruan singkat; terima keterbatasan |
| Berkas audio tidak didukung atau gagal dibaca | Pesan galat dan kembali ke trek asli; tidak menghapus pilihan lama |
| Izin URI hilang | Tangani sebagai berkas hilang; opsi Hapus |
| Antrean/auto-next | Item hanya diganti untuk video aktif; video berikutnya memuat pilihannya sendiri |
| Equalizer/Visualizer | Tidak berubah; audio eksternal lewat sink yang sama |

## 5. Berkas yang kemungkinan berubah
`playback/MusicService.kt` (pabrik sumber), `playback/MediaItemMapper.kt` (extras), `playback/PlayerManager.kt` (ganti item, pilih trek), `domain/repository/PlaybackController.kt`, `feature/video/VideoFullscreenControls.kt` dan `VideoPlayerViewModel.kt` (menu, pemilih), `data/local/SettingKeys.kt` dan repositori (penyimpanan per video), tes baru untuk pemetaan state.

## 6. Pengujian dan rollback
- JVM: pemetaan extras, pemilihan nama/label, pembersihan state.
- Perangkat (terpisah): menambah audio berbeda format (mp3, aac, flac), ganti trek, hapus, resume, auto-next ke video lain, musik dan video biasa tetap normal, Equalizer dan Visualizer bekerja pada audio eksternal.
- Rollback: satu commit; item tanpa extras tidak berubah sehingga membatalkan aman. Tidak ada migrasi.

## 7. Keputusan yang diperlukan
- **E1.** Setuju mengubah `MusicService` (pabrik sumber pembungkus) untuk fitur ini?
- **E2.** Versi pertama tanpa penyelarasan audio (delay) disetujui?
- **E3.** Jadwal: sesudah 1c (rekomendasi), atau sebelum?
