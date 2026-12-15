package com.localify.app.core.window

import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.localify.app.domain.ui.ImmersivePage
import com.localify.app.domain.ui.ImmersiveRequests
import com.localify.app.domain.ui.ImmersiveSettings

/**
 * Satu-satunya pengelola bar sistem (milik MainActivity). Halaman meminta lewat [request] dan melepas lewat [release]; pengelola menerapkan
 * hasil efektif ke jendela Activity hanya saat berubah. Bar sementara tetap muncul lewat geser dari tepi (tanpa penyembunyian paksa).
 */
class SystemBarsController(private val activity: ComponentActivity) {
    private val requests = ImmersiveRequests()
    private var settings = ImmersiveSettings()
    private var mode = com.localify.app.domain.ui.BarsMode.SHOWN
    private var edgeToEdge = false

    /** Mode bar sistem saat ini (dibaca jendela popup agar menyembunyikan jenis bar yang sama). */
    val currentMode: com.localify.app.domain.ui.BarsMode get() = mode
    private val hiddenState = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** true selama bar sistem sedang disembunyikan (immersive aktif); halaman memakainya untuk menampilkan tombol Kembali sendiri. */
    val hidden: kotlinx.coroutines.flow.StateFlow<Boolean> = hiddenState

    /**
     * Layar penuh video: selagi HUD tampil, bar sistem ikut tampil (mengambang di atas video, jendela tidak berubah ukuran); saat HUD hilang kembali tersembunyi.
     * Hanya berpengaruh dalam mode [BarsMode.HIDDEN_ALL]; otomatis dibersihkan begitu mode berubah (layar penuh dilepas).
     */
    fun setHudPeek(on: Boolean) {
        if (peek == on) return
        peek = on
        if (mode == com.localify.app.domain.ui.BarsMode.HIDDEN_ALL) hideOn(activity.window, activity.window.decorView)
        paintPeek(on || statusPeek)
    }

    /**
     * Sesi Shorts: HANYA status bar yang tampil (mengambang di atas video; bar navigasi tetap tersembunyi). Berlaku di mode [BarsMode.HIDDEN_ALL];
     * dibersihkan otomatis bila mode berubah. Terpisah dari [setHudPeek] yang menampilkan kedua bar bersama HUD video biasa.
     */
    fun setStatusPeek(on: Boolean) {
        if (statusPeek == on) return
        statusPeek = on
        if (mode == com.localify.app.domain.ui.BarsMode.HIDDEN_ALL) hideOn(activity.window, activity.window.decorView)
        paintPeek(peek || statusPeek)
    }
    private var statusPeek = false

    /** Selagi bar tampil di atas video: hitam + ikon terang (seperti pemutar video); dipulihkan ke warna tema begitu bar disembunyikan lagi. */
    @Suppress("DEPRECATION")
    private fun paintPeek(on: Boolean) {
        val w = activity.window
        val c = WindowCompat.getInsetsController(w, w.decorView)
        if (on) {
            w.statusBarColor = android.graphics.Color.BLACK; w.navigationBarColor = android.graphics.Color.BLACK
            c.isAppearanceLightStatusBars = false; c.isAppearanceLightNavigationBars = false
        } else {
            themeBg?.let { w.statusBarColor = it; w.navigationBarColor = it }
            themeLight?.let { c.isAppearanceLightStatusBars = it; c.isAppearanceLightNavigationBars = it }
        }
    }
    private var peek = false

    fun request(page: ImmersivePage): Int { val id = requests.register(page); refresh(); return id }
    fun release(id: Int) { requests.unregister(id); refresh() }
    fun updateSettings(s: ImmersiveSettings) { settings = s; refresh() }

    /** Penerapan ulang saat jendela utama mendapat fokus kembali (popup/dialog menutup) atau Activity dilanjutkan; tidak melakukan apa pun bila bar memang tampil. */
    fun reapply() { if (mode != com.localify.app.domain.ui.BarsMode.SHOWN) hideOn(activity.window, activity.window.decorView) }

    /** Menerapkan status saat ini ke jendela sekunder (dialog, sheet) agar tidak memunculkan bar sistem. */
    fun applyTo(window: android.view.Window, view: android.view.View) { if (mode != com.localify.app.domain.ui.BarsMode.SHOWN) hideOn(window, view) }

    /**
     * Menyelaraskan warna bar sistem, ikon (terang/gelap), dan latar jendela dengan tema aktif. Warna bar mengikuti latar tema (sebelumnya tetap #121212 dari XML);
     * tidak mengubah status tersembunyi/tampil (immersive tetap diatur [request]/[release]). Aman dipanggil berulang (hanya bila berubah).
     */
    @Suppress("DEPRECATION")
    fun applyTheme(background: Int, lightIcons: Boolean) {
        if (themeBg == background && themeLight == lightIcons) return
        themeBg = background; themeLight = lightIcons
        if (peek || statusPeek) return // warna tema diterapkan saat bar disembunyikan lagi (paintPeek(false))
        val w = activity.window
        w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(background))
        w.statusBarColor = background
        w.navigationBarColor = background
        val c = WindowCompat.getInsetsController(w, w.decorView)
        c.isAppearanceLightStatusBars = lightIcons
        c.isAppearanceLightNavigationBars = lightIcons
    }

    private var themeBg: Int? = null
    private var themeLight: Boolean? = null

    private fun refresh() {
        val want = requests.effectiveMode(settings)
        if (want == mode) return
        mode = want
        if (want != com.localify.app.domain.ui.BarsMode.HIDDEN_ALL && (peek || statusPeek)) { peek = false; statusPeek = false; paintPeek(false) }
        hiddenState.value = want != com.localify.app.domain.ui.BarsMode.SHOWN
        val win = activity.window
        // Halaman immersive biasa: bar navigasi disembunyikan, status bar tampil transparan di atas latar edge-to-edge (sama seperti Search/Studio). Layar penuh video mengatur jendelanya
        // sendiri (FullscreenWindow), jadi edge-to-edge dibiarkan sebagaimana adanya; edge-to-edge dilepas hanya saat semua bar tampil kembali.
        if (want == com.localify.app.domain.ui.BarsMode.NAV_HIDDEN && !edgeToEdge) { edgeToEdge = true; EdgeToEdgeWindow.enter(win) }
        if (want == com.localify.app.domain.ui.BarsMode.SHOWN && edgeToEdge) { edgeToEdge = false; EdgeToEdgeWindow.exit(win, activity.findViewById(android.R.id.content)) }
        if (want == com.localify.app.domain.ui.BarsMode.SHOWN) WindowCompat.getInsetsController(win, win.decorView).show(WindowInsetsCompat.Type.systemBars())
        else hideOn(win, win.decorView)
    }

    private fun hideOn(window: android.view.Window, view: android.view.View) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        when (mode) {
            com.localify.app.domain.ui.BarsMode.HIDDEN_ALL -> when {
                peek -> controller.show(WindowInsetsCompat.Type.systemBars())
                statusPeek -> { controller.hide(WindowInsetsCompat.Type.navigationBars()); controller.show(WindowInsetsCompat.Type.statusBars()) }
                else -> controller.hide(WindowInsetsCompat.Type.systemBars())
            }
            com.localify.app.domain.ui.BarsMode.NAV_HIDDEN -> { controller.hide(WindowInsetsCompat.Type.navigationBars()); controller.show(WindowInsetsCompat.Type.statusBars()) }
            com.localify.app.domain.ui.BarsMode.SHOWN -> Unit
        }
    }
}
