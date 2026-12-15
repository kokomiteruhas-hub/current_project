package com.localify.app

import com.localify.app.widget.calculateSampleSize
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetArtworkTest {
    @Test fun smallImage_isNotSubsampled() = assertEquals(1, calculateSampleSize(100, 100, 192))

    @Test fun largeSquareImage_isSubsampledKeepingAtLeastMaxPx() {
        // 4000 -> 2000 -> 1000 -> 500 -> 250 (sample 16); 125 < 192 berhenti.
        assertEquals(16, calculateSampleSize(4000, 4000, 200))
    }

    @Test fun shortSideLimitsSubsampling() = assertEquals(1, calculateSampleSize(1000, 300, 200))

    @Test fun exactMultiple() = assertEquals(2, calculateSampleSize(400, 400, 200))
}
