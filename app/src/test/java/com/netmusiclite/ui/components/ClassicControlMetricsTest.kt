package com.netmusiclite.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ClassicControlMetricsTest {
    @Test fun compactClassicIconTargetsAreRaisedToAccessibleMinimum() {
        assertEquals(44f, effectiveClassicControlSizeDp(32f), 0.0001f)
        assertEquals(44f, effectiveClassicControlSizeDp(40f), 0.0001f)
        assertEquals(46f, effectiveClassicControlSizeDp(46f), 0.0001f)
    }

    @Test fun iconGlyphGrowsProportionallyWithTheTarget() {
        assertEquals(19.25f, effectiveClassicIconSizeDp(32f, 14f), 0.0001f)
        assertEquals(22f, effectiveClassicIconSizeDp(40f, 20f), 0.0001f)
    }
}
