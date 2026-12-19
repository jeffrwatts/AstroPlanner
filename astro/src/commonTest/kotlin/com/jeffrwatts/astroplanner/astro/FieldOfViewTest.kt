package com.jeffrwatts.astroplanner.astro

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FieldOfViewTest {

    // Celestron C8 (2032 mm) with a ZWO ASI 294MC Pro (4.63 µm, 4144 × 2822): commonly quoted as
    // about 32.5′ × 22.1′ at 0.47″ per pixel.
    private val c8With294 = Optics(focalLengthMillimeters = 2032.0, pixelSizeMicrometers = 4.63, widthPixels = 4144, heightPixels = 2822)

    @Test
    fun fieldOfViewOfATelescopeAndCamera() {
        val fov = FieldOfViewMath.fieldOfView(c8With294)

        assertEquals(0.540999, fov.widthDegrees, 1e-6)
        assertEquals(0.368413, fov.heightDegrees, 1e-6)
        assertEquals(0.469983, fov.arcsecondsPerPixel, 1e-6)
    }

    @Test
    fun reducerShortensTheFocalLength() {
        val fov = FieldOfViewMath.fieldOfView(c8With294.copy(reducerFactor = 0.63))

        assertEquals(0.858719, fov.widthDegrees, 1e-6)
        assertEquals(0.584780, fov.heightDegrees, 1e-6)
        assertEquals(0.746005, fov.arcsecondsPerPixel, 1e-6)
    }

    @Test
    fun opticsRejectNonPositiveSizes() {
        assertFailsWith<IllegalArgumentException> { c8With294.copy(focalLengthMillimeters = 0.0) }
        assertFailsWith<IllegalArgumentException> { c8With294.copy(widthPixels = 0) }
    }

    @Test
    fun offsetsNorthAndEastOnTheTangentPlane() {
        val center = EquatorialPosition(rightAscensionHours = 5.0, declinationDegrees = 60.0)

        // One degree north along the meridian is tan(1°) on the tangent plane.
        val north = FieldOfViewMath.offsetOf(EquatorialPosition(5.0, 61.0), center)!!
        assertEquals(0.0, north.eastDegrees, 1e-12)
        assertEquals(1.0001016, north.northDegrees, 1e-7)

        // Four minutes of right ascension is 1° of hour angle, about cos(60°) = 0.5° of sky.
        val east = FieldOfViewMath.offsetOf(EquatorialPosition(5.0 + 4.0 / 60.0, 60.0), center)!!
        assertEquals(0.5, east.eastDegrees, 1e-3)
        assertTrue(east.northDegrees > 0, "a parallel curves towards the pole on the tangent plane")
    }

    @Test
    fun positionAtInvertsOffsetOfEverywhere() {
        val centers = listOf(
            EquatorialPosition(5.5881, -5.3911),   // Orion Nebula
            EquatorialPosition(0.7123, 41.2692),   // Andromeda Galaxy
            EquatorialPosition(23.99, 10.0),       // wraps through 0h
            EquatorialPosition(2.5, 89.2),         // next to the pole
            EquatorialPosition(18.0, -88.0),
        )
        val offsets = listOf(SkyOffset(0.3, -0.2), SkyOffset(-1.5, 2.0), SkyOffset(3.0, 0.0))
        for (center in centers) for (offset in offsets) {
            val position = FieldOfViewMath.positionAt(offset, center)
            assertTrue(position.rightAscensionHours in 0.0..<24.0)
            val back = FieldOfViewMath.offsetOf(position, center)!!
            assertEquals(offset.eastDegrees, back.eastDegrees, 1e-9, "east at $center $offset")
            assertEquals(offset.northDegrees, back.northDegrees, 1e-9, "north at $center $offset")
        }
    }

    @Test
    fun zeroOffsetIsTheCentre() {
        val center = EquatorialPosition(12.0, 30.0)

        assertEquals(center, FieldOfViewMath.positionAt(SkyOffset(0.0, 0.0), center))
    }

    @Test
    fun targetBehindTheTangentPlaneHasNoOffset() {
        assertNull(FieldOfViewMath.offsetOf(EquatorialPosition(17.0, -20.0), EquatorialPosition(5.0, 20.0)))
    }

    @Test
    fun rotationTurnsNorthTowardsEastAndKeepsLength() {
        val turned = FieldOfViewMath.rotate(SkyOffset(0.0, 1.0), 90.0)
        assertEquals(1.0, turned.eastDegrees, 1e-12)
        assertEquals(0.0, turned.northDegrees, 1e-12)

        val corner = SkyOffset(0.27, 0.18)
        val rotated = FieldOfViewMath.rotate(corner, 37.0)
        assertTrue(abs(hypot(corner.eastDegrees, corner.northDegrees) - hypot(rotated.eastDegrees, rotated.northDegrees)) < 1e-12)
    }
}
