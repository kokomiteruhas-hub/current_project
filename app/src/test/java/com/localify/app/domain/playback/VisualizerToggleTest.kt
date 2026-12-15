package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class VisualizerToggleTest {
    @Test fun onTurnsOff() { assertEquals(VisualizerStyle.OFF, VisualizerToggle.next(VisualizerStyle.GALAXY, VisualizerStyle.BARS)) }
    @Test fun offRestoresLastActiveStyle() { assertEquals(VisualizerStyle.GALAXY, VisualizerToggle.next(VisualizerStyle.OFF, VisualizerStyle.GALAXY)) }
    @Test fun offWithoutHistoryUsesDefault() { assertEquals(VisualizerToggle.DEFAULT_ON, VisualizerToggle.next(VisualizerStyle.OFF, null)) }
    @Test fun storedOffAsLastIsIgnored() { assertEquals(VisualizerToggle.DEFAULT_ON, VisualizerToggle.next(VisualizerStyle.OFF, VisualizerStyle.OFF)) }
    @Test fun twoTapsReturnToTheSameStyle() {
        val first = VisualizerToggle.next(VisualizerStyle.FIRE, null)
        assertEquals(VisualizerStyle.FIRE, VisualizerToggle.next(first, VisualizerStyle.FIRE))
    }
}
