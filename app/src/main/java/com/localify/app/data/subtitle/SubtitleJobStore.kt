package com.localify.app.data.subtitle

import android.content.Context
import com.localify.app.domain.video.SubtitleCue
import com.localify.app.domain.video.SubtitleParser
import com.localify.app.domain.video.SubtitleWriters
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Status satu pekerjaan AI Subtitle. READY = semua potongan selesai, menunggu pengguna menyimpan/membuang hasilnya. */
enum class SubStatus { QUEUED, RUNNING, PAUSED, BLOCKED, READY, SAVED, FAILED, CANCELLED;
    val terminal: Boolean get() = this == SAVED || this == FAILED || this == CANCELLED
}

/** Isi manifest pekerjaan (disimpan di disk, berversi). [epoch] naik tiap perpindahan pemilik sewa; hanya pemilik ([leaseOwner]) pada [epoch] itu yang boleh menulis. */
data class SubtitleManifest(
    val jobId: String, val videoId: String, val mediaKey: String, val title: String, val uri: String,
    val modelId: String, val language: String, val chunkMs: Long, val totalMs: Long, val sizeBytes: Long, val totalChunks: Int,
    val status: SubStatus = SubStatus.QUEUED, val reason: String = "", val nextChunk: Int = 0,
    val epoch: Int = 0, val leaseOwner: String? = null, val heartbeatMs: Long = 0L,
    val takeovers: Int = 0, val takeoverWindowStartMs: Long = 0L,
    /** true bila dimulai/dilanjutkan oleh pengguna (menentukan penangguhan playback); pemulihan otomatis menjadikannya false. */
    val userInitiated: Boolean = true,
    val createdMs: Long = 0L, val version: Int = 1
) {
    val percent: Int get() = if (totalChunks <= 0) 0 else (nextChunk * 100 / totalChunks).coerceIn(0, 100)
}

class LeaseLostException : RuntimeException("lease hilang")

/** Satu-satunya slot pekerjaan Subtitle (global). Semua penulisan manifest/potongan terjadi di bawah kunci dan memeriksa epoch+pemilik, lalu rename atomik. */
@Singleton
class SubtitleJobStore(private val dir: File, private val now: () -> Long = System::currentTimeMillis) {
    @Inject constructor(@ApplicationContext context: Context) : this(File(context.noBackupFilesDir, "ai_subtitle"))

    val runs = SubtitleRunRegistry(now)
    private val _current = MutableStateFlow<SubtitleManifest?>(null)
    val current: StateFlow<SubtitleManifest?> = _current

    private val manifestFile get() = File(dir, "manifest.properties")
    private fun chunkFile(i: Int) = File(dir, "chunk_$i.ass")
    private val resultFile get() = File(dir, "result.ass")

    /** Membaca dari disk dan memperbarui [current]. null bila tidak ada pekerjaan; manifest rusak -> slot dibersihkan dan null. */
    fun refresh(): SubtitleManifest? = synchronized(LOCK) {
        val m = readLocked()
        _current.value = m
        m
    }

    /** Slot bebas (tidak ada pekerjaan, atau yang terakhir sudah final): pekerjaan baru boleh dibuat. */
    fun isFree(): Boolean = synchronized(LOCK) { readLocked()?.status?.terminal != false }

    /** Membuat pekerjaan baru; false bila slot dipakai pekerjaan yang belum final. */
    fun create(m: SubtitleManifest): Boolean = synchronized(LOCK) {
        val existing = readLocked()
        if (existing != null && !existing.status.terminal) return false
        dir.deleteRecursively(); dir.mkdirs()
        write(m, "new"); true
    }

    /** Mengambil sewa: hanya bila pekerjaan belum final dan sewa kosong/basi. Mengembalikan manifest baru (epoch naik, RUNNING) atau null. */
    fun acquire(owner: String): SubtitleManifest? = synchronized(LOCK) {
        val m = readLocked() ?: return null
        if (m.status.terminal || m.status == SubStatus.READY || m.status == SubStatus.BLOCKED) return null
        if (m.leaseOwner != null && now() - m.heartbeatMs < STALE_MS) return null
        // Sisa berkas sementara dari pemilik lama (mati/dipagari) adalah yatim: pemilik lama tidak bisa menulis lagi sebelum memeriksa sewa, jadi aman dibuang.
        dir.listFiles { f -> f.name.endsWith(".tmp") }?.forEach { it.delete() }
        val n = m.copy(status = SubStatus.RUNNING, reason = "", epoch = m.epoch + 1, leaseOwner = owner, heartbeatMs = now())
        write(n, owner); n
    }

    /** Menulis perubahan sebagai pemilik sewa [owner]/[epoch]; salah satunya tidak cocok -> [LeaseLostException] (tidak ada yang ditulis). */
    fun commit(owner: String, epoch: Int, change: (SubtitleManifest) -> SubtitleManifest): SubtitleManifest = synchronized(LOCK) {
        val m = readLocked() ?: throw LeaseLostException()
        if (m.epoch != epoch || m.leaseOwner != owner) throw LeaseLostException()
        val n = change(m).copy(epoch = m.epoch, leaseOwner = owner, jobId = m.jobId)
        write(n, owner); n
    }

    fun heartbeat(owner: String, epoch: Int): SubtitleManifest = commit(owner, epoch) { it.copy(heartbeatMs = now()) }

    /** Melepas sewa (status ditentukan [change]); diam bila sewa sudah hilang. */
    fun release(owner: String, epoch: Int, change: (SubtitleManifest) -> SubtitleManifest) {
        synchronized(LOCK) {
            val m = readLocked() ?: return
            if (m.epoch != epoch || m.leaseOwner != owner) return
            write(change(m).copy(epoch = m.epoch, leaseOwner = null, jobId = m.jobId), owner)
        }
    }

    /** Tindakan pengguna (batal/lanjutkan/hapus): menaikkan epoch dan mengosongkan sewa, jadi worker yang masih berjalan langsung ditolak. */
    fun userChange(change: (SubtitleManifest) -> SubtitleManifest): SubtitleManifest? = synchronized(LOCK) {
        val m = readLocked() ?: return null
        trace("userChange")
        val n = change(m).copy(epoch = m.epoch + 1, leaseOwner = null, jobId = m.jobId)
        write(n, "user"); n
    }

    sealed interface Fence { data class Ok(val m: SubtitleManifest) : Fence; data class TooMany(val m: SubtitleManifest) : Fence; data object None : Fence }

    /** Pagar pengambilalihan: epoch+1, sewa kosong, PAUSED(INTERRUPTED); lebih dari [MAX_TAKEOVERS] dalam [TAKEOVER_WINDOW_MS] -> FAILED(STUCK). */
    fun fence(): Fence = synchronized(LOCK) {
        val m = readLocked() ?: return Fence.None
        if (m.status.terminal) return Fence.None
        val t = now()
        val inWindow = m.takeoverWindowStartMs != 0L && t - m.takeoverWindowStartMs < TAKEOVER_WINDOW_MS
        val count = if (inWindow) m.takeovers + 1 else 1
        val start = if (inWindow) m.takeoverWindowStartMs else t
        if (count > MAX_TAKEOVERS) {
            val n = m.copy(status = SubStatus.FAILED, reason = "STUCK", epoch = m.epoch + 1, leaseOwner = null, takeovers = count, takeoverWindowStartMs = start)
            write(n, "fence"); return Fence.TooMany(n)
        }
        val n = m.copy(status = SubStatus.PAUSED, reason = "INTERRUPTED", epoch = m.epoch + 1, leaseOwner = null, takeovers = count, takeoverWindowStartMs = start, userInitiated = false)
        write(n, "fence"); Fence.Ok(n)
    }

    // ---------- potongan dan hasil ----------

    /** Menyimpan cue milik potongan [index] (hanya pemilik sewa). */
    fun writeChunk(owner: String, epoch: Int, index: Int, cues: List<SubtitleCue>) = synchronized(LOCK) {
        val m = readLocked() ?: throw LeaseLostException()
        if (m.epoch != epoch || m.leaseOwner != owner) throw LeaseLostException()
        atomicWrite(chunkFile(index), SubtitleWriters.ass(cues), "$epoch")
    }

    /** Cue potongan 0 sampai [count]-1 yang sudah tersimpan (potongan hilang/rusak dibaca kosong). */
    fun readChunks(count: Int): List<List<SubtitleCue>> = synchronized(LOCK) {
        (0 until count).map { i -> chunkFile(i).takeIf { it.isFile }?.let { SubtitleParser.parse(it.readText()) }.orEmpty() }
    }

    fun writeResult(owner: String, epoch: Int, text: String) = synchronized(LOCK) {
        val m = readLocked() ?: throw LeaseLostException()
        if (m.epoch != epoch || m.leaseOwner != owner) throw LeaseLostException()
        atomicWrite(resultFile, text, "$epoch")
    }

    /** Menimpa hasil (suntingan pengguna di pratinjau). */
    fun overwriteResult(text: String) = synchronized(LOCK) { atomicWrite(resultFile, text, "user") }

    fun resultText(): String? = synchronized(LOCK) { resultFile.takeIf { it.isFile }?.readText() }

    fun clear() = synchronized(LOCK) { trace("clear"); dir.deleteRecursively(); _current.value = null }

    /** Jejak diagnosa (tanpa isi pengguna): siapa yang mengubah/menghapus slot. */
    private fun trace(what: String) { runCatching { android.util.Log.i("LocalifySub", what + " <- " + Throwable().stackTrace.drop(2).take(4).joinToString(" < ") { it.className.substringAfterLast(".") + "." + it.methodName }) } }

    // ---------- internal ----------

    private fun readLocked(): SubtitleManifest? {
        val f = manifestFile
        if (!f.isFile) return null
        return try {
            f.inputStream().use { Properties().apply { load(it) } }.toManifest()
        } catch (e: Exception) {
            runCatching { android.util.Log.w("LocalifySub", "manifest tidak terbaca, slot dibersihkan: " + e) }
            dir.deleteRecursively(); null // manifest rusak: tidak ada yang bisa dipulihkan dengan aman
        }
    }

    private fun write(m: SubtitleManifest, tag: String) {
        // Batal oleh pengguna = tidak ada yang perlu dipulihkan: buang manifest, potongan, dan hasil sementara sekaligus (slot bebas).
        if (m.status == SubStatus.CANCELLED) { dir.deleteRecursively(); _current.value = null; return }
        dir.mkdirs()
        val p = Properties()
        p["version"] = m.version.toString(); p["jobId"] = m.jobId; p["videoId"] = m.videoId; p["mediaKey"] = m.mediaKey; p["title"] = m.title; p["uri"] = m.uri
        p["modelId"] = m.modelId; p["language"] = m.language; p["chunkMs"] = m.chunkMs.toString(); p["totalMs"] = m.totalMs.toString()
        p["sizeBytes"] = m.sizeBytes.toString(); p["totalChunks"] = m.totalChunks.toString(); p["status"] = m.status.name; p["reason"] = m.reason
        p["nextChunk"] = m.nextChunk.toString(); p["epoch"] = m.epoch.toString(); p["leaseOwner"] = m.leaseOwner.orEmpty()
        p["heartbeatMs"] = m.heartbeatMs.toString(); p["takeovers"] = m.takeovers.toString(); p["takeoverWindowStartMs"] = m.takeoverWindowStartMs.toString()
        p["userInitiated"] = m.userInitiated.toString(); p["createdMs"] = m.createdMs.toString()
        val tmp = File(dir, "manifest.$tag.${m.epoch}.tmp")
        tmp.outputStream().use { p.store(it, null) }
        move(tmp, manifestFile)
        _current.value = m
    }

    private fun atomicWrite(target: File, text: String, tag: String) {
        dir.mkdirs()
        val tmp = File(dir, target.name + ".$tag.tmp")
        tmp.writeText(text)
        move(tmp, target)
    }

    private fun move(from: File, to: File) {
        try {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (e: IOException) {
            throw e
        }
    }

    private fun Properties.toManifest(): SubtitleManifest {
        fun s(k: String) = getProperty(k) ?: error("kunci $k hilang")
        if (s("version").toInt() != 1) error("versi tidak dikenal")
        return SubtitleManifest(
            jobId = s("jobId"), videoId = s("videoId"), mediaKey = s("mediaKey"), title = s("title"), uri = s("uri"), modelId = s("modelId"),
            language = s("language"), chunkMs = s("chunkMs").toLong(), totalMs = s("totalMs").toLong(), sizeBytes = s("sizeBytes").toLong(),
            totalChunks = s("totalChunks").toInt(), status = SubStatus.valueOf(s("status")), reason = s("reason"), nextChunk = s("nextChunk").toInt(),
            epoch = s("epoch").toInt(), leaseOwner = s("leaseOwner").ifEmpty { null }, heartbeatMs = s("heartbeatMs").toLong(),
            takeovers = s("takeovers").toInt(), takeoverWindowStartMs = s("takeoverWindowStartMs").toLong(),
            userInitiated = s("userInitiated").toBoolean(), createdMs = s("createdMs").toLong()
        )
    }

    companion object {
        const val STALE_MS = 90_000L
        const val MAX_TAKEOVERS = 3
        const val TAKEOVER_WINDOW_MS = 10 * 60_000L
        private val LOCK = Any()
    }
}

/** Catatan worker yang sedang berjalan di PROSES ini (aplikasi satu proses). Dipakai membedakan worker hantu (tak terdaftar) dari worker macet (terdaftar, tick basi). */
class SubtitleRunRegistry(private val now: () -> Long = System::currentTimeMillis) {
    class Entry(val owner: String, @Volatile var lastTickMs: Long, val abort: () -> Unit)

    private val map = ConcurrentHashMap<String, Entry>()
    fun register(owner: String, abort: () -> Unit) { map[owner] = Entry(owner, now(), abort) }
    fun tick(owner: String) { map[owner]?.lastTickMs = now() }
    fun unregister(owner: String) { map.remove(owner) }
    fun entry(): Entry? = map.values.firstOrNull()
    fun abortAll() { map.values.forEach { runCatching { it.abort() } } }
}

enum class WorkState { NONE, ENQUEUED, RUNNING, BLOCKED, FINISHED }

sealed interface ReconcileAction {
    data object None : ReconcileAction
    data object CancelWork : ReconcileAction
    data class Enqueue(val delayMs: Long) : ReconcileAction
    data object TakeOver : ReconcileAction
}

/** Keputusan murni rekonsiliasi (manifest x status WorkManager x catatan proses). */
object SubtitleReconciler {
    const val RETRY_DELAY_MS = 3 * 60_000L

    fun decide(m: SubtitleManifest?, work: WorkState, entry: SubtitleRunRegistry.Entry?, now: Long): ReconcileAction {
        if (m == null) return if (work == WorkState.ENQUEUED || work == WorkState.RUNNING) ReconcileAction.CancelWork else ReconcileAction.None
        val workActive = work == WorkState.ENQUEUED || work == WorkState.RUNNING
        val stale = now - m.heartbeatMs >= SubtitleJobStore.STALE_MS
        return when (m.status) {
            // READY: Work yang masih RUNNING sedang menutup diri (melepas sewa, memposting notifikasi); membatalkannya membuat worker mengira pengguna membatalkan dan hasil hilang.
            SubStatus.READY -> if (work == WorkState.ENQUEUED) ReconcileAction.CancelWork else ReconcileAction.None
            SubStatus.SAVED, SubStatus.FAILED, SubStatus.CANCELLED, SubStatus.BLOCKED ->
                if (workActive) ReconcileAction.CancelWork else ReconcileAction.None
            SubStatus.RUNNING -> when {
                work == WorkState.RUNNING && !stale -> ReconcileAction.None
                work == WorkState.RUNNING -> if (entry == null || now - entry.lastTickMs >= SubtitleJobStore.STALE_MS) ReconcileAction.TakeOver else ReconcileAction.None // tick segar = hanya terlambat menulis
                work == WorkState.ENQUEUED -> ReconcileAction.None // worker berikutnya mengambil sewa basi sendiri
                entry != null && now - entry.lastTickMs < SubtitleJobStore.STALE_MS -> ReconcileAction.None // baru mulai
                else -> ReconcileAction.TakeOver // tidak ada worker apa pun
            }
            SubStatus.QUEUED -> if (workActive) ReconcileAction.None else ReconcileAction.Enqueue(0)
            SubStatus.PAUSED -> if (workActive) ReconcileAction.None else ReconcileAction.Enqueue(RETRY_DELAY_MS)
        }
    }
}
