package com.localify.app.domain.theme

/**
 * Wallpaper Sedang Diputar dari artwork lagu: artwork hanya menentukan GAMBAR; seluruh efek (blur, kecerahan, saturasi, opacity, zoom, posisi, mode pas, scrim otomatis)
 * tetap berasal dari konfigurasi Theme Studio (preset aktif) lewat [WallpaperLayer.spec]. Tidak ada pengaturan efek kedua. Murni (dites JVM).
 */
object NowPlayingArtwork {
    /**
     * Spec efek untuk artwork bila Theme Studio tidak punya wallpaper yang berlaku untuk halaman ini: spec latar halaman Sedang Diputar bila memilih wallpaper, selain itu spec global
     * (aturan yang sama dengan [ResolvedWallpapers.forPage]); semuanya dijepit. Bila Theme Studio punya wallpaper yang berlaku, pemanggil memakai spec lapisan itu langsung.
     */
    fun effectSpec(preset: ThemePreset): BackgroundSpec {
        val page = preset.pages[PageKey.NOW_PLAYING]?.takeIf { it.wallpaperId != null }
        return (page ?: preset.global).clamped()
    }

    /** ID lapisan artwork: path + waktu ubah berkas, sehingga artwork yang diganti pada lagu yang sama (path sama) dikenali sebagai gambar baru, dan yang sama tidak diproses ulang. */
    fun layerId(path: String, lastModified: Long): String = "art:$lastModified:$path"

    /** Lapisan artwork dengan efek [spec] dari Theme Studio. [luma]/[width]/[height] dari pembacaan artwork (untuk scrim otomatis dan zoom/posisi). */
    fun layer(path: String, lastModified: Long, luma: Float, width: Int, height: Int, spec: BackgroundSpec): WallpaperLayer =
        WallpaperLayer(layerId(path, lastModified), luma.coerceIn(0f, 1f), spec.fit, spec.clamped(), width, height, sourcePath = path)
}
