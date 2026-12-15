package com.localify.app.domain.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperProtectionTest {
    @Test fun strictDecode_distinguishesValidEmptyFromUnreadable() {
        assertEquals(emptyList<WallpaperMeta>(), WallpaperLogic.decodeIndexStrict(null))   // belum pernah ada indeks
        assertEquals(emptyList<WallpaperMeta>(), WallpaperLogic.decodeIndexStrict("[]"))   // kosong yang valid
        assertNull(WallpaperLogic.decodeIndexStrict("rusak{"))                              // korup
        assertNull(WallpaperLogic.decodeIndexStrict("{\"a\":1}"))                           // bukan daftar
        val list = listOf(WallpaperMeta("w_a", "A", 10, 10, 1, 0.5f, 1L))
        assertEquals(list, WallpaperLogic.decodeIndexStrict(WallpaperLogic.encodeIndex(list)))
        assertNotNull(WallpaperLogic.decodeIndexStrict("[{\"id\":\"!!\"}]")) // terbaca (entri buruk dibuang), bukan "tidak tepercaya"
    }

    @Test fun safeOrphans_untrustedDeletesNothing() {
        val files = listOf("w_a.webp", "w_a.t.webp", "w_zzz.webp")
        assertTrue(WallpaperLogic.safeOrphans(files, setOf("w_a"), trusted = false).isEmpty())
        assertTrue(WallpaperLogic.safeOrphans(files, emptySet(), trusted = false).isEmpty())
    }

    @Test fun safeOrphans_emptyIndexButFilesPresent_isSuspicious_skipsAll() {
        assertTrue(WallpaperLogic.safeOrphans(listOf("w_a.webp", "w_b.webp"), emptySet(), trusted = true).isEmpty())
    }

    @Test fun safeOrphans_emptyIndexAndNoWallpaperFiles_nothingToDo_andNormalCleanupStillWorks() {
        assertTrue(WallpaperLogic.safeOrphans(listOf("catatan.txt"), emptySet(), trusted = true).isEmpty())
        assertEquals(listOf("w_zzz.webp"), WallpaperLogic.safeOrphans(listOf("w_a.webp", "w_a.t.webp", "w_zzz.webp"), setOf("w_a"), trusted = true))
    }
}
