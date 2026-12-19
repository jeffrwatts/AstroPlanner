package com.jeffrwatts.astroplanner.alignment

import kotlin.test.Test
import kotlin.test.assertEquals

class PolarisClockMathTest {

    private fun assertClock(expected: Double, actual: ClockPosition) = assertEquals(expected, actual.hours, 1e-9)

    @Test
    fun nakedEyePolarisIsAtTwelveAtUpperCulminationAndTurnsCounterclockwise() {
        assertClock(0.0, PolarisClockMath.clockPosition(0.0))
        // Six hours later it is west of the pole: 9 o'clock facing north.
        assertClock(9.0, PolarisClockMath.clockPosition(6.0))
        assertClock(6.0, PolarisClockMath.clockPosition(12.0))
        assertClock(3.0, PolarisClockMath.clockPosition(18.0))
    }

    @Test
    fun flipsFollowTheOptics() {
        // Hour angle 6 h: 9 o'clock to the eye.
        assertClock(3.0, PolarisClockMath.clockPosition(6.0, flipHorizontal = true))
        assertClock(9.0, PolarisClockMath.clockPosition(6.0, flipVertical = true))
        // A straight-through finder turns the view upside down.
        assertClock(3.0, PolarisClockMath.clockPosition(6.0, flipHorizontal = true, flipVertical = true))
        assertClock(4.0, PolarisClockMath.clockPosition(4.0, flipHorizontal = true, flipVertical = true))
    }

    @Test
    fun labelsReadLikeAClock() {
        assertEquals("12:00", ClockPosition(0.0).label)
        assertEquals("4:37", ClockPosition(4.0 + 37.0 / 60).label)
        assertEquals("12:00", ClockPosition(11.9999).label)
        assertEquals("9:30", ClockPosition(9.5).label)
    }
}
