package com.localify.app.data.ai

/**
 * Binding JNI ke mesin Whisper (libwhisper). Nama kelas dan paket terikat pada JNI_FN di localify_whisper_jni.cpp: jangan diganti tanpa mengubah keduanya.
 * Pada ABI selain arm64-v8a, library berisi STUB: nativeEngineAvailable() == 0.
 */
object WhisperNative {
    @Volatile var loadError: String? = null
        private set

    val loaded: Boolean = try {
        System.loadLibrary("localify_whisper")
        true
    } catch (t: UnsatisfiedLinkError) {
        loadError = t.message
        false
    }

    // Kode galat sesuai lw::Code di native.
    const val OK = 0
    const val UNSUPPORTED = -1
    const val FILE_MISSING = -2
    const val BAD_MAGIC = -3
    const val INIT_FAILED = -4
    const val CANCELLED = -5
    const val TRANSCRIBE_FAILED = -6
    const val BUSY = -7
    const val BAD_ARG = -8

    @JvmStatic external fun nativeEngineAvailable(): Int
    @JvmStatic external fun nativeEngineInfo(): String
    @JvmStatic external fun nativeCheckHeader(path: String): Int
    /**
     * 0 = gagal (lihat nativeLastError()/nativeLastLog()); selain 0 = handle buram.
     * JANGAN menguji "> 0": handle adalah pointer ber-tag (Android 11+ arm64) dan bisa NEGATIF sebagai Long.
     */
    @JvmStatic external fun nativeInit(path: String): Long
    @JvmStatic external fun nativeLastError(): Int
    /** Log asli whisper.cpp/ggml (ekor, maks ~16 KB). */
    @JvmStatic external fun nativeLastLog(): String
    @JvmStatic external fun nativeClearLog()
    @JvmStatic external fun nativeFree(handle: Long)
    @JvmStatic external fun nativeTranscribe(handle: Long, pcm: FloatArray, lang: String, threads: Int): Int
    @JvmStatic external fun nativeCancel(handle: Long)
    @JvmStatic external fun nativeProgress(handle: Long): Int
    /** Statistik run satu baris (elapsed, CPU, progres, jendela, segmen, RSS); aman dipanggil dari thread lain. */
    @JvmStatic external fun nativeRunStats(handle: Long): String
    @JvmStatic external fun nativeSegCount(handle: Long): Int
    @JvmStatic external fun nativeSegT0(handle: Long, i: Int): Long
    @JvmStatic external fun nativeSegT1(handle: Long, i: Int): Long
    @JvmStatic external fun nativeSegTextUtf8(handle: Long, i: Int): ByteArray?
    fun segText(handle: Long, i: Int): String = nativeSegTextUtf8(handle, i)?.toString(Charsets.UTF_8) ?: ""

    // Waktu per token (8.8). Satuan waktu 10 ms; hanya token teks. Teks berupa byte UTF-8 mentah (bisa terpotong).
    @JvmStatic external fun nativeSetTokenTimestamps(handle: Long, enabled: Boolean)
    @JvmStatic external fun nativeTokCount(handle: Long, seg: Int): Int
    @JvmStatic external fun nativeTokT0(handle: Long, seg: Int, j: Int): Long
    @JvmStatic external fun nativeTokT1(handle: Long, seg: Int, j: Int): Long
    @JvmStatic external fun nativeTokTextUtf8(handle: Long, seg: Int, j: Int): ByteArray?

    fun codeName(c: Int): String = when (c) {
        OK -> "OK"
        UNSUPPORTED -> "UNSUPPORTED(stub)"
        FILE_MISSING -> "FILE_MISSING"
        BAD_MAGIC -> "BAD_MAGIC"
        INIT_FAILED -> "INIT_FAILED"
        CANCELLED -> "CANCELLED"
        TRANSCRIBE_FAILED -> "TRANSCRIBE_FAILED"
        BUSY -> "BUSY"
        BAD_ARG -> "BAD_ARG"
        else -> "KODE_$c"
    }
}
