package com.localify.app.domain.files

import org.junit.Assert.assertEquals
import org.junit.Test

class PickerSortTest {
    private val items = listOf(
        PickItem("1", "b.mp4", false, size = 300, modified = 20),
        PickItem("2", "A.mp4", false, size = 100, modified = 30),
        PickItem("3", "c.mp4", false, size = 200, modified = 10),
        PickItem("4", "zdir", true, modified = 5),
        PickItem("5", "adir", true, modified = 50)
    )
    private fun names(s: PickerSort) = PickerFilter.filter(items, emptyList(), "", s).map { it.name }

    @Test fun nameAsc_foldersFirst_caseInsensitive() = assertEquals(listOf("adir", "zdir", "A.mp4", "b.mp4", "c.mp4"), names(PickerSort.NAME_ASC))
    @Test fun nameDesc() = assertEquals(listOf("zdir", "adir", "c.mp4", "b.mp4", "A.mp4"), names(PickerSort.NAME_DESC))
    @Test fun newest() = assertEquals(listOf("adir", "zdir", "A.mp4", "b.mp4", "c.mp4"), names(PickerSort.NEWEST))
    @Test fun oldest() = assertEquals(listOf("zdir", "adir", "c.mp4", "b.mp4", "A.mp4"), names(PickerSort.OLDEST))
    @Test fun sizeDesc() = assertEquals(listOf("adir", "zdir", "b.mp4", "c.mp4", "A.mp4"), names(PickerSort.SIZE_DESC))
    @Test fun sizeAsc() = assertEquals(listOf("adir", "zdir", "A.mp4", "c.mp4", "b.mp4"), names(PickerSort.SIZE_ASC))
    @Test fun storedValue_fallsBackToName() = assertEquals(PickerSort.NAME_ASC, PickerSort.fromStored("rusak"))
}
