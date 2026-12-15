package com.localify.app.data.local

/** Kunci tabel app_settings. */
object SettingKeys {
    const val CROSSFADE_SECONDS = "crossfade_seconds"
    /** Durasi fade saat putar/jeda dalam milidetik; 0 = mati (bawaan). */
    const val PLAY_PAUSE_FADE_MS = "play_pause_fade_ms"
    const val EQ_ENABLED = "eq_enabled"
    const val EQ_LEVELS = "eq_levels"
    /** Indeks preset terakhir (-1 = kustom), pilihan "Pertahankan keras suara", dan saklar induk "Efek suara" (bawaan hidup). */
    const val EQ_PRESET = "eq_preset"
    const val EQ_KEEP_LOUDNESS = "eq_keep_loudness"
    const val FX_MASTER_ENABLED = "fx_master_enabled"
    /** Efek tambahan di layar Equalizer; "1" = hidup. Kekuatan 0..1000, gain loudness dalam milibel. */
    const val FX_BASS_ENABLED = "fx_bass_enabled"
    const val FX_BASS_STRENGTH = "fx_bass_strength"
    const val FX_SPATIAL_ENABLED = "fx_spatial_enabled"
    const val FX_SPATIAL_STRENGTH = "fx_spatial_strength"
    const val FX_SPATIAL_MODE = "fx_spatial_mode"
    const val FX_LOUDNESS_ENABLED = "fx_loudness_enabled"
    const val FX_LOUDNESS_GAIN_MB = "fx_loudness_gain_mb"
    const val BT_AUTOPLAY = "bluetooth_autoplay"
    /** "1" = pindai audio perangkat lewat MediaStore (Phase 9.0); bawaan mati. */
    const val MEDIASTORE_ENABLED = "mediastore_enabled"
    /** "1" = pindai video perangkat lewat MediaStore (Phase 9.1); bawaan mati. */
    const val MEDIASTORE_VIDEO_ENABLED = "mediastore_video_enabled"
    /** Saklar global: pemindaian SAF menyertakan folder bertitik dan folder ber-.nomedia ("1" = ya). Bawaan mati. */
    const val SCAN_INCLUDE_HIDDEN = "scan_include_hidden"
    /** Koreksi sekali width/height video anamorfik (PAR): "1" = selesai; kursor = id terakhir yang diproses (dapat dilanjutkan). */
    const val VIDEO_DIM_FIX_DONE = "video_dim_fix_v1_done"
    const val VIDEO_DIM_FIX_CURSOR = "video_dim_fix_v1_cursor"
    /** Berkas yang gagal dibaca saat koreksi: "id:percobaan,..." (dicoba lagi tiap scan, maksimal 3 kali). */
    const val VIDEO_DIM_FIX_RETRY = "video_dim_fix_v1_retry"
    /** Tampilan tab Video: "large"/"medium"/"small"/"list"/"details"; kunci dan arah urutan ("1" = turun). */
    const val VIDEO_VIEW_MODE = "video_view_mode"
    const val VIDEO_SORT_KEY = "video_sort_key"
    const val VIDEO_SORT_DESC = "video_sort_desc"
    /** Skala pemutar video (global): mode ("fit"/"stretch"/"crop"/"original"/"custom") dan rasio untuk mode Kostum. */
    const val VISUALIZER_STYLE = "visualizer_style"
    /** Visualizer Musik (kunci lama visualizer_style/intensity/delay/thump adalah milik Musik); kunci Video menyusul dengan awalan vis_video_. */
    const val VIS_MUSIC_VARIANT = "vis_music_variant"
    const val VIS_MUSIC_POSITION = "vis_music_position"
    const val VIS_MUSIC_SIZE = "vis_music_size"
    const val VIS_MUSIC_BG = "vis_music_bg"
    const val VIS_MUSIC_OPACITY = "vis_music_opacity"
    const val VIS_VIDEO_STYLE = "vis_video_style"
    /** Gaya Visualizer video terakhir yang aktif: dipakai saat ikon diketuk dari OFF ke ON. */
    const val VIS_VIDEO_LAST_STYLE = "vis_video_last_style"
    const val VIS_MUSIC_LAST_STYLE = "vis_music_last_style"
    const val VIS_VIDEO_INTENSITY = "vis_video_intensity"
    const val VIS_VIDEO_VARIANT = "vis_video_variant"
    const val VIS_VIDEO_POSITION = "vis_video_position"
    const val VIS_VIDEO_SIZE = "vis_video_size"
    const val VIS_VIDEO_BG = "vis_video_bg"
    const val VIS_VIDEO_OPACITY = "vis_video_opacity"
    /** Redesain Kapsul Aurora: desain, mode warna, palet, hue manual per pemutar; pantulan (Musik) dan mode hemat global. */
    const val VIS_MUSIC_DESIGN = "vis_music_design"
    const val VIS_MUSIC_COLOR_MODE = "vis_music_color_mode"
    const val VIS_MUSIC_PALETTE = "vis_music_palette"
    const val VIS_MUSIC_HUE = "vis_music_hue"
    const val VIS_VIDEO_DESIGN = "vis_video_design"
    const val VIS_VIDEO_COLOR_MODE = "vis_video_color_mode"
    const val VIS_VIDEO_PALETTE = "vis_video_palette"
    const val VIS_VIDEO_HUE = "vis_video_hue"
    const val VIS_VIDEO_AMBIENT_ALSO = "vis_video_ambient_also"
    const val VIS_REFLECTION = "vis_reflection"
    const val VIS_POWER_SOURCE = "vis_power_source"
    const val VIS_POWER_MANUAL = "vis_power_manual"
    const val VISUALIZER_THUMP = "visualizer_thump"
    const val VISUALIZER_BASS_RES = "visualizer_bass_res"
    const val VISUALIZER_DELAY_MS = "visualizer_delay_ms"
    const val VISUALIZER_INTENSITY = "visualizer_intensity"
    const val FX_SURROUND_LEVEL = "fx_surround_level"
    const val REPLAYGAIN_MODE = "replaygain_mode"
    const val REPLAYGAIN_HEADROOM = "replaygain_headroom_db"
    const val VIDEO_SEEK_EXACT = "video_seek_exact"
    const val VIDEO_SKIP_SECONDS = "video_skip_seconds"
    const val VIDEO_SCALE_MODE = "video_scale_mode"
    const val VIDEO_ASPECT = "video_aspect"
    /** Header rekomendasi Home: tampil, geser otomatis, interval detik, kekuatan gerak gambar. */
    /** Immersive (sembunyikan bar sistem) per halaman: Music Now Playing, Lirik/Karaoke, Library video; "1" = hidup, bawaan mati. */
    /** Mode stereo video (0 normal, 1 tukar, 2 mono, 3 kiri, 4 kanan) dan "Gunakan dekoder audio SW" ("1" = hidup). Global. */
    const val VIDEO_STEREO_MODE = "video_stereo_mode"
    /** Konfigurasi Video Enhancement (global): satu string berversi; lihat EnhanceConfig.encode. */
    const val VIDEO_ENHANCE_CONFIG = "video_enhance_config"
    /** Notifikasi rekomendasi acak (Android 13+): master (opt-in), jenis lagu/video, kuota harian (SATU kunci: tanggal lokal, jumlah, waktu terakhir, jenis terakhir), dan riwayat anti-ulang per jenis. */
    const val RECO_NOTIF_ENABLED = "reco_notif_enabled"
    const val RECO_NOTIF_SONGS = "reco_notif_songs"
    const val RECO_NOTIF_VIDEOS = "reco_notif_videos"
    const val RECO_NOTIF_QUOTA = "reco_notif_quota"
    const val RECO_NOTIF_USED_SONGS = "reco_notif_used_songs"
    const val RECO_NOTIF_USED_VIDEOS = "reco_notif_used_videos"
    const val VIDEO_AUDIO_SW = "video_audio_sw"
    /** "1" = dekoder VIDEO software; selain itu Otomatis. */
    const val VIDEO_DECODER_SW = "video_decoder_sw"
    /** Gesture video: "0" = mati (bawaan hidup), dan sensitivitas seek geser (0 lambat, 1 normal, 2 cepat). Global. */
    const val VIDEO_GESTURE_SEEK = "video_gesture_seek"
    const val VIDEO_GESTURE_BRIGHTNESS = "video_gesture_brightness"
    const val VIDEO_GESTURE_VOLUME = "video_gesture_volume"
    const val VIDEO_GESTURE_DOUBLE_TAP = "video_gesture_double_tap"
    const val VIDEO_GESTURE_ZOOM = "video_gesture_zoom"
    const val VIDEO_GESTURE_SUBTITLE = "video_gesture_subtitle"
    const val VIDEO_GESTURE_EXIT = "video_gesture_exit"
    const val VIDEO_SEEK_SENSITIVITY = "video_seek_sensitivity"
    const val IMMERSIVE_MUSIC = "immersive_music"
    const val IMMERSIVE_LYRICS = "immersive_lyrics"
    const val IMMERSIVE_LIBRARY = "immersive_library"
    const val IMMERSIVE_HOME = "immersive_home"
    const val IMMERSIVE_SETTINGS = "immersive_settings"
    const val STATUS_BAR_SEARCH_STUDIO = "status_bar_search_studio"
    const val HOME_HEADER_ENABLED = "home_header_enabled"
    const val HOME_HEADER_AUTOSLIDE = "home_header_autoslide"
    const val HOME_HEADER_INTERVAL = "home_header_interval"
    const val HOME_HEADER_MOTION = "home_header_motion"
    /** Batas tampil rekomendasi per item (minimal dan maksimal) dan lama istirahat (hari). */
    const val HOME_HEADER_SHOW_MIN = "home_header_show_min"
    const val HOME_HEADER_SHOW_MAX = "home_header_show_max"
    const val HOME_HEADER_REST_DAYS = "home_header_rest_days"
    /** Jumlah slot header (5..10), minimal video/lagu, dan ambang segar-ulang setelah di latar (menit; 0 = tidak pernah). */
    const val HOME_HEADER_SLOTS = "home_header_slots"
    const val HOME_HEADER_MIN_VIDEOS = "home_header_min_videos"
    const val HOME_HEADER_MIN_SONGS = "home_header_min_songs"
    const val HOME_HEADER_REFRESH_MIN = "home_header_refresh_min"
    /** Pengaturan Playlist Video (gaya cover bawaan, putar otomatis berikutnya, ulang) dan sesi playlist yang sedang aktif. */
    const val VPL_COVER_STYLE = "vpl_cover_style"
    const val VPL_AUTOPLAY_NEXT = "vpl_autoplay_next"
    const val VPL_REPEAT = "vpl_repeat"
    const val VPL_ACTIVE_SESSION = "vpl_active_session"
    const val VPL_CARD_ORDER = "vpl_card_order"
    /** Pengaturan Media Feed (Tahap F). */
    const val FEED_ENABLED = "feed_enabled"
    const val FEED_PREVIEW = "feed_preview"
    const val FEED_PREVIEW_SEC = "feed_preview_sec"
    const val FEED_COMMUNITY = "feed_community"
    const val FEED_MUSIC = "feed_music"
    const val FEED_SHORTS = "feed_shorts"
    const val FEED_RANDOM_PHOTOS = "feed_random_photos"
    const val FEED_AVOID_DUP = "feed_avoid_dup"
    const val FEED_ORDER = "feed_order"
    const val FEED_FILE_INFO = "feed_file_info"
    const val FEED_MINI_LAYOUT = "feed_mini_layout"
    const val FEED_PREVIEW_FPS = "feed_preview_fps"
    const val FEED_AUTO_REFRESH = "feed_auto_refresh"
    /** Riwayat tampil rekomendasi header (teks "kunci|jumlah|istirahatSampai;..."). */
    const val HOME_FEATURED_HISTORY = "home_featured_history"
    /** Folder yang TIDAK boleh muncul di rekomendasi header (satu kunci per baris; lihat FeaturedFolderRules). */
    const val FEATURED_BLOCKED_FOLDERS = "featured_blocked_folders"
    /** Gaya subtitle global (D-R30): ukuran, warna, latar, jarak bawah. */
    const val SUBTITLE_SIZE = "subtitle_size"
    const val SUBTITLE_COLOR = "subtitle_color"
    const val SUBTITLE_BG = "subtitle_bg"
    const val SUBTITLE_BOTTOM = "subtitle_bottom"
    const val SUBTITLE_FONT = "subtitle_font"
    const val AI_ENABLED = "ai_lyrics_enabled"
    const val AI_ACTIVE_MODEL = "ai_active_model"
    const val AI_DEFAULT_LANGUAGE = "ai_default_language"
    /** "1" = lirik AI hanya dibuat saat ponsel mengisi daya; bawaan mati. */
    const val AI_CHARGING_ONLY = "ai_charging_only"
    /** "0" = jangan jeda saat ponsel panas; bawaan hidup (jeda). */
    const val AI_PAUSE_ON_THERMAL = "ai_pause_on_thermal"
    const val LYRICS_ALIGN = "lyrics_align"
    /** "normal" atau "karaoke"; bawaan normal. Global, tanpa migrasi. */
    const val LYRICS_MODE = "lyrics_mode"
    /** "1" = tampilkan lirik dalam huruf latin (romaji/romanisasi); bawaan mati. Global, tanpa migrasi. */
    const val LYRICS_ROMANIZE = "lyrics_romanize"
    /** Epoch ms backup JSON terakhir yang berhasil ditulis (Phase 10.6). Tidak ikut Backup. */
    const val BACKUP_LAST_AT = "backup_last_at"
    /** "jump" (bawaan) atau "smooth": renderer Karaoke bersama untuk Music Lyrics dan Video Subtitle. Global, hanya cara menggambar. */
    const val KARAOKE_RENDERER = "karaoke_renderer"
    /** "1" = subtitle video tampil per kata (Karaoke); bawaan mati. Global. Hanya cara tampil, subtitle tidak berubah. */
    const val VIDEO_SUBTITLE_KARAOKE = "video_subtitle_karaoke"
    /** "1" = tambah baris Romaji Jepang di bawah subtitle video; bawaan mati. Terpisah dari Romaji lirik. */
    const val VIDEO_SUBTITLE_ROMANIZE = "video_subtitle_romanize"
    private const val LYRICS_OFFSET_PREFIX = "lyrics_offset_ms:"

    /** Kunci geser waktu lirik per lagu (milidetik; positif = lirik muncul lebih lambat). */
    fun lyricsOffset(songId: String): String = LYRICS_OFFSET_PREFIX + songId

    /** Audio eksternal per video (nilai: ExternalAudio.encode); satu kunci per videoId. */
    fun videoExtAudio(videoId: String): String = "video_ext_audio:" + videoId

    /** Penyelarasan audio per video (milidetik, bilangan bulat). */
    fun videoAudioSync(videoId: String): String = "video_audio_sync:" + videoId
}
