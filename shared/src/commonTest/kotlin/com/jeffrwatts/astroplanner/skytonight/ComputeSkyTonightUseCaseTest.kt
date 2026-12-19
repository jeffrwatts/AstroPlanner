package com.jeffrwatts.astroplanner.skytonight

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.objectdetails.ComputeObjectNightUseCase
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * How Sky Tonight combines the catalog with the `:astro` calculations. The calculations
 * themselves are checked against JPL Horizons in `:astro`; the Mauna Kea night below is the same
 * Horizons reference.
 */
class ComputeSkyTonightUseCaseTest {

    private val compute = ComputeSkyTonightUseCase()
    private val maunaKea = GeoLocation(19.8207, -155.4681, 4205.0)
    private val orion = DeepSkyObject("m42", "Orion Nebula", 5.5881, -5.3911, ObjectType.NEBULA, "Emission Nebula", "Orion", "Ori")
    private val polaris = DeepSkyObject("polaris", "Polaris area", 2.5, 89.3, ObjectType.STAR, "", null)
    private val southern = DeepSkyObject("south", "Far south", 6.0, -80.0, ObjectType.OTHER, "", null)

    // Horizons: astronomical night at Mauna Kea, 2025-01-02 05:13:02 to 15:38:52 UT.
    private val darkStart = Instant.parse("2025-01-02T05:13:02Z")
    private val darkEnd = Instant.parse("2025-01-02T15:38:52Z")

    @Test
    fun nightIsTheOneInProgressWhenDark() {
        val sky = compute(emptyList(), maunaKea, Instant.parse("2025-01-02T14:00:00Z"))
        assertNear(darkStart, sky.night!!.darkStart, 2.seconds)
        assertNear(darkEnd, sky.night.darkEnd, 2.seconds)
    }

    @Test
    fun nightIsTheComingOneDuringTheDay() {
        val sky = compute(emptyList(), maunaKea, Instant.parse("2025-01-01T22:00:00Z"))
        assertNear(darkStart, sky.night!!.darkStart, 2.seconds)
    }

    @Test
    fun moonIsForTheNightSoItDoesNotChangeWithinIt() {
        val early = compute(emptyList(), maunaKea, Instant.parse("2025-01-02T06:00:00Z")).moon
        val late = compute(emptyList(), maunaKea, Instant.parse("2025-01-02T14:00:00Z")).moon
        assertEquals(early, late)
        listOfNotNull(early.riseDuringNight, early.setDuringNight).forEach {
            assertTrue(it in darkStart..darkEnd.plus(2.seconds), "$it is during the night")
        }
    }

    @Test
    fun listHasMoonAndPlanetsButNotTheSunSortedByAltitude() {
        val sky = compute(listOf(orion, polaris), maunaKea, Instant.parse("2025-01-02T08:00:00Z"))

        assertEquals(10, sky.objects.size)
        assertEquals(setOf("moon", "mercury", "venus", "mars", "jupiter", "saturn", "uranus", "neptune", "m42", "polaris"), sky.objects.map { it.id }.toSet())
        assertEquals(sky.objects.sortedByDescending { it.position.altitudeDegrees }, sky.objects)
        assertEquals(SkyObjectKind.MOON, sky.objects.single { it.id == "moon" }.kind)
        assertEquals("m42 · Orion (Ori)", sky.objects.single { it.id == "m42" }.description)
        assertEquals(ObjectType.NEBULA, sky.objects.single { it.id == "m42" }.deepSkyType)
        assertEquals(null, sky.objects.single { it.id == "jupiter" }.deepSkyType)
    }

    @Test
    fun objectAboveHorizonShowsItsSetAndOneBelowItsRise() {
        val at = Instant.parse("2025-01-02T08:00:00Z")
        val sky = compute(listOf(orion), maunaKea, at)
        val target = SkyTarget.Fixed(orion.rightAscensionHours, orion.declinationDegrees)

        val m42 = sky.objects.single { it.id == "m42" }
        assertTrue(m42.position.altitudeDegrees > 0)
        assertEquals(Sky.nextSet(target, at, maunaKea), m42.nextHorizonCrossing)

        val later = Instant.parse("2025-01-02T16:00:00Z")
        val m42Down = compute(listOf(orion), maunaKea, later).objects.single { it.id == "m42" }
        assertTrue(m42Down.position.altitudeDegrees < 0)
        assertEquals(Sky.nextRise(target, later, maunaKea), m42Down.nextHorizonCrossing)
    }

    @Test
    fun inTheDaytimeTheTransitIsTonightsNotThisMorningsAndMatchesDetails() {
        // 10:00 HST on Jan 2: this morning's M42 transit has passed; the night ahead runs Jan 2-3.
        val at = Instant.parse("2025-01-02T20:00:00Z")
        val sky = compute(listOf(orion), maunaKea, at)
        val m42 = sky.objects.single { it.id == "m42" }
        assertTrue(m42.transit > at)
        assertTrue(m42.transit in sky.night!!.darkStart..sky.night.darkEnd)
        val details = ComputeObjectNightUseCase()(SkyTarget.Fixed(orion.rightAscensionHours, orion.declinationDegrees), maunaKea, at)
        assertEquals(details.transit, m42.transit)
    }

    @Test
    fun duringTheNightTheTransitMayAlreadyBePast() {
        val at = Instant.parse("2025-01-02T12:00:00Z")
        val m42 = compute(listOf(orion), maunaKea, at).objects.single { it.id == "m42" }
        assertTrue(abs((m42.transit - at).inWholeMinutes) <= 12 * 60)
        assertTrue(m42.transit < at, "M42 transits near 09:40 UT, before the time shown")
    }

    @Test
    fun circumpolarAndNeverRisingHaveNoCrossing() {
        val sky = compute(listOf(polaris, southern), maunaKea, Instant.parse("2025-01-02T08:00:00Z"))
        assertNull(sky.objects.single { it.id == "polaris" }.nextHorizonCrossing)
        assertNull(sky.objects.single { it.id == "south" }.nextHorizonCrossing)
        assertTrue(sky.objects.single { it.id == "south" }.position.altitudeDegrees < 0)
    }

    private fun assertNear(expected: Instant, actual: Instant, tolerance: Duration) {
        assertTrue((expected - actual).absoluteValue <= tolerance, "expected $expected, got $actual")
    }
}

