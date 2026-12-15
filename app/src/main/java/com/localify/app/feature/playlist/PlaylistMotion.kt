package com.localify.app.feature.playlist

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/** Lingkup transisi bersama (cover kartu Home -> cover besar detail). Null = tidak tersedia, cover tampil tanpa shared element (fallback). */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalPlaylistSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalPlaylistVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Hormati "Hapus animasi" sistem (skala animator 0): animasi decoratif dimatikan. */
@Composable
fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember { runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
}

/** Cover playlist [id] sebagai elemen bersama antar Home dan halaman detail. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.playlistSharedCover(id: Long): Modifier {
    val shared = LocalPlaylistSharedScope.current
    val visibility = LocalPlaylistVisibilityScope.current
    if (shared == null || visibility == null || rememberReduceMotion()) return this
    return with(shared) {
        this@playlistSharedCover.sharedElement(
            rememberSharedContentState("vpl-cover-$id"), visibility,
            boundsTransform = { _, _ -> tween(durationMillis = 340, easing = FastOutSlowInEasing) }
        )
    }
}
