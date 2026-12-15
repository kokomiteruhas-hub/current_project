package com.localify.app.domain.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrashRecordsTest {
    private fun r(kind: MediaFileKind, id: Long, exp: Long = 1000, name: String = "a") = TrashRecord(kind, id, 5, exp, name)

    @Test fun roundTrip_keepsFields_andSanitizesName() {
        val out = TrashRecords.decode(TrashRecords.encode(listOf(r(MediaFileKind.AUDIO, 7, 99, "x\ty\nz"), r(MediaFileKind.VIDEO, 8))))
        assertEquals(2, out.size)
        assertEquals(MediaFileKind.AUDIO, out[0].kind); assertEquals(7L, out[0].mediaStoreId); assertEquals(99L, out[0].expiresAtSec); assertEquals("x y z", out[0].name)
        assertEquals(MediaFileKind.VIDEO, out[1].kind)
    }

    @Test fun decode_ignoresBadLines() {
        assertTrue(TrashRecords.decode(null).isEmpty())
        assertTrue(TrashRecords.decode("").isEmpty())
        assertEquals(1, TrashRecords.decode("junk\nAUDIO\t1\t2\t3\tok\nVIDEO\tx\t2\t3\tbad").size)
    }

    @Test fun add_replacesSameItem_andDropsExpired() {
        val cur = listOf(r(MediaFileKind.AUDIO, 1, exp = 500), r(MediaFileKind.AUDIO, 2, exp = 5000, name = "old"))
        val out = TrashRecords.add(cur, listOf(r(MediaFileKind.AUDIO, 2, exp = 6000, name = "new")), nowSec = 1000)
        assertEquals(listOf(2L), out.map { it.mediaStoreId }) // id 1 kedaluwarsa
        assertEquals("new", out[0].name)
    }

    @Test fun sameIdDifferentKind_areDifferentItems() {
        val out = TrashRecords.add(listOf(r(MediaFileKind.AUDIO, 1, exp = 9000)), listOf(r(MediaFileKind.VIDEO, 1, exp = 9000)), 0)
        assertEquals(2, out.size)
        assertEquals(1, TrashRecords.remove(out, MediaFileKind.AUDIO, 1).size)
    }
}
