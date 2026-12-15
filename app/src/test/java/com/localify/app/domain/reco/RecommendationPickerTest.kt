package com.localify.app.domain.reco

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RecommendationPickerTest {
    private fun ids(n: Int) = (1..n).map { "id$it" }

    /** Random terkendali: nextInt(until) mengembalikan nilai skrip secara berurutan (dibatasi 0 until-1); skrip habis = berulang. */
    private class ScriptedRandom(private vararg val seq: Int) : Random() {
        var i = 0
        override fun nextBits(bitCount: Int): Int = 0
        override fun nextInt(until: Int): Int = seq[i++ % seq.size].coerceIn(0, until - 1)
    }

    @Test fun pick_returnsAMemberOfTheCandidates() {
        val p = RecommendationPicker(Random(1))
        val c = ids(10)
        repeat(50) { assertTrue(p.pick(c) in c) }
    }

    @Test fun pick_doesNotRepeatBeforeThePoolIsExhausted() {
        val p = RecommendationPicker(Random(7))
        val c = ids(25)
        val picked = List(25) { p.pick(c)!! }
        assertEquals(25, picked.toSet().size)
        assertEquals(0, p.cycles)
        assertEquals(25, p.usedCount)
    }

    @Test fun pool_resetsAfterEveryItemWasUsed_andStartsRandomAgain() {
        val p = RecommendationPicker(Random(3))
        val c = ids(8)
        repeat(8) { p.pick(c) }
        val second = List(8) { p.pick(c)!! }
        assertEquals(1, p.cycles)
        assertEquals(c.toSet(), second.toSet()) // siklus kedua kembali memuat semua kandidat tepat sekali
        assertNotEquals(null, p.pick(c)) // siklus ketiga juga berjalan
        assertEquals(2, p.cycles)
    }

    @Test fun duplicateIdsInInput_areOneItem() {
        val p = RecommendationPicker(Random(5))
        val c = listOf("a", "a", "b", "b", "c", "a")
        val first = List(3) { p.pick(c)!! }
        assertEquals(setOf("a", "b", "c"), first.toSet())
        assertEquals(0, p.cycles) // tiga id unik, bukan enam item
        p.pick(c)
        assertEquals(1, p.cycles)
    }

    @Test fun emptyCandidates_returnNullWithoutCrash() {
        val p = RecommendationPicker(Random(2))
        assertNull(p.pick(emptyList()))
        assertTrue(p.pickMany(emptyList(), 5).isEmpty())
        assertNull(p.pick(listOf("a"), exclude = setOf("a"))) // semua dikecualikan = kosong
        assertEquals(0, p.cycles)
    }

    @Test fun removedCandidate_isNeverPickedAgain_andLeavesTheHistory() {
        val p = RecommendationPicker(Random(11))
        val all = ids(6)
        repeat(3) { p.pick(all) }
        val gone = p.usedSnapshot().first()
        val rest = all - gone
        repeat(200) { assertNotEquals(gone, p.pick(rest)) }
        assertFalse(gone in p.usedSnapshot())
    }

    @Test fun newCandidate_entersThePool() {
        val p = RecommendationPicker(ScriptedRandom(0))
        val a = listOf("a", "b")
        p.pick(a); p.pick(a) // pool lama habis terpakai
        assertEquals(0, p.cycles)
        val grown = listOf("a", "b", "c")
        assertEquals("c", p.pick(grown)) // satu-satunya yang belum terpakai
        assertEquals(0, p.cycles)
    }

    @Test fun changingCandidateLists_neverBreaksState() {
        val p = RecommendationPicker(Random(99))
        val rnd = Random(123)
        val universe = ids(40)
        repeat(500) {
            val sub = universe.filter { rnd.nextInt(3) != 0 }
            val r = p.pick(sub)
            if (sub.isEmpty()) assertNull(r) else assertTrue(r in sub)
            // Riwayat selalu bagian dari kandidat terbaru (id yang hilang dipangkas) dan tidak melebihi jumlahnya.
            assertTrue(p.usedSnapshot().all { it in sub })
            assertTrue(p.usedCount <= sub.size)
        }
        // Setelah rangkaian perubahan, picker tetap bekerja pada kolam penuh.
        assertTrue(p.pick(universe) in universe)
    }

    @Test fun twoInstances_haveIndependentAntiDuplicateState() {
        val c = ids(4)
        val a = RecommendationPicker(ScriptedRandom(0))
        val b = RecommendationPicker(ScriptedRandom(0))
        val aPicks = List(3) { a.pick(c)!! }
        assertEquals(3, a.usedCount)
        assertEquals(0, b.usedCount)
        assertEquals(aPicks.first(), b.pick(c)) // b mulai dari awal: boleh memilih yang sudah dipilih a
        assertEquals(3, a.usedCount) // dan tidak mengubah state a
    }

    @Test fun injectedRandom_makesSelectionDeterministic() {
        val c = ids(10)
        val x = RecommendationPicker(Random(42)); val y = RecommendationPicker(Random(42))
        assertEquals(List(10) { x.pick(c) }, List(10) { y.pick(c) })
        // Skrip memilih INDEKS di antara kandidat yang masih tersisa: [id1..id4] indeks 2 = id3; sisa [id1,id2,id4] indeks 0 = id1; sisa [id2,id4] indeks 1 = id4.
        val s = RecommendationPicker(ScriptedRandom(2, 0, 1))
        assertEquals(listOf("id3", "id1", "id4"), List(3) { s.pick(c.take(4))!! })
    }

    // ---- perilaku tambahan ----

    @Test fun afterANewCycle_theLastPickIsNotRepeatedBackToBack() {
        val p = RecommendationPicker(Random(8))
        val c = ids(3)
        val seq = List(300) { p.pick(c)!! }
        for (i in 1 until seq.size) assertNotEquals("berurutan di $i", seq[i - 1], seq[i])
    }

    @Test fun singleCandidatePool_mayRepeatBecauseThereIsNoAlternative() {
        val p = RecommendationPicker(Random(1))
        assertEquals("only", p.pick(listOf("only")))
        assertEquals("only", p.pick(listOf("only")))
        assertEquals(1, p.cycles)
    }

    @Test fun pickMany_returnsDistinctIds_andNeverMoreThanThePool() {
        val p = RecommendationPicker(Random(4))
        val c = ids(5)
        val r = p.pickMany(c, 3)
        assertEquals(3, r.size); assertEquals(3, r.toSet().size)
        val big = RecommendationPicker(Random(4)).pickMany(c, 12)
        assertEquals(5, big.size); assertEquals(c.toSet(), big.toSet())
        assertTrue(p.pickMany(c, 0).isEmpty()); assertTrue(p.pickMany(c, -3).isEmpty())
    }

    @Test fun pickMany_continuesIntoANewCycleWithoutDuplicatesInOneResult() {
        val p = RecommendationPicker(Random(6))
        val c = ids(6)
        p.pickMany(c, 4) // 4 terpakai, 2 sisa
        val r = p.pickMany(c, 4) // 2 sisa dulu, lalu siklus baru untuk sisanya
        assertEquals(4, r.size); assertEquals(4, r.toSet().size)
        assertEquals(1, p.cycles)
    }

    @Test fun exclude_isNeverPicked_andDoesNotWipeTheHistory() {
        val p = RecommendationPicker(ScriptedRandom(0))
        val c = listOf("a", "b", "c")
        assertEquals("a", p.pick(c)) // a terpakai
        repeat(20) { assertNotEquals("a", p.pick(c, exclude = setOf("a"))) }
        assertTrue("a" in p.usedSnapshot() || p.cycles > 0) // a tidak dianggap belum pernah dipakai hanya karena dikecualikan
        val q = RecommendationPicker(ScriptedRandom(0))
        q.pick(c) // a
        q.pick(c, exclude = setOf("a")) // b
        assertTrue("a" in q.usedSnapshot())
    }

    @Test fun manualReset_startsANewCycle() {
        val p = RecommendationPicker(Random(9))
        val c = ids(4)
        val before = List(4) { p.pick(c)!! }
        p.reset()
        assertEquals(0, p.usedCount); assertEquals(1, p.cycles)
        assertNotEquals(before.last(), p.pick(c)) // tidak langsung mengulang pilihan terakhir
    }

    @Test fun snapshotAndRestore_roundTrip_andStaleIdsArePruned() {
        val c = ids(5)
        val a = RecommendationPicker(Random(10))
        val picked = List(3) { a.pick(c)!! }
        val saved = a.usedSnapshot()
        assertEquals(picked, saved)
        val b = RecommendationPicker(Random(77))
        b.restoreUsed(saved + "id-lama-yang-sudah-dihapus")
        val next = List(2) { b.pick(c)!! }
        assertTrue(next.none { it in saved }) // yang sudah terpakai tidak dipilih lagi
        assertFalse("id-lama-yang-sudah-dihapus" in b.usedSnapshot()) // id basi dipangkas
    }
}
