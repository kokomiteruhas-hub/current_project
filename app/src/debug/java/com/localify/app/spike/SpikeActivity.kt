package com.localify.app.spike

import com.localify.app.data.ai.WhisperNative

import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import android.view.ViewGroup
import android.widget.Button
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Spike 8.0 — layar uji DEBUG saja (tidak ada di rilis). Satu proses (T7). Tanpa INTERNET.
 * Tidak menyentuh pemutaran, database, atau manifest utama.
 * Alur: Info engine -> Impor model (SAF, SHA-256 satu lintasan) -> Muat -> Pilih WAV -> Transkripsi -> Batal -> Bebaskan.
 */
class SpikeActivity : ComponentActivity() {
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var out: TextView
    private val handle = AtomicLong(0L)
    private var pcm: FloatArray? = null
    private var modelFile: File? = null

    // Pilihan uji (sesi 3). Nilai awal SENGAJA sama dengan perilaku lama (bahasa "id", threads = cores-1) agar
    // tidak ada perubahan diam-diam; pilihan aktif selalu tampil di label dan di log "TRANSKRIPSI mulai".
    private val langCodes = arrayOf("id", "ja", "ko", "en", "auto")
    private val langLabels = arrayOf("Indonesia (id)", "Jepang (ja)", "Korea (ko)", "Inggris (en)", "Deteksi otomatis (auto)")
    @Volatile private var selLang = "id"
    @Volatile private var selThreads = 0   // 0 = default lama: availableProcessors()-1
    private val heartbeat = Executors.newSingleThreadScheduledExecutor()
    private var hbFuture: ScheduledFuture<*>? = null

    private val pickModel = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) importModel(uri) }
    private val pickAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) loadWav(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }
        fun btn(label: String, action: () -> Unit) = Button(this).apply {
            text = label; setOnClickListener { action() }
            root.addView(this, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        btn("1. Info engine / ABI") { info() }
        btn("2. Impor model GGML (SAF)") { pickModel.launch(arrayOf("*/*")) }
        btn("3. Muat model") { loadModel() }
        btn("4. Pilih audio WAV 16 kHz mono PCM16") { pickAudio.launch(arrayOf("audio/*", "application/octet-stream")) }
        fun picker(title: String, labels: Array<String>, initial: Int, onSel: (Int) -> Unit) {
            root.addView(TextView(this).apply { text = title; textSize = 13f })
            root.addView(Spinner(this).apply {
                adapter = ArrayAdapter(this@SpikeActivity, android.R.layout.simple_spinner_dropdown_item, labels)
                setSelection(initial)
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { onSel(pos) }
                    override fun onNothingSelected(p: AdapterView<*>?) {}
                }
            })
        }
        val cores = Runtime.getRuntime().availableProcessors()
        val threadOpts = intArrayOf(0, 1, 2, 3, 4, 6).filter { it <= cores }.toIntArray()
        picker("Bahasa transkripsi (awal: id = perilaku lama; pilih ja untuk audio Jepang)", langLabels, 0) { selLang = langCodes[it] }
        picker("Threads (awal: default lama = cores-1 = ${(cores - 1).coerceAtLeast(1)})",
            threadOpts.map { if (it == 0) "default lama (cores-1)" else "$it threads" }.toTypedArray(), 0) { selThreads = threadOpts[it] }
        btn("5. Transkripsi (bahasa & threads sesuai pilihan di atas)") { transcribe(selLang, selThreads) }
        btn("6. Batal (ukur latensi)") { cancel() }
        btn("7. Bebaskan model") { freeModel() }
        out = TextView(this).apply { setTextIsSelectable(true); textSize = 12f }
        root.addView(out)
        setContentView(ScrollView(this).apply { addView(root) })
        info()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Batalkan lalu bebaskan di thread kerja (setelah transkripsi yang berjalan kembali) agar tidak ada konteks tertinggal.
        val h = handle.getAndSet(0L)
        if (h != 0L) {
            WhisperNative.nativeCancel(h)
            io.execute { WhisperNative.nativeFree(h) }
        }
        heartbeat.shutdownNow()
        io.shutdown()
    }

    private fun log(s: String) {
        val line = "[${java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date())}] $s"
        runOnUiThread { out.append(line + "\n") }
        try { File(filesDir, "spike_log.txt").appendText(line + "\n") } catch (_: Throwable) {}
    }

    private fun mem(): String {
        val st = try { File("/proc/self/status").readLines() } catch (_: Throwable) { emptyList() }
        fun kb(k: String) = st.firstOrNull { it.startsWith(k) }?.substringAfter(':')?.trim() ?: "?"
        val mi = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
        return "VmHWM=${kb("VmHWM")} VmRSS=${kb("VmRSS")} PSS=${mi.totalPss}kB nativePSS=${mi.nativePss}kB"
    }

    private fun info() {
        log("ABI perangkat: ${Build.SUPPORTED_ABIS.joinToString()} | ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        log("lib dimuat=${WhisperNative.loaded} galat=${WhisperNative.loadError}")
        if (WhisperNative.loaded) {
            log("engine tersedia=${WhisperNative.nativeEngineAvailable()}")
            log("info: ${WhisperNative.nativeEngineInfo()}")
        }
        log("memori awal: ${mem()}")
    }

    private fun importModel(uri: Uri) = io.execute {
        try {
            val dir = File(noBackupFilesDir, "spike_models").apply { mkdirs() }
            val part = File(dir, "model.bin.part")
            val md = MessageDigest.getInstance("SHA-256")
            var total = 0L
            val t0 = SystemClock.elapsedRealtime()
            contentResolver.openInputStream(uri)!!.use { ins ->
                part.outputStream().use { os ->
                    val buf = ByteArray(1 shl 20)
                    while (true) {
                        val n = ins.read(buf); if (n < 0) break
                        md.update(buf, 0, n); os.write(buf, 0, n); total += n
                    }
                }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            val dst = File(dir, "model.bin")
            if (dst.exists()) dst.delete()
            if (!part.renameTo(dst)) throw IllegalStateException("rename gagal")
            modelFile = dst
            log("IMPOR OK: $total byte, SHA-256=$hex, ${SystemClock.elapsedRealtime() - t0} ms, lokasi=noBackupFilesDir/spike_models/model.bin")
            log("Bandingkan SHA-256 dan ukuran di atas dengan nilai sumber resmi (PHASE8_SPIKE_REPORT §5). Aplikasi TIDAK membandingkan otomatis.")
        } catch (t: Throwable) { log("IMPOR GAGAL: $t") }
    }

    private fun loadModel() = io.execute {
        val f = modelFile ?: File(File(noBackupFilesDir, "spike_models"), "model.bin").takeIf { it.exists() }
        if (f == null) { log("Belum ada model. Impor dulu."); return@execute }
        if (!WhisperNative.loaded) { log("Library tidak termuat: ${WhisperNative.loadError}"); return@execute }
        if (handle.get() != 0L) { log("Model sudah dimuat (handle=0x${java.lang.Long.toHexString(handle.get())})."); return@execute }
        log("sebelum muat: ${mem()}")
        val hc = WhisperNative.nativeCheckHeader(f.absolutePath)
        log("cek header: ${WhisperNative.codeName(hc)}")
        val t0 = SystemClock.elapsedRealtime()
        log("berkas: ${f.absolutePath} ada=${f.exists()} bisaBaca=${f.canRead()} ukuran=${f.length()} byte")
        WhisperNative.nativeClearLog()
        val h = WhisperNative.nativeInit(f.absolutePath)
        val dt = SystemClock.elapsedRealtime() - t0
        if (h != 0L) {
            handle.set(h)
            // handle negatif sebagai Long = pointer ber-tag (normal di Android 11+ arm64) — akar bug B-1.
            log("MUAT OK dalam $dt ms (${f.length()} byte) handle=0x${java.lang.Long.toHexString(h)} (sebagai Long: ${if (h < 0) "NEGATIF" else "positif"})")
        } else {
            log("MUAT GAGAL: ${WhisperNative.codeName(WhisperNative.nativeLastError())} ($dt ms)")
        }
        logNative("log whisper.cpp/ggml saat muat")
        log("sesudah muat: ${mem()}")
    }

    private fun logNative(title: String) {
        val t = WhisperNative.nativeLastLog().trimEnd()
        log("--- $title (${t.length} char) ---")
        if (t.isEmpty()) log("(kosong)") else t.lines().takeLast(60).forEach { log("  | $it") }
        log("--- akhir log native ---")
    }

    private fun loadWav(uri: Uri) = io.execute {
        try {
            val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(bytes.size > 44 && String(bytes, 0, 4) == "RIFF" && String(bytes, 8, 4) == "WAVE") { "bukan WAV RIFF" }
            var pos = 12; var fmtOk = false; var dataOff = -1; var dataLen = 0
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4); val len = bb.getInt(pos + 4)
                if (id == "fmt ") {
                    val fmt = bb.getShort(pos + 8).toInt(); val ch = bb.getShort(pos + 10).toInt()
                    val rate = bb.getInt(pos + 12); val bits = bb.getShort(pos + 22).toInt()
                    require(fmt == 1 && ch == 1 && rate == 16000 && bits == 16) { "WAV harus PCM16 mono 16 kHz (didapat fmt=$fmt ch=$ch rate=$rate bits=$bits). Konversi: ffmpeg -i in.mp3 -ar 16000 -ac 1 -c:a pcm_s16le out.wav" }
                    fmtOk = true
                } else if (id == "data") { dataOff = pos + 8; dataLen = minOf(len, bytes.size - dataOff); break }
                pos += 8 + len + (len and 1)
            }
            require(fmtOk && dataOff > 0) { "chunk fmt/data tidak lengkap" }
            val n = dataLen / 2
            pcm = FloatArray(n) { bb.getShort(dataOff + it * 2) / 32768f }
            log("WAV OK: $n sampel = ${"%.2f".format(n / 16000.0)} detik")
        } catch (t: Throwable) { log("WAV GAGAL: ${t.message}") }
    }

    private fun cpuJiffies(): Long = try {
        // utime+stime proses (field 14,15 /proc/self/stat; satuan jiffy 10 ms pada Android). Hanya untuk heartbeat.
        val f = File("/proc/self/stat").readText().substringAfterLast(')').trim().split(' ')
        f[11].toLong() + f[12].toLong()
    } catch (_: Throwable) { -1L }

    /** Heartbeat tiap 5 s selama transkripsi: bukti hidup/macet tanpa membebani (satu pembacaan atomik + /proc). */
    private fun startHeartbeat(h: Long) {
        val t0 = SystemClock.elapsedRealtime()
        hbFuture = heartbeat.scheduleWithFixedDelay({
            try {
                log("  HB +${(SystemClock.elapsedRealtime() - t0) / 1000}s | ${WhisperNative.nativeRunStats(h)} | cpuProses=${cpuJiffies() * 10}ms | ${mem()}")
            } catch (_: Throwable) {}
        }, 5, 5, TimeUnit.SECONDS)
    }
    private fun stopHeartbeat() { hbFuture?.cancel(false); hbFuture = null }

    private fun transcribe(lang: String, threadsSel: Int) = io.execute {
        val h = handle.get(); val p = pcm
        if (h == 0L) { log("Muat model dulu."); return@execute }
        if (p == null) { log("Pilih WAV dulu."); return@execute }
        val cores = Runtime.getRuntime().availableProcessors()
        val threads = if (threadsSel > 0) threadsSel else (cores - 1).coerceAtLeast(1)
        log("TRANSKRIPSI mulai: lang=$lang threads=$threads (cores=$cores, ${if (threadsSel > 0) "dipilih" else "default lama"}) durasi=${"%.2f".format(p.size / 16000.0)}s | ${mem()}")
        val t0 = SystemClock.elapsedRealtime()
        WhisperNative.nativeClearLog()
        startHeartbeat(h)
        val rc = try { WhisperNative.nativeTranscribe(h, p, lang, threads) } finally { stopHeartbeat() }
        val dt = SystemClock.elapsedRealtime() - t0
        log("TRANSKRIPSI selesai: ${WhisperNative.codeName(rc)} dalam $dt ms, RTF=${"%.3f".format(dt / 1000.0 / (p.size / 16000.0))} | ${mem()}")
        logNative("log whisper.cpp/ggml + [localify] progres/timings")
        if (rc == WhisperNative.OK) {
            val n = WhisperNative.nativeSegCount(h)
            log("segmen=$n")
            for (i in 0 until n) log("  [${WhisperNative.nativeSegT0(h, i) * 10}-${WhisperNative.nativeSegT1(h, i) * 10} ms] ${WhisperNative.segText(h, i).trim()}")
        }
    }

    private fun cancel() {
        val h = handle.get(); if (h == 0L) { log("Tidak ada model."); return }
        val t = SystemClock.elapsedRealtime()
        WhisperNative.nativeCancel(h)
        log("Batal diminta pada t=$t. Latensi batal = selisih ke baris 'TRANSKRIPSI selesai: CANCELLED' (catat dari log).")
    }

    private fun freeModel() = io.execute {
        val h = handle.getAndSet(0L)
        if (h != 0L) { WhisperNative.nativeFree(h); log("model dibebaskan | ${mem()}") } else log("Tidak ada model termuat.")
    }
}
