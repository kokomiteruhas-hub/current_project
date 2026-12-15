package com.localify.app.domain.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedTransformTest {
    @Test fun dragUpRaisesProgressAndDragDownLowersIt() {
        assertEquals(0.5f, FeedTransform.progressAfterDrag(0f, -220f, 440f), 1e-6f)
        assertEquals(0.25f, FeedTransform.progressAfterDrag(0.75f, 220f, 440f), 1e-6f)
    }

    @Test fun progressIsClampedAndSafeWithZeroDistance() {
        assertEquals(1f, FeedTransform.progressAfterDrag(0.9f, -5000f, 440f), 0f)
        assertEquals(0f, FeedTransform.progressAfterDrag(0.1f, 5000f, 440f), 0f)
        assertEquals(0.3f, FeedTransform.progressAfterDrag(0.3f, 100f, 0f), 0f)
    }

    @Test fun settleFollowsPositionAndVelocity() {
        assertEquals(1f, FeedTransform.settleTarget(0.6f, 0f), 0f)
        assertEquals(0f, FeedTransform.settleTarget(0.4f, 0f), 0f)
        // fling cepat ke atas dari posisi rendah membuka; fling cepat ke bawah dari posisi tinggi menutup
        assertEquals(1f, FeedTransform.settleTarget(0.3f, 2.5f), 0f)
        assertEquals(0f, FeedTransform.settleTarget(0.7f, -2.5f), 0f)
    }

    @Test fun fadesAreMonotonicAndBounded() {
        assertEquals(1f, FeedTransform.alphaOut(0f), 0f); assertEquals(0f, FeedTransform.alphaOut(0.35f), 0f); assertEquals(0f, FeedTransform.alphaOut(1f), 0f)
        assertEquals(0f, FeedTransform.alphaIn(0.55f), 0f); assertEquals(1f, FeedTransform.alphaIn(1f), 0f)
        var prevOut = 1f; var prevIn = 0f
        for (i in 0..100) { val p = i / 100f; assertTrue(FeedTransform.alphaOut(p) <= prevOut); assertTrue(FeedTransform.alphaIn(p) >= prevIn); prevOut = FeedTransform.alphaOut(p); prevIn = FeedTransform.alphaIn(p) }
    }

    @Test fun lerpEndpoints() {
        assertEquals(10f, FeedTransform.lerp(10f, 50f, 0f), 0f); assertEquals(50f, FeedTransform.lerp(10f, 50f, 1f), 0f); assertEquals(30f, FeedTransform.lerp(10f, 50f, 0.5f), 0f)
    }
}
