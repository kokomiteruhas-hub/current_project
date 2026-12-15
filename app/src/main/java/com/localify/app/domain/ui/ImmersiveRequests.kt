package com.localify.app.domain.ui

/**
 * Daftar permintaan halaman yang sedang tampil. Halaman mendaftar saat tampil dan melepas saat keluar, tanpa memanggil hide/show sendiri.
 * Hasil efektif mengikuti halaman berprioritas tertinggi yang terdaftar (urutan [ImmersivePage]); tanpa permintaan = bar tampil.
 * Murni dan dipakai di thread utama saja.
 */
class ImmersiveRequests {
    private val active = LinkedHashMap<Int, ImmersivePage>()
    private var next = 0

    fun register(page: ImmersivePage): Int { val id = next++; active[id] = page; return id }
    fun unregister(id: Int) { active.remove(id) }

    fun effectiveHidden(settings: ImmersiveSettings): Boolean {
        val top = active.values.minByOrNull { it.ordinal } ?: return false
        return ImmersivePolicy.wantsHidden(top, settings)
    }

    /** Mode efektif: halaman berprioritas tertinggi menentukan; bila ingin disembunyikan, hanya layar penuh video yang menyembunyikan status bar juga. */
    fun effectiveMode(settings: ImmersiveSettings): BarsMode {
        val top = active.values.minByOrNull { it.ordinal } ?: return BarsMode.SHOWN
        if (!ImmersivePolicy.wantsHidden(top, settings)) return BarsMode.SHOWN
        if (top == ImmersivePage.VIDEO_FULLSCREEN) return BarsMode.HIDDEN_ALL
        if (!settings.statusBarImmersive) return BarsMode.HIDDEN_ALL // saklar "Tampilkan Status Bar" mati: perilaku imersif lama (status bar ikut disembunyikan)
        return BarsMode.NAV_HIDDEN
    }
}
