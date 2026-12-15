package com.localify.app.core.window

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.localify.app.domain.ui.WindowAlpha
import com.localify.app.domain.ui.WindowRole
import com.localify.app.domain.video.HudDefaults
import com.localify.app.domain.video.HudItem
import com.localify.app.domain.video.HudPlace
import com.localify.app.domain.video.HudSide
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Transparansi window yang DIATUR pengguna (null = belum diatur: bawaan per mode tema dan peran, lihat [WindowAlpha]). Disediakan di akar aplikasi. */
val LocalWindowAlpha = compositionLocalOf<Float?> { null }

/** Warna latar window dengan transparansi pilihan pengguna dikalikan ke alpha bawaannya. */
@Composable
fun Color.windowTint(role: WindowRole = WindowRole.OVERLAY): Color = copy(alpha = alpha * windowAlpha(role))

/**
 * Preferensi tampilan lokal (SharedPreferences, tanpa permission): alpha window, durasi HUD, lipatan baris alat, dan item HUD yang disembunyikan.
 * Nilai bawaan sama dengan perilaku sebelum pengaturan ini ada.
 */
object UiPrefs {
    private const val FILE = "ui_prefs"
    private var prefs: android.content.SharedPreferences? = null
    private val _windowAlpha = MutableStateFlow(1f)
    private val _windowAlphaCustom = MutableStateFlow<Float?>(null)
    /** Nilai transparansi yang diatur pengguna; null = belum pernah diatur (bawaan per mode tema). */
    val windowAlphaCustom: StateFlow<Float?> = _windowAlphaCustom
    private val _hudSeconds = MutableStateFlow(HudDefaults.HUD_SECONDS_DEFAULT)
    private val _toolsCollapsed = MutableStateFlow(false)
    private val _placements = MutableStateFlow<Map<HudItem, HudPlace>>(HudItem.parsePlacements(null))
    private val _sides = MutableStateFlow<Map<HudItem, HudSide>>(HudItem.parseSides(null))
    private val _remainingShow = MutableStateFlow(true)
    private val _remainingPos = MutableStateFlow(com.localify.app.domain.video.RemainingPosition.TOP_LEFT)
    val remainingPos: StateFlow<com.localify.app.domain.video.RemainingPosition> = _remainingPos
    private val _remainingSp = MutableStateFlow(com.localify.app.domain.video.RemainingTime.SP_DEFAULT)
    /** Remaining Time (sisa waktu) di pojok kiri atas layar penuh video: tampil (bawaan ya) dan ukuran teks (sp). */
    val remainingShow: StateFlow<Boolean> = _remainingShow
    val remainingSp: StateFlow<Float> = _remainingSp
    val windowAlpha: StateFlow<Float> = _windowAlpha
    val hudSeconds: StateFlow<Float> = _hudSeconds
    val toolsCollapsed: StateFlow<Boolean> = _toolsCollapsed
    val placements: StateFlow<Map<HudItem, HudPlace>> = _placements
    val sides: StateFlow<Map<HudItem, HudSide>> = _sides

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        _windowAlpha.value = HudDefaults.clampAlpha(p.getFloat("window_alpha", 1f))
        _windowAlphaCustom.value = if (p.contains("window_alpha")) _windowAlpha.value else null
        _hudSeconds.value = HudDefaults.clampHudSeconds(p.getFloat("hud_seconds", HudDefaults.HUD_SECONDS_DEFAULT))
        _toolsCollapsed.value = p.getBoolean("tools_collapsed", false)
        _remainingShow.value = p.getBoolean("remaining_show", true)
        _remainingPos.value = com.localify.app.domain.video.RemainingPosition.fromStored(p.getString("remaining_pos", null))
        _remainingSp.value = com.localify.app.domain.video.RemainingTime.clampSp(p.getFloat("remaining_sp", com.localify.app.domain.video.RemainingTime.SP_DEFAULT))
        _placements.value = HudItem.parsePlacements(p.getString("hud_places", null), p.getString("hud_hidden", null))
        _sides.value = HudItem.parseSides(p.getString("hud_sides", null))
    }

    fun setWindowAlpha(v: Float) { val c = HudDefaults.clampAlpha(v); _windowAlpha.value = c; _windowAlphaCustom.value = c; prefs?.edit()?.putFloat("window_alpha", c)?.apply() }
    fun setHudSeconds(v: Float) { val c = HudDefaults.clampHudSeconds(v); _hudSeconds.value = c; prefs?.edit()?.putFloat("hud_seconds", c)?.apply() }
    fun setRemainingPos(v: com.localify.app.domain.video.RemainingPosition) { _remainingPos.value = v; prefs?.edit()?.putString("remaining_pos", v.stored)?.apply() }
    fun setRemainingShow(v: Boolean) { _remainingShow.value = v; prefs?.edit()?.putBoolean("remaining_show", v)?.apply() }
    fun setRemainingSp(v: Float) { val c = com.localify.app.domain.video.RemainingTime.clampSp(v); _remainingSp.value = c; prefs?.edit()?.putFloat("remaining_sp", c)?.apply() }
    fun setToolsCollapsed(v: Boolean) { _toolsCollapsed.value = v; prefs?.edit()?.putBoolean("tools_collapsed", v)?.apply() }
    fun setSide(item: HudItem, side: HudSide) {
        val next = _sides.value + (item to side)
        _sides.value = next
        prefs?.edit()?.putString("hud_sides", HudItem.encodeSides(next))?.apply()
    }
    fun setPlace(item: HudItem, place: HudPlace) {
        val next = _placements.value + (item to place)
        _placements.value = next
        prefs?.edit()?.putString("hud_places", HudItem.encodePlacements(next))?.apply()
    }
}

/** true bila tema aktif gelap (dari permukaan tema, jadi benar untuk preset, Dinamis, dan warna kustom). */
@Composable
fun isThemeDark(): Boolean = com.localify.app.domain.theme.ThemeColorLogic.isDark(androidx.compose.material3.MaterialTheme.colorScheme.surface.toArgb())

/** Opasitas efektif untuk [role]: nilai pengguna bila pernah diatur, selain itu bawaan per mode tema ([WindowAlpha]). */
@Composable
fun windowAlpha(role: WindowRole): Float = WindowAlpha.effective(LocalWindowAlpha.current, role, isThemeDark())

/** Scrim di belakang dialog/sheet: hitam 40% (terang) atau 50% (gelap). */
@Composable
fun windowScrim(): Color = Color.Black.copy(alpha = WindowAlpha.scrimAlpha(isThemeDark()))

/**
 * Latar window mengikuti WARNA TEMA aktif ([base]) dengan opasitas per peran/pengaturan pengguna. Tidak lagi memaksa hitam: kontrol di dalamnya
 * (ListItem, Switch, Slider, chip) memakai warna tema, jadi latar dan isi selalu searah (terang-gelap).
 */
@Composable
fun windowContainer(base: Color, role: WindowRole = WindowRole.DIALOG): Color = base.copy(alpha = base.alpha * windowAlpha(role))

/** Warna isi window = warna tema ([base]); tetap sebagai fungsi agar semua pemanggil lama tetap memakai satu jalur. */
@Composable
fun windowContent(base: Color): Color = base

/** Warna panel overlay melayang (kecepatan, A-B, rekomendasi, dst.): latar, isi, dan lapisan dalam. */
class PanelColors(val bg: Color, val fg: Color, val inner: Color, val inner2: Color, val border: Color)

/**
 * Panel overlay mengikuti Theme Engine: Gelap = tampilan lama persis (101010 + isi putih, opasitas 90%); Terang = permukaan tema + isi `onSurface`
 * (opasitas 94%). Opasitas = pengaturan pengguna bila ada. Dengan begitu isi tidak pernah gelap di latar gelap atau sebaliknya.
 */
@Composable
fun overlayPanelColors(): PanelColors {
    val cs = androidx.compose.material3.MaterialTheme.colorScheme
    val a = windowAlpha(WindowRole.OVERLAY)
    return if (isThemeDark()) PanelColors(Color(0xFF101010).copy(alpha = a), Color.White, Color(0xFF1E1E1E), Color(0xFF3A3A3A), Color.White.copy(alpha = 0.25f))
    else PanelColors(cs.surface.copy(alpha = a), cs.onSurface, cs.surfaceVariant, cs.surfaceContainerHighest, cs.outline.copy(alpha = 0.5f))
}
