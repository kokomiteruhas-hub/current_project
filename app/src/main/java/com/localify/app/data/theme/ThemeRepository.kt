package com.localify.app.data.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.localify.app.domain.theme.BuiltInPresets
import com.localify.app.domain.theme.ThemeConfig
import com.localify.app.domain.theme.ThemeDefaults
import com.localify.app.domain.theme.ThemeJson
import com.localify.app.domain.theme.ThemePreset
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private val Context.themeStore: DataStore<Preferences> by preferencesDataStore(name = "theme_studio")

/**
 * Penyimpanan konfigurasi Theme Studio (D-R16: DataStore; tidak ada tabel/migrasi Room, pengaturan lain tidak dipindah dari Room).
 * Konfigurasi dimuat ASINKRON dari [start] (dipanggil di Application.onCreate); tidak ada pembacaan yang memblokir main thread.
 * [loaded] menandai pembacaan pertama selesai: MainActivity menahan frame pertama sampai siap (atau batas waktu), sehingga tidak ada kilatan tema.
 */
@Singleton
class ThemeRepository internal constructor(private val store: DataStore<Preferences>) {
    @Inject constructor(@ApplicationContext context: Context) : this(context.themeStore)

    private val _config = MutableStateFlow(ThemeConfig())
    val config: StateFlow<ThemeConfig> = _config.asStateFlow()
    private val _wallpapers = MutableStateFlow<List<com.localify.app.domain.theme.WallpaperMeta>>(emptyList())
    /** Indeks wallpaper tersimpan (maks 10); berkasnya dikelola [WallpaperStore]. */
    val wallpapers: StateFlow<List<com.localify.app.domain.theme.WallpaperMeta>> = _wallpapers.asStateFlow()
    private val _indexTrusted = MutableStateFlow(false)
    /** true = indeks wallpaper berhasil dibaca dan valid (kosong yang valid termasuk). false = belum dibaca, gagal dibaca, atau korup: JANGAN menghapus apa pun berdasarkan indeks ini. */
    val indexTrusted: StateFlow<Boolean> = _indexTrusted.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    private var started = false

    @Synchronized
    fun start(scope: CoroutineScope) {
        if (started) return
        started = true
        scope.launch {
            // Indeks wallpaper dianggap TEPERCAYA hanya bila pembacaan berhasil dan JSON-nya terbaca (atau memang belum ada). Kegagalan baca/korup TIDAK sama dengan "kosong":
            // keputusan yang menghapus data (pembersihan berkas, pemangkasan indeks) wajib memeriksa [indexTrusted].
            store.data.map { p ->
                val strict = com.localify.app.domain.theme.WallpaperLogic.decodeIndexStrict(p[WALLPAPERS])
                Triple(ThemeJson.decodeStored(p[ACTIVE], p[PRESETS]), strict ?: emptyList(), strict != null)
            }
                .catch { emit(Triple(ThemeConfig(), emptyList(), false)) } // berkas rusak: bawaan; data tidak ditimpa sampai pengguna menyimpan; indeks TIDAK tepercaya
                .collect { (c, w, ok) -> _config.value = c; _wallpapers.value = w; _indexTrusted.value = ok; _loaded.value = true }
        }
    }

    // Semua perubahan membaca keadaan TERSIMPAN di dalam transaksi edit (bukan salinan StateFlow yang bisa tertinggal), jadi urutan upsert -> setActive aman.

    suspend fun setActive(id: String) {
        store.edit { p ->
            val valid = BuiltInPresets.byId(id) != null || ThemeJson.decodePresets(p[PRESETS]).any { it.id == id }
            p[ACTIVE] = if (valid) id else ThemeDefaults.DEFAULT_ID
        }
    }

    /** Menyimpan (menambah atau mengganti) preset buatan pengguna. Preset bawaan tidak bisa ditimpa. */
    suspend fun upsertPreset(preset: ThemePreset) {
        if (BuiltInPresets.byId(preset.id) != null) return
        store.edit { p ->
            val list = ThemeJson.decodePresets(p[PRESETS]).filterNot { it.id == preset.id } + preset.copy(builtIn = false)
            p[PRESETS] = ThemeJson.encodePresets(list.takeLast(ThemeJson.MAX_USER_PRESETS))
        }
    }

    /**
     * Menghapus preset pengguna; bila itu yang aktif, kembali ke bawaan. Berkas wallpaper TIDAK disentuh (indeks wallpaper tidak berubah), sehingga wallpaper
     * yang dipakai preset lain tetap utuh. Preset bawaan tidak bisa dihapus. true bila ada yang dihapus.
     */
    suspend fun deletePreset(id: String): Boolean {
        var removed = false
        if (BuiltInPresets.byId(id) != null) return false
        store.edit { p ->
            val list = ThemeJson.decodePresets(p[PRESETS])
            if (list.any { it.id == id }) {
                removed = true
                p[PRESETS] = ThemeJson.encodePresets(list.filterNot { it.id == id })
                if (p[ACTIVE] == id) p[ACTIVE] = ThemeDefaults.DEFAULT_ID
            }
        }
        return removed
    }

    /**
     * Simpan [draft] sebagai preset pengguna BARU bernama [name] dan (bila [activate]) aktifkan, dalam satu transaksi. Nama divalidasi terhadap isi tersimpan
     * (bawaan + pengguna, tanpa membedakan huruf besar/kecil); batas [ThemeJson.MAX_USER_PRESETS]; referensi wallpaper yang tidak ada di indeks dilepas.
     */
    suspend fun saveAsNew(draft: ThemePreset, name: String, nowMs: Long, random: Int, activate: Boolean = true): com.localify.app.domain.theme.PresetOutcome {
        var out = com.localify.app.domain.theme.PresetOutcome(error = com.localify.app.domain.theme.PresetError.NOT_FOUND)
        store.edit { p ->
            val list = ThemeJson.decodePresets(p[PRESETS])
            val err = com.localify.app.domain.theme.PresetManagement.validateName(name, BuiltInPresets.ALL + list)
            if (err != null) { out = com.localify.app.domain.theme.PresetOutcome(error = err); return@edit }
            if (list.size >= ThemeJson.MAX_USER_PRESETS) { out = com.localify.app.domain.theme.PresetOutcome(error = com.localify.app.domain.theme.PresetError.LIMIT); return@edit }
            val known = com.localify.app.domain.theme.WallpaperLogic.decodeIndex(p[WALLPAPERS]).map { it.id }.toSet()
            val made = com.localify.app.domain.theme.PresetManagement.fromDraft(draft, com.localify.app.domain.theme.PresetManagement.freshId(list, nowMs, random), name, known)
            p[PRESETS] = ThemeJson.encodePresets(list + made)
            if (activate) p[ACTIVE] = made.id
            out = com.localify.app.domain.theme.PresetOutcome(made)
        }
        return out
    }

    /** Ganti nama preset pengguna [id] (nama divalidasi, unik; preset bawaan tidak bisa). Isi preset lain tidak berubah. */
    suspend fun renamePreset(id: String, name: String): com.localify.app.domain.theme.PresetOutcome {
        var out = com.localify.app.domain.theme.PresetOutcome(error = com.localify.app.domain.theme.PresetError.NOT_FOUND)
        if (BuiltInPresets.byId(id) != null) return com.localify.app.domain.theme.PresetOutcome(error = com.localify.app.domain.theme.PresetError.BUILT_IN)
        store.edit { p ->
            val list = ThemeJson.decodePresets(p[PRESETS])
            val cur = list.firstOrNull { it.id == id } ?: return@edit
            val err = com.localify.app.domain.theme.PresetManagement.validateName(name, BuiltInPresets.ALL + list, exceptId = id)
            if (err != null) { out = com.localify.app.domain.theme.PresetOutcome(error = err); return@edit }
            val renamed = cur.copy(name = com.localify.app.domain.theme.PresetManagement.normalize(name))
            p[PRESETS] = ThemeJson.encodePresets(list.map { if (it.id == id) renamed else it })
            out = com.localify.app.domain.theme.PresetOutcome(renamed)
        }
        return out
    }

    /**
     * Duplikat preset (bawaan atau pengguna) menjadi preset pengguna baru: seluruh konfigurasi (mode, aksen, palet, latar global, halaman) ikut. Preset bawaan
     * hanya DIBACA (tidak pernah ditulis ke penyimpanan pengguna dengan id-nya). Tidak mengaktifkan hasilnya.
     */
    suspend fun duplicatePreset(id: String, nowMs: Long, random: Int): com.localify.app.domain.theme.PresetOutcome {
        var out = com.localify.app.domain.theme.PresetOutcome(error = com.localify.app.domain.theme.PresetError.NOT_FOUND)
        store.edit { p ->
            val list = ThemeJson.decodePresets(p[PRESETS])
            val src = list.firstOrNull { it.id == id } ?: BuiltInPresets.byId(id) ?: return@edit
            if (list.size >= ThemeJson.MAX_USER_PRESETS) { out = com.localify.app.domain.theme.PresetOutcome(error = com.localify.app.domain.theme.PresetError.LIMIT); return@edit }
            val made = com.localify.app.domain.theme.PresetManagement.copyOf(src, com.localify.app.domain.theme.PresetManagement.freshId(list, nowMs, random), com.localify.app.domain.theme.PresetManagement.duplicateName(src.name, BuiltInPresets.ALL + list))
            p[PRESETS] = ThemeJson.encodePresets(list + made)
            out = com.localify.app.domain.theme.PresetOutcome(made)
        }
        return out
    }

    /**
     * Apply Theme Studio: menyimpan preset (bila bukan bawaan) DAN mengaktifkannya dalam SATU transaksi edit, sehingga konfigurasi aktif tidak pernah berada
     * di keadaan setengah jadi (preset tersimpan tetapi belum aktif, atau sebaliknya).
     */
    suspend fun apply(preset: ThemePreset) {
        store.edit { p ->
            if (BuiltInPresets.byId(preset.id) == null) {
                val list = ThemeJson.decodePresets(p[PRESETS]).filterNot { it.id == preset.id } + preset.copy(builtIn = false)
                p[PRESETS] = ThemeJson.encodePresets(list.takeLast(ThemeJson.MAX_USER_PRESETS))
            }
            p[ACTIVE] = preset.id
        }
    }

    /** Menambah wallpaper ke indeks. false bila sudah [com.localify.app.domain.theme.WallpaperLogic.MAX_WALLPAPERS] atau id sudah ada (keputusan dalam transaksi, tahan balapan). */
    suspend fun addWallpaper(meta: com.localify.app.domain.theme.WallpaperMeta): Boolean {
        var added = false
        store.edit { p ->
            val list = com.localify.app.domain.theme.WallpaperLogic.decodeIndex(p[WALLPAPERS])
            if (com.localify.app.domain.theme.WallpaperLogic.canAdd(list.size) && list.none { it.id == meta.id }) {
                p[WALLPAPERS] = com.localify.app.domain.theme.WallpaperLogic.encodeIndex(list + meta); added = true
            }
        }
        return added
    }

    /**
     * Menghapus wallpaper dari indeks DAN melepas semua referensinya dari preset pengguna dalam SATU transaksi, sehingga tidak pernah ada referensi menggantung.
     * Kembalian = nama pemakai yang terlepas (untuk pesan). Berkas dihapus pemanggil SESUDAH ini; bila gagal hanya menyisakan berkas yatim (dibersihkan nanti).
     */
    suspend fun removeWallpaper(id: String): List<String> {
        var affected: List<String> = emptyList()
        store.edit { p ->
            val presets = ThemeJson.decodePresets(p[PRESETS])
            val cfg = ThemeConfig(userPresets = presets)
            affected = com.localify.app.domain.theme.WallpaperLogic.usages(cfg, id)
            if (affected.isNotEmpty()) p[PRESETS] = ThemeJson.encodePresets(presets.map { com.localify.app.domain.theme.WallpaperLogic.clearReference(it, id) })
            p[WALLPAPERS] = com.localify.app.domain.theme.WallpaperLogic.encodeIndex(com.localify.app.domain.theme.WallpaperLogic.decodeIndex(p[WALLPAPERS]).filterNot { it.id == id })
        }
        return affected
    }

    /**
     * Pangkas entri indeks yang berkasnya benar-benar tidak ada ([exists] false), dalam satu transaksi. Tidak menyentuh berkas apa pun, tidak mengubah preset (referensi menggantung
     * tetap memakai fallback yang ada: halaman -> global -> tema). Dilewati bila indeks tersimpan tidak terbaca/korup. Kembalian = id yang dipangkas.
     */
    suspend fun pruneMissingWallpapers(exists: (String) -> Boolean): List<String> {
        var removed: List<String> = emptyList()
        store.edit { p ->
            val index = com.localify.app.domain.theme.WallpaperLogic.decodeIndexStrict(p[WALLPAPERS]) ?: return@edit
            val missing = index.filter { !exists(it.id) }.map { it.id }
            if (missing.isNotEmpty()) {
                p[WALLPAPERS] = com.localify.app.domain.theme.WallpaperLogic.encodeIndex(index.filterNot { it.id in missing })
                removed = missing
            }
        }
        return removed
    }

    /** Kembalikan tema bawaan Localify (preset buatan pengguna tidak dihapus). */
    suspend fun resetToDefault() = store.edit { it[ACTIVE] = ThemeDefaults.DEFAULT_ID }

    private companion object {
        val ACTIVE = stringPreferencesKey("active_preset")
        val PRESETS = stringPreferencesKey("user_presets_json")
        val WALLPAPERS = stringPreferencesKey("wallpapers_json")
    }
}
