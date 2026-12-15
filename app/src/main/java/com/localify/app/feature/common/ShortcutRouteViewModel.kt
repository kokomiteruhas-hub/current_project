package com.localify.app.feature.common

import androidx.lifecycle.ViewModel
import com.localify.app.data.shortcut.ShortcutSync
import com.localify.app.domain.shortcut.ShortcutTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Pemeriksa keberadaan tujuan shortcut untuk UI navigasi. */
@HiltViewModel
class ShortcutRouteViewModel @Inject constructor(private val sync: ShortcutSync) : ViewModel() {
    suspend fun exists(target: ShortcutTarget): Boolean = runCatching { sync.exists(target) }.getOrDefault(true)
}
