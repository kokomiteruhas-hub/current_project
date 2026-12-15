package com.localify.app.feature.video

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import com.localify.app.core.window.windowContainer
import com.localify.app.core.window.windowContent
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.AlignHorizontalRight
import androidx.compose.material.icons.filled.AlignHorizontalLeft
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * Menu yang tersusun di dalam komposisi yang sama (bukan jendela Popup). Dipakai di layar penuh video: Popup adalah jendela baru yang mengambil
 * fokus dan memunculkan navigation bar. Ketuk di luar atau tombol Kembali menutupnya.
 */
@Composable
internal fun BoxScope.InlineMenu(
    visible: Boolean,
    onDismiss: () -> Unit,
    alignment: Alignment,
    top: androidx.compose.ui.unit.Dp,
    start: androidx.compose.ui.unit.Dp = 8.dp,
    minWidth: androidx.compose.ui.unit.Dp = 120.dp,
    end: androidx.compose.ui.unit.Dp = 8.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    androidx.compose.animation.AnimatedVisibility(visible, Modifier.fillMaxSize(), enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)), exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160))) {
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }) {
        Surface(
            Modifier.align(alignment).statusBarsPadding().padding(top = top, start = start, end = end)
                .width(androidx.compose.foundation.layout.IntrinsicSize.Max).widthIn(min = 88.dp, max = 220.dp).pointerInput(Unit) { detectTapGestures { } },
            shape = RoundedCornerShape(12.dp), color = windowContainer(MaterialTheme.colorScheme.surfaceContainerHigh, com.localify.app.domain.ui.WindowRole.OVERLAY), contentColor = windowContent(MaterialTheme.colorScheme.onSurface), tonalElevation = 3.dp, shadowElevation = 8.dp
        ) {
            Column(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max).padding(vertical = 2.dp).heightIn(max = 300.dp).verticalScroll(rememberScrollState())) { content() }
        }
    }
    }
}

/** Baris menu ringkas (tinggi 36 dp) untuk [InlineMenu]. */
@Composable
internal fun MenuRow(text: String, dense: Boolean = false, onClick: () -> Unit) {
    androidx.compose.material3.Text(
        text, style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = if (dense) 12.dp else 14.dp, vertical = if (dense) 4.dp else 6.dp)
    )
}

/** Baris menu dengan saklar on/off yang ringkas. */
@Composable
internal fun MenuSwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.scale(0.7f))
    }
}

/** Baris pilihan (radio) ringkas. */
@Composable
internal fun MenuRadioRow(text: String, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.RadioButton(selected = selected, onClick = null, modifier = Modifier.scale(0.8f))
        androidx.compose.material3.Text(text, Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Baris kotak centang ringkas. */
@Composable
internal fun MenuCheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.scale(0.8f))
        androidx.compose.material3.Text(text, Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Garis pemisah tipis antar-kelompok menu. */
@Composable
internal fun MenuDivider() {
    androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** Judul kelompok di jendela menu. */
@Composable
internal fun MenuSection(title: String) {
    androidx.compose.material3.Text(
        title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
    )
}

/**
 * Baris tombol HUD berbasis ikon: ketuk ikon tombol = jalankan fiturnya; tiga ikon di kanan (atas, bawah, sembunyi) selalu terlihat dan yang terpilih
 * disorot, jadi tempatnya dipilih langsung tanpa teks dan tanpa memutar-mutar.
 */
@Composable
internal fun MenuPlaceRow(
    description: String, leading: @Composable () -> Unit, place: com.localify.app.domain.video.HudPlace,
    onAction: () -> Unit, onSelect: (com.localify.app.domain.video.HudPlace) -> Unit
) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(40.dp).background(androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.08f), androidx.compose.foundation.shape.CircleShape)
                .clickable(onClick = onAction).semantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) { leading() }
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        val content = androidx.compose.material3.LocalContentColor.current
        androidx.compose.foundation.layout.Row(
            Modifier.background(content.copy(alpha = 0.10f), RoundedCornerShape(50)).padding(2.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)
        ) {
            com.localify.app.domain.video.HudPlace.entries.forEach { p ->
                val selected = p == place
                val bg by androidx.compose.animation.animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                    androidx.compose.animation.core.tween(180), label = "placeBg"
                )
                androidx.compose.foundation.layout.Box(
                    Modifier.size(width = 32.dp, height = 32.dp).background(bg, RoundedCornerShape(50)).clickable { onSelect(p) }
                        .semantics { contentDescription = p.label },
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.Icon(
                        when (p) {
                            com.localify.app.domain.video.HudPlace.TOP -> androidx.compose.material.icons.Icons.Default.VerticalAlignTop
                            com.localify.app.domain.video.HudPlace.BOTTOM -> androidx.compose.material.icons.Icons.Default.VerticalAlignBottom
                            com.localify.app.domain.video.HudPlace.HIDDEN -> androidx.compose.material.icons.Icons.Default.VisibilityOff
                        },
                        contentDescription = null, tint = if (selected) MaterialTheme.colorScheme.onPrimary else content, modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Kelompok pengaturan di jendela menu: kartu bergaris halus dengan judul; bila [expanded] diberikan, judul menjadi tombol lipat (minimize) dengan animasi.
 */
@Composable
internal fun MenuGroup(title: String, expanded: Boolean? = null, onToggle: (() -> Unit)? = null, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val tint = androidx.compose.material3.LocalContentColor.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)
            .background(tint.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
            .animateContentSize(androidx.compose.animation.core.tween(200))
            .padding(bottom = 6.dp)
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().then(if (onToggle != null) Modifier.clickable(onClick = onToggle) else Modifier).padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.Text(title, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            if (expanded != null) androidx.compose.material3.Icon(
                if (expanded) androidx.compose.material.icons.Icons.Default.ExpandLess else androidx.compose.material.icons.Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Ciutkan" else "Buka", tint = tint
            )
        }
        if (expanded != false) content()
    }
}

/**
 * Baris tombol HUD yang ringkas: ketuk ikon tombol = jalankan; tiga ikon tunggal di kanan: letak atas/bawah, sisi kiri/kanan (hanya berlaku di baris bawah),
 * dan tampil/sembunyi. Satu ikon per pilihan, ikonnya menunjukkan keadaan sekarang.
 */
@Composable
internal fun MenuHudRow(
    description: String, leading: @Composable () -> Unit, place: com.localify.app.domain.video.HudPlace, side: com.localify.app.domain.video.HudSide,
    onAction: () -> Unit, onTogglePlace: () -> Unit, onToggleSide: () -> Unit, onToggleShown: () -> Unit
) {
    val hidden = place == com.localify.app.domain.video.HudPlace.HIDDEN
    val bottom = place == com.localify.app.domain.video.HudPlace.BOTTOM
    val tint = androidx.compose.material3.LocalContentColor.current
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(38.dp).background(tint.copy(alpha = if (hidden) 0.04f else 0.10f), androidx.compose.foundation.shape.CircleShape)
                .clickable(onClick = onAction).semantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides tint.copy(alpha = if (hidden) 0.4f else 1f)) { leading() } }
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        @Composable fun cell(enabled: Boolean, desc: String, onClick: () -> Unit, icon: androidx.compose.ui.graphics.vector.ImageVector, accent: Boolean = false) {
            androidx.compose.foundation.layout.Box(
                Modifier.size(32.dp).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = desc },
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Icon(
                    icon, contentDescription = null, modifier = Modifier.size(20.dp),
                    tint = if (!enabled) tint.copy(alpha = 0.25f) else if (accent) MaterialTheme.colorScheme.primary else tint
                )
            }
        }
        val icons = androidx.compose.material.icons.Icons.Default
        cell(!hidden, if (bottom) "Di bawah (ketuk: pindah ke atas)" else "Di atas (ketuk: pindah ke bawah)", onTogglePlace,
            if (bottom) icons.VerticalAlignBottom else icons.VerticalAlignTop, accent = !hidden)
        cell(bottom, if (side == com.localify.app.domain.video.HudSide.LEFT) "Sisi kiri (ketuk: kanan)" else "Sisi kanan (ketuk: kiri)", onToggleSide,
            if (side == com.localify.app.domain.video.HudSide.LEFT) icons.AlignHorizontalLeft else icons.AlignHorizontalRight, accent = bottom)
        cell(true, if (hidden) "Tersembunyi (ketuk: tampilkan)" else "Tampil (ketuk: sembunyikan)", onToggleShown,
            if (hidden) icons.VisibilityOff else icons.Visibility, accent = !hidden)
    }
}
