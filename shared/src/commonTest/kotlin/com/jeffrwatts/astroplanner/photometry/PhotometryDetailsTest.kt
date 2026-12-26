package com.jeffrwatts.astroplanner.photometry

import com.jeffrwatts.astroplanner.astro.Ephemeris
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.photometry.model.BandMagnitude
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class PhotometryDetailsTest {
    private val mpUma = PhotometryTarget(
        "mpuma", "MP UMa", PhotometryKind.VARIABLE, 11.3437978, 39.35017, 30,
        variableType = "DSCT", magnitudeBright = 10.62, magnitudeFaint = 10.71, magnitudeBand = "V",
        ephemeris = Ephemeris(2456824.769, 0.0712805, 5e-8), eventKind = EventKind.MAXIMUM, chartId = "X43505SJB",
    )
    private val maunaKea = GeoLocation(19.8207, -155.4681, 4205.0)
    // A night in January 2027 at Mauna Kea, 19:00 to 05:30 HST.
    private val start = Instant.parse("2027-01-11T05:00:00Z")
    private val end = Instant.parse("2027-01-11T15:30:00Z")

    @Test
    fun aVariableListsItsMaximaInTheNightWithAltitudeAndUncertainty() {
        val details = mpUma.details(emptyList(), start, end, maunaKea)

        // A 1.71-hour period gives six maxima in ten and a half hours.
        assertEquals(6, details.events.size)
        assertTrue(details.events.all { it.time in start..end })
        assertTrue(details.events.zipWithNext().all { (a, b) -> b.time - a.time in (1.71.hours - 60.seconds)..(1.71.hours + 60.seconds) })
        assertTrue(details.events.last().altitudeDegrees > 50, "MP UMa is high before dawn")
        assertEquals("±5 min", details.events.first().uncertaintyText)
        assertEquals("±5 min", details.uncertaintyText)
        assertEquals(EventKind.MAXIMUM, details.eventKind)
        assertEquals("1 h 42.6 min (0.0712805 d)", details.periodText)
        assertEquals("10.62–10.71 V", details.rangeText)
        assertEquals("X43505SJB", details.chartId)
    }

    @Test
    fun withoutALocationThereAreNoEvents() {
        val details = mpUma.details(emptyList(), start, end, null)
        assertEquals(emptyList(), details.events)
        assertEquals(null, details.uncertaintyText)
    }

    @Test
    fun aStandardFieldCountsItsStarsAndBandsInPhotometricOrder() {
        val sa98 = PhotometryTarget("sa98", "SA 98", PhotometryKind.STANDARD_FIELD, 6.8666667, -0.33, 30, chartId = "X43505SJE")
        fun star(auid: String, vararg bands: String) = ComparisonStar(auid, 6.87, -0.3, "120", bands.map { BandMagnitude(it, 12.0) })

        val details = sa98.details(listOf(star("a", "V", "B", "Ic"), star("b", "Rc", "U", "V")), start, end, maunaKea)

        assertEquals(2, details.starCount)
        assertEquals(listOf("U", "B", "V", "Rc", "Ic"), details.bands)
        assertNull(details.periodText)
        assertEquals(emptyList(), details.events)
    }

    @Test
    fun periodsReadInTheirNaturalUnit() {
        assertEquals("48.0 min (0.0333333 d)", formatPeriod(0.0333333))
        assertEquals("3 h 23.5 min (0.1413004 d)", formatPeriod(0.1413004))
        assertEquals("2.867 d", formatPeriod(2.867))
    }
}
