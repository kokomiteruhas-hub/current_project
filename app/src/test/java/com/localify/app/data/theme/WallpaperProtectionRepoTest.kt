package com.localify.app.data.theme

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.localify.app.domain.theme.WallpaperLogic
import com.localify.app.domain.theme.WallpaperMeta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Bugfix perlindungan data wallpaper: pembersihan berkas tidak boleh berjalan/menghapus massal saat DataStore gagal dibaca, korup, atau kosong mencurigakan. */
class WallpaperProtectionRepoTest {
    @get:Rule val tmp = TemporaryFolder()
    private val WALL = stringPreferencesKey("wallpapers_json")

    private fun <T> run(block: suspend () -> T): T = runBlocking { withTimeout(15_000) { block() } }
    private fun meta(id: String) = WallpaperMeta(id, id, 10, 10, 1, 0.5f, 1L)

    private fun dirWith(vararg ids: String): File = tmp.newFolder().also { d -> ids.forEach { File(d, "$it.webp").writeText("x"); File(d, "$it.t.webp").writeText("t") } }

    private class Env(val repo: ThemeRepository, val store: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>, val job: Job)
    private fun env(file: File): Env {
        val job = Job(); val scope = CoroutineScope(job + Dispatchers.IO)
        val ds = PreferenceDataStoreFactory.create(scope = scope) { file }
        return Env(ThemeRepository(ds).also { it.start(scope) }, ds, job)
    }

    // 1. DataStore gagal dibaca -> tidak ada berkas dihapus
    @Test fun unreadableDataStore_deletesNothing_andIsNotTrusted() = run {
        val file = File(tmp.root, "a.preferences_pb").also { it.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7)) }
        val e = env(file); e.repo.loaded.first { it }
        assertFalse(e.repo.indexTrusted.value)
        val dir = dirWith("w_a", "w_b", "w_c", "w_d", "w_e", "w_f")
        val before = dir.list()!!.toSet()
        assertTrue(WallpaperMaintenance.reconcile(e.repo, dir).isEmpty())
        assertEquals(before, dir.list()!!.toSet()); e.job.cancel()
    }

    // JSON indeks korup di DataStore yang sendirinya valid -> juga tidak tepercaya, tidak ada penghapusan, indeks tidak dipangkas
    @Test fun corruptIndexJson_isNotTrusted_noDeletion_noPrune() = run {
        val file = File(tmp.root, "b.preferences_pb")
        val e0 = env(file); e0.repo.loaded.first { it }; e0.store.edit { it[WALL] = "rusak{" }; e0.job.cancel()
        kotlinx.coroutines.delay(200)
        val e = env(file); e.repo.loaded.first { it }
        assertFalse(e.repo.indexTrusted.value)
        val dir = dirWith("w_a", "w_b")
        assertTrue(WallpaperMaintenance.reconcile(e.repo, dir).isEmpty())
        assertEquals(setOf("w_a.webp", "w_a.t.webp", "w_b.webp", "w_b.t.webp"), dir.list()!!.toSet())
        assertTrue(e.repo.pruneMissingWallpapers { false }.isEmpty()) // tidak memangkas indeks yang tak terbaca
        e.job.cancel()
    }

    // 2. Metadata valid berisi enam wallpaper -> keenam berkas tetap ada
    @Test fun validSixEntries_keepsAllSixFiles() = run {
        val e = env(File(tmp.root, "c.preferences_pb")); e.repo.loaded.first { it }
        val ids = (1..6).map { "w_$it" }; ids.forEach { assertTrue(e.repo.addWallpaper(meta(it))) }
        e.repo.wallpapers.first { it.size == 6 }
        val dir = dirWith(*ids.toTypedArray())
        assertTrue(e.repo.indexTrusted.value)
        assertTrue(WallpaperMaintenance.reconcile(e.repo, dir).isEmpty())
        assertEquals(12, dir.list()!!.size); assertEquals(6, e.repo.wallpapers.value.size); e.job.cancel()
    }

    // 3. Metadata kosong tetapi folder berisi gambar -> pembersihan dilewati
    @Test fun emptyIndexButFolderHasImages_skipsCleanup() = run {
        val e = env(File(tmp.root, "d.preferences_pb")); e.repo.loaded.first { it }
        assertTrue(e.repo.indexTrusted.value) // kosong yang valid
        val dir = dirWith("w_a", "w_b")
        assertTrue(WallpaperMaintenance.reconcile(e.repo, dir).isEmpty())
        assertEquals(4, dir.list()!!.size); e.job.cancel()
    }

    // 4. Metadata menunjuk berkas hilang -> entri dipangkas tanpa menghapus gambar lain
    @Test fun missingFiles_prunedFromIndex_otherImagesAndEntriesKept() = run {
        val e = env(File(tmp.root, "e.preferences_pb")); e.repo.loaded.first { it }
        listOf("w_a", "w_b", "w_c").forEach { e.repo.addWallpaper(meta(it)) }
        e.repo.wallpapers.first { it.size == 3 }
        val dir = dirWith("w_a", "w_c") // w_b hilang
        assertTrue(WallpaperMaintenance.reconcile(e.repo, dir).isEmpty()) // tidak ada berkas yang dihapus
        val c = e.repo.wallpapers.first { it.size == 2 }
        assertEquals(listOf("w_a", "w_c"), c.map { it.id })
        assertEquals(setOf("w_a.webp", "w_a.t.webp", "w_c.webp", "w_c.t.webp"), dir.list()!!.toSet())
        e.job.cancel()
    }

    @Test fun prune_doesNotTouchPresetReferences_fallbackStaysAsIs() = run {
        val e = env(File(tmp.root, "f.preferences_pb")); e.repo.loaded.first { it }
        e.repo.addWallpaper(meta("w_a")); e.repo.addWallpaper(meta("w_b"))
        val p = com.localify.app.domain.theme.ThemePreset("custom", "Kustom", global = com.localify.app.domain.theme.BackgroundSpec(wallpaperId = "w_a"),
            pages = mapOf(com.localify.app.domain.theme.PageKey.HOME to com.localify.app.domain.theme.BackgroundSpec(wallpaperId = "w_b")))
        e.repo.apply(p); e.repo.config.first { it.activePresetId == "custom" }
        assertEquals(listOf("w_a"), e.repo.pruneMissingWallpapers { it == "w_b" })
        val c = e.repo.config.value.userPresets.single()
        assertEquals("w_a", c.global.wallpaperId); assertEquals("w_b", c.pages[com.localify.app.domain.theme.PageKey.HOME]!!.wallpaperId) // referensi tetap; resolver yang jatuh ke fallback
        assertEquals(listOf("w_b"), e.repo.wallpapers.first { it.size == 1 }.map { it.id }); e.job.cancel()
    }

    // 5. Metadata valid dengan berkas yatim -> pembersihan normal tetap bekerja
    @Test fun validIndexWithTrueOrphans_normalCleanupStillWorks() = run {
        val e = env(File(tmp.root, "g.preferences_pb")); e.repo.loaded.first { it }
        e.repo.addWallpaper(meta("w_a")); e.repo.wallpapers.first { it.size == 1 }
        val dir = dirWith("w_a", "w_orphan"); File(dir, "w_x.tmp").writeText("t"); File(dir, "catatan.txt").writeText("n")
        val removed = WallpaperMaintenance.reconcile(e.repo, dir)
        assertEquals(setOf("w_orphan.webp", "w_orphan.t.webp", "w_x.tmp"), removed.toSet()) // sisa .tmp berawalan w_ ikut yatim (aturan lama)
        assertEquals(setOf("w_a.webp", "w_a.t.webp", "catatan.txt"), dir.list()!!.toSet()) // .tmp dibuang, berkas non-wallpaper utuh
        e.job.cancel()
    }

    // 6. Kegagalan saat pembersihan -> tidak ada penghapusan yang tidak semestinya
    @Test fun failuresDuringCleanup_neverWidenDeletion() {
        val dir = dirWith("w_a", "w_o1", "w_o2")
        val seen = ArrayList<String>()
        val removed = WallpaperMaintenance.cleanOrphans(dir, setOf("w_a"), trusted = true) { f -> seen += f.name; if (f.name.startsWith("w_o1")) throw java.io.IOException("gagal") else f.delete() }
        assertTrue(seen.none { it.startsWith("w_a") }) // wallpaper valid tidak pernah disentuh
        assertEquals(setOf("w_o2.webp", "w_o2.t.webp"), removed.toSet())
        assertTrue(File(dir, "w_a.webp").exists() && File(dir, "w_a.t.webp").exists() && File(dir, "w_o1.webp").exists()) // yang gagal dihapus tetap ada, tidak ada efek lain
        // folder tidak terbaca (bukan direktori) -> aman
        assertTrue(WallpaperMaintenance.cleanOrphans(File(tmp.root, "tidak-ada"), setOf("w_a"), trusted = true).isEmpty())
    }
}
