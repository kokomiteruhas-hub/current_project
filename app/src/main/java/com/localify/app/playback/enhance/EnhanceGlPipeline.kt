package com.localify.app.playback.enhance

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import com.localify.app.domain.video.EnhanceParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Tahap GL Video Enhancement di antara dekoder dan permukaan tampilan. Dekoder (ExoPlayer, satu-satunya) menulis ke [prepare] -> SurfaceTexture OES; tiap frame
 * digambar ke permukaan tampilan (window surface EGL dari Surface TextureView) dengan SATU shader gabungan (varian dikompilasi per kombinasi efek aktif, jadi efek
 * yang mati tidak membebani GPU). Pacing frame tetap ditentukan ExoPlayer (stempel waktu frame diteruskan). Seluruh pekerjaan GL berjalan di satu HandlerThread
 * yang dihentikan penuh oleh [release]. Kegagalan apa pun dilaporkan lewat [onFailure] dan pemanggil kembali ke jalur langsung.
 *
 * Algoritma (ruang warna SDR gamma-encoded dari dekoder, 3x3 tetangga pada kisi piksel KELUARAN): denoise bilateral berbobot luma (menjaga tepi), sharpen unsharp-mask
 * pada luma saja dengan coring (noise tidak dikuatkan) dan batas overshoot terhadap min/maks lokal (tanpa halo), lalu brightness/gamma (angkat tengah-tonal yang
 * menjaga hitam dan putih), contrast (kurva-S luma yang dilindungi di bayangan dan highlight), warna (vibrance dengan perlindungan warna kulit + saturasi ringan),
 * dan dither statis ±0,5 LSB (anti banding).
 */
class EnhanceGlPipeline(private val onFailure: (String) -> Unit) {
    private val thread = HandlerThread("EnhanceGL").also { it.start() }
    private val handler = Handler(thread.looper)

    @Volatile private var params = EnhanceParams()

    private class Prog(val id: Int, val aPos: Int, val aTex: Int, val uMat: Int, val uTex: Int, val uDX: Int, val uDY: Int, val uSharp: Int, val uDenoise: Int, val uContrast: Int, val uColor: Int, val uBright: Int, val uGamma: Int)

    private var dpy: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var ctx: EGLContext = EGL14.EGL_NO_CONTEXT
    private var cfg: EGLConfig? = null
    private var pbuffer: EGLSurface = EGL14.EGL_NO_SURFACE
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var texId = 0
    private val programs = HashMap<Int, Prog>()
    private var st: SurfaceTexture? = null
    private var input: Surface? = null
    private var hasFrame = false
    private val stMatrix = FloatArray(16)
    private val sizeBuf = IntArray(1)
    @Volatile private var failed = false

    private val quad: FloatBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        // x, y, s, t (segi empat penuh layar; s,t sebelum matriks transformasi SurfaceTexture)
        put(floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f)); position(0)
    }

    private fun <T> call(block: () -> T): T? {
        val latch = CountDownLatch(1)
        var result: T? = null
        var error: Throwable? = null
        handler.post { try { result = block() } catch (t: Throwable) { error = t } finally { latch.countDown() } }
        if (!latch.await(3, TimeUnit.SECONDS)) return null
        return if (error != null) null else result
    }

    /** Menyiapkan EGL, tekstur OES, dan SurfaceTexture; mengembalikan Surface masukan untuk dekoder, atau null bila gagal. Dipanggil dari thread mana pun. */
    fun prepare(initial: EnhanceParams): Surface? { params = initial; return call { initGl(); input } }

    /** Memasang permukaan tampilan (mengganti yang lama). false bila gagal (mis. permukaan masih dipegang produser lain). */
    fun attachDisplay(display: Surface): Boolean = call { createWindow(display); true } ?: false

    /** Melepas permukaan tampilan (koneksi produser ke Surface diputus) tanpa menghentikan pipeline. */
    fun detachDisplay() { call { destroyWindow() } }

    /** Mengganti parameter efek; berlaku di frame berikutnya, dan frame terakhir digambar ulang segera (termasuk saat video dijeda). */
    fun setParams(p: EnhanceParams) {
        params = p
        handler.post { if (!failed && hasFrame && window != EGL14.EGL_NO_SURFACE) drawSafely(redraw = true) }
    }

    /** Melepas semua sumber daya GL dan menghentikan thread; aman dipanggil dua kali. */
    fun release() {
        call { releaseGl() }
        thread.quitSafely()
        runCatching { thread.join(2000) }
    }

    // ---- hanya di thread GL ----

    private fun initGl() {
        dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(dpy != EGL14.EGL_NO_DISPLAY) { "eglGetDisplay" }
        val ver = IntArray(2)
        check(EGL14.eglInitialize(dpy, ver, 0, ver, 1)) { "eglInitialize" }
        val attribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val n = IntArray(1)
        check(EGL14.eglChooseConfig(dpy, attribs, 0, configs, 0, 1, n, 0) && n[0] > 0) { "eglChooseConfig" }
        cfg = configs[0]
        ctx = EGL14.eglCreateContext(dpy, cfg, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        check(ctx != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
        pbuffer = EGL14.eglCreatePbufferSurface(dpy, cfg, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        check(pbuffer != EGL14.EGL_NO_SURFACE) { "eglCreatePbufferSurface" }
        check(EGL14.eglMakeCurrent(dpy, pbuffer, pbuffer, ctx)) { "eglMakeCurrent pbuffer" }

        programFor(params.mask) // gagal kompilasi di sini = gagal prepare (kembali ke jalur langsung)
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        texId = tex[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        val s = SurfaceTexture(texId)
        s.setOnFrameAvailableListener({ onFrame() }, handler)
        st = s
        input = Surface(s)
    }

    private fun createWindow(display: Surface) {
        destroyWindow()
        window = EGL14.eglCreateWindowSurface(dpy, cfg, display, intArrayOf(EGL14.EGL_NONE), 0)
        check(window != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface 0x" + Integer.toHexString(EGL14.eglGetError()) }
        check(EGL14.eglMakeCurrent(dpy, window, window, ctx)) { "eglMakeCurrent window" }
        EGL14.eglSwapInterval(dpy, 0)
    }

    private fun destroyWindow() {
        if (window != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(dpy, pbuffer, pbuffer, ctx)
            EGL14.eglDestroySurface(dpy, window)
            window = EGL14.EGL_NO_SURFACE
        }
    }

    private fun onFrame() {
        val s = st ?: return
        if (failed) return
        try {
            s.updateTexImage()
            hasFrame = true
        } catch (t: Throwable) {
            fail(t); return
        }
        if (window == EGL14.EGL_NO_SURFACE) return
        drawSafely(redraw = false)
    }

    private fun drawSafely(redraw: Boolean) {
        val s = st ?: return
        try {
            draw(s, redraw)
        } catch (t: Throwable) {
            fail(t)
        }
    }

    private fun draw(s: SurfaceTexture, redraw: Boolean) {
        val p = params
        val prog = programFor(p.mask)
        s.getTransformMatrix(stMatrix)
        EGL14.eglQuerySurface(dpy, window, EGL14.EGL_WIDTH, sizeBuf, 0); val w = sizeBuf[0].coerceAtLeast(1)
        EGL14.eglQuerySurface(dpy, window, EGL14.EGL_HEIGHT, sizeBuf, 0); val h = sizeBuf[0].coerceAtLeast(1)
        GLES20.glViewport(0, 0, w, h)
        GLES20.glUseProgram(prog.id)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId)
        GLES20.glUniform1i(prog.uTex, 0)
        GLES20.glUniformMatrix4fv(prog.uMat, 1, false, stMatrix, 0)
        // Selisih satu piksel KELUARAN dalam koordinat tekstur (melalui bagian linear matriks transformasi, jadi benar juga untuk video yang diputar).
        val sx = 1f / w; val sy = 1f / h
        if (prog.uDX >= 0) GLES20.glUniform2f(prog.uDX, stMatrix[0] * sx, stMatrix[1] * sx)
        if (prog.uDY >= 0) GLES20.glUniform2f(prog.uDY, stMatrix[4] * sy, stMatrix[5] * sy)
        if (prog.uSharp >= 0) GLES20.glUniform1f(prog.uSharp, p.sharpen)
        if (prog.uDenoise >= 0) GLES20.glUniform1f(prog.uDenoise, p.denoise)
        if (prog.uContrast >= 0) GLES20.glUniform1f(prog.uContrast, p.contrast)
        if (prog.uColor >= 0) GLES20.glUniform1f(prog.uColor, p.color)
        if (prog.uBright >= 0) GLES20.glUniform1f(prog.uBright, p.brightness)
        if (prog.uGamma >= 0) GLES20.glUniform1f(prog.uGamma, p.gamma)
        quad.position(0)
        GLES20.glVertexAttribPointer(prog.aPos, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(prog.aPos)
        quad.position(2)
        GLES20.glVertexAttribPointer(prog.aTex, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(prog.aTex)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        if (!redraw) EGLExt.eglPresentationTimeANDROID(dpy, window, s.timestamp)
        check(EGL14.eglSwapBuffers(dpy, window)) { "eglSwapBuffers 0x" + Integer.toHexString(EGL14.eglGetError()) }
    }

    private fun fail(t: Throwable) {
        if (failed) return
        failed = true
        onFailure(t.message ?: t.javaClass.simpleName)
    }

    private fun releaseGl() {
        runCatching { destroyWindow() }
        runCatching { input?.release() }
        runCatching { st?.setOnFrameAvailableListener(null) }
        runCatching { st?.release() }
        input = null; st = null; hasFrame = false
        if (texId != 0) { runCatching { GLES20.glDeleteTextures(1, intArrayOf(texId), 0) }; texId = 0 }
        programs.values.forEach { runCatching { GLES20.glDeleteProgram(it.id) } }
        programs.clear()
        if (dpy != EGL14.EGL_NO_DISPLAY) {
            runCatching { EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT) }
            if (pbuffer != EGL14.EGL_NO_SURFACE) runCatching { EGL14.eglDestroySurface(dpy, pbuffer) }
            if (ctx != EGL14.EGL_NO_CONTEXT) runCatching { EGL14.eglDestroyContext(dpy, ctx) }
            runCatching { EGL14.eglTerminate(dpy) }
        }
        pbuffer = EGL14.EGL_NO_SURFACE; ctx = EGL14.EGL_NO_CONTEXT; dpy = EGL14.EGL_NO_DISPLAY
    }

    private fun programFor(mask: Int): Prog = programs.getOrPut(mask) {
        val id = buildProgram(EnhanceShaders.VERTEX, EnhanceShaders.fragment(mask))
        Prog(
            id, GLES20.glGetAttribLocation(id, "aPos"), GLES20.glGetAttribLocation(id, "aTex"), GLES20.glGetUniformLocation(id, "uMat"), GLES20.glGetUniformLocation(id, "sTex"),
            GLES20.glGetUniformLocation(id, "uDX"), GLES20.glGetUniformLocation(id, "uDY"), GLES20.glGetUniformLocation(id, "uSharp"), GLES20.glGetUniformLocation(id, "uDenoise"),
            GLES20.glGetUniformLocation(id, "uContrast"), GLES20.glGetUniformLocation(id, "uColor"), GLES20.glGetUniformLocation(id, "uBright"), GLES20.glGetUniformLocation(id, "uGamma")
        )
    }

    private fun buildProgram(vs: String, fs: String): Int {
        val v = compile(GLES20.GL_VERTEX_SHADER, vs)
        val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, v); GLES20.glAttachShader(p, f); GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        GLES20.glDeleteShader(v); GLES20.glDeleteShader(f)
        check(ok[0] == GLES20.GL_TRUE) { "link: " + GLES20.glGetProgramInfoLog(p) }
        return p
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] == GLES20.GL_TRUE) { "compile: " + GLES20.glGetShaderInfoLog(s) }
        return s
    }

}
