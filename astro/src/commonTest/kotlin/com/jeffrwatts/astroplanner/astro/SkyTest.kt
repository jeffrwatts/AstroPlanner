package com.jeffrwatts.astroplanner.astro

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * [Sky] against JPL Horizons (https://ssd.jpl.nasa.gov/horizons/), retrieved 2026-12-18.
 *
 * Event times come from Horizons observer tables at one-minute steps, interpolated to the
 * crossing: hour angle 0 for transits; airless altitude -18° for astronomical twilight;
 * airless altitude -0.5667° (34' of refraction) for a planet's set; and -(34' + semidiameter)
 * for moonrise. Sites: Kitt Peak (-111.6, 31.96, 2.1 km) and Mauna Kea (-155.4681, 19.8207,
 * 4.205 km).
 *
 * Measured agreement when written: transits and twilight within 1 s; positions within 0.4';
 * Moon illumination within 0.2%. Rise and set differ by 30-60 s because Astronomy Engine scales
 * horizon refraction by the air density at the site's elevation, while the references assume
 * sea-level refraction; hence the 2-minute tolerance there.
 */
class SkyTest {

    private val kittPeak = GeoLocation(31.96, -111.6, 2100.0)
    private val maunaKea = GeoLocation(19.8207, -155.4681, 4205.0)
    private val jupiter = SkyTarget.SolarSystem(SolarSystemBody.JUPITER)
    private val moon = SkyTarget.SolarSystem(SolarSystemBody.MOON)

    /** Jupiter's astrometric J2000 position from Horizons, used as a fixed catalog target. */
    private val jupiterAsFixed = SkyTarget.Fixed(
        rightAscensionHours = 71.466069816 / 15.0,
        declinationDegrees = 21.737448093,
    )

    @Test
    fun planetPosition() {
        val p = Sky.position(jupiter, Instant.parse("2025-01-01T06:00:00Z"), kittPeak)
        assertSameDirection(p, azimuth = 215.816489174, altitude = 77.736891008)
        assertFalse(p.isRising, "past the meridian")
    }

    @Test
    fun planetIsRisingBeforeTransit() {
        assertTrue(Sky.position(jupiter, Instant.parse("2025-01-01T05:00:00Z"), kittPeak).isRising)
    }

    @Test
    fun fixedTargetIsPrecessedFromJ2000() {
        // Horizons' astrometric J2000 coordinates, treated as a catalog position, must land
        // where Horizons puts Jupiter in the sky. Without precession to the date this is ~20'
        // off. Aberration (~20") is not applied to fixed targets.
        val p = Sky.position(jupiterAsFixed, Instant.parse("2025-01-01T08:00:00Z"), maunaKea)
        assertSameDirection(p, azimuth = 69.890918943, altitude = 83.983722857)
    }

    @Test
    fun planetTransit() {
        assertNear("2025-01-01T05:29:19Z", Sky.nextTransit(jupiter, Instant.parse("2025-01-01T00:00:00Z"), kittPeak))
        assertNear("2025-01-01T08:24:15Z", Sky.nextTransit(jupiter, Instant.parse("2025-01-01T00:00:00Z"), maunaKea))
    }

    @Test
    fun fixedTargetTransit() {
        assertNear("2025-01-01T08:24:15Z", Sky.nextTransit(jupiterAsFixed, Instant.parse("2025-01-01T00:00:00Z"), maunaKea))
    }

    @Test
    fun planetSet() {
        assertNear(
            "2025-01-01T12:28:45Z",
            Sky.nextSet(jupiter, Instant.parse("2025-01-01T06:00:00Z"), kittPeak),
            tolerance = 2.minutes,
        )
    }

    @Test
    fun fixedTargetSet() {
        assertNear(
            "2025-01-01T12:28:45Z",
            Sky.nextSet(jupiterAsFixed, Instant.parse("2025-01-01T06:00:00Z"), kittPeak),
            tolerance = 2.minutes,
        )
    }

    @Test
    fun moonrise() {
        assertNear(
            "2025-01-11T01:04:51Z",
            Sky.nextRise(moon, Instant.parse("2025-01-10T20:00:00Z"), maunaKea),
            tolerance = 2.minutes,
        )
    }

    @Test
    fun nightAtMaunaKea() {
        // Searching from local noon (HST, UTC-10) on 2025-01-01 finds that evening's night.
        val night = assertNotNull(Sky.nextNight(maunaKea, Instant.parse("2025-01-01T22:00:00Z")))
        assertNear("2025-01-02T05:13:02Z", night.darkStart)
        assertNear("2025-01-02T15:38:52Z", night.darkEnd)
    }

    @Test
    fun moonPhase() {
        // Horizons illuminated fraction (topocentric, Mauna Kea): 84.39% on 2025-01-10 08:00
        // (before full moon on 01-13), 63.54% on 2025-01-20 08:00 (after).
        val waxing = Sky.moonPhase(Instant.parse("2025-01-10T08:00:00Z"))
        assertEquals(0.8439, waxing.illuminatedFraction, 0.01)
        assertTrue(waxing.isWaxing)
        val waning = Sky.moonPhase(Instant.parse("2025-01-20T08:00:00Z"))
        assertEquals(0.6354, waning.illuminatedFraction, 0.01)
        assertFalse(waning.isWaxing)
    }

    @Test
    fun targetsThatNeverRiseOrNeverSet() {
        val now = Instant.parse("2025-01-01T00:00:00Z")
        assertNull(Sky.nextRise(SkyTarget.Fixed(6.0, -80.0), now, kittPeak), "never rises at +32°")
        assertNull(Sky.nextSet(SkyTarget.Fixed(2.5, 89.3), now, kittPeak), "circumpolar at +32°")
    }

    @Test
    fun apparentEquatorialMatchesHorizonsTopocentric() {
        // Horizons quantity 2 (apparent RA/Dec, topocentric, airless).
        val jupiterKp = Sky.apparentEquatorial(jupiter, Instant.parse("2025-01-01T06:00:00Z"), kittPeak)
        assertEquals(71.853766591 / 15.0, jupiterKp.rightAscensionHours, 1.0 / 3600.0)
        assertEquals(21.784815845, jupiterKp.declinationDegrees, 1.0 / 60.0)

        val moonMk = Sky.apparentEquatorial(moon, Instant.parse("2025-01-02T08:00:00Z"), maunaKea)
        assertEquals(314.690486116 / 15.0, moonMk.rightAscensionHours, 1.0 / 3600.0)
        assertEquals(-20.994423907, moonMk.declinationDegrees, 1.0 / 60.0)
    }

    private fun assertNear(expected: String, actual: Instant?, tolerance: Duration = 1.minutes) {
        assertNotNull(actual, "expected $expected, got null")
        val error = (actual - Instant.parse(expected)).absoluteValue
        assertTrue(error <= tolerance, "expected $expected, got $actual ($error off; tolerance $tolerance)")
    }

    /** Compares azimuth/altitude as a direction on the sky, within one arcminute. */
    private fun assertSameDirection(actual: SkyPosition, azimuth: Double, altitude: Double) {
        val r = PI / 180.0
        val c = sin(actual.altitudeDegrees * r) * sin(altitude * r) +
            cos(actual.altitudeDegrees * r) * cos(altitude * r) * cos((actual.azimuthDegrees - azimuth) * r)
        val arcmin = acos(c.coerceIn(-1.0, 1.0)) / r * 60.0
        assertTrue(abs(arcmin) <= 1.0, "position is $arcmin arcmin from Horizons: $actual")
    }

    @Test
    fun hourAngleIsZeroAtTransitAndRunsWithSiderealTime() {
        val polaris = SkyTarget.Fixed(2.530301028, 89.264109444)
        val transit = Sky.nextTransit(polaris, Instant.parse("2026-12-20T00:00:00Z"), maunaKea)

        val atTransit = Sky.hourAngle(polaris, transit, maunaKea)
        assertTrue(atTransit < 0.01 || atTransit > 23.99, "hour angle at transit was $atTransit")
        // Six solar hours is 6.0164 sidereal hours.
        assertEquals(6.0164, Sky.hourAngle(polaris, transit + 6.hours, maunaKea), 0.002)
    }

    @Test
    fun solarMidnightIsTheSunsLowestPointEvenUnderTheMidnightSun() {
        val tromso = GeoLocation(69.65, 18.96, 0.0)
        val sun = SkyTarget.SolarSystem(SolarSystemBody.SUN)
        val near = Instant.parse("2025-06-21T20:00:00Z")

        val midnight = Sky.solarMidnight(tromso, near)

        assertTrue(midnight > near - 12.hours && midnight <= near + 12.hours, "within 12 h of $near: $midnight")
        val low = Sky.position(sun, midnight, tromso).altitudeDegrees
        assertTrue(low > 0.0, "the Sun stays up: $low")
        assertTrue(Sky.position(sun, midnight - 30.minutes, tromso).altitudeDegrees > low)
        assertTrue(Sky.position(sun, midnight + 30.minutes, tromso).altitudeDegrees > low)
        // Tromsø is 19° east of Greenwich; solar midnight is near 22:45 UT, less the equation of time.
        assertTrue(abs((midnight - Instant.parse("2025-06-21T22:45:00Z")).inWholeMinutes) < 15, "$midnight")
    }

    @Test
    fun polarisHasPrecessedWellAwayFromItsJ2000RightAscension() {
        val polaris = SkyTarget.Fixed(2.530301028, 89.264109444)

        val ofDate = Sky.apparentEquatorial(polaris, Instant.parse("2026-12-20T00:00:00Z"), maunaKea)

        // Near the pole precession moves right ascension fast: about 0.4 h in 27 years.
        assertTrue(ofDate.rightAscensionHours - 2.5303 > 0.3, "RA of date ${ofDate.rightAscensionHours}")
        assertEquals(89.37, ofDate.declinationDegrees, 0.02)
    }
}
