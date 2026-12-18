package com.jeffrwatts.astroplanner.astro

import io.github.cosinekitty.astronomy.Aberration
import io.github.cosinekitty.astronomy.Body
import io.github.cosinekitty.astronomy.EquatorEpoch
import io.github.cosinekitty.astronomy.Observer
import io.github.cosinekitty.astronomy.Refraction
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.equator
import io.github.cosinekitty.astronomy.geoVector
import io.github.cosinekitty.astronomy.horizon
import io.github.cosinekitty.astronomy.rotationEqjEqd
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Checks the vendored engine, as built for each platform, against JPL Horizons.
 *
 * Reference values: JPL Horizons observer tables (https://ssd.jpl.nasa.gov/horizons/), apparent
 * RA/Dec of date (quantity 2), airless, in degrees, retrieved 2026-12-18. The engine documents
 * an accuracy of about one arcminute; the tolerance is set to that.
 */
class EngineReferenceTest {

    private val time = Time(2025, 1, 1, 0, 0, 0.0)

    @Test
    fun sunGeocentric() = assertGeocentric(Body.Sun, raDeg = 281.760093490, decDeg = -22.998208031)

    @Test
    fun moonGeocentric() = assertGeocentric(Body.Moon, raDeg = 296.680295918, decDeg = -25.860479138)

    @Test
    fun jupiterGeocentric() = assertGeocentric(Body.Jupiter, raDeg = 71.882230701, decDeg = 21.787379009)

    @Test
    fun jupiterAltitudeAzimuthFromKittPeak() {
        // Horizons site: geodetic longitude -111.6, latitude 31.96, 2.1 km; 2025-01-01 06:00 UT.
        val observer = Observer(latitude = 31.96, longitude = -111.6, height = 2100.0)
        val t = Time(2025, 1, 1, 6, 0, 0.0)
        val eq = equator(Body.Jupiter, t, observer, EquatorEpoch.OfDate, Aberration.Corrected)
        val hor = horizon(t, observer, eq.ra, eq.dec, Refraction.None)

        assertWithinArcminutes("Jupiter topocentric RA/Dec", eq.ra * 15.0, eq.dec, 71.853766591, 21.784815845)
        // Azimuth/elevation compared as a direction on the sky (same formula, az for RA, alt for Dec).
        assertWithinArcminutes("Jupiter azimuth/altitude", hor.azimuth, hor.altitude, 215.816489174, 77.736891008)
    }

    private fun assertGeocentric(body: Body, raDeg: Double, decDeg: Double) {
        val ofDate = rotationEqjEqd(time).rotate(geoVector(body, time, Aberration.Corrected)).toEquatorial()
        assertWithinArcminutes("$body geocentric RA/Dec", ofDate.ra * 15.0, ofDate.dec, raDeg, decDeg)
    }

    private fun assertWithinArcminutes(
        what: String,
        lonDeg: Double,
        latDeg: Double,
        expectedLonDeg: Double,
        expectedLatDeg: Double,
        toleranceArcmin: Double = 1.0,
    ) {
        val separation = angularSeparationDeg(lonDeg, latDeg, expectedLonDeg, expectedLatDeg) * 60.0
        assertTrue(
            separation <= toleranceArcmin,
            "$what is $separation arcmin from Horizons (tolerance $toleranceArcmin)",
        )
    }

    private fun angularSeparationDeg(lon1: Double, lat1: Double, lon2: Double, lat2: Double): Double {
        val r = PI / 180.0
        val c = sin(lat1 * r) * sin(lat2 * r) + cos(lat1 * r) * cos(lat2 * r) * cos((lon1 - lon2) * r)
        return acos(c.coerceIn(-1.0, 1.0)) / r
    }
}
