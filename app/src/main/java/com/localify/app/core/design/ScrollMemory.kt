package com.localify.app.core.design

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow

/**
 * Ingatan posisi gulir per lokasi (kunci teks, mis. "media|volume|jalur"): membuka folder lalu kembali (atau pindah tab dan kembali) mengembalikan daftar
 * ke titik yang sama. Hanya di memori proses; tiap lokasi punya posisinya sendiri sehingga masuk ke folder baru selalu mulai dari atas.
 */
object ScrollMemory {
    private val map = HashMap<String, Pair<Int, Int>>()
    fun get(key: String): Pair<Int, Int> = synchronized(map) { map[key] ?: (0 to 0) }
    fun put(key: String, index: Int, offset: Int) { synchronized(map) { map[key] = index to offset } }
}

/** State daftar yang dipulihkan dari [ScrollMemory] untuk [key] dan menyimpan posisinya tiap berubah. */
@Composable
fun rememberRestoredListState(key: String): LazyListState {
    val state = rememberSaveable(key, saver = LazyListState.Saver) { ScrollMemory.get(key).let { LazyListState(it.first, it.second) } }
    LaunchedEffect(key, state) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { ScrollMemory.put(key, it.first, it.second) } }
    return state
}

/** Padanan [rememberRestoredListState] untuk kisi. */
@Composable
fun rememberRestoredGridState(key: String): LazyGridState {
    val state = rememberSaveable(key, saver = LazyGridState.Saver) { ScrollMemory.get(key).let { LazyGridState(it.first, it.second) } }
    LaunchedEffect(key, state) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { ScrollMemory.put(key, it.first, it.second) } }
    return state
}
