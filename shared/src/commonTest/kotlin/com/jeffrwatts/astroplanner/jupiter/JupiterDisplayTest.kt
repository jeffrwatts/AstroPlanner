package com.jeffrwatts.astroplanner.jupiter

import com.jeffrwatts.astroplanner.astro.JupiterMoon
import com.jeffrwatts.astroplanner.astro.JupiterMoonState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JupiterDisplayTest {

    @Test
    fun daylightIsZeroInNauticalTwilightAndOneWithTheSunUp() {
        assertEquals(0f, JupiterDisplay.daylight(-30.0))
        assertEquals(0f, JupiterDisplay.daylight(-12.0))
        assertEquals(0.5f, JupiterDisplay.daylight(-6.0))
        assertEquals(1f, JupiterDisplay.daylight(0.0))
        assertEquals(1f, JupiterDisplay.daylight(40.0))
    }

    @Test
    fun surfaceFacingUsIsInTheMiddleAndTheLimbIsAtTheEdge() {
        val centre = JupiterDisplay.surfacePoint(0.0, 0.0, 0.0)
        assertEquals(0.0, centre.x, 1e-9)
        assertEquals(0.0, centre.y, 1e-9)
        assertTrue(centre.isVisible)

        // The central meridian has turned 90° past the point: it is on the west (right) limb.
        val west = JupiterDisplay.surfacePoint(90.0, 0.0, 0.0)
        assertEquals(1.0, west.x, 1e-9)
        assertEquals(-1.0, JupiterDisplay.surfacePoint(-90.0, 0.0, 0.0).x, 1e-9)

        assertFalse(JupiterDisplay.surfacePoint(120.0, 0.0, 0.0).isVisible)
    }

    @Test
    fun southernPointsAreBelowTheEquatorAndTiltMovesThem() {
        val flat = JupiterDisplay.surfacePoint(0.0, JupiterDisplay.RED_SPOT_LATITUDE_DEGREES, 0.0)
        assertTrue(flat.y < 0)
        // With the north pole tilted towards us, the same point moves down the disk.
        val tilted = JupiterDisplay.surfacePoint(0.0, JupiterDisplay.RED_SPOT_LATITUDE_DEGREES, 3.0)
        assertTrue(tilted.y < flat.y)
    }

    @Test
    fun hiddenMoonsAreDescribed() {
        fun moon(occulted: Boolean = false, eclipsed: Boolean = false) =
            JupiterMoonState(JupiterMoon.IO, 0.0, 0.0, isTransiting = false, isOcculted = occulted, isEclipsed = eclipsed, shadow = null)

        assertEquals(MoonStatus.VISIBLE, JupiterDisplay.moonStatus(moon()))
        assertEquals(MoonStatus.BEHIND_JUPITER, JupiterDisplay.moonStatus(moon(occulted = true)))
        assertEquals(MoonStatus.ECLIPSED, JupiterDisplay.moonStatus(moon(eclipsed = true)))
    }
}
