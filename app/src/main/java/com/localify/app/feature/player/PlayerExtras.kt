package com.localify.app.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.localify.app.core.util.formatDuration
import com.localify.app.domain.model.SleepTimer

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private val SLEEP_MINUTES = listOf(5, 10, 15, 30, 45, 60)

internal fun speedLabel(speed: Float): String =
    if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"

internal fun sleepStatusText(timer: SleepTimer): String? = when (timer) {
    SleepTimer.Off -> null
    SleepTimer.EndOfTrack -> "Timer tidur: berhenti di akhir lagu"
    is SleepTimer.Countdown -> "Timer tidur: ${formatDuration(timer.remainingMs)} lagi"
}

@Composable
internal fun SpeedMenu(speed: Float, onSelect: (Float) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text(speedLabel(speed)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { com.localify.app.core.window.ImmersivePopupEffect()
            SPEEDS.forEach { option ->
                DropdownMenuItem(
                    text = { Text(if (option == speed) "✓ ${speedLabel(option)}" else speedLabel(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}

@Composable
internal fun SleepTimerMenu(
    timer: SleepTimer,
    onMinutes: (Int) -> Unit,
    onEndOfTrack: () -> Unit,
    onCancel: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val active = timer != SleepTimer.Off
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.Default.Timer,
                contentDescription = "Timer tidur",
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { com.localify.app.core.window.ImmersivePopupEffect()
            if (active) {
                DropdownMenuItem(text = { Text("Matikan timer") }, onClick = { expanded = false; onCancel() })
            }
            SLEEP_MINUTES.forEach { minutes ->
                DropdownMenuItem(text = { Text("$minutes menit") }, onClick = { expanded = false; onMinutes(minutes) })
            }
            DropdownMenuItem(text = { Text("Akhir lagu") }, onClick = { expanded = false; onEndOfTrack() })
        }
    }
}
