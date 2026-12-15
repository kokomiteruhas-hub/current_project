package com.localify.app.domain.playback

/**
 * Ketuk ikon Visualizer di pemutar video: ON <-> OFF tanpa membuka pengaturan. Status ON/OFF = gaya != [VisualizerStyle.OFF] (model yang sudah ada).
 * Menyalakan kembali memakai gaya terakhir yang aktif ([lastOn]); bila belum pernah ada, [DEFAULT_ON].
 */
object VisualizerToggle {
    val DEFAULT_ON = VisualizerStyle.BARS

    fun next(current: VisualizerStyle, lastOn: VisualizerStyle?): VisualizerStyle =
        if (current != VisualizerStyle.OFF) VisualizerStyle.OFF else lastOn?.takeIf { it != VisualizerStyle.OFF } ?: DEFAULT_ON
}
