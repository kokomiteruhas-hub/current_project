package com.localify.app.feature.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * HUD sesi Shorts (gaya YouTube Shorts), selalu tampil dan TIDAK ikut auto-hide: bar atas (kembali, "Shorts", mute, ⋯), kolom aksi kanan
 * (Favorit, Simpan ke playlist, Detail), judul kiri bawah, dan garis progres tipis di tepi bawah. Ketuk layar = putar/jeda (ditangani
 * lapisan gestur; HUD ini tidak menangkap ketukan di luar tombolnya) dengan ikon putar/jeda sesaat di tengah.
 */
@Composable
internal fun ShortsHud(
    title: String, flash: Boolean?, positionMs: Long, durationMs: Long,
    muted: Boolean, favorite: Boolean, inPlaylist: Boolean,
    vizOn: Boolean, onViz: () -> Unit, onVizLong: () -> Unit, onEqualizer: () -> Unit, enhanceButton: @Composable () -> Unit,
    onBack: () -> Unit, onMute: () -> Unit, onMore: () -> Unit, onFavorite: () -> Unit, onPlaylist: () -> Unit, onInfo: () -> Unit
) {
    val white = Color.White
    val shadow = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 6f))
    Box(Modifier.fillMaxSize()) {
        // Gradasi atas dan bawah supaya ikon/teks putih terbaca di atas video terang.
        Box(Modifier.fillMaxWidth().height(140.dp).align(Alignment.TopCenter).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))))
        Box(Modifier.fillMaxWidth().height(220.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp).align(Alignment.TopCenter), verticalAlignment = Alignment.CenterVertically) {
            Text("Shorts", Modifier.weight(1f).padding(start = 14.dp), color = white, fontSize = 20.sp, fontWeight = FontWeight.Medium, style = shadow)
            enhanceButton() // Peningkat Video (ikon di bar atas)
            IconButton(onClick = onMute) { Icon(if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp, contentDescription = if (muted) "Nyalakan suara" else "Bisukan", tint = white) }
            IconButton(onClick = onMore) { Icon(Icons.Default.MoreHoriz, contentDescription = "Menu", tint = white) }
        }

        Column(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 8.dp, bottom = 70.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
        ) {
            ActionButton(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorit", if (favorite) Color(0xFFFF4D6A) else white, onFavorite)
            ActionButton(if (inPlaylist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, "Simpan", if (inPlaylist) MaterialTheme.colorScheme.primary else white, onPlaylist)
            ActionButton(Icons.Default.Info, "Detail", white, onInfo)
            // Ketuk = Visualizer ON/OFF, tahan = pengaturan (sama dengan HUD video biasa).
            ActionButton(Icons.Default.GraphicEq, "Visualizer", if (vizOn) MaterialTheme.colorScheme.primary else white, onViz, onVizLong)
            ActionButton(Icons.Default.Equalizer, "Equalizer", white, onEqualizer)
        }

        // Tombol kembali tetap di pojok kanan bawah (konsisten dengan HUD video Localify lainnya).
        IconButton(
            onClick = onBack,
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 10.dp, bottom = 10.dp).size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
        ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = white) }

        Text(
            title, Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 14.dp, end = 84.dp, bottom = 26.dp),
            color = white, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, style = shadow
        )

        // Progres tipis di tepi bawah (tanpa geser; seperti YouTube Shorts).
        val frac = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
        Box(Modifier.align(Alignment.BottomStart).navigationBarsPadding().fillMaxWidth().height(2.dp).background(white.copy(alpha = 0.3f))) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        }

        AnimatedVisibility(flash != null, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.size(76.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Icon(if (flash == true) Icons.Default.PlayArrow else Icons.Default.Pause, contentDescription = null, tint = white, modifier = Modifier.size(44.dp))
            }
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun ActionButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    Column(Modifier.clip(CircleShape).combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = 6.dp, vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(30.dp))
        Text(label, color = Color.White, fontSize = 12.sp, style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 6f)))
    }
}
