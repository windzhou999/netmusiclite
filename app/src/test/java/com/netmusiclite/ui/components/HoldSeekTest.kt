package com.netmusiclite.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class HoldSeekTest {
    @Test fun roundQuarterTurnUsesTrackDuration() {
        assertEquals(60000.0, seekStep(0.0, 240000, .25, true), .001)
    }
    @Test fun squareQuarterTurnUsesFixedTime() {
        assertEquals(7500.0, seekStep(0.0, 240000, .25, false), .001)
    }
    @Test fun crossingSeamUsesShortArcBothWays() {
        assertEquals(10600.0, seekStep(10000.0, 240000, -.98, false), .001)
        assertEquals(5200.0, seekStep(10000.0, 240000, .98, true), .001)
    }
    @Test fun endpointsClamp() {
        assertEquals(0.0, seekStep(100.0, 20000, -.25, false), .001)
        assertEquals(20000.0, seekStep(19000.0, 20000, .25, true), .001)
    }

    @Test fun firstContactAndCenterReentryDoNotJump() {
        val state = SeekPreview(180000, 90000)
        state.rotate(.2, true)
        state.rotate(null, true)
        state.rotate(-.4, true)
        assertEquals(false, state.changed)
        state.rotate(-.3, true)
        assertEquals(108000.0, state.target, .001)
    }

    @Test fun crownResetsTouchBaselineAndClamps() {
        val state = SeekPreview(90000, 88000)
        state.rotate(.25, true)
        state.crown(4f)
        state.rotate(-.1, true)
        assertEquals(90000.0, state.target, .001)
        state.crown(-2f)
        assertEquals(false, state.changed)
    }

    @Test fun clockHandlesHourBoundary() {
        assertEquals("59:59", seekClock(3599999))
        assertEquals("1:00:00", seekClock(3600000))
    }
}
