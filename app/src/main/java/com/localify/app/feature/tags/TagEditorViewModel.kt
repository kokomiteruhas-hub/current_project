package com.localify.app.feature.tags

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.tags.CoverCompressor
import com.localify.app.data.tags.TagEditorRepository
import com.localify.app.data.tags.TagSong
import com.localify.app.domain.tags.CoverEdit
import com.localify.app.domain.tags.CoverImage
import com.localify.app.domain.tags.CoverPolicy
import com.localify.app.domain.tags.TagEdit
import com.localify.app.domain.tags.TagField
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** Isi formulir (teks mentah). Pembersihan dan validasi ada di [normalized]/[errors]. */
data class TagForm(
    val title: String = "", val artist: String = "", val album: String = "", val albumArtist: String = "",
    val genre: String = "", val year: String = "", val track: String = ""
) {
    fun with(f: TagField, v: String): TagForm = when (f) {
        TagField.TITLE -> copy(title = v); TagField.ARTIST -> copy(artist = v); TagField.ALBUM -> copy(album = v); TagField.ALBUM_ARTIST -> copy(albumArtist = v)
        TagField.GENRE -> copy(genre = v); TagField.YEAR -> copy(year = v); TagField.TRACK -> copy(track = v)
    }
    fun raw(f: TagField): String = when (f) {
        TagField.TITLE -> title; TagField.ARTIST -> artist; TagField.ALBUM -> album; TagField.ALBUM_ARTIST -> albumArtist
        TagField.GENRE -> genre; TagField.YEAR -> year; TagField.TRACK -> track
    }
    /** Nilai bersih (tanpa karakter kontrol, trim); angka dinormalkan; kosong = tidak ada. */
    fun normalized(): Map<TagField, String> = TagField.entries.mapNotNull { f ->
        val s = raw(f).filter { it >= ' ' && it != '\u007f' }.trim()
        val v = if (f == TagField.YEAR || f == TagField.TRACK) (s.toIntOrNull()?.toString() ?: s) else s
        if (v.isEmpty()) null else f to v
    }.toMap()
    fun errors(): Map<TagField, String> = buildMap {
        val n = normalized()
        if (n[TagField.TITLE] == null) put(TagField.TITLE, "Judul wajib diisi")
        n[TagField.YEAR]?.let { y -> if (y.toIntOrNull()?.let { it in 1..9999 } != true) put(TagField.YEAR, "Tahun 1–9999") }
        n[TagField.TRACK]?.let { t -> if (t.toIntOrNull()?.let { it in 1..9999 } != true) put(TagField.TRACK, "Nomor 1–9999") }
        TagField.entries.forEach { f -> if ((n[f]?.length ?: 0) > 512) put(f, "Terlalu panjang") }
    }
    companion object {
        fun of(m: Map<TagField, String>) = TagForm(m[TagField.TITLE].orEmpty(), m[TagField.ARTIST].orEmpty(), m[TagField.ALBUM].orEmpty(), m[TagField.ALBUM_ARTIST].orEmpty(), m[TagField.GENRE].orEmpty(), m[TagField.YEAR].orEmpty(), m[TagField.TRACK].orEmpty())
    }
}

class CoverState(val edit: CoverEdit = CoverEdit.Keep, val preview: ByteArray? = null, val info: String? = null)

class TagStatus(val ok: Boolean, val message: String)

data class TagEditorUi(
    val loading: Boolean = true,
    val song: TagSong? = null,
    val form: TagForm = TagForm(),
    val cover: CoverState = CoverState(),
    val currentCover: ByteArray? = null,
    val busy: Boolean = false,
    val status: TagStatus? = null,
    val confirmFile: Boolean = false,
    val pendingGrant: IntentSender? = null
) {
    private val base: Map<TagField, String> get() = song?.displayFields.orEmpty()
    val errors: Map<TagField, String> get() = form.errors()
    val coverChanged: Boolean get() = cover.edit !is CoverEdit.Keep
    val dirty: Boolean get() = song != null && (form.normalized() != base || coverChanged)
    /** Alasan Simpan ke File tidak tersedia (null = tersedia). */
    val fileBlocked: String? get() = song?.let { if (it.fileFields == null) (it.fileMessage ?: "Berkas tidak dapat diedit.") else null }
    val canSaveFile: Boolean get() = song != null && fileBlocked == null && errors.isEmpty() && dirty && !busy
    private val textChanged: Boolean get() = form.normalized() != base
    private val coverReplaced: Boolean get() = cover.edit is CoverEdit.Replace
    /** Simpan Lokal: teks (butuh identitas lagu) dan/atau sampul baru (disimpan sebagai sampul album). Hapus sampul hanya lewat Simpan ke File. */
    val canSaveLocal: Boolean get() = song != null && errors.isEmpty() && !busy && cover.edit !is CoverEdit.Remove &&
        (!textChanged || song.canonicalKey != null) && (textChanged || coverReplaced)
}

@HiltViewModel
class TagEditorViewModel @Inject constructor(
    savedState: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val repo: TagEditorRepository
) : ViewModel() {
    private val songId: String = checkNotNull(savedState["songId"])
    private val _ui = MutableStateFlow(TagEditorUi())
    val ui: StateFlow<TagEditorUi> = _ui

    init { reload(null) }

    private fun reload(status: TagStatus?) {
        viewModelScope.launch {
            val s = repo.load(songId)
            // Pratinjau = sampul yang dipakai Localify (sampul album); bila album tak punya, sampul tersemat di file.
            val current = s?.albumArtworkPath?.let { p -> withContext(Dispatchers.IO) { runCatching { File(p).takeIf { it.length() in 1..4_000_000 }?.readBytes() }.getOrNull() } } ?: s?.fileCover ?: s?.albumArtworkPath?.let { p -> withContext(Dispatchers.IO) { runCatching { File(p).takeIf { it.length() in 1..4_000_000 }?.readBytes() }.getOrNull() } }
            _ui.value = TagEditorUi(loading = false, song = s, form = TagForm.of(s?.displayFields.orEmpty()), currentCover = current, status = status)
        }
    }

    fun onField(f: TagField, v: String) { _ui.value = _ui.value.copy(form = _ui.value.form.with(f, v), status = null) }

    fun pickCover(uri: Uri) {
        _ui.value = _ui.value.copy(busy = true, status = null)
        viewModelScope.launch {
            val r = withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { readLimited(it, CoverPolicy.MAX_INPUT_BYTES) } ?: error("Gambar tidak dapat dibuka.")
                    bytes to CoverCompressor.prepare(bytes).getOrThrow()
                }
            }
            val ui = _ui.value
            _ui.value = r.fold(
                { (orig, img) -> ui.copy(busy = false, cover = CoverState(CoverEdit.Replace(img), img.bytes, coverInfo(orig.size, img))) },
                { e -> ui.copy(busy = false, status = TagStatus(false, e.message ?: "Gambar tidak dapat diproses.")) }
            )
        }
    }

    fun removeCover() { _ui.value = _ui.value.copy(cover = CoverState(CoverEdit.Remove), status = null) }
    fun resetCover() { _ui.value = _ui.value.copy(cover = CoverState(), status = null) }

    fun askSaveFile() { if (_ui.value.canSaveFile) _ui.value = _ui.value.copy(confirmFile = true) }
    fun cancelConfirm() { _ui.value = _ui.value.copy(confirmFile = false) }
    fun consumeGrant() { _ui.value = _ui.value.copy(pendingGrant = null) }
    fun dismissStatus() { _ui.value = _ui.value.copy(status = null) }

    /** Setelah pengguna menyetujui/menolak izin tulis sistem (MediaStore). */
    fun onGrantResult(ok: Boolean) {
        if (ok) saveFile() else _ui.value = _ui.value.copy(status = TagStatus(false, "Izin menulis ditolak; berkas tidak diubah."))
    }

    fun saveFile() {
        val ui = _ui.value
        val song = ui.song ?: return
        val base = song.fileFields ?: return
        if (ui.busy) return
        val cur = ui.form.normalized()
        val changed = TagField.entries.filter { cur[it].orEmpty() != base[it].orEmpty() }.associateWith { cur[it].orEmpty() }
        val cover = when (val c = ui.cover.edit) { CoverEdit.Remove -> if (song.fileCover != null) CoverEdit.Remove else CoverEdit.Keep; else -> c }
        val edit = TagEdit(changed, cover)
        _ui.value = ui.copy(busy = true, confirmFile = false, status = null)
        viewModelScope.launch {
            when (val r = repo.saveToFile(song, edit)) {
                is TagEditorRepository.SaveResult.Saved -> reload(TagStatus(true, r.message))
                is TagEditorRepository.SaveResult.Failed -> _ui.value = _ui.value.copy(busy = false, status = TagStatus(false, r.message))
                is TagEditorRepository.SaveResult.NeedsWriteGrant -> _ui.value = _ui.value.copy(busy = false, pendingGrant = r.sender)
            }
        }
    }

    fun saveLocal() {
        val ui = _ui.value
        val song = ui.song ?: return
        if (!ui.canSaveLocal) return
        val cur = ui.form.normalized()
        val changed = TagField.entries.filter { cur[it].orEmpty() != song.displayFields[it].orEmpty() }.associateWith { cur[it].orEmpty() }
        _ui.value = ui.copy(busy = true, status = null)
        viewModelScope.launch {
            when (val r = repo.saveLocally(song, changed, cur, ui.cover.edit)) {
                is TagEditorRepository.SaveResult.Saved -> reload(TagStatus(true, r.message))
                is TagEditorRepository.SaveResult.Failed -> _ui.value = _ui.value.copy(busy = false, status = TagStatus(false, r.message))
                is TagEditorRepository.SaveResult.NeedsWriteGrant -> _ui.value = _ui.value.copy(busy = false)
            }
        }
    }

    private fun coverInfo(originalBytes: Int, img: CoverImage): String {
        val kb = img.bytes.size / 1024
        val same = originalBytes == img.bytes.size
        return if (same) "${img.width}×${img.height} • $kb KB" else "${img.width}×${img.height} • $kb KB (dikompres dari ${originalBytes / 1024} KB)"
    }

    private fun readLimited(input: java.io.InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(64 * 1024)
        while (true) { val n = input.read(buf); if (n < 0) break; if (out.size() + n > max) error("Gambar terlalu besar."); out.write(buf, 0, n) }
        return out.toByteArray()
    }
}
