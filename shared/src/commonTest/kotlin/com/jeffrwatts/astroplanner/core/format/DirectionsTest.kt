package com.jeffrwatts.astroplanner.core.format

import kotlin.test.Test
import kotlin.test.assertEquals

class DirectionsTest {
    @Test
    fun compassPoints() {
        assertEquals("N", compassPoint(0.0))
        assertEquals("NNE", compassPoint(22.5))
        assertEquals("E", compassPoint(100.0))
        assertEquals("SW", compassPoint(225.0))
        assertEquals("N", compassPoint(355.0), "wraps back to north")
    }

    @Test
    fun wholeAzimuths() {
        assertEquals(181, wholeAzimuth(180.6))
        assertEquals(0, wholeAzimuth(359.6), "reads 0°, not 360°")
    }
}
