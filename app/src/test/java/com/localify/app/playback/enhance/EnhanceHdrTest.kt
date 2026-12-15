package com.localify.app.playback.enhance

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhanceHdrTest {
    @Test fun constantsMatchMedia3() {
        // Nilai di EnhanceHdr disalin agar kelas murni; harus tetap sama dengan konstanta Media3.
        assertEquals(C.COLOR_TRANSFER_ST2084, 6); assertEquals(C.COLOR_TRANSFER_HLG, 7)
    }

    @Test fun pqHlgAndDolbyVision_areHdr() {
        assertTrue(EnhanceHdr.isHdr(C.COLOR_TRANSFER_ST2084, "video/hevc"))
        assertTrue(EnhanceHdr.isHdr(C.COLOR_TRANSFER_HLG, "video/hevc"))
        assertTrue(EnhanceHdr.isHdr(null, "video/dolby-vision"))
    }

    @Test fun sdrAndUnknown_areNotHdr() {
        assertFalse(EnhanceHdr.isHdr(C.COLOR_TRANSFER_SDR, "video/avc"))
        assertFalse(EnhanceHdr.isHdr(C.COLOR_TRANSFER_SRGB, "video/hevc"))
        assertFalse(EnhanceHdr.isHdr(null, "video/avc"))
        assertFalse(EnhanceHdr.isHdr(null, null))
        assertFalse(EnhanceHdr.isHdr(C.COLOR_TRANSFER_GAMMA_2_2, "video/vp9"))
    }
}
