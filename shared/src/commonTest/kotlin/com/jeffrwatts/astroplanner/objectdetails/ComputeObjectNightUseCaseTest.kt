package com.jeffrwatts.astroplanner.objectdetails

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.astro.SolarSystemBody
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class ComputeObjectNightUseCaseTest {

    private val compute = ComputeObjectNightUseCase()
    private val maunaKea = GeoLocation(19.8207, -155.4681, 4205.0)
    private val orion = SkyTarget.Fixed(5.5881, -5.3911)
    private val at = Instant.parse("2025-01-02T08:00:00Z")

    // Horizons: the Mauna Kea night of Jan 1-2, 2025 runs 05:13:02 to 15:38:52 UT.
    private val darkStart = Instant.parse("2025-01-02T05:13:02Z")
    private val darkEnd = Instant.parse("2025-01-02T15:38:52Z")

    @Test
    fun chartCoversTheNightInTenMinuteSteps() {
        val night = compute(orion, maunaKea, at)

        assertTrue((night.chartStart - darkStart).absoluteValue <= 2.seconds)
        assertTrue((night.chartEnd - darkEnd).absoluteValue <= 2.seconds)
        assertEquals(night.chartStart, night.samples.first().time)
        assertEquals(night.chartEnd, night.samples.last().time)
        assertEquals(64, night.samples.size, "10 h 26 min in 10-minute steps, plus the end")
    }

    @Test
    fun samplesAreTheObjectAndMoonAltitudes() {
        val night = compute(orion, maunaKea, at)
        val sample = night.samples[12]
        val moon = SkyTarget.SolarSystem(SolarSystemBody.MOON)

        assertEquals(Sky.position(orion, sample.time, maunaKea).altitudeDegrees, sample.objectAltitudeDegrees)
        assertEquals(Sky.position(moon, sample.time, maunaKea).altitudeDegrees, sample.moonAltitudeDegrees)
    }

    @Test
    fun transitIsInTheNightWithRiseBeforeAndSetAfter() {
        val night = compute(orion, maunaKea, at)

        assertTrue(night.transit in night.chartStart..night.chartEnd, "M42 transits around midnight in January")
        assertTrue(night.samples.maxOf { it.objectAltitudeDegrees } <= night.transitAltitudeDegrees + 0.01)
        assertTrue(night.rise!! < night.transit && night.transit < night.set!!)
        // Transit altitude for Dec −5.4° at latitude 19.8°: 90 − 25.2 = 64.8°.
        assertTrue(abs(night.transitAltitudeDegrees - 64.8) < 0.2, "${night.transitAltitudeDegrees}")
    }

    @Test
    fun circumpolarHasNoRiseOrSet() {
        val night = compute(SkyTarget.Fixed(2.5, 89.3), maunaKea, at)
        assertNull(night.rise)
        assertNull(night.set)
    }

    @Test
    fun minimumAltitudeCrossingsAreFoundToTheSecond() {
        val night = compute(orion, maunaKea, at, minimumAltitudeDegrees = 30.0)

        // Orion climbs through 30° in the evening and sinks through it before dawn.
        val (up, down) = night.minimumAltitudeCrossings
        assertTrue(up.isRising)
        assertTrue(!down.isRising)
        assertTrue(up.time < night.transit && night.transit < down.time)
        assertEquals(30.0, Sky.position(orion, up.time, maunaKea).altitudeDegrees, 0.02)
        assertEquals(30.0, Sky.position(orion, down.time, maunaKea).altitudeDegrees, 0.02)
        assertEquals(night.transit, night.transitInChart)
    }

    @Test
    fun noCrossingsForAnObjectThatNeverReachesTheMinimum() {
        // Orion transits at about 65° from Mauna Kea.
        assertTrue(compute(orion, maunaKea, at, minimumAltitudeDegrees = 70.0).minimumAltitudeCrossings.isEmpty())
    }

    @Test
    fun aLongNightKeepsDuskToDawnAndIsAllDark() {
        val night = compute(orion, maunaKea, at)

        assertEquals(DarkSpan(night.chartStart, night.chartEnd), night.darkSpan)
    }

    @Test
    fun aShortNightIsWidenedEvenlyToEightHours() {
        val paris = GeoLocation(48.0, 0.0, 0.0)
        val night = compute(orion, paris, Instant.parse("2025-06-01T00:00:00Z"))

        val dark = night.night!!
        assertTrue(dark.darkEnd - dark.darkStart < ObjectNight.MIN_CHART_SPAN, "the night is short")
        assertEquals(ObjectNight.MIN_CHART_SPAN, night.chartEnd - night.chartStart)
        assertEquals(night.chartStart - dark.darkStart, dark.darkEnd - night.chartEnd, "equal margins around the night")
        assertEquals(DarkSpan(dark.darkStart, dark.darkEnd), night.darkSpan)
        assertSamplesSpanTheChart(night)
    }

    @Test
    fun withoutAnAstronomicalNightTheChartIsCenteredOnSolarMidnight() {
        val tromso = GeoLocation(69.65, 18.96, 0.0)
        val at = Instant.parse("2025-06-21T20:00:00Z")
        val night = compute(orion, tromso, at)

        assertNull(night.night)
        assertNull(night.darkSpan)
        assertEquals(ObjectNight.MIN_CHART_SPAN, night.chartEnd - night.chartStart)
        val middle = night.chartStart + (night.chartEnd - night.chartStart) / 2
        assertEquals(Sky.nextSolarMidnight(tromso, at - ObjectNight.MIN_CHART_SPAN / 2), middle)
        assertSamplesSpanTheChart(night)
    }

    private fun assertSamplesSpanTheChart(night: ObjectNight) {
        assertEquals(night.chartStart, night.samples.first().time)
        assertEquals(night.chartEnd, night.samples.last().time)
        assertEquals(49, night.samples.size, "8 hours in 10-minute steps, plus the end")
    }


    /** During the day, the coming night is charted, not the one before, as elsewhere in the app. */
    @Test
    fun withoutAnAstronomicalNightTheDayShowsTheComingNightAndTheSmallHoursTheCurrentOne() {
        val tromso = GeoLocation(69.65, 18.96, 0.0)
        // Solar midnight in Tromsø is near 22:45 UT in late June.
        val comingMidnight = Sky.nextSolarMidnight(tromso, Instant.parse("2025-06-21T12:00:00Z"))

        val midday = compute(orion, tromso, Instant.parse("2025-06-21T10:00:00Z"))
        assertTrue(comingMidnight in midday.chartStart..midday.chartEnd, "at 10:00 UT the chart is the coming night")

        val smallHours = compute(orion, tromso, Instant.parse("2025-06-22T01:00:00Z"))
        assertTrue(comingMidnight in smallHours.chartStart..smallHours.chartEnd, "at 01:00 UT it is still the night in progress")
    }
}
