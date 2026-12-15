package com.localify.app.data.theme

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.localify.app.domain.theme.ThemeDefaults
import com.localify.app.domain.theme.ThemeMode
import com.localify.app.domain.theme.ThemePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ThemeRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun repo(file: File, job: Job): ThemeRepository {
        val scope = CoroutineScope(job + Dispatchers.IO)
        val r = ThemeRepository(PreferenceDataStoreFactory.create(scope = scope) { file })
        r.start(scope)
        return r
    }

    private fun <T> run(block: suspend () -> T): T = runBlocking { withTimeout(10_000) { block() } }

    @Test fun firstLoad_isDefault_andMarksLoaded() = run {
        val job = Job()
        val r = repo(File(tmp.root, "a.preferences_pb"), job)
        r.loaded.first { it }
        assertEquals(ThemeDefaults.DEFAULT_ID, r.config.value.activePresetId)
        job.cancel()
    }

    @Test fun userPreset_persistsAcrossNewRepositoryOnSameFile() = run {
        val file = File(tmp.root, "b.preferences_pb")
        val job1 = Job(); val r1 = repo(file, job1); r1.loaded.first { it }
        r1.upsertPreset(ThemePreset("u1", "Punyaku", ThemeMode.LIGHT))
        r1.setActive("u1")
        r1.config.first { it.activePresetId == "u1" }
        job1.cancelAndJoin() // DataStore melarang dua instans aktif untuk berkas yang sama

        val job2 = Job(); val r2 = repo(file, job2); r2.loaded.first { it }
        r2.config.first { it.userPresets.isNotEmpty() }
        assertEquals("u1", r2.config.value.active().id)
        assertEquals(ThemeMode.LIGHT, r2.config.value.active().mode)
        job2.cancel()
    }

    @Test fun deleteActive_fallsBackToDefault_andBuiltInsCannotBeOverwritten() = run {
        val job = Job(); val r = repo(File(tmp.root, "c.preferences_pb"), job); r.loaded.first { it }
        r.upsertPreset(ThemePreset("u1", "A")); r.setActive("u1"); r.config.first { it.activePresetId == "u1" }
        r.deletePreset("u1")
        r.config.first { it.activePresetId == ThemeDefaults.DEFAULT_ID }
        assertTrue(r.config.value.userPresets.isEmpty())
        r.upsertPreset(ThemePreset(ThemeDefaults.DEFAULT_ID, "Palsu")) // ditolak
        r.setActive("tidak-ada") // tidak sah -> bawaan
        assertEquals(ThemeDefaults.DEFAULT_ID, r.config.value.activePresetId)
        assertFalse(r.config.value.userPresets.any { it.name == "Palsu" })
        job.cancel()
    }

    @Test fun corruptFile_givesDefaultInsteadOfCrashing() = run {
        val file = File(tmp.root, "d.preferences_pb").also { it.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7)) }
        val job = Job(); val r = repo(file, job)
        r.loaded.first { it }
        assertEquals(ThemeDefaults.DEFAULT_ID, r.config.value.activePresetId)
        job.cancel()
    }

    @Test fun apply_isAtomic_customSavedAndActiveTogether_builtInNoCopy() = run {
        val job = Job(); val r = repo(File(tmp.root, "e.preferences_pb"), job); r.loaded.first { it }
        val custom = ThemePreset("custom", "Kustom", ThemeMode.LIGHT, accent = 0xFF123456.toInt())
        r.apply(custom)
        val c = r.config.first { it.activePresetId == "custom" }
        assertEquals(1, c.userPresets.size); assertEquals(0xFF123456.toInt(), c.active().accent) // aktif dan tersimpan di satu pembaruan
        r.apply(com.localify.app.domain.theme.BuiltInPresets.BLUE)
        val c2 = r.config.first { it.activePresetId == "localify_blue" }
        assertEquals(1, c2.userPresets.size) // preset bawaan tidak disalin ke daftar pengguna
        job.cancel()
    }

    private fun wp(id: String) = com.localify.app.domain.theme.WallpaperMeta(id, id, 10, 10, 1, 0.5f, 1L)

    @Test fun wallpapers_limitTen_eleventhRejected_andPersisted() = run {
        val file = File(tmp.root, "f.preferences_pb")
        val job = Job(); val r = repo(file, job); r.loaded.first { it }
        for (i in 1..10) assertTrue(r.addWallpaper(wp("w_$i")))
        assertFalse(r.addWallpaper(wp("w_11")))
        assertFalse(r.addWallpaper(wp("w_1"))) // id ganda ditolak
        r.wallpapers.first { it.size == 10 }
        job.cancelAndJoin()
        val job2 = Job(); val r2 = repo(file, job2); r2.wallpapers.first { it.size == 10 }
        assertEquals(10, r2.wallpapers.value.size); job2.cancel()
    }

    @Test fun removeWallpaper_clearsReferencesAtomically_noDangling_unrelatedUntouched() = run {
        val job = Job(); val r = repo(File(tmp.root, "g.preferences_pb"), job); r.loaded.first { it }
        r.addWallpaper(wp("w_a")); r.addWallpaper(wp("w_b"))
        val used = com.localify.app.domain.theme.ThemePreset("custom", "Kustom", global = com.localify.app.domain.theme.BackgroundSpec(wallpaperId = "w_a"),
            pages = mapOf(com.localify.app.domain.theme.PageKey.HOME to com.localify.app.domain.theme.BackgroundSpec(wallpaperId = "w_b")))
        val other = com.localify.app.domain.theme.ThemePreset("p2", "Lain", global = com.localify.app.domain.theme.BackgroundSpec(wallpaperId = "w_b"))
        r.apply(used); r.upsertPreset(other)
        r.config.first { it.userPresets.size == 2 }
        val affected = r.removeWallpaper("w_a")
        assertEquals(listOf("Kustom"), affected)
        val c = r.config.first { it.userPresets.firstOrNull { p -> p.id == "custom" }?.global?.wallpaperId == null }
        assertEquals("w_b", c.userPresets.first { it.id == "custom" }.pages[com.localify.app.domain.theme.PageKey.HOME]!!.wallpaperId) // referensi lain tetap
        assertEquals("w_b", c.userPresets.first { it.id == "p2" }.global.wallpaperId) // preset tak terkait tidak berubah
        assertEquals(listOf("w_b"), r.wallpapers.first { it.size == 1 }.map { it.id })
        assertTrue(r.removeWallpaper("w_tidak_ada").isEmpty()) // aman bila tidak ada
        job.cancel()
    }

    // ---------- 10.1f: pengelolaan preset ----------
    private fun draftWith(wp: String?) = com.localify.app.domain.theme.ThemePreset("localify_default", "x", ThemeMode.LIGHT, accent = 0xFFFF0000.toInt(),
        global = com.localify.app.domain.theme.BackgroundSpec(wallpaperId = wp), pages = if (wp == null) emptyMap() else mapOf(com.localify.app.domain.theme.PageKey.HOME to com.localify.app.domain.theme.BackgroundSpec(wallpaperId = wp)))

    @Test fun saveAsNew_savesActivates_validatesNames_persists() = run {
        val file = File(tmp.root, "p1.preferences_pb")
        val job = Job(); val r = repo(file, job); r.loaded.first { it }
        r.addWallpaper(wp("w_a"))
        val ok = r.saveAsNew(draftWith("w_a"), "  Malam   Merah ", 1L, 1)
        assertTrue(ok.ok); assertEquals("Malam Merah", ok.preset!!.name)
        val c = r.config.first { it.activePresetId == ok.preset!!.id }
        assertEquals(ThemeMode.LIGHT, c.active().mode); assertEquals("w_a", c.active().global.wallpaperId); assertEquals("w_a", c.active().pages[com.localify.app.domain.theme.PageKey.HOME]!!.wallpaperId)
        assertEquals(com.localify.app.domain.theme.PresetError.DUPLICATE, r.saveAsNew(draftWith(null), "malam merah", 2L, 2).error) // nama ganda
        assertEquals(com.localify.app.domain.theme.PresetError.DUPLICATE, r.saveAsNew(draftWith(null), "Ungu", 2L, 2).error) // bentrok bawaan
        assertEquals(com.localify.app.domain.theme.PresetError.EMPTY, r.saveAsNew(draftWith(null), "  ", 2L, 2).error)
        assertEquals(1, r.config.value.userPresets.size) // penolakan tidak mengubah apa pun
        assertFalse(r.config.value.userPresets.any { it.builtIn } || r.config.value.userPresets.any { com.localify.app.domain.theme.BuiltInPresets.byId(it.id) != null }) // bawaan tidak tersalin
        job.cancelAndJoin()
        val job2 = Job(); val r2 = repo(file, job2); r2.config.first { it.userPresets.isNotEmpty() }
        assertEquals("Malam Merah", r2.config.value.active().name); job2.cancel()
    }

    @Test fun saveAsNew_dropsReferenceToMissingWallpaper() = run {
        val job = Job(); val r = repo(File(tmp.root, "p2.preferences_pb"), job); r.loaded.first { it }
        val p = r.saveAsNew(draftWith("w_hilang"), "Tanpa Berkas", 1L, 1).preset!!
        assertNull(p.global.wallpaperId); assertTrue(p.pages.isEmpty()); job.cancel()
    }

    @Test fun rename_unique_keepsContent_builtInRejected() = run {
        val job = Job(); val r = repo(File(tmp.root, "p3.preferences_pb"), job); r.loaded.first { it }
        val a = r.saveAsNew(draftWith(null), "A", 1L, 1, activate = false).preset!!
        val b = r.saveAsNew(draftWith(null), "B", 2L, 2, activate = false).preset!!
        assertEquals(com.localify.app.domain.theme.PresetError.DUPLICATE, r.renamePreset(a.id, "b").error)
        assertTrue(r.renamePreset(a.id, "a").ok) // nama sendiri (beda huruf) boleh
        val n = r.renamePreset(a.id, " Alpha ").preset!!
        assertEquals("Alpha", n.name); assertEquals(a.accent, n.accent); assertEquals(a.id, n.id)
        assertEquals("B", r.config.first { c -> c.userPresets.any { it.name == "Alpha" } }.userPresets.first { it.id == b.id }.name)
        assertEquals(com.localify.app.domain.theme.PresetError.BUILT_IN, r.renamePreset(ThemeDefaults.DEFAULT_ID, "Z").error)
        assertEquals(com.localify.app.domain.theme.PresetError.NOT_FOUND, r.renamePreset("u_x", "Z").error)
        job.cancel()
    }

    @Test fun duplicate_copiesWholeConfig_uniqueName_builtInNotWrittenAsIs() = run {
        val job = Job(); val r = repo(File(tmp.root, "p4.preferences_pb"), job); r.loaded.first { it }
        r.addWallpaper(wp("w_a"))
        val src = r.saveAsNew(draftWith("w_a"), "Sumber", 1L, 1, activate = false).preset!!
        val d1 = r.duplicatePreset(src.id, 2L, 2).preset!!; val d2 = r.duplicatePreset(src.id, 3L, 3).preset!!
        assertEquals("Sumber (salinan)", d1.name); assertEquals("Sumber (salinan 2)", d2.name)
        assertFalse(d1.id == src.id); assertEquals(src.mode, d1.mode); assertEquals(src.accent, d1.accent); assertEquals(src.global, d1.global); assertEquals(src.pages, d1.pages)
        val db = r.duplicatePreset("localify_blue", 4L, 4).preset!!
        assertEquals("Biru malam (salinan)", db.name); assertEquals(com.localify.app.domain.theme.BuiltInPresets.BLUE.accent, db.accent)
        val c = r.config.first { it.userPresets.size == 4 }
        assertTrue(c.userPresets.none { com.localify.app.domain.theme.BuiltInPresets.byId(it.id) != null })
        assertEquals(ThemeDefaults.DEFAULT_ID, c.activePresetId) // duplikat tidak mengaktifkan
        assertEquals(com.localify.app.domain.theme.PresetError.NOT_FOUND, r.duplicatePreset("u_x", 5L, 5).error)
        job.cancel()
    }

    @Test fun delete_activeFallsBackToDefault_wallpapersUntouched_otherPresetsKeepWallpaper() = run {
        val job = Job(); val r = repo(File(tmp.root, "p5.preferences_pb"), job); r.loaded.first { it }
        r.addWallpaper(wp("w_a"))
        val a = r.saveAsNew(draftWith("w_a"), "A", 1L, 1).preset!!   // aktif
        val b = r.saveAsNew(draftWith("w_a"), "B", 2L, 2, activate = false).preset!!
        r.config.first { it.userPresets.size == 2 && it.activePresetId == a.id }
        assertTrue(r.deletePreset(a.id))
        val c = r.config.first { it.userPresets.size == 1 }
        assertEquals(ThemeDefaults.DEFAULT_ID, c.activePresetId)
        assertEquals("w_a", c.userPresets.single { it.id == b.id }.global.wallpaperId) // preset lain tetap memakai wallpaper
        assertEquals(listOf("w_a"), r.wallpapers.value.map { it.id }) // indeks wallpaper tidak berubah
        assertFalse(r.deletePreset(a.id)); assertFalse(r.deletePreset(ThemeDefaults.DEFAULT_ID)) // ulang/bawaan: tidak ada yang dihapus
        job.cancel()
    }

    @Test fun apply_selectRestoreDefault_andLegacyCustomStillWork() = run {
        val job = Job(); val r = repo(File(tmp.root, "p6.preferences_pb"), job); r.loaded.first { it }
        val legacy = com.localify.app.domain.theme.ThemePreset("custom", "Kustom", accent = 0xFF00FF00.toInt())
        r.apply(legacy); r.config.first { it.activePresetId == "custom" }
        val mine = r.saveAsNew(draftWith(null), "Mine", 1L, 1, activate = false).preset!!
        r.apply(mine); assertEquals("Mine", r.config.first { it.activePresetId == mine.id }.active().name)
        assertEquals(2, r.config.value.userPresets.size) // "custom" lama tidak hilang
        r.resetToDefault(); assertEquals(ThemeDefaults.DEFAULT_ID, r.config.first { it.activePresetId == ThemeDefaults.DEFAULT_ID }.activePresetId)
        assertEquals(2, r.config.value.userPresets.size) // pulihkan default tidak menghapus preset pengguna
        job.cancel()
    }

    @Test fun limit_isEnforced() = run {
        val job = Job(); val r = repo(File(tmp.root, "p7.preferences_pb"), job); r.loaded.first { it }
        for (i in 1..com.localify.app.domain.theme.ThemeJson.MAX_USER_PRESETS) assertTrue(r.saveAsNew(draftWith(null), "P$i", i.toLong(), i, activate = false).ok)
        assertEquals(com.localify.app.domain.theme.PresetError.LIMIT, r.saveAsNew(draftWith(null), "Lebih", 99L, 99).error)
        assertEquals(com.localify.app.domain.theme.PresetError.LIMIT, r.duplicatePreset("localify_blue", 99L, 99).error)
        job.cancel()
    }

    // ---------- 10.1d-2B: seluruh BackgroundSpec bertahan ----------
    @Test fun applyWholeSpec_persistsAcrossRestart_discardLeavesActiveUntouched_oldPresetUnchanged() = run {
        val file = File(tmp.root, "p8.preferences_pb")
        val job1 = Job(); val r1 = repo(file, job1); r1.loaded.first { it }
        val old = com.localify.app.domain.theme.ThemePreset("custom", "Kustom", global = com.localify.app.domain.theme.BackgroundSpec(wallpaperId = "w_a"))
        r1.apply(old); r1.config.first { it.activePresetId == "custom" }
        val draft = com.localify.app.domain.theme.ThemeStudioLogic.setFit(com.localify.app.domain.theme.ThemeStudioLogic.setBrightness(com.localify.app.domain.theme.ThemeStudioLogic.setSaturation(
            com.localify.app.domain.theme.ThemeStudioLogic.setOpacity(com.localify.app.domain.theme.ThemeStudioLogic.setBlur(com.localify.app.domain.theme.ThemeStudioLogic.setOffset(
                com.localify.app.domain.theme.ThemeStudioLogic.setZoom(old, 2.5f), 0.4f, -0.3f), 9), 70), 130), 15), com.localify.app.domain.theme.WallpaperFit.FIT)
        // draf belum diterapkan: konfigurasi tersimpan tetap seperti semula (Batal = tidak menulis apa pun)
        assertEquals(com.localify.app.domain.theme.BackgroundSpec(wallpaperId = "w_a"), r1.config.value.active().global)
        val applied = com.localify.app.domain.theme.ThemeStudioLogic.toApplyIn(draft, r1.config.value.userPresets)
        r1.apply(applied); r1.config.first { it.active().global.zoom == 2.5f }
        job1.cancelAndJoin()
        val job2 = Job(); val r2 = repo(file, job2); r2.config.first { it.userPresets.isNotEmpty() }
        assertEquals(draft.global, r2.config.value.active().global) // zoom, posisi, blur, opacity, saturasi, kecerahan, fit semua kembali sama
        job2.cancel()
    }
}
