package com.localify.app.domain.video

import kotlin.math.abs

enum class HZone { LEFT, CENTER, RIGHT }

enum class VerticalAction { BRIGHTNESS, VOLUME, MODE_SWITCH, NONE }

/**
 * Tiga zona horizontal untuk geser tegak di video (murni, JVM): kiri = kecerahan, tengah = pergantian mode kotak/layar penuh, kanan = volume.
 * Gerakan ambigu (tidak jelas tegak) diabaikan; satu gerakan menghasilkan paling banyak satu aksi.
 */
object VideoGestureZones {
    /** Geser tegak sah bila |dy| minimal sekian kali |dx|; di antara 1x dan ini dianggap ambigu (diagonal) dan diabaikan. */
    const val VERTICAL_DOMINANCE = 1.5f

    fun zoneOf(x: Float, width: Float): HZone {
        val w = width.coerceAtLeast(1f)
        return when { x < w / 3f -> HZone.LEFT; x < w * 2f / 3f -> HZone.CENTER; else -> HZone.RIGHT }
    }

    fun isClearlyVertical(dx: Float, dy: Float): Boolean = abs(dy) > abs(dx) && abs(dy) >= VERTICAL_DOMINANCE * abs(dx)

    /**
     * Aksi untuk geser tegak yang dimulai di [startX] pada lebar [width]. [switchEnabled] false (mis. sesi Shorts) menonaktifkan zona tengah;
     * [switchUp] = arah yang sah untuk pergantian mode (true: ke atas masuk layar penuh, false: ke bawah keluar dari layar penuh).
     */
    fun verticalAction(startX: Float, width: Float, dx: Float, dy: Float, brightnessOn: Boolean, volumeOn: Boolean, switchEnabled: Boolean, switchUp: Boolean): VerticalAction {
        if (!isClearlyVertical(dx, dy)) return VerticalAction.NONE
        return when (zoneOf(startX, width)) {
            HZone.LEFT -> if (brightnessOn) VerticalAction.BRIGHTNESS else VerticalAction.NONE
            HZone.RIGHT -> if (volumeOn) VerticalAction.VOLUME else VerticalAction.NONE
            HZone.CENTER -> if (switchEnabled && (dy < 0f) == switchUp) VerticalAction.MODE_SWITCH else VerticalAction.NONE
        }
    }
}

/**
 * Geometri dan keputusan swipe-up overlay rekomendasi (murni, JVM). Zona awal berada di pita bawah layar tepat di ATAS inset gestur sistem
 * (bukan di tepi navigasi sistem); overlay hanya boleh dimulai bila HUD tersembunyi, layar tidak terkunci, dan bukan sesi Shorts.
 */
object RecommendationOverlayGesture {
    /** Ambang buka: dilepas di atas ini overlay menyelesaikan pembukaan, di bawahnya menutup. */
    const val OPEN_THRESHOLD = 0.5f

    fun canStart(hudVisible: Boolean, locked: Boolean, shorts: Boolean, pip: Boolean, overlayAvailable: Boolean): Boolean =
        !hudVisible && !locked && !shorts && !pip && overlayAvailable

    /** true bila titik sentuh awal [y] berada di pita [bandPx] di atas [bottomGestureInsetPx] dari dasar layar setinggi [height]. */
    fun inStartZone(y: Float, height: Float, bottomGestureInsetPx: Float, bandPx: Float): Boolean {
        val bottom = height - bottomGestureInsetPx.coerceAtLeast(0f)
        return y <= bottom && y >= bottom - bandPx
    }

    /** Gerak awal sah: ke atas dan jelas tegak (bukan diagonal atau mendatar). */
    fun isUpwardDrag(dx: Float, dy: Float): Boolean = dy < 0f && VideoGestureZones.isClearlyVertical(dx, dy)

    /** Progres 0..1 mengikuti jari: jarak tarik ke atas dibagi tinggi panel; [startProgress] untuk menarik turun panel yang sudah terbuka. */
    fun progress(startProgress: Float, dy: Float, panelHeight: Float): Float =
        (startProgress - dy / panelHeight.coerceAtLeast(1f)).coerceIn(0f, 1f)

    fun settlesOpen(progress: Float): Boolean = progress >= OPEN_THRESHOLD
}
