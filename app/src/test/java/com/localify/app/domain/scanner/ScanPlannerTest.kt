package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanPlannerTest {
    private fun seen(uri: String, size: Long = 10, mod: Long = 5) = SeenFile(uri, size, mod)
    private fun known(uri: String, size: Long = 10, mod: Long = 5, missing: Boolean = false) = KnownFile(uri, size, mod, missing)

    @Test fun newFile_isProcessed() {
        val plan = ScanPlanner.plan(listOf(seen("a")), emptyList())
        assertEquals(listOf("a"), plan.toProcess.map { it.uri })
        assertEquals(0, plan.unchanged)
        assertEquals(emptyList<String>(), plan.missing)
    }

    @Test fun unchangedFile_isSkipped() {
        val plan = ScanPlanner.plan(listOf(seen("a")), listOf(known("a")))
        assertEquals(emptyList<SeenFile>(), plan.toProcess)
        assertEquals(1, plan.unchanged)
    }

    @Test fun changedSizeOrTime_isProcessed() {
        val plan = ScanPlanner.plan(
            listOf(seen("a", size = 11), seen("b", mod = 6)),
            listOf(known("a"), known("b"))
        )
        assertEquals(listOf("a", "b"), plan.toProcess.map { it.uri })
        assertEquals(0, plan.unchanged)
    }

    @Test fun previouslyMissingFileThatReturns_isProcessedEvenIfSame() {
        val plan = ScanPlanner.plan(listOf(seen("a")), listOf(known("a", missing = true)))
        assertEquals(listOf("a"), plan.toProcess.map { it.uri })
    }

    @Test fun notSeenAnymore_becomesMissing() {
        val plan = ScanPlanner.plan(listOf(seen("a")), listOf(known("a"), known("b")))
        assertEquals(listOf("b"), plan.missing)
    }

    @Test fun alreadyMissing_isNotReportedAgain() {
        val plan = ScanPlanner.plan(emptyList(), listOf(known("b", missing = true)))
        assertEquals(emptyList<String>(), plan.missing)
    }

    @Test fun emptyWalk_marksEverythingKnownAsMissing() {
        val plan = ScanPlanner.plan(emptyList(), listOf(known("a"), known("b")))
        assertEquals(listOf("a", "b"), plan.missing)
    }

    @Test fun movedFile_oldIsMissing_newIsProcessed() {
        val plan = ScanPlanner.plan(listOf(seen("dir2/a")), listOf(known("dir1/a")))
        assertEquals(listOf("dir2/a"), plan.toProcess.map { it.uri })
        assertEquals(listOf("dir1/a"), plan.missing)
    }
}
