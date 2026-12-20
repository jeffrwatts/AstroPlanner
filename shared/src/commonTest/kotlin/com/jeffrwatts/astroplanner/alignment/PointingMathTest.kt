package com.jeffrwatts.astroplanner.alignment

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PointingMathTest {

    private val upright = listOf(1.0, 0.0, 0.0, 0.0, 0.0, -1.0, 0.0, 1.0, 0.0)

    private fun assertDirection(altitude: Double, azimuth: Double, actual: HorizontalDirection) {
        assertEquals(altitude, actual.altitudeDegrees, 1e-6, "altitude")
        assertEquals(azimuth, actual.azimuthDegrees, 1e-6, "azimuth")
    }

    @Test
    fun heldUprightTheCameraLooksAtTheHorizon() {
        // Screen facing the user, who faces north: the camera looks north.
        assertDirection(0.0, 0.0, PointingMath.horizontal(PointingMath.cameraDirection(upright)))
    }

    @Test
    fun flatOnATableTheCameraLooksDown() {
        val flat = listOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)

        assertEquals(-90.0, PointingMath.horizontal(PointingMath.cameraDirection(flat)).altitudeDegrees, 1e-6)
    }

    @Test
    fun tiltedBackAndTurnedEastTheCameraFollows() {
        // Camera tipped up 20° and turned to azimuth 90°: rotation about x by 20°, then about up by -90°.
        val tilt = 20.0 * PI / 180
        val (c, s) = cos(tilt) to sin(tilt)
        // Columns are the phone's x, y, z axes in world coordinates.
        val x = Triple(0.0, -1.0, 0.0)
        val y = Triple(-s, 0.0, c)
        val z = Triple(-c, 0.0, -s)
        val m = listOf(x.first, y.first, z.first, x.second, y.second, z.second, x.third, y.third, z.third)

        assertDirection(20.0, 90.0, PointingMath.horizontal(PointingMath.cameraDirection(m)))
    }

    @Test
    fun smoothingDoesNotJumpAcrossNorth() {
        val westOfNorth = WorldVector(-0.05, 1.0, 0.0).normalized()
        val eastOfNorth = WorldVector(0.05, 1.0, 0.0).normalized()

        val azimuth = PointingMath.horizontal(PointingMath.smooth(westOfNorth, eastOfNorth, 0.5)).azimuthDegrees

        assertTrue(azimuth < 1.0 || azimuth > 359.0, "stays near north, was $azimuth")
    }

    @Test
    fun smoothingMovesPartWayAndStartsAtTheFirstReading() {
        val north = WorldVector(0.0, 1.0, 0.0)
        val east = WorldVector(1.0, 0.0, 0.0)

        assertEquals(north, PointingMath.smooth(null, north, 0.2))
        val halfway = PointingMath.smooth(north, east, 0.5)
        assertEquals(45.0, PointingMath.horizontal(halfway).azimuthDegrees, 1e-6)
        assertEquals(1.0, sqrt(halfway.east * halfway.east + halfway.north * halfway.north + halfway.up * halfway.up), 1e-9)
    }

    @Test
    fun aNonFiniteReadingDoesNotPoisonSmoothing() {
        val north = WorldVector(0.0, 1.0, 0.0)
        val nan = WorldVector(Double.NaN, Double.NaN, Double.NaN)

        assertEquals(north, PointingMath.smooth(north, nan, 0.2))
        val recovered = PointingMath.smooth(PointingMath.smooth(north, nan, 0.2), WorldVector(1.0, 0.0, 0.0), 0.5)
        assertEquals(45.0, PointingMath.horizontal(recovered).azimuthDegrees, 1e-6)
    }

    @Test
    fun aNonFiniteDirectionNormalizesToZero() {
        assertEquals(WorldVector(0.0, 0.0, 0.0), WorldVector(Double.NaN, 1.0, 0.0).normalized())
        assertEquals(WorldVector(0.0, 0.0, 0.0), WorldVector(Double.POSITIVE_INFINITY, 1.0, 0.0).normalized())
    }

    @Test
    fun theCelestialPoleIsAtTheLatitude() {
        assertDirection(19.8, 0.0, PointingMath.celestialPole(19.8))
        assertDirection(33.9, 180.0, PointingMath.celestialPole(-33.9))
    }

    @Test
    fun correctionTakesTheShortWayRound() {
        val pole = HorizontalDirection(19.8, 0.0)

        val fromWest = PointingMath.correction(HorizontalDirection(15.0, 350.0), pole)
        assertEquals(10.0, fromWest.turnDegrees, 1e-9)
        assertEquals(4.8, fromWest.raiseDegrees, 1e-9)

        val fromEast = PointingMath.correction(HorizontalDirection(25.0, 12.0), pole)
        assertEquals(-12.0, fromEast.turnDegrees, 1e-9)
        assertEquals(-5.2, fromEast.raiseDegrees, 1e-9)

        assertTrue(Correction(0.5, -0.9).isWithin(1.0))
        assertFalse(Correction(1.5, 0.0).isWithin(1.0))
    }
}
