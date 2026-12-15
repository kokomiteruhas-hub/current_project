# Localify — Master Specification

## Product
Localify is an offline-first Android music player for audio files selected from the user's device. Use original Localify branding and assets; create a familiar, polished music-player experience without copying Spotify proprietary assets.

## Technology
- Kotlin, Jetpack Compose, Material 3
- MVVM with clean separation of UI, domain, and data
- Room for local metadata and user library state
- AndroidX Media3 ExoPlayer and MediaSession for playback
- Storage Access Framework (SAF) for user-selected folders
- DataStore for preferences

## Planned features
- Home, Search, Library, Settings, persistent mini-player, Now Playing
- Local folder selection and recursive audio scan
- MP3, FLAC, WAV, M4A/AAC, OGG subject to device/decoder support
- Metadata and embedded artwork
- Songs, albums, artists, folders, playlists, favorites
- Queue, shuffle, repeat, playback history and sorting
- Background playback, notification, lock-screen and headset controls
- Local LRC lyrics, sleep timer, playback speed
- Equalizer and crossfade where device/audio engine supports them
- Smart playlists, local-library recommendations and listening statistics
- Android home-screen playback widget

## Data rules
- Never store audio files as database BLOBs.
- Persist SAF URI permissions.
- Preserve playlists/favorites when a source file is temporarily unavailable.
- Use stable IDs, transactions, indexes, and migrations.
- No required login, cloud backend, or internet connection.

## Completion criteria
A release candidate must install, scan selected folders, display metadata/artwork, play music in foreground/background, expose media controls, maintain queue/playlists/favorites across restart, and pass device testing for supported advanced features.

## Delivery
Implement in phases. Build and test after each phase. Report Implemented, Tested, Not Tested, and Pending accurately. Never fabricate build or test results.

---

## Product vision (ditegaskan V0.2.0)
Aplikasi pemutar musik offline dengan pengalaman dan desain semirip mungkin dengan Spotify Mobile (dark premium UI, aksen hijau, mini player, Now Playing penuh, playlist, widget, background playback). Identitas visual milik Localify; tidak menyalin logo/aset/kode proprietary Spotify. Tanpa login, akun, server, streaming, cloud, atau koneksi internet. Permission INTERNET tidak boleh ditambahkan tanpa alasan teknis terdokumentasi.

## Architecture
MVVM + Clean Architecture dengan dependency Hilt.
- `domain/` : model, `repository` (interface), `usecase`. Tanpa dependensi Room/Android.
- `data/` : `local` (Room entity, DAO, database), `repository` (implementasi + mapper), `scanner` (Phase 2).
- `core/design/` : design system terpusat (Color, Type, Dimens/Spacing/Sizes/Shapes, Theme, `components/`).
- `feature/<nama>/` : ViewModel + layar Compose per fitur (home, search, library, settings; playlist/album/artist/player/lyrics menyusul).
- `navigation/` : NavHost + bottom navigation.
- `di/` : modul Hilt.
- `playback/` (Phase 3), `widget/` (Phase 6).
Aturan layer: UI -> ViewModel -> UseCase/Repository (interface domain) -> DAO. UI tidak mengakses DAO. Hanya satu sumber playback (satu ExoPlayer di MusicService) yang diamati semua UI.

## Implementation rules
1. Kerjakan per fase; jangan merusak fitur yang berfungsi; perubahan sekecil mungkin untuk bug.
2. Akses database hanya lewat repository; gunakan Coroutines + Flow.
3. Setiap perubahan schema Room wajib menaikkan versi + Migration; dilarang `fallbackToDestructiveMigration`.
4. File musik tidak pernah disalin atau disimpan sebagai BLOB; lagu hilang ditandai `isMissing`, playlist/favorit tidak dihapus.
5. Tidak ada tombol/fitur palsu; fitur bergantung hardware/decoder harus didokumentasikan keterbatasannya.
6. Fitur hanya disebut selesai jika implementasi DAN pengujian terverifikasi. Jangan mengarang hasil build/test.
7. HANDOVER.md, CHANGELOG.md, BUILD_NOTES.md wajib diperbarui tiap sesi.

## Roadmap
Phase 1 Foundation -> 2 Local Music Engine -> 3 Playback Engine -> 4 Complete UI -> 5 Advanced Features -> 6 Android Integration -> 7 Testing and Release.

## Acceptance criteria (rilis akhir)
Install & buka tanpa crash kritis; bekerja tanpa internet; pilih folder & scan subfolder; metadata + artwork tampil; musik diputar; background playback; kontrol notification & lock screen; queue; playlist & favorit tersimpan; search; lirik LRC lokal; equalizer (jika didukung); widget; data bertahan setelah aplikasi ditutup dan perangkat restart; release APK berhasil dibuat.

## Keputusan desain 2026-11-16 (disetujui pengguna)

- Protokol: persetujuan per tahap berlaku; aturan "lanjut otomatis tanpa konfirmasi" tidak dipakai.
- Model AI diimpor lewat SAF (tanpa INTERNET), bukan diunduh.
- Urutan Phase 8: 8.6 tampilan lirik, 8.7 romanisasi, 8.8 waktu per kata dan mode Karaoke, tahap D, ZIP akhir Phase 8, penggabungan ke current_project. Phase 8 belum selesai sebelum 8.8.
- Menu lirik: panel bawah berkelompok (Lirik, Sinkronisasi, Tampilan). Geser waktu per lagu dengan slider -5 sampai +5 detik, langkah 0,1; rata lirik kiri/tengah/kanan (bawaan tengah). Disimpan di app_settings (kunci lyrics_align dan lyrics_offset_ms:<id lagu>), tanpa migrasi.
- Now Playing: ikon kiri membuka lirik dari tampilan album dan kembali ke album dari tampilan lirik, tanpa mengganggu playback (dikerjakan di gelombang 3 tahap 8.6).
- Dua mode lirik: Lirik Biasa (sorot per baris) dan Karaoke (sorot per kata). Dipilih dari tampilan lirik; tetap bisa kembali ke album saat Karaoke aktif. Kedua mode memakai data lirik yang sama; ganti mode tidak mengubah lirik atau timestamp dan tidak menjalankan ulang AI.
- Lagu tanpa waktu per kata: Karaoke tetap bisa dipilih, jatuh ke sorot per baris dengan keterangan kecil.
- Subtitle video dari lirik lagu (Phase 9 F, menggantikan AI Subtitle Generator): AI Subtitle untuk video dibatalkan karena spesifikasi perangkat tidak bisa dijamin untuk video panjang. Gantinya, subtitle video dapat mengambil lirik bertanda waktu dari lagu di library lewat menu subtitle. Whisper tetap hanya untuk lirik lagu. Butir AI Subtitle Generator dihapus dari Definisi Selesai.
- Phase 10: rata lirik 8.6 adalah pengecualian yang disetujui; Customization Studio mengambil alih kunci lyrics_align. Komponen baru memakai token tema. Backup wajib menyertakan lyrics_offset_ms:* dan lyrics_align.

## Keputusan desain 2026-11-18 sampai 2026-11-19 (disetujui pengguna)
Status fase: Phase 8 (Lirik AI) dan Phase 9 (Video Player + scanner) selesai; Phase 10 (Advanced Multimedia) berjalan. Rincian implementasi: CHANGELOG.md; rancangan: `VIDEO_PLAYER_MX_STYLE_AUDIT.md`, `IMMERSIVE_FOUNDATION_DESIGN.md`, `EXTERNAL_AUDIO_DESIGN.md`. Aturan tetap: satu ExoPlayer, tanpa permission INTERNET, tanpa player tambahan.

- **Orientasi:** aplikasi Potret secara default (manifest). Hanya Video Fullscreen yang mengatur orientasi (Otomatis = sensor, Lanskap, Potret); awal selalu Potret; keluar layar penuh kembali Potret; Music, Lirik, Video Kotak, dan halaman lain tetap Potret. PiP tidak mengubah orientasi. Satu penerap `requestedOrientation` (`VideoPlayerHost`) memakai aturan murni `OrientationPolicy`.
- **Pewarisan lanskap:** bila layar penuh video sedang lanskap dan media berganti ke Music (Next/Previous, auto-next, atau antrean), Music dan Lirik tetap lanskap; Music yang mewarisi lalu pindah ke video membuka layar penuh lanskap. Kembali (di Now Playing) atau menutup Sedang Diputar melepas warisan. Layar penuh tidak pernah diwariskan ke Music; menutup video tidak mewariskan apa pun; orientasi Video Kotak tetap Potret.
- **Immersive global:** satu pengelola bar sistem (`SystemBarsController`) dengan kebijakan per halaman (`ImmersivePolicy`); layar penuh video selalu imersif; Sedang Diputar, Lirik/Karaoke, dan Library video punya saklar di Pengaturan (bawaan mati); tombol Kembali bulat di pojok kanan bawah saat imersif. State imersif terpisah dari orientasi, fullscreen/kotak, dan Visualizer. Menu di layar penuh video dibuat di dalam komposisi (bukan Popup) agar bar sistem tidak muncul.
- **Gesture video:** seek geser, kecerahan, volume, ketuk dua kali, cubit zoom (tahan 300 ms; satu jari tetap kecerahan/volume/seek saat di-zoom, gambar digeser dengan dua jari), dan ketuk 3x untuk kembali Potret dari layar penuh lanskap dapat dimatikan satu per satu; bawaan semua hidup (perilaku lama). Seek geser sebanding panjang video (40%, batas 120 detik sampai 10 menit per lebar layar); tulisan posisi tujuan tampil di tengah layar (tanpa pratinjau adegan; pratinjau hanya saat menggeser bilah waktu). Gestur subtitle (geser mendatar, geser tegak, cubit) hanya aktif di atas teks subtitle.
- **Audio video:** audio eksternal per video digabung dengan `MergingMediaSource` lewat pabrik sumber di `MusicService` (hanya untuk item yang membawanya); mode stereo dan sinkronisasi audio (batas 2000 ms) lewat `VideoAudioFxProcessor`, aktif hanya untuk video; pilihan dekoder audio software. Boost volume di atas 100% dihapus dari roadmap; ekstensi codec (FFmpeg) dan HW+/pemilihan decoder lanjutan diputuskan terpisah.
- **Subtitle (disetujui; dinyatakan lolos uji semua oleh pengguna 2026-11-19):** format tambahan SSA/ASS (teks saja) dan SAMI; huruf bawaan Android (Sans, Serif, Monospace, Santai); delay trek tertanam hanya positif (0 sampai +5 detik) karena pemutar tidak memberi waktu per baris.
- **Pemilih berkas:** pemilih bawaan Localify dipakai untuk impor subtitle, audio eksternal, dan lirik; dibuka di folder media yang sedang diputar. Berkas non-media (model AI, kamus kuromoji, lirik massal) mengingat folder terakhir dibuka per tujuan.
- **Visualizer:** satu renderer dan satu jalur analisis (`SpectrumAnalyzer`, 40 pita) untuk Musik dan Video; desain Kapsul Aurora (bawaan) dan Klasik; warna Palet, Dari sampul (hanya di atas sampul), atau Manual dengan kontras minimal 3:1 terhadap sampul; mode hemat Otomatis/Manual; pengaturan berupa jendela. `SpectrumAnalyzer`, `BassResolution`, `SpectrumTapProcessor`, dan `MusicalMotionEngine` tidak diubah.
- **Equalizer:** bass digital satu lapis (low-shelf dengan pembatas khusus bass), preamp otomatis dari respons gabungan band, saklar induk "Efek suara"; pengujian dengar dilakukan manual di HP (loopback tidak dipakai).
