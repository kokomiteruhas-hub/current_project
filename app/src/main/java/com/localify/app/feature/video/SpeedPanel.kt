package com.localify.app.feature.video

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localify.app.domain.video.PlaybackSpeeds
import kotlinx.coroutines.delay

private val DOT_PRESETS = listOf(0.25f, 0.5f, 1f, 2f, 4f)

/** Jarak dari bawah bilah status ke atas panel: tinggi header (48 dp) + baris alat (48 dp) layar penuh, ditambah celah kecil. */
private val SPEED_PANEL_TOP = 100.dp

/**
 * Panel kecepatan ala MX Player di bagian bawah layar penuh: tombol -/+ (langkah 0,05x), kotak nilai (ketuk untuk mengetik angka), slider dengan titik di
 * preset (0,25/0,5/1/2/4), dan tombol atur ulang ke 1,00x. Ketuk di luar panel atau Kembali menutupnya. Slider diterapkan setelah jeda singkat agar tidak
 * membebani pemutar selagi digeser.
 */
@Composable
internal fun BoxScope.SpeedPanel(visible: Boolean, speed: Float, onSpeed: (Float) -> Unit, bottomInset: androidx.compose.ui.unit.Dp = 100.dp, onHeight: (Int) -> Unit = {}, onDismiss: () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(visible, Modifier.fillMaxSize(), enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)), exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160))) {
    BackHandler(onBack = onDismiss)
    // Nilai lokal mengikuti jari seketika dan diterapkan ke pemutar pada SETIAP langkah (0,05x), tanpa jeda dan tanpa menunggu jari dilepas.
    // Nilai dari pemutar (speed) hanya menyinkronkan tampilan saat tidak sedang digeser, supaya balasan lambat tidak menarik slider mundur.
    var value by remember { mutableFloatStateOf(speed) }
    var dragging by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(speed) { if (!dragging) value = speed }
    fun apply(v: Float) { val s = PlaybackSpeeds.snap(v); if (s != value) { value = s; onSpeed(s) } }
    val label = { v: Float -> "%.2fx".format(java.util.Locale.getDefault(), v) }
    fun commit() {
        text.trim().replace(',', '.').toFloatOrNull()?.let { apply(it) }
        editing = false
    }
    val panel = com.localify.app.core.window.overlayPanelColors()
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }) {
        // Satu baris ringkas (sekitar 52 dp): [-] [nilai] ---slider--- [+] [atur ulang]. Diletakkan di bagian tengah-atas layar, tepat di bawah baris alat
        // (tombol kecepatan), supaya tidak menutupi header, baris alat, bilah waktu, maupun kontrol bawah. Lebar dibatasi dan ditengahkan di layar lebar.
        Row(
            // Di atas HUD bawah (bilah waktu + kontrol bawah): tinggi blok itu ([bottomInset]) diukur oleh pemanggil, jadi tidak pernah menutupi HUD.
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 8.dp).widthIn(max = 560.dp).fillMaxWidth().onSizeChanged { onHeight(it.height) }
                .padding(horizontal = 8.dp).background(panel.bg, RoundedCornerShape(12.dp))
                .pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            RoundButton(Icons.Default.Remove, "Kurangi") { apply(value - PlaybackSpeeds.STEP) }
            Row(
                Modifier.background(panel.inner, RoundedCornerShape(8.dp)).clickable { text = label(value).removeSuffix("x"); editing = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (editing) {
                    BasicTextField(
                        value = text, onValueChange = { text = it }, singleLine = true,
                        textStyle = TextStyle(color = panel.fg, fontSize = 16.sp),
                        cursorBrush = SolidColor(panel.fg),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { commit() }),
                        modifier = Modifier.size(width = 44.dp, height = 22.dp)
                    )
                    Text("x", color = panel.fg, fontSize = 16.sp)
                } else {
                    Text(label(value), color = panel.fg, fontSize = 16.sp, maxLines = 1)
                }
            }
            Box(Modifier.weight(1f).height(32.dp), contentAlignment = Alignment.Center) {
                Slider(
                    value = value, onValueChange = { dragging = true; apply(it) },
                    onValueChangeFinished = { dragging = false; onSpeed(value) },
                    valueRange = PlaybackSpeeds.MIN..PlaybackSpeeds.MAX, modifier = Modifier.fillMaxWidth()
                )
                // Titik di preset, di atas jalur slider (lebar jalur = lebar dikurangi 10 dp di tiap ujung seperti Slider M3).
                Canvas(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 10.dp)) {
                    for (p in DOT_PRESETS) {
                        val x = size.width * (p - PlaybackSpeeds.MIN) / (PlaybackSpeeds.MAX - PlaybackSpeeds.MIN)
                        drawCircle(panel.fg.copy(alpha = 0.85f), radius = 2.dp.toPx(), center = Offset(x, size.height / 2f))
                    }
                }
            }
            RoundButton(Icons.Default.Add, "Tambah") { apply(value + PlaybackSpeeds.STEP) }
            RoundButton(Icons.Default.Refresh, "Atur ulang ke 1x") { apply(1f) }
        }
    }
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    val p = com.localify.app.core.window.overlayPanelColors()
    IconButton(onClick = onClick, modifier = Modifier.size(34.dp).background(p.inner, CircleShape)) {
        Icon(icon, contentDescription = description, tint = p.fg, modifier = Modifier.size(18.dp))
    }
}
