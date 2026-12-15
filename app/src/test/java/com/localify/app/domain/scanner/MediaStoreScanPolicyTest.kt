package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStoreScanPolicyTest {
    @Test fun signature_isStableRegardlessOfVolumeOrder() {
        val a = MediaStoreScanPolicy.signature("v1", linkedMapOf("external_primary" to 5L, "1a2b" to 9L), "fp")
        val b = MediaStoreScanPolicy.signature("v1", linkedMapOf("1a2b" to 9L, "external_primary" to 5L), "fp")
        assertEquals(a, b)
    }

    @Test fun signature_nullWithoutGenerations() {
        assertNull(MediaStoreScanPolicy.signature("v1", emptyMap(), "fp"))
        assertNull(MediaStoreScanPolicy.signature(null, mapOf("a" to 1L), "fp"))
    }

    @Test fun unchangedSignature_skipsScan() {
        val s = MediaStoreScanPolicy.signature("v1", mapOf("a" to 1L), "fp")
        assertFalse(MediaStoreScanPolicy.shouldScan(s, s))
    }

    @Test fun generationOrRulesChange_triggersScan() {
        val old = MediaStoreScanPolicy.signature("v1", mapOf("a" to 1L), "fp")
        assertTrue(MediaStoreScanPolicy.shouldScan(old, MediaStoreScanPolicy.signature("v1", mapOf("a" to 2L), "fp")))
        assertTrue(MediaStoreScanPolicy.shouldScan(old, MediaStoreScanPolicy.signature("v1", mapOf("a" to 1L), "fp2")))
        assertTrue(MediaStoreScanPolicy.shouldScan(old, MediaStoreScanPolicy.signature("v2", mapOf("a" to 1L), "fp")))
    }

    @Test fun firstRunOrUnknownSignature_scans() {
        assertTrue(MediaStoreScanPolicy.shouldScan(null, MediaStoreScanPolicy.signature("v1", mapOf("a" to 1L), "fp")))
        assertTrue(MediaStoreScanPolicy.shouldScan("apa saja", null))
    }
}
