package com.localify.app.domain.playlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardDragTest {
    private val size = 500f; private val gap = 40f; private val pad = 40f // slot 540
    private fun drop(left: Float, scroll: Float = 0f, n: Int = 6) = CardDrag.dropIndex(left, size, gap, pad, scroll, n)

    @Test fun dropIndexRightAndLeft() {
        assertEquals(0, drop(40f)); assertEquals(1, drop(600f)); assertEquals(2, drop(1100f))
        assertEquals(0, drop(-300f)) // ke kiri melewati awal: dijepit
        assertEquals(5, drop(9999f)) // dijepit ke akhir
    }

    @Test fun dropIndexAccountsForScroll() {
        // kartu 3 (slot kiri 1660) saat scroll 1500: kiri viewport 160 -> indeks 3
        assertEquals(3, drop(160f, scroll = 1500f))
    }

    @Test fun multiCardJumpInOneGesture() {
        val order = listOf(10L, 20L, 30L, 40L, 50L)
        assertEquals(listOf(20L, 30L, 40L, 10L, 50L), CardDrag.commit(order, 0, 3))
        assertEquals(listOf(40L, 10L, 20L, 30L, 50L), CardDrag.commit(order, 3, 0))
    }

    @Test fun backAndForthEndsWhereFingerEnds() {
        // tujuan hanya fungsi posisi akhir jari, bukan riwayat: bolak-balik tidak menumpuk pertukaran
        val seq = listOf(1500f, 40f, 1100f, 600f).map { drop(it) }
        assertEquals(1, seq.last())
        assertEquals(listOf(20L, 10L, 30L), CardDrag.commit(listOf(10L, 20L, 30L), 0, seq.last()))
    }

    @Test fun shiftsOthersByOneSlotAndDraggedStays() {
        val slot = 540f
        // from=1 ke drop=3: kartu 2,3 bergeser kiri
        assertEquals(listOf(0f, 0f, -slot, -slot, 0f), (0..4).map { CardDrag.shift(it, 1, 3, slot) })
        // from=3 ke drop=1: kartu 1,2 bergeser kanan
        assertEquals(listOf(0f, slot, slot, 0f, 0f), (0..4).map { CardDrag.shift(it, 3, 1, slot) })
        assertEquals(0f, CardDrag.shift(2, 2, 2, slot)) // tidak berpindah
    }

    @Test fun noChangeWhenDroppedInPlaceAndCancelKeepsOrder() {
        val order = listOf(1L, 2L, 3L)
        assertNull(CardDrag.commit(order, 1, 1)) // lepas di tempat: tidak menyimpan
        assertNull(CardDrag.commit(order, 9, 0)) // asal tidak valid: tidak menyimpan
        // pembatalan = tidak memanggil commit: urutan tetap
        assertEquals(listOf(1L, 2L, 3L), order)
    }

    @Test fun autoScrollOnlyWhileHeldSlotStaysVisible() {
        assertTrue(CardDrag.canAutoScroll(slotLeft = 300f, d = 14f, size = 500f, viewportEnd = 1080f))
        assertFalse(CardDrag.canAutoScroll(slotLeft = -470f, d = 14f, size = 500f, viewportEnd = 1080f)) // slot nyaris keluar kiri
        assertTrue(CardDrag.canAutoScroll(slotLeft = 700f, d = -14f, size = 500f, viewportEnd = 1080f))
        assertFalse(CardDrag.canAutoScroll(slotLeft = 1050f, d = -14f, size = 500f, viewportEnd = 1080f)) // slot nyaris keluar kanan
    }
}
