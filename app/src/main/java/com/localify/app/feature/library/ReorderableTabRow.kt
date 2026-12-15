package com.localify.app.feature.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.layout.positionInParent
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.localify.app.core.design.Spacing
import com.localify.app.domain.library.LibraryTabId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Baris tab Your Library yang bisa digulir mendatar DAN diurutkan ulang: tekan-tahan sebuah tab untuk mengangkatnya, lalu geser ke kiri/kanan; tab lain
 * bergeser halus mengikuti. Mendekati tepi layar menggulir otomatis. Ketukan biasa tetap membuka tab, dan geseran sebelum tekan-tahan tetap menggulir.
 * Urutan baru dilaporkan lewat [onReorder] saat jari dilepas (disimpan permanen oleh pemanggil).
 *
 * Teknik: tata letak Row mengikuti urutan kerja; perpindahan posisi tab lain dianimasikan (FLIP: selisih posisi lama dan baru dianimasikan ke nol),
 * sedangkan tab yang diangkat mengikuti jari lewat translasi.
 */
@Composable
fun ReorderableTabRow(
    order: List<LibraryTabId>,
    selected: LibraryTabId,
    onSelect: (LibraryTabId) -> Unit,
    onReorder: (List<LibraryTabId>) -> Unit,
    modifier: Modifier = Modifier
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val gapPx = with(density) { Spacing.sm.toPx() }
    val edgePx = with(density) { 56.dp.toPx() }
    val padPx = with(density) { Spacing.md.toPx() }

    var working by remember(order) { mutableStateOf(order) }
    val widths = remember { mutableStateMapOf<LibraryTabId, Int>() }
    val lefts = remember { mutableStateMapOf<LibraryTabId, Float>() }
    var viewport by remember { mutableStateOf(0) }
    var dragged by remember { mutableStateOf<LibraryTabId?>(null) }
    var dragLeft by remember { mutableStateOf(0f) } // sisi kiri tab yang diangkat di koordinat isi (px)
    var suppressClick by remember { mutableStateOf(false) }

    // Posisi kiri sebuah indeks pada urutan [list] dari lebar yang sudah terukur.
    fun leftOf(list: List<LibraryTabId>, index: Int): Float {
        var x = padPx
        for (i in 0 until index) x += (widths[list[i]] ?: 0) + gapPx
        return x
    }

    fun reorderTo(tab: LibraryTabId) {
        val w = (widths[tab] ?: return).toFloat()
        val center = dragLeft + w / 2f
        val others = working.filter { it != tab }
        var x = padPx
        var insertAt = 0
        for ((i, o) in others.withIndex()) {
            val ow = (widths[o] ?: 0).toFloat()
            if (x + ow / 2f < center) insertAt = i + 1
            x += ow + gapPx
        }
        val current = working.indexOf(tab)
        if (insertAt != current) working = LibraryTabId.move(working, current, insertAt)
    }

    Row(
        modifier.fillMaxWidth().onSizeChanged { viewport = it.width }.horizontalScroll(scroll).padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        working.forEach { tab ->
            key(tab) {
                val anim = remember { Animatable(0f) }
                var lastLeft by remember { mutableStateOf<Float?>(null) }
                val isDragged = dragged == tab
                Box(
                    Modifier
                        .zIndex(if (isDragged) 1f else 0f)
                        .onSizeChanged { widths[tab] = it.width }
                        .onGloballyPositioned { c ->
                            val x = c.positionInParent().x
                            lefts[tab] = x
                            val prev = lastLeft
                            // FLIP: posisi tata letak berubah (tab lain bergeser) -> mulai dari selisih lama lalu animasikan ke nol. Tab yang diangkat tidak dianimasikan.
                            if (prev != null && prev != x && !isDragged) scope.launch { anim.snapTo(anim.value + (prev - x)); anim.animateTo(0f, spring(stiffness = 500f)) }
                            lastLeft = x
                        }
                        .graphicsLayer {
                            translationX = if (isDragged) dragLeft - (lefts[tab] ?: dragLeft) else anim.value
                            val s = if (isDragged) 1.08f else 1f
                            scaleX = s; scaleY = s
                            shadowElevation = if (isDragged) 14.dp.toPx() else 0f
                            alpha = if (isDragged) 0.96f else 1f
                        }
                        .pointerInput(tab) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    suppressClick = true
                                    dragged = tab
                                    dragLeft = lefts[tab] ?: leftOf(working, working.indexOf(tab))
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragLeft += amount.x
                                    // Gulir otomatis bila tab yang diangkat mendekati tepi tampilan; isi bergeser, jadi tab ikut maju agar tetap di bawah jari.
                                    val w = (widths[tab] ?: 0).toFloat()
                                    val visibleLeft = dragLeft - scroll.value
                                    val step = when {
                                        visibleLeft < edgePx -> -24f
                                        visibleLeft + w > viewport - edgePx -> 24f
                                        else -> 0f
                                    }
                                    if (step != 0f) scope.launch { val before = scroll.value; scroll.scrollBy(step); dragLeft += scroll.value - before }
                                    reorderTo(tab)
                                },
                                onDragEnd = {
                                    val finalLeft = leftOf(working, working.indexOf(tab))
                                    val from = dragLeft - finalLeft
                                    dragged = null
                                    if (working != order) onReorder(working)
                                    // Mendarat halus dari posisi jari ke slotnya.
                                    scope.launch { anim.snapTo(from); anim.animateTo(0f, spring(stiffness = 400f)) }
                                    scope.launch { delay(250); suppressClick = false }
                                },
                                onDragCancel = {
                                    dragged = null
                                    working = order
                                    scope.launch { delay(250); suppressClick = false }
                                }
                            )
                        }
                ) {
                    FilterChip(selected = selected == tab, onClick = { if (!suppressClick) onSelect(tab) }, label = { Text(tab.label) })
                }
            }
        }
    }
    // Urutan dari luar (mis. dipulihkan) mengganti urutan kerja saat tidak sedang mengangkat tab.
    LaunchedEffect(order) { if (dragged == null) working = order }
}
