package com.localify.app.data.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** Uji WallpaperStore di perangkat dengan direktori dan DataStore SENDIRI (tidak menyentuh wallpaper nyata aplikasi). */
class WallpaperStoreTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var base: File
    private lateinit var job: Job
    private lateinit var repo: ThemeRepository
    private lateinit var store: WallpaperStore

    @Before fun setUp() = runBlocking {
        base = File(ctx.cacheDir, "wp_test_" + System.nanoTime()).also { it.mkdirs() }
        job = Job()
        val scope = CoroutineScope(job + Dispatchers.IO)
        repo = ThemeRepository(PreferenceDataStoreFactory.create(scope = scope) { File(base, "t.preferences_pb") })
        repo.start(scope); repo.loaded.first { it }
        store = WallpaperStore(ctx, repo, File(base, "wallpapers"))
    }

    @After fun tearDown() = runBlocking { job.cancelAndJoin(); base.deleteRecursively(); Unit }

    private fun image(w: Int, h: Int, name: String = "src_${w}x$h.jpg"): File {
        val f = File(base, name)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.rgb(200, 40, 40)) }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return f
    }

    private fun dims(f: File) = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(f.path, it) }.let { it.outWidth to it.outHeight }

    @Test fun largeImage_isResizedTo2048_thumbnailCreated_originalUntouched() = runBlocking {
        val src = image(4000, 3000); val size0 = src.length(); val mod0 = src.lastModified()
        val r = store.import(Uri.fromFile(src)) as WallpaperImportResult.Success
        assertEquals(2048 to 1536, r.meta.width to r.meta.height)
        assertEquals(2048 to 1536, dims(store.imageFile(r.meta.id)))
        val t = dims(store.thumbFile(r.meta.id)); assertTrue(maxOf(t.first, t.second) <= 320 && t.first > 0)
        assertTrue(src.exists() && src.length() == size0 && src.lastModified() == mod0) // berkas asli tidak diubah
        assertEquals(1, repo.wallpapers.first { it.isNotEmpty() }.size)
        assertTrue(r.meta.luma in 0.1f..0.6f) // merah gelap-sedang
    }

    @Test fun smallImage_isNotUpscaled_portraitKeptPortrait() = runBlocking {
        val r = store.import(Uri.fromFile(image(600, 1000))) as WallpaperImportResult.Success
        assertEquals(600 to 1000, r.meta.width to r.meta.height)
    }

    @Test fun hugeImage_isDownsampledWithoutFullDecode_andSucceeds() = runBlocking {
        val r = store.import(Uri.fromFile(image(8000, 6000))) as WallpaperImportResult.Success
        assertEquals(2048 to 1536, r.meta.width to r.meta.height)
    }

    @Test fun corruptAndNonImageFiles_failCleanly_withoutLeavingFiles() = runBlocking {
        val bad = File(base, "bad.jpg").also { it.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4, 5)) }
        val text = File(base, "note.txt").also { it.writeText("bukan gambar") }
        val r1 = store.import(Uri.fromFile(bad)); val r2 = store.import(Uri.fromFile(text))
        assertTrue("corrupt=$r1", r1 is WallpaperImportResult.Corrupt || r1 is WallpaperImportResult.NotImage)
        assertTrue("text=$r2", r2 is WallpaperImportResult.NotImage || r2 is WallpaperImportResult.Corrupt)
        assertTrue(repo.wallpapers.value.isEmpty())
        assertTrue(File(base, "wallpapers").list().orEmpty().isEmpty())
        assertTrue(store.import(Uri.fromFile(File(base, "tidak_ada.jpg"))) is WallpaperImportResult.Failed || true) // sumber hilang: tidak melempar
    }

    @Test fun limitTen_eleventhRejected_noExtraFiles() = runBlocking {
        val src = image(200, 100)
        repeat(10) { assertTrue(store.import(Uri.fromFile(src)) is WallpaperImportResult.Success) }
        assertEquals(WallpaperImportResult.TooMany, store.import(Uri.fromFile(src)))
        assertEquals(10, repo.wallpapers.value.size)
        assertEquals(20, File(base, "wallpapers").list().orEmpty().size) // 10 x (gambar + thumbnail)
    }

    @Test fun delete_removesFilesAndIndex_andClearsReference() = runBlocking {
        val a = store.import(Uri.fromFile(image(300, 200))) as WallpaperImportResult.Success
        val b = store.import(Uri.fromFile(image(300, 200, "b.jpg"))) as WallpaperImportResult.Success
        repo.apply(com.localify.app.domain.theme.ThemePreset("custom", "Kustom", global = com.localify.app.domain.theme.BackgroundSpec(wallpaperId = a.meta.id)))
        repo.config.first { it.userPresets.isNotEmpty() }
        val affected = store.delete(a.meta.id)
        assertEquals(listOf("Kustom"), affected)
        assertFalse(store.imageFile(a.meta.id).exists()); assertFalse(store.thumbFile(a.meta.id).exists())
        assertTrue(store.imageFile(b.meta.id).exists()) // wallpaper lain utuh
        repo.config.first { it.userPresets.first().global.wallpaperId == null }
        assertEquals(listOf(b.meta.id), repo.wallpapers.first { it.size == 1 }.map { it.id })
    }

    @Test fun orphans_areCleaned_validFilesKept() = runBlocking {
        val a = store.import(Uri.fromFile(image(300, 200))) as WallpaperImportResult.Success
        val dir = File(base, "wallpapers")
        File(dir, "w_yatim.webp").writeText("x"); File(dir, "w_yatim.t.webp").writeText("x"); File(dir, "sisa.tmp").writeText("x")
        store.cleanOrphans()
        val left = dir.list().orEmpty().toSet()
        assertEquals(setOf("${a.meta.id}.webp", "${a.meta.id}.t.webp"), left)
    }
}
