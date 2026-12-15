package com.localify.app.domain.library

import com.localify.app.domain.video.VideoTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pengukuran biaya komputasi Your Library pada JVM (BUKAN perangkat; angka HP lebih lambat beberapa kali). Hasil dicetak ke keluaran tes dan dicatat di laporan audit.
 * Batas atas sengaja longgar supaya tes tidak flaky; tujuannya mengukur selisih pendekatan lama (pindai per folder, hitung semua tab) dan baru.
 */
class LibraryPerfBenchmarkTest {
    private val n = 20_000
    private val rnd = java.util.Random(42)
    private val entries = List(n) { i ->
        MediaEntry(
            key = (if (i % 5 == 0) "v:" else "s:") + i, kind = if (i % 5 == 0) MediaKind.VIDEO else MediaKind.AUDIO,
            title = "Judul ${rnd.nextInt(1_000_000)}", artist = if (i % 7 == 0) null else "Artis ${rnd.nextInt(500)}", album = "Album ${rnd.nextInt(2000)}",
            year = 1980 + rnd.nextInt(45), dateAdded = rnd.nextInt(10_000_000).toLong(), lastModified = rnd.nextInt(10_000_000).toLong(),
            durationMs = 30_000L + rnd.nextInt(600_000), sizeBytes = 1_000_000L + rnd.nextInt(90_000_000), plays = rnd.nextInt(30), lastPlayedAt = rnd.nextInt(10_000_000).toLong(),
            mimeType = listOf("audio/mpeg", "audio/flac", "audio/mp4")[rnd.nextInt(3)], height = listOf(480, 720, 1080, 2160)[rnd.nextInt(4)], favorite = i % 9 == 0
        )
    }

    private inline fun <T> timed(label: String, repeat: Int = 5, block: () -> T): Long {
        block() // pemanasan JIT
        val times = LongArray(repeat) { val t0 = System.nanoTime(); block(); (System.nanoTime() - t0) / 1_000 }
        val med = times.sorted()[repeat / 2]
        println("BENCH $label: median ${med / 1000.0} ms (n=$n)")
        return med
    }

    @Test fun sortAndFilterCost() {
        val byName = timed("sort NAME") { entries.sortedBy(SortSpec(SortField.NAME, true)) }
        val byDur = timed("sort DURATION desc") { entries.sortedBy(SortSpec(SortField.DURATION, false)) }
        val byPlays = timed("sort MOST_PLAYED desc") { entries.sortedBy(SortSpec(SortField.MOST_PLAYED, false)) }
        val sel: FilterSelection = mapOf("duration" to setOf("short", "medium"), "format" to setOf("mp3", "flac"))
        val filtered = timed("filter durasi+format") { entries.filter { LibraryFilters.matches(it, sel) } }
        val one = timed("satu tab: filter+sort") { entries.filter { LibraryFilters.matches(it, sel) }.sortedBy(SortSpec(SortField.NAME, true)) }
        val three = timed("tiga tab sekaligus (lama): 3x filter+sort") { repeat(3) { entries.filter { LibraryFilters.matches(it, sel) }.sortedBy(SortSpec(SortField.NAME, true)) } }
        println("BENCH ringkas: satu tab ${one / 1000.0} ms vs tiga tab ${three / 1000.0} ms")
        assertTrue(byName < 5_000_000 && byDur < 5_000_000 && byPlays < 5_000_000 && filtered < 5_000_000)
        assertTrue(three >= one) // menghitung tiga tab tidak mungkin lebih murah daripada satu
    }

    @Test fun locationNormalizationCost() {
        val rel = List(n) { "Movies/Anime/Seri ${it % 300}/Musim ${it % 4}/" }
        val t = timed("VideoTree.locationOf x n") { rel.forEach { VideoTree.locationOf("external_primary", it) } }
        assertTrue(t < 10_000_000)
    }

    @Test fun folderAggregation_singlePass_vs_perFolderScan() {
        val folders = 300
        val items = List(n) { FolderStats.Item("v", "root/d${it % folders}/s${it % 7}/", it % 5 != 0, it.toLong(), (it % 6).toLong()) }
        val folderKeys = (0 until folders).map { "root/d$it/" }
        val naive = timed("lama: pindai tiap folder (F=$folders x N)") {
            folderKeys.map { p -> items.filter { it.path.startsWith(p) }.let { ins -> Triple(ins.count { it.audio }, ins.count { !it.audio }, ins.sumOf { it.sizeBytes }) } }
        }
        val single = timed("baru: FolderStats.aggregate satu lintasan") { FolderStats.aggregate(items) }
        println("BENCH ringkas folder: lama ${naive / 1000.0} ms vs baru ${single / 1000.0} ms")
        // Hasil harus identik dengan pindai per folder.
        val agg = FolderStats.aggregate(items)
        folderKeys.forEach { p ->
            val ins = items.filter { it.path.startsWith(p) }
            val a = agg.getValue(FolderStats.key("v", p))
            assertEquals(ins.count { it.audio }, a.audio); assertEquals(ins.count { !it.audio }, a.video); assertEquals(ins.sumOf { it.sizeBytes }, a.sizeBytes)
        }
        assertTrue(single < naive) // satu lintasan harus lebih cepat dari 300 pemindaian
    }
}
