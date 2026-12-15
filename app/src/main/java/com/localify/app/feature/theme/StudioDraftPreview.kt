package com.localify.app.feature.theme

import androidx.compose.material3.ColorScheme
import com.localify.app.domain.theme.WallpaperLayer
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Jembatan sempit (bukan renderer/draf baru) dari Theme Studio ke akar aplikasi, hanya berlaku selama rute Studio aktif dan dilepas (null) saat Studio keluar dari komposisi
 * (Batal/Terapkan/kembali), sehingga draf tidak pernah bocor ke halaman lain atau mengubah data tersimpan:
 * - [override]: layer wallpaper dari DRAF (`ResolvedWallpapers.of(draft, ...)`, sama dengan kartu pratinjau) untuk latar root. [Holder] membedakan "tanpa override" (null) dari "override: tanpa wallpaper".
 * - [scheme]: skema warna dari DRAF (mode, Dynamic, aksen, palet; `LocalifyColorSchemes.build`) agar seluruh Studio langsung berganti tampilan tanpa Terapkan.
 */
object StudioDraftPreview {
    class Holder(val layer: WallpaperLayer?)

    val override = MutableStateFlow<Holder?>(null)
    val scheme = MutableStateFlow<ColorScheme?>(null)
}
