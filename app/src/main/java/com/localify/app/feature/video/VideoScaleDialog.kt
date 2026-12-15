package com.localify.app.feature.video

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaCodecList
import android.os.BatteryManager
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.localify.app.domain.video.VideoAspectPreset
import com.localify.app.domain.video.VideoScaleMode
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Dialog "Perbesaran Video" ala MX Player: Pas ke Layar, Rentangkan, Potong, 100%, Kostum (dengan pilihan rasio). */
@Composable
fun VideoScaleDialog(
    mode: VideoScaleMode,
    aspect: VideoAspectPreset,
    onSelect: (VideoScaleMode, VideoAspectPreset) -> Unit,
    onDismiss: () -> Unit
) {
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Perbesaran Video") },
        text = {
            Column {
                VideoScaleMode.entries.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(m, aspect) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = mode == m, onClick = { onSelect(m, aspect) })
                        Text(m.label)
                    }
                }
                if (mode == VideoScaleMode.CUSTOM) {
                    Text("Rasio layar", Modifier.padding(top = 8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoAspectPreset.entries.forEach { p ->
                            FilterChip(selected = aspect == p, onClick = { onSelect(mode, p) }, label = { Text(p.label) })
                        }
                    }
                    Text("Cubit layar penuh untuk memperbesar/memperkecil bebas.", Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

/** Perkiraan jenis dekoder untuk header: "HW" bila dekoder pertama untuk codec itu berakselerasi perangkat keras. */
internal fun decoderLabel(mime: String?): String {
    if (mime == null) return ""
    val first = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        .firstOrNull { !it.isEncoder && it.supportedTypes.any { t -> t.equals(mime, ignoreCase = true) } } ?: return "SW"
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        if (first.isHardwareAccelerated) "HW" else "SW"
    } else {
        if (first.name.startsWith("OMX.google.") || first.name.startsWith("c2.android.")) "SW" else "HW"
    }
}

@Composable
internal fun rememberBatteryPercent(): Int {
    val ctx = LocalContext.current
    var percent by remember { mutableIntStateOf(readBattery(ctx)) }
    LaunchedEffect(Unit) { while (true) { percent = readBattery(ctx); delay(30_000) } }
    return percent
}

private fun readBattery(ctx: Context): Int {
    val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return -1
    val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    return if (level < 0 || scale <= 0) -1 else level * 100 / scale
}

@Composable
internal fun rememberClock(): String {
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var text by remember { mutableStateOf(fmt.format(Date())) }
    LaunchedEffect(Unit) { while (true) { text = fmt.format(Date()); delay(15_000) } }
    return text
}
