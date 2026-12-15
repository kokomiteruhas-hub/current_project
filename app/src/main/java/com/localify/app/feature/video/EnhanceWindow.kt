package com.localify.app.feature.video

import androidx.compose.material.icons.filled.AutoAwesome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.domain.video.EnhanceConfig
import com.localify.app.domain.video.EnhancePreset
import com.localify.app.playback.enhance.VideoEnhanceController
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class EnhanceViewModel @Inject constructor(private val controller: VideoEnhanceController) : ViewModel() {
    val config = controller.config
    fun update(transform: (EnhanceConfig) -> EnhanceConfig) = controller.update(transform)
}

/**
 * Jendela pengaturan Video Enhancement: memakai [VideoMenuWindow] (jendela mengambang Localify: transparansi pengguna, tombol tutup, dua kolom di layar lebar, mengikuti
 * immersive). Tata letak ringkas: satu baris per efek (nama, nilai, sakelar kecil) dan slider tipis hanya saat efek menyala. Video tetap berjalan; setiap sakelar dan slider
 * berlaku langsung pada gambar dan tersimpan otomatis.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun EnhanceWindow(onDismiss: () -> Unit, sampleThumbnail: suspend () -> String? = { null }, vm: EnhanceViewModel = hiltViewModel()) {
    val c by vm.config.collectAsStateWithLifecycle()
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val landscape = cfg.screenWidthDp > cfg.screenHeightDp
    val effects: @Composable () -> Unit = {
            MenuGroup("Efek") {
                EffectLine("Sharpening", c.sharpen.on, "${(c.sharpen.amount * 100).roundToInt()}") { on -> vm.update { it.withSharpen(it.sharpen.copy(on = on)) } }
                if (c.sharpen.on) CompactSlider(c.sharpen.amount, 0f..1f) { v -> vm.update { it.withSharpen(it.sharpen.copy(amount = v)) } }
                EffectLine("Denoise", c.denoise.on, "${(c.denoise.amount * 100).roundToInt()}") { on -> vm.update { it.withDenoise(it.denoise.copy(on = on)) } }
                if (c.denoise.on) CompactSlider(c.denoise.amount, 0f..1f) { v -> vm.update { it.withDenoise(it.denoise.copy(amount = v)) } }
                EffectLine("Contrast", c.contrast.on, "${(c.contrast.amount * 100).roundToInt()}") { on -> vm.update { it.withContrast(it.contrast.copy(on = on)) } }
                if (c.contrast.on) CompactSlider(c.contrast.amount, 0f..1f) { v -> vm.update { it.withContrast(it.contrast.copy(amount = v)) } }
                EffectLine("Warna (vibrance)", c.color.on, "${(c.color.amount * 100).roundToInt()}") { on -> vm.update { it.withColor(it.color.copy(on = on)) } }
                if (c.color.on) CompactSlider(c.color.amount, 0f..1f) { v -> vm.update { it.withColor(it.color.copy(amount = v)) } }
                EffectLine("Brightness & Gamma", c.bgOn, "") { on -> vm.update { it.withBg(on = on) } }
                if (c.bgOn) {
                    SliderLabel("Brightness ${(c.brightness * 100).roundToInt()}")
                    CompactSlider(c.brightness, -1f..1f) { v -> vm.update { it.withBg(brightness = v) } }
                    SliderLabel("Gamma ${String.format(Locale.US, "%.2f", c.gamma)}")
                    CompactSlider(c.gamma, EnhanceConfig.GAMMA_MIN..EnhanceConfig.GAMMA_MAX) { v -> vm.update { it.withBg(gamma = v) } }
                }
            }
    }
    VideoMenuWindow(
        onDismiss = onDismiss, title = "Peningkat video", rightPinned = landscape, // landscape: sampel tetap di tempat, hanya kolom efek yang menggulir
        // Landscape (dua kolom): kiri = pengaktif + preset + efek, kanan = sampel yang selalu terlihat. Potret (satu kolom): pengaktif + preset, sampel, lalu efek.
        right = {
            if (landscape) MenuGroup("Sampel") { EnhanceSample(c, sampleThumbnail, landscape = true) } else effects()
        },
        left = {
            MenuGroup("Peningkat video") {
                EffectLine("Aktifkan", c.master, "") { on -> vm.update { it.withMaster(on) } }
                Text(
                    if (c.master && !c.isActive) "Belum ada efek yang dinyalakan." else "Hanya memengaruhi tampilan; berkas tidak diubah. Video HDR tidak diproses.",
                    Modifier.padding(horizontal = 14.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(Modifier.padding(horizontal = 10.dp, vertical = 4.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    EnhancePreset.entries.forEach { p ->
                        FilterChip(
                            selected = c.preset == p, onClick = { vm.update { it.applyPreset(p) } },
                            label = { Text(p.label, style = MaterialTheme.typography.labelMedium) }, modifier = Modifier.height(30.dp)
                        )
                    }
                    TextButton(onClick = { vm.update { it.reset() } }, Modifier.height(30.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                        Text("Reset", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (landscape) effects() else MenuGroup("Sampel") { EnhanceSample(c, sampleThumbnail, landscape = false) }
        }
    )
}

/** Baris ringkas: nama, nilai (opsional), dan sakelar yang diperkecil (sama seperti [MenuSwitchRow]). */
@Composable
private fun EffectLine(title: String, on: Boolean, value: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        if (on && value.isNotEmpty()) Text(value, Modifier.padding(end = 2.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Switch(checked = on, onCheckedChange = onChange, modifier = Modifier.scale(0.7f).height(28.dp))
    }
}

@Composable
private fun SliderLabel(text: String) {
    Text(text, Modifier.padding(horizontal = 14.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Slider tipis (tinggi 28 dp) untuk intensitas. */
@Composable
private fun CompactSlider(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(28.dp))
}

/**
 * Tombol HUD Video Enhancement (sama seperti Visualizer): KETUK = peningkat ON/OFF, TAHAN = buka pengaturan ([onOpenSettings]). Ikon berwarna aksen selama efek
 * benar-benar aktif; bila dinyalakan tanpa efek aktif muncul petunjuk untuk menahan ikon.
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal fun EnhanceHudButton(onOpenSettings: () -> Unit, iconMod: Modifier, ic: Modifier, activeTint: androidx.compose.ui.graphics.Color, idleTint: androidx.compose.ui.graphics.Color, enabled: () -> Boolean = { true }, vm: EnhanceViewModel = hiltViewModel()) {
    val c by vm.config.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.foundation.layout.Box(
        iconMod.defaultMinSize(40.dp, 40.dp).clip(androidx.compose.foundation.shape.CircleShape).combinedClickable(
            onClickLabel = "Peningkat video hidup/mati", onLongClickLabel = "Pengaturan peningkat video",
            onClick = {
                if (!enabled()) return@combinedClickable
                val turnOn = !c.master
                vm.update { it.withMaster(turnOn) }
                if (turnOn && !c.copy(master = true).isActive) android.widget.Toast.makeText(ctx, "Belum ada efek aktif: tahan ikon untuk pengaturan", android.widget.Toast.LENGTH_SHORT).show()
            },
            onLongClick = { if (enabled()) onOpenSettings() }
        ),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.AutoAwesome, contentDescription = "Peningkat video", modifier = ic, tint = if (c.isActive) activeTint else idleTint)
    }
}

/**
 * Sampel perubahan: thumbnail video yang sedang dibuka, kiri "Asli" dan kanan "Hasil" (perkiraan CPU dengan rumus yang sama seperti shader, [com.localify.app.domain.video.EnhanceSample]).
 * Berubah langsung mengikuti sakelar/slider/preset; dihitung di luar main thread dan dibatalkan bila pengaturan berubah lagi. Tidak memengaruhi pemutaran.
 */
@Composable
private fun EnhanceSample(c: EnhanceConfig, thumbnailPath: suspend () -> String?, landscape: Boolean) {
    val base by androidx.compose.runtime.produceState<SampleBase?>(null) {
        value = withContext(Dispatchers.IO) {
            val path = runCatching { thumbnailPath() }.getOrNull() ?: return@withContext null
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(path, it) }
                var sample = 1; while (bounds.outWidth / (sample * 2) >= SAMPLE_WIDTH) sample *= 2
                val raw = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@runCatching null
                val scale = SAMPLE_WIDTH.toFloat() / raw.width
                val bmp = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(raw, SAMPLE_WIDTH, (raw.height * scale).toInt().coerceAtLeast(1), true) else raw
                val px = IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
                SampleBase(px, bmp.width, bmp.height)
            }.getOrNull()
        }
    }
    val params = if (c.master) c.params() else com.localify.app.domain.video.EnhanceParams()
    val before = base
    if (before == null) {
        Text("Sampel tidak tersedia (tidak ada thumbnail video).", Modifier.padding(horizontal = 14.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val beforeImg = remember(before) { before.toImage(before.px) }
    val after by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, before, params) {
        value = withContext(Dispatchers.Default) { before.toImage(com.localify.app.domain.video.EnhanceSample.apply(before.px, before.w, before.h, params)) }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Asli" to beforeImg, "Hasil" to (after ?: beforeImg)).forEach { (label, img) ->
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.foundation.Image(
                    img, contentDescription = label, contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().then(if (landscape) Modifier.heightIn(max = SAMPLE_LANDSCAPE_HEIGHT) else Modifier).aspectRatio(before.w.toFloat() / before.h)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(androidx.compose.ui.graphics.Color.Black)
                )
            }
        }
    }
    Text(
        if (params.mask == 0) "Belum ada efek yang aktif: sampel Hasil sama dengan Asli." else "Perkiraan pada thumbnail; hasil di video bisa sedikit berbeda. Video HDR tidak diproses.",
        Modifier.padding(horizontal = 14.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private const val SAMPLE_WIDTH = 360
private val SAMPLE_LANDSCAPE_HEIGHT = 300.dp

private class SampleBase(val px: IntArray, val w: Int, val h: Int) {
    fun toImage(pixels: IntArray): androidx.compose.ui.graphics.ImageBitmap =
        android.graphics.Bitmap.createBitmap(pixels, w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}
