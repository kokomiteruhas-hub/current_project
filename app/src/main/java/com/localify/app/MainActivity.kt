package com.localify.app

import androidx.compose.foundation.layout.fillMaxSize
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.localify.app.domain.reco.ForegroundGate
import com.localify.app.domain.reco.RecommendationIntent
import com.localify.app.feature.reco.OpenResult
import com.localify.app.feature.reco.RecommendationOpener
import kotlinx.coroutines.launch
import javax.inject.Inject
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.localify.app.core.design.LocalifyTheme
import com.localify.app.feature.video.VideoPip
import com.localify.app.navigation.LocalifyApp
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    /** Satu-satunya pengelola bar sistem (immersive); halaman meminta lewat request/release. */
    val systemBars by lazy { com.localify.app.core.window.SystemBarsController(this) }

    @Inject lateinit var recommendationOpener: RecommendationOpener
    @Inject lateinit var themeRepository: com.localify.app.data.theme.ThemeRepository

    private companion object { const val THEME_READY_TIMEOUT_MS = 400L }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        addOnPictureInPictureModeChangedListener { info -> VideoPip.inPip.value = info.isInPictureInPictureMode; ForegroundGate.pip = info.isInPictureInPictureMode }
        // Tanpa kilatan tema: (1) cermin warna latar terakhir (SharedPreferences kecil, bukan DataStore) menyetel jendela dan bar sistem SEBELUM frame pertama;
        // (2) frame pertama ditahan sampai konfigurasi tema (DataStore, dimuat asinkron di Application) siap, dengan batas waktu pengaman; tanpa runBlocking.
        com.localify.app.core.design.ThemeBoot.read(this)?.let { systemBars.applyTheme(it, lightIcons = com.localify.app.domain.theme.ThemeColorLogic.luminance(it) > 0.5) }
        holdFirstFrameUntilThemeReady()
        setContent {
            val themeConfig by themeRepository.config.collectAsState()
            LocalifyTheme(themeConfig) { com.localify.app.feature.playlist.ProvideVideoPlaylistUi { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) { LocalifyApp(); com.localify.app.feature.feed.PhotoViewerOverlay() } } }
        }
        handleRecommendationIntent(intent)
        handleShortcutIntent(intent)
    }

    private fun holdFirstFrameUntilThemeReady() {
        val content = findViewById<android.view.View>(android.R.id.content)
        var giveUp = false
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        handler.postDelayed({ giveUp = true }, THEME_READY_TIMEOUT_MS)
        content.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!themeRepository.loaded.value && !giveUp) return false // sistem mencoba lagi di frame berikutnya
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleRecommendationIntent(intent)
        handleShortcutIntent(intent)
    }

    /**
     * Ketukan notifikasi rekomendasi (proses mati, background, atau sedang berjalan): memutar media lewat jalur playback yang ada. Nonce yang sudah diproses disimpan permanen,
     * jadi intent yang sama tidak diproses dua kali walau Activity dibuat ulang atau intent awal terkirim lagi setelah proses dimatikan.
     */
    private fun handleRecommendationIntent(intent: Intent?) {
        val request = RecommendationIntent.parse(
            intent?.action, intent?.getStringExtra(RecommendationIntent.EXTRA_KIND), intent?.getStringExtra(RecommendationIntent.EXTRA_ID), intent?.getStringExtra(RecommendationIntent.EXTRA_NONCE)
        ) ?: return
        val prefs = getSharedPreferences("localify_ui", MODE_PRIVATE)
        if (!RecommendationIntent.shouldHandle(request.nonce, prefs.getString("reco_last_nonce", null))) return
        prefs.edit().putString("reco_last_nonce", request.nonce).commit()
        lifecycleScope.launch {
            if (runCatching { recommendationOpener.open(request) }.getOrDefault(OpenResult.UNAVAILABLE) == OpenResult.UNAVAILABLE) {
                android.widget.Toast.makeText(this@MainActivity, "Media rekomendasi sudah tidak tersedia.", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Shortcut Home Screen folder/playlist: hanya meneruskan tujuan ke UI navigasi (tidak memutar apa pun). Intent asing atau tidak valid diabaikan. */
    private fun handleShortcutIntent(intent: Intent?) {
        val i = intent ?: return
        val target = com.localify.app.domain.shortcut.ShortcutLinks.parse(
            i.action, i.getStringExtra(com.localify.app.domain.shortcut.ShortcutLinks.EXTRA_KIND), i.getStringExtra(com.localify.app.domain.shortcut.ShortcutLinks.EXTRA_ID),
            i.getStringExtra(com.localify.app.domain.shortcut.ShortcutLinks.EXTRA_VOLUME), i.getStringExtra(com.localify.app.domain.shortcut.ShortcutLinks.EXTRA_PATH)
        ) ?: return
        i.action = null // satu intent diproses sekali, juga saat Activity dibuat ulang dengan intent yang sama
        com.localify.app.core.shortcut.ShortcutNav.pending.value = target
    }

    override fun onStart() {
        super.onStart()
        com.localify.app.playback.enhance.EnhanceVisibility.set(true, android.os.Handler(android.os.Looper.getMainLooper()))
        ForegroundGate.pip = isInPictureInPictureMode // status PiP disegarkan dari sumber asli; PiP bukan foreground untuk notifikasi rekomendasi
        ForegroundGate.started = true
    }

    override fun onStop() {
        super.onStop()
        com.localify.app.playback.enhance.EnhanceVisibility.set(false, android.os.Handler(android.os.Looper.getMainLooper()))
        ForegroundGate.started = false
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Popup/dialog menutup dan jendela utama kembali berfokus: terapkan ulang status bar sistem (tidak saat PiP).
        if (hasFocus && !VideoPip.inPip.value) systemBars.reapply()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 8-11: tidak ada PiP otomatis; masuk PiP manual saat pengguna meninggalkan video yang sedang memutar.
        if (VideoPip.armed && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) enterVideoPip()
    }

    /** PiP otomatis (Android 12+) hanya selama video MEMUTAR dan tampil; musik tidak pernah memicunya. */
    // Parameter PiP terakhir: rasio asli video (dijepit ke batas sistem) dan kotak video di jendela sebagai sourceRectHint, supaya animasi masuk PiP milik sistem berangkat dari kotak video
    // (bukan dari seluruh jendela dengan rasio 16:9 yang lalu dikoreksi = lompatan).
    private var pipAspect = Rational(16, 9)
    private var pipHint: android.graphics.Rect? = null

    private fun pipParams(autoEnter: Boolean?): PictureInPictureParams {
        val b = PictureInPictureParams.Builder().setAspectRatio(pipAspect)
        pipHint?.let { b.setSourceRectHint(it) }
        if (autoEnter != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) b.setAutoEnterEnabled(autoEnter)
        return b.build()
    }

    fun armVideoPip(armed: Boolean, aspect: Rational? = null, hint: android.graphics.Rect? = null, updateHint: Boolean = false) {
        VideoPip.armed = armed
        if (aspect != null) pipAspect = aspect
        if (updateHint) pipHint = hint
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setPictureInPictureParams(pipParams(armed))
    }

    fun enterVideoPip() {
        // Satu permintaan = satu masuk: tidak diulang bila sudah di PiP atau activity sedang berakhir.
        if (isInPictureInPictureMode || isFinishing || isDestroyed) return
        runCatching { enterPictureInPictureMode(pipParams(null)) }
    }

    /** 0 = otomatis (ikuti sensor; hanya untuk Video Fullscreen), 1 = lanskap, 2 = potret (juga bawaan aplikasi). */
    fun setVideoOrientation(mode: Int) {
        requestedOrientation = when (mode) {
            0 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
            1 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            2 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    /** Kecerahan jendela ini saja (0..1); negatif = kembali ke kecerahan sistem. Tidak mengubah pengaturan sistem. */
    fun setWindowBrightness(value: Float) {
        val lp = window.attributes
        lp.screenBrightness = if (value < 0f) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else value.coerceIn(0.01f, 1f)
        window.attributes = lp
    }

    fun windowBrightness(): Float {
        val b = window.attributes.screenBrightness
        if (b >= 0f) return b
        return try {
            android.provider.Settings.System.getInt(contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f
        } catch (e: Exception) {
            0.5f
        }
    }
}
