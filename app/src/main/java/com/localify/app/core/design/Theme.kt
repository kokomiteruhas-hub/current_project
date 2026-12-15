package com.localify.app.core.design

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.localify.app.domain.theme.ResolvedColors
import com.localify.app.domain.theme.ThemeConfig
import com.localify.app.domain.theme.ThemeMode
import com.localify.app.domain.theme.ThemePreset
import com.localify.app.domain.theme.ThemeResolver
import com.localify.app.feature.video.findMainActivity

/** Skema gelap bawaan Localify SEBELUM Theme Studio; dipakai persis untuk preset bawaan agar identitas visual tidak berubah. */
private val LegacyDarkColors = darkColorScheme(
    primary = LocalifyGreen,
    onPrimary = LocalifyBlack,
    background = LocalifyBlack,
    onBackground = LocalifyWhite,
    surface = LocalifySurface,
    onSurface = LocalifyWhite,
    surfaceVariant = LocalifySurfaceHigh,
    onSurfaceVariant = LocalifyTextSecondary,
    error = LocalifyError
)

/** Satu-satunya pembangun [ColorScheme]: tema = konfigurasi -> ColorScheme -> `MaterialTheme.colorScheme` (tanpa sistem warna paralel). */
object LocalifyColorSchemes {
    fun isDark(preset: ThemePreset, systemDark: Boolean) = when (preset.mode) { ThemeMode.SYSTEM -> systemDark; ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }

    fun build(context: Context, preset: ThemePreset, dark: Boolean): ColorScheme {
        if (preset.dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        if (ThemeResolver.isLegacyDark(preset, dark)) return LegacyDarkColors
        return fromResolved(ThemeResolver.resolve(preset, dark))
    }

    private fun c(argb: Int) = Color(argb)

    fun fromResolved(r: ResolvedColors): ColorScheme {
        val base = if (r.dark) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = c(r.primary), onPrimary = c(r.onPrimary), primaryContainer = c(r.primaryContainer), onPrimaryContainer = c(r.onPrimaryContainer),
            secondary = c(r.primary), onSecondary = c(r.onPrimary), secondaryContainer = c(r.primaryContainer), onSecondaryContainer = c(r.onPrimaryContainer),
            tertiary = c(r.primary), onTertiary = c(r.onPrimary), tertiaryContainer = c(r.primaryContainer), onTertiaryContainer = c(r.onPrimaryContainer),
            background = c(r.background), onBackground = c(r.onBackground), surface = c(r.surface), onSurface = c(r.onSurface),
            surfaceVariant = c(r.surfaceVariant), onSurfaceVariant = c(r.onSurfaceVariant), surfaceTint = c(r.primary),
            surfaceBright = c(r.surfaceHigh), surfaceDim = c(r.background),
            surfaceContainerLowest = c(r.surfaceLowest), surfaceContainerLow = c(r.surfaceLow), surfaceContainer = c(r.surfaceContainer),
            surfaceContainerHigh = c(r.surfaceHigh), surfaceContainerHighest = c(r.surfaceHighest),
            outline = c(r.outline), outlineVariant = c(r.outlineVariant), error = c(r.error), onError = c(r.onError),
            inverseSurface = c(r.onSurface), inverseOnSurface = c(r.surface), inversePrimary = c(r.primaryContainer)
        )
    }
}

/**
 * Tema aplikasi: menerapkan [config] (preset aktif) sebagai MaterialTheme. Bar sistem, latar jendela, dan cermin warna awal diselaraskan lewat
 * [com.localify.app.core.window.SystemBarsController] supaya tidak ada kilatan warna sebelum Compose menggambar pada peluncuran berikutnya.
 */
@Composable
fun LocalifyTheme(config: ThemeConfig = ThemeConfig(), content: @Composable () -> Unit) {
    val preset = config.active()
    val dark = LocalifyColorSchemes.isDark(preset, isSystemInDarkTheme())
    val context = LocalContext.current
    val scheme = remember(preset, dark) { LocalifyColorSchemes.build(context, preset, dark) }
    val background = scheme.background.toArgb()
    SideEffect {
        context.findMainActivity()?.systemBars?.applyTheme(background, lightIcons = !dark)
        ThemeBoot.save(context, background)
    }
    // Material3 1.3 memperbarui ColorScheme yang diingat SECARA DI TEMPAT dan tidak mengosongkan cache warna komponen (ListItem, dll.), sehingga sebagian
    // komponen tetap berwarna tema lama setelah Apply. Memindahkan isi aplikasi (movableContentOf) memicu crash lookahead "Placement happened before lookahead"
    // karena ada SharedTransitionLayout. Penyelesaian paling aman: saat skema berganti SETELAH komposisi pertama, Activity dibuat ulang sekali (state di
    // ViewModel/NavController dipulihkan sistem; pemutaran di service tidak terganggu). Warna jendela/bar sudah disetel di atas sehingga tidak ada kilatan.
    val firstScheme = remember { androidx.compose.runtime.mutableStateOf(scheme) }
    androidx.compose.runtime.LaunchedEffect(scheme) {
        if (scheme !== firstScheme.value) {
            firstScheme.value = scheme
            (context as? android.app.Activity)?.recreate()
        }
    }
    MaterialTheme(colorScheme = scheme, typography = LocalifyTypography, shapes = LocalifyShapes, content = content)
}

/** Cermin kecil warna latar terakhir (SharedPreferences, dibaca sinkron saat Activity dibuat) untuk menghindari kilatan; sumber kebenaran tetap DataStore. */
object ThemeBoot {
    private const val FILE = "localify_ui"
    private const val KEY = "theme_boot_bg"

    fun read(context: Context): Int? = runCatching {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (p.contains(KEY)) p.getInt(KEY, 0) else null
    }.getOrNull()

    fun save(context: Context, argb: Int) {
        runCatching {
            val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            if (!p.contains(KEY) || p.getInt(KEY, 0) != argb) p.edit().putInt(KEY, argb).apply()
        }
    }
}
