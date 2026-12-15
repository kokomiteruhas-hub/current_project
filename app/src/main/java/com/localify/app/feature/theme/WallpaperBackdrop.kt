package com.localify.app.feature.theme

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import com.localify.app.domain.theme.BoxBlur
import com.localify.app.domain.theme.WallpaperRender
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.localify.app.core.window.isThemeDark
import com.localify.app.data.theme.ThemeRepository
import com.localify.app.data.theme.WallpaperStore
import com.localify.app.domain.theme.ResolvedWallpapers
import com.localify.app.domain.theme.WallpaperFit
import com.localify.app.domain.theme.WallpaperLayer
import com.localify.app.domain.theme.WallpaperScrim
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * Wallpaper yang SEDANG BERLAKU (preset aktif): global dan per halaman, sudah divalidasi (ada di indeks DAN berkas fisik dapat dipakai; yang tidak valid jatuh ke
 * global lalu ke tema). Tidak ada state tema kedua: diturunkan dari [ThemeRepository]. Pemeriksaan berkas berjalan di IO dan di-memo per id (berkas tidak berubah setelah impor).
 */
@HiltViewModel
class WallpaperLayerViewModel @Inject constructor(repository: ThemeRepository, @ApplicationContext context: android.content.Context) : ViewModel() {
    private val usableMemo = ConcurrentHashMap<String, Boolean>()

    /** Spec efek Theme Studio untuk artwork Sedang Diputar (satu sumber: preset aktif); dipakai hanya bila tidak ada wallpaper Theme Studio yang berlaku. */
    val artworkSpec: StateFlow<com.localify.app.domain.theme.BackgroundSpec> = repository.config.map { com.localify.app.domain.theme.NowPlayingArtwork.effectSpec(it.active()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.localify.app.domain.theme.BackgroundSpec())

    val resolved: StateFlow<ResolvedWallpapers> = combine(repository.config, repository.wallpapers) { cfg, index ->
        ResolvedWallpapers.of(cfg.active(), index) { id -> usableMemo.getOrPut(id) { WallpaperStore.isUsable(context, id) } }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, ResolvedWallpapers.NONE)
}

@Composable
fun rememberResolvedWallpapers(): ResolvedWallpapers = hiltViewModel<WallpaperLayerViewModel>().resolved.collectAsStateWithLifecycle().value

/**
 * Latar: warna latar tema + wallpaper (dari berkas salinan internal; sumber tidak pernah disentuh) + scrim berwarna latar tema dengan opasitas otomatis per wallpaper.
 * [layer] null = hanya warna latar. Penyesuaian dari `layer.spec` (10.1d-2A): zoom/posisi (graphicsLayer, tanpa tepi kosong), saturasi+kecerahan (satu ColorMatrix),
 * opacity (alpha gambar), blur (API 31+: `Modifier.blur`/RenderEffect GPU; API 26-30: bitmap kecil di-box-blur lewat [BoxBlurTransformation], di-upscale GPU) dan scrim dari
 * luma efektif. Spec default = tanpa modifier/filter tambahan (tampilan identik versi lama). FILL = menutup layar dengan pemotongan; FIT = utuh.
 * Perpindahan antar wallpaper (ID berbeda) atau ke/dari tanpa wallpaper memudar dalam SATU Crossfade; perubahan spec pada ID yang sama diterapkan langsung tanpa
 * memudar (siap untuk slider live). Berkas tak terbaca = warna latar saja. Dipakai layer di belakang Scaffold dan kartu pratinjau Studio.
 */
@Composable
fun WallpaperBackdrop(layer: WallpaperLayer?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val dark = isThemeDark()
    // Crossfade berkunci ID: layer terakhir tiap ID dicatat agar sisi yang memudar keluar tetap memakai spec-nya sendiri.
    // Dibatasi 3 entri (layer sekarang + yang sedang memudar): ID artwork berganti tiap lagu, jadi peta tidak boleh tumbuh tanpa batas.
    val seen = remember { object : LinkedHashMap<String, WallpaperLayer>() { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, WallpaperLayer>) = size > 3 } }
    layer?.let { seen[it.id] = it }
    Box(modifier.background(cs.background)) {
        Crossfade(targetState = layer?.id, animationSpec = tween(250), label = "wallpaper") { id ->
            val l = id?.let { seen[it] }
            if (l != null) WallpaperImage(l, ctx, cs.background.toArgb(), cs.onSurfaceVariant.toArgb(), dark)
        }
    }
}

@Composable
private fun WallpaperImage(l: WallpaperLayer, ctx: android.content.Context, background: Int, onBackgroundVariant: Int, dark: Boolean) {
    val spec = l.spec
    val nativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurDp = WallpaperRender.blurDp(spec)
    val fallbackRadius = if (nativeBlur) 0 else WallpaperRender.fallbackRadiusPx(spec.blur)
    val matrix = remember(spec.saturation, spec.brightness) { WallpaperRender.colorMatrix(spec)?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }
    val scrim = remember(l.luma, spec.brightness, spec.opacity, dark, background, onBackgroundVariant) {
        val bgLuma = com.localify.app.domain.theme.ThemeColorLogic.luminance(background).toFloat()
        WallpaperScrim.alpha(WallpaperRender.effectiveLuma(l.luma, spec, bgLuma), dark, background, onBackgroundVariant)
    }
    val identity = spec.zoom == 1f && spec.offsetX == 0f && spec.offsetY == 0f
    val boxMod = Modifier.fillMaxSize().clipToBounds().then(if (nativeBlur && spec.blur > 0) Modifier.blur(blurDp.dp, BlurredEdgeTreatment.Rectangle) else Modifier)
    // Opacity = alpha pada GRUP (gambar + scrim) di atas warna latar tema: kekuatan wallpaper = opacity x (1 - scrim), linear dan monoton (0% = tidak terlihat, 100% = penuh, scrim tetap menjaga keterbacaan). Default 100% tanpa lapisan tambahan.
    val groupAlpha = WallpaperRender.opacityFactor(spec)
    Box(Modifier.fillMaxSize().then(if (groupAlpha < 1f) Modifier.graphicsLayer { alpha = groupAlpha; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen } else Modifier)) {
        Box(boxMod) {
            val request = remember(l.id, fallbackRadius) {
                coil.request.ImageRequest.Builder(ctx).data(l.sourcePath?.let { java.io.File(it) } ?: WallpaperStore.imageFile(ctx, l.id)).crossfade(false).apply {
                    if (fallbackRadius > 0) { size(WallpaperRender.FALLBACK_SIDE); transformations(BoxBlurTransformation(fallbackRadius)) }
                }.build()
            }
            coil.compose.AsyncImage(
                model = request, contentDescription = null, colorFilter = matrix,
                contentScale = if (l.fit == WallpaperFit.FIT) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(
                    if (identity) Modifier else Modifier.graphicsLayer {
                        val x = WallpaperRender.transform(spec, size.width, size.height, l.width, l.height)
                        scaleX = x.scale; scaleY = x.scale; translationX = x.tx; translationY = x.ty
                    }
                )
            )
        }
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(background).copy(alpha = scrim)))
    }
}

/**
 * Cadangan blur API 26-30 (RenderEffect tidak ada): bitmap sudah didecode kecil (sisi <= [WallpaperRender.FALLBACK_SIDE], memori < 1 MB), di-box-blur di CPU
 * (3 lintasan, tepi dijepit) di dispatcher Coil, hasilnya di-cache Coil per radius, lalu diperbesar oleh GPU. Tidak mengubah berkas sumber.
 */
private class BoxBlurTransformation(private val radius: Int) : coil.transform.Transformation {
    override val cacheKey: String = WallpaperRender.fallbackKey(radius)
    override suspend fun transform(input: Bitmap, size: coil.size.Size): Bitmap {
        val w = input.width; val h = input.height
        val px = IntArray(w * h); input.getPixels(px, 0, w, 0, 0, w, h)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(BoxBlur.blur(px, w, h, radius), 0, w, 0, 0, w, h)
        return out
    }
}

/** Hasil pembacaan satu artwork (validasi + data untuk scrim/transformasi); di-memo kecil agar lagu yang sama tidak dibaca ulang. */
private class ArtworkInfo(val id: String, val path: String, val lastModified: Long, val luma: Float, val width: Int, val height: Int)

private object ArtworkInfoCache {
    private val cache = object : LinkedHashMap<String, ArtworkInfo?>(16, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ArtworkInfo?>) = size > 16 }

    /** null = artwork tidak valid (tidak ada, kosong, tidak bisa didecode): pemanggil jatuh ke wallpaper Theme Studio. Berjalan di IO. */
    @Synchronized
    fun load(path: String): ArtworkInfo? {
        val f = java.io.File(path)
        val id = com.localify.app.domain.theme.NowPlayingArtwork.layerId(path, f.lastModified())
        if (cache.containsKey(id)) return cache[id]
        val info = runCatching {
            if (!f.isFile || f.length() <= 0L) return@runCatching null
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(path, o)
            if (o.outWidth <= 0 || o.outHeight <= 0) return@runCatching null
            // Contoh kecil (sisi >= 32 px) sekaligus membuktikan artwork bisa didecode dan memberi rata-rata luminans untuk scrim; langsung dilepas.
            val sample = com.localify.app.domain.theme.WallpaperLogic.sampleSize(o.outWidth, o.outHeight, 32)
            val bmp = android.graphics.BitmapFactory.decodeFile(path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@runCatching null
            try {
                val px = IntArray(bmp.width * bmp.height); bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                var sum = 0.0
                for (c in px) sum += (0.2126 * ((c shr 16) and 0xFF) + 0.7152 * ((c shr 8) and 0xFF) + 0.0722 * (c and 0xFF)) / 255.0
                ArtworkInfo(id, path, f.lastModified(), (sum / px.size).toFloat().coerceIn(0f, 1f), o.outWidth, o.outHeight)
            } finally { bmp.recycle() }
        }.getOrNull()
        cache[id] = info
        return info
    }
}

/**
 * Latar layar Sedang Diputar: artwork lagu (bila [artworkPath] valid) sebagai gambar, dengan efek/scrim Theme Studio yang SAMA (spec wallpaper Theme Studio yang berlaku, atau spec preset aktif bila belum
 * ada wallpaper). Artwork tidak ada/rusak -> wallpaper Theme Studio (perilaku lama). Pembacaan artwork di IO; berganti lagu membatalkan pembacaan lama (hasil lama tidak menimpa yang baru) dan gambar
 * sebelumnya dipertahankan sampai yang baru siap (tanpa kedip). Kunci = path + waktu ubah: lagu/seek/putar ulang yang sama tidak membaca ulang.
 */
@Composable
fun rememberNowPlayingLayer(artworkPath: String?): WallpaperLayer? {
    val vm = hiltViewModel<WallpaperLayerViewModel>()
    val resolved = vm.resolved.collectAsStateWithLifecycle().value
    val presetSpec = vm.artworkSpec.collectAsStateWithLifecycle().value
    val themeLayer = resolved.forPage(com.localify.app.domain.theme.PageKey.NOW_PLAYING)
    val info = androidx.compose.runtime.produceState<ArtworkInfo?>(null, artworkPath) {
        value = if (artworkPath == null) null else kotlinx.coroutines.withContext(Dispatchers.IO) { ArtworkInfoCache.load(artworkPath) }
    }.value
    val spec = themeLayer?.spec ?: presetSpec
    return remember(info, spec, themeLayer) {
        info?.let { com.localify.app.domain.theme.NowPlayingArtwork.layer(it.path, it.lastModified, it.luma, it.width, it.height, spec) } ?: themeLayer
    }
}
