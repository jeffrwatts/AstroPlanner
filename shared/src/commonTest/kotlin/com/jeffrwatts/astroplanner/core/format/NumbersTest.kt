package com.jeffrwatts.astroplanner.core.format

import com.jeffrwatts.astroplanner.deepsky.model.AngularSize
import com.jeffrwatts.astroplanner.astro.FieldOfView
import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlin.test.Test
import kotlin.test.assertEquals

class NumbersTest {
    @Test
    fun decimals() {
        assertEquals("1.23", formatDecimal(1.234, 2))
        assertEquals("1.24", formatDecimal(1.2351, 2))
        assertEquals("0.05", formatDecimal(0.05, 2), "pads the fraction")
        assertEquals("12", formatDecimal(11.6, 0))
        assertEquals("-155.4558", formatDecimal(-155.45581, 4))
        assertEquals("10.0", formatDecimal(9.96, 1), "carries into the whole part")
    }

    @Test
    fun signs() {
        assertEquals("+1.2", formatDecimal(1.2, 1, showPlus = true))
        assertEquals("-3.4", formatDecimal(-3.4, 1, showPlus = true))
        assertEquals("0.0", formatDecimal(-0.01, 1), "no minus sign on zero")
        assertEquals("+0.0", formatDecimal(-0.01, 1, showPlus = true))
    }

    @Test
    fun notFinite() {
        assertEquals("NaN", formatDecimal(Double.NaN, 1))
    }

    @Test
    fun factors() {
        assertEquals("0.63", formatFactor(0.63))
        assertEquals("0.7", formatFactor(0.7))
        assertEquals("2", formatFactor(2.0))
        assertEquals("10", formatFactor(10.0))
    }

    @Test
    fun coordinatesAndDistances() {
        assertEquals("19.7610°, -155.4558°", formatCoordinates(GeoLocation(19.761, -155.4558)))
        assertEquals("30 m", formatDistance(30.2))
        assertEquals("999 m", formatDistance(999.0))
        assertEquals("2 km", formatDistance(2_400.0))
    }

    @Test
    fun fieldOfView() {
        val fov = FieldOfView(widthDegrees = 0.8623, heightDegrees = 0.5791, arcsecondsPerPixel = 0.7512)
        assertEquals("0.86° × 0.58°", formatFieldSize(fov))
        assertEquals("0.75", formatPixelScale(fov))
    }

    @Test
    fun angularSizeIsInDegreesFromOneDegreeElseArcminutes() {
        assertEquals("1.33° × 1.00°", formatAngularSize(AngularSize(80.0, 60.0)))
        assertEquals("20′ × 17′", formatAngularSize(AngularSize(20.4, 17.0)))
        assertEquals("0.8′ × 0.7′", formatAngularSize(AngularSize(0.8, 0.7)))
        assertEquals("2.5′", formatAngularSize(AngularSize(2.5)))
    }
}
