package com.localify.app.feature.library

import android.content.Context
import com.localify.app.domain.library.LibraryTabId
import com.localify.app.domain.library.SortSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Lokasi folder terakhir pada sebuah tab: [volume] null = akar. Disimpan sebagai teks dua baris (volume, jalur relatif). */
data class FolderLoc(val volume: String?, val path: String) {
    val isRoot: Boolean get() = volume == null
    fun encode(): String = "${volume.orEmpty()}\n$path"

    companion object {
        val ROOT = FolderLoc(null, "")
        fun decode(s: String?): FolderLoc {
            if (s.isNullOrEmpty()) return ROOT
            val i = s.indexOf('\n')
            if (i < 0) return ROOT
            val v = s.substring(0, i)
            return if (v.isEmpty()) ROOT else FolderLoc(v, s.substring(i + 1))
        }
    }
}

/** Mode tab Media: daftar datar semua media, atau telusuri per folder. */
enum class MediaMode(val id: String) { ALL("all"), FOLDERS("folders"); companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } ?: ALL } }

/**
 * Preferensi Your Library (SharedPreferences lokal, tanpa permission): urutan tab, urutan per tab, tab terakhir, mode tab Media, dan folder terakhir
 * per tab (agar kembali ke Your Library memulihkan tempat terakhir). Nilai tak valid jatuh ke bawaan.
 */
object LibraryPrefs {
    private const val FILE = "library_prefs"
    private var prefs: android.content.SharedPreferences? = null
    private val _tabOrder = MutableStateFlow(LibraryTabId.DEFAULT)
    private val _sorts = MutableStateFlow<Map<LibraryTabId, SortSpec>>(emptyMap())
    private val _lastTab = MutableStateFlow<LibraryTabId?>(null)
    private val _mediaMode = MutableStateFlow(MediaMode.ALL)
    private val _mediaDensity = MutableStateFlow(com.localify.app.domain.video.VideoViewMode.LARGE)
    private val _locations = MutableStateFlow<Map<LibraryTabId, FolderLoc>>(emptyMap())
    val tabOrder: StateFlow<List<LibraryTabId>> = _tabOrder
    val sorts: StateFlow<Map<LibraryTabId, SortSpec>> = _sorts
    val lastTab: StateFlow<LibraryTabId?> = _lastTab
    val mediaMode: StateFlow<MediaMode> = _mediaMode
    /** Kepadatan tab Media (Ikon besar/sedang/kecil, Daftar, Rincian): pilihan yang sama dengan tab Video, tetapi tersimpan sendiri. */
    val mediaDensity: StateFlow<com.localify.app.domain.video.VideoViewMode> = _mediaDensity
    val locations: StateFlow<Map<LibraryTabId, FolderLoc>> = _locations

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        _tabOrder.value = LibraryTabId.parseOrder(p.getString("tab_order", null))
        _sorts.value = LibraryTabId.entries.associateWith { SortSpec.parse(p.getString("sort_${it.id}", null), it) }
        _lastTab.value = LibraryTabId.fromId(p.getString("last_tab", null))
        _mediaMode.value = MediaMode.of(p.getString("media_mode", null))
        _mediaDensity.value = com.localify.app.domain.video.VideoViewMode.fromStored(p.getString("media_density", null))
        _locations.value = LibraryTabId.entries.mapNotNull { t -> p.getString("loc_${t.id}", null)?.let { t to FolderLoc.decode(it) } }.toMap()
    }

    fun setTabOrder(order: List<LibraryTabId>) { _tabOrder.value = order; prefs?.edit()?.putString("tab_order", LibraryTabId.encodeOrder(order))?.apply() }
    fun sortOf(tab: LibraryTabId): SortSpec = _sorts.value[tab] ?: SortSpec.parse(null, tab)
    fun setSort(tab: LibraryTabId, spec: SortSpec) { _sorts.value = _sorts.value + (tab to spec); prefs?.edit()?.putString("sort_${tab.id}", spec.stored)?.apply() }
    fun setLastTab(tab: LibraryTabId) { if (_lastTab.value == tab) return; _lastTab.value = tab; prefs?.edit()?.putString("last_tab", tab.id)?.apply() }
    fun setMediaDensity(m: com.localify.app.domain.video.VideoViewMode) { _mediaDensity.value = m; prefs?.edit()?.putString("media_density", m.stored)?.apply() }
    fun setMediaMode(m: MediaMode) { _mediaMode.value = m; prefs?.edit()?.putString("media_mode", m.id)?.apply() }
    fun locationOf(tab: LibraryTabId): FolderLoc = _locations.value[tab] ?: FolderLoc.ROOT
    fun setLocation(tab: LibraryTabId, loc: FolderLoc) {
        if (locationOf(tab) == loc) return
        _locations.value = _locations.value + (tab to loc); prefs?.edit()?.putString("loc_${tab.id}", loc.encode())?.apply()
    }
}
