package com.localify.app.core.window

import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.localify.app.feature.video.findMainActivity

/**
 * Status bar transparan + edge-to-edge + display cutout, LOKAL untuk halaman yang memanggilnya (Search, Theme Studio). Status bar tetap tampil (jam, sinyal, baterai), tetapi latar
 * aplikasi (Scaffold/wallpaper) memanjang ke belakangnya dan ke area notch/punch-hole. Konten tidak bergeser: tanpa edge-to-edge DecorView memberi jarak status bar; dengan edge-to-edge
 * jarak yang sama diberikan oleh Scaffold lewat inset (tidak ada inset ganda). Jendela dipulihkan penuh saat halaman ditinggalkan. Bar navigasi tidak disentuh.
 *
 * Perubahan jendela di-POST (bukan sinkron di komposisi; lihat catatan FullscreenWindow soal crash lookahead) dan dihitung penggunanya agar masuk-keluar cepat/antar halaman tidak
 * memulihkan di tengah jalan. Cutout SHORT_EDGES hanya API 28+; API 26-27 tidak punya konsep cutout (hanya status bar transparan + edge-to-edge).
 */
internal object EdgeToEdgeWindow {
    private var users = 0

    /** true selama ada pengguna edge-to-edge (halaman Search/Studio atau mode immersive biasa); dipakai penutup layar penuh video agar tidak mengembalikan decorFits. */
    val active: Boolean get() = users > 0
    private var originalCutout: Int? = null
    private var originalStatusColor: Int? = null

    fun enter(win: Window?) {
        win ?: return
        users++
        if (originalStatusColor == null) {
            originalStatusColor = win.statusBarColor
            if (Build.VERSION.SDK_INT >= 28) originalCutout = win.attributes.layoutInDisplayCutoutMode
        }
        win.decorView.post {
            WindowCompat.setDecorFitsSystemWindows(win, false)
            win.statusBarColor = android.graphics.Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 29) win.isStatusBarContrastEnforced = false
            if (Build.VERSION.SDK_INT >= 28) win.attributes = win.attributes.also { it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        }
    }

    fun exit(win: Window?, composeRoot: View) {
        win ?: return
        users--
        win.decorView.post {
            if (users > 0) return@post // halaman lain yang memakai efek ini sudah tampil: tetap edge-to-edge
            originalStatusColor?.let { win.statusBarColor = it }
            if (Build.VERSION.SDK_INT >= 28) originalCutout?.let { o -> win.attributes = win.attributes.also { it.layoutInDisplayCutoutMode = o } }
            originalStatusColor = null; originalCutout = null
            WindowCompat.setDecorFitsSystemWindows(win, true)
            // DecorView dengan decorFits=true mengonsumsi inset; reset agar Compose tidak menyimpan inset basi.
            ViewCompat.dispatchApplyWindowInsets(composeRoot, WindowInsetsCompat.CONSUMED)
        }
    }
}

/** Panggil di halaman yang ingin status bar transparan + edge-to-edge selama tampil; dilepas otomatis saat keluar. */
@Composable
fun TransparentStatusBarEffect() {
    val activity = LocalContext.current.findMainActivity() ?: return
    val root = LocalView.current
    DisposableEffect(activity) {
        EdgeToEdgeWindow.enter(activity.window)
        onDispose { EdgeToEdgeWindow.exit(activity.window, root) }
    }
}

/**
 * Keyboard (IME) untuk halaman edge-to-edge: tanpa DecorView yang menyesuaikan diri jendela tidak diperkecil saat keyboard muncul, jadi isi bagian bawah tertutup keyboard. Modifier ini
 * menambah padding bawah sebesar bagian akhir elemen yang tertutup keyboard (bukan seluruh tinggi keyboard, karena bar bawah aplikasi sudah memakai ruang di bawah elemen ini).
 * Pasang SETELAH ukuran penuh: `Modifier.fillMaxSize().imeAvoid()`. Tanpa keyboard hasilnya 0 (tidak mengubah tata letak).
 */
@Composable
fun Modifier.imeAvoid(): Modifier {
    val view = LocalView.current
    val density = LocalDensity.current
    var bottomInWindow by remember { mutableIntStateOf(0) }
    val imeBottom = WindowInsets.ime.getBottom(density)
    val overlap = (bottomInWindow - (view.rootView.height - imeBottom)).coerceAtLeast(0)
    return this
        .onGloballyPositioned { bottomInWindow = (it.positionInWindow().y + it.size.height).toInt() }
        .padding(bottom = with(density) { overlap.toDp() })
}
