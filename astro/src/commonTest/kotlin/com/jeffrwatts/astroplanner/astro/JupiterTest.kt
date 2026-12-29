package com.jeffrwatts.astroplanner.astro

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * [Jupiter] against the owner's Stellarium screenshots (issue #57), taken at Mauna Kea. HST is
 * UTC-10.
 */
class JupiterTest {

    /** Tue Dec 22 2026, 03:57:40 HST: Io and Europa on the disk, two shadows on it. */
    private val nightWithShadows = Instant.parse("2026-12-22T13:57:40Z")

    /** Wed Dec 23 2026, 05:33:29 HST: the Great Red Spot near the middle, no moon on the disk. */
    private val redSpotNearMiddle = Instant.parse("2026-12-23T15:33:29Z")

    @Test
    fun ioAndEuropaAreOnTheDiskWithTwoShadows() {
        val view = Jupiter.view(nightWithShadows)
        assertTrue(view.moon(JupiterMoon.IO).isTransiting, "Io on the disk")
        assertTrue(view.moon(JupiterMoon.EUROPA).isTransiting, "Europa on the disk")
        assertEquals(2, view.moons.count { it.shadow != null }, "two shadows on the disk")
        assertTrue(view.moons.none { it.isOcculted || it.isEclipsed })
    }

    @Test
    fun noMoonIsOnTheDiskWhenTheRedSpotIsNearTheMiddle() {
        val view = Jupiter.view(redSpotNearMiddle)
        assertTrue(view.moons.none { it.isTransiting || it.shadow != null })
    }

    @Test
    fun centralMeridianIsNearTheRedSpotWhenItIsNearTheMiddle() {
        // The app's first Red Spot fit (91.0 on 2026-06-01, 1.75 per month) put the spot at about 102.8.
        val longitude = Jupiter.centralMeridianSystemII(redSpotNearMiddle)
        assertTrue(angleBetween(longitude, 102.8) < 10.0, "central meridian $longitude")
    }

    @Test
    fun moonsStayWithinTheirOrbits() {
        val view = Jupiter.view(nightWithShadows)
        // Orbital radii in Jupiter radii: Io 5.9, Europa 9.4, Ganymede 15.0, Callisto 26.4.
        val limits = listOf(6.0, 9.5, 15.1, 26.5)
        view.moons.zip(limits).forEach { (state, limit) ->
            val separation = kotlin.math.hypot(state.eastRadii, state.northRadii)
            assertTrue(separation <= limit, "${state.moon} at $separation")
        }
    }

    @Test
    fun northPoleIsRoughlyTowardsNorth() {
        val view = Jupiter.view(nightWithShadows)
        assertTrue(abs(view.northPoleAngleDegrees) < 30.0, "pole angle ${view.northPoleAngleDegrees}")
        assertTrue(abs(view.earthLatitudeDegrees) < 4.0, "Earth latitude ${view.earthLatitudeDegrees}")
    }

    @Test
    fun redSpotTransitsOccurOnceADayAndOneHalf() {
        // System II turns once in about 9 h 55 m, so a 24 h window holds two or three crossings.
        val start = Instant.parse("2026-12-22T04:00:00Z")
        val events = Jupiter.events(start, start + 24.hours) { 102.8 }
        val transits = events.filter { it.kind == JupiterEventKind.RED_SPOT_TRANSIT }
        assertTrue(transits.size in 2..3, "${transits.size} transits")
        transits.forEach { event ->
            val offset = angleBetween(Jupiter.centralMeridianSystemII(event.time), 102.8)
            assertTrue(offset < 0.1, "spot ${offset}° from the meridian at ${event.time}")
        }
    }

    @Test
    fun eachEventBracketsTheGeometryItDescribes() {
        val start = Instant.parse("2026-12-22T04:00:00Z")
        val end = start + 24.hours
        val events = Jupiter.events(start, end) { 102.8 }
        val geometric = events.filter { it.moon != null }
        assertTrue(geometric.isNotEmpty())
        assertEquals(events.sortedBy { it.time }, events)

        val before = 30.seconds
        for (event in geometric) {
            val moon = event.moon!!
            val inside: (JupiterMoonState) -> Boolean = when (event.kind) {
                JupiterEventKind.MOON_TRANSIT_START, JupiterEventKind.MOON_TRANSIT_END -> { s -> s.isTransiting }
                JupiterEventKind.SHADOW_TRANSIT_START, JupiterEventKind.SHADOW_TRANSIT_END -> { s -> s.shadow != null }
                JupiterEventKind.OCCULTATION_START, JupiterEventKind.OCCULTATION_END -> { s -> s.isOccultated() }
                JupiterEventKind.ECLIPSE_START, JupiterEventKind.ECLIPSE_END -> { s -> s.isEclipsed }
                JupiterEventKind.RED_SPOT_TRANSIT -> error("has a moon")
            }
            val isStart = event.kind.name.endsWith("START")
            val ahead = inside(Jupiter.view(event.time + before).moon(moon))
            val behind = inside(Jupiter.view(event.time - before).moon(moon))
            assertEquals(isStart, ahead, "${event.kind} ${event.moon}: state after")
            assertEquals(!isStart, behind, "${event.kind} ${event.moon}: state before")
        }

        // Starts and ends alternate for each moon and kind.
        for (moon in JupiterMoon.entries) {
            val kinds = geometric.filter { it.moon == moon }
            listOf(
                JupiterEventKind.MOON_TRANSIT_START to JupiterEventKind.MOON_TRANSIT_END,
                JupiterEventKind.SHADOW_TRANSIT_START to JupiterEventKind.SHADOW_TRANSIT_END,
                JupiterEventKind.OCCULTATION_START to JupiterEventKind.OCCULTATION_END,
                JupiterEventKind.ECLIPSE_START to JupiterEventKind.ECLIPSE_END,
            ).forEach { (startKind, endKind) ->
                val sequence = kinds.filter { it.kind == startKind || it.kind == endKind }
                sequence.zipWithNext().forEach { (a, b) -> assertTrue(a.kind != b.kind, "$moon $startKind alternates") }
            }
        }
    }

    @Test
    fun anIntervalUnderWayAtTheStartHasNoStartEvent() {
        val events = Jupiter.events(nightWithShadows, nightWithShadows + 10.minutes) { 102.8 }
        assertTrue(events.none { it.kind == JupiterEventKind.MOON_TRANSIT_START && it.moon == JupiterMoon.IO })
        assertNotNull(Jupiter.view(nightWithShadows))
    }

    private fun JupiterMoonState.isOccultated() = isOcculted

    private fun angleBetween(a: Double, b: Double): Double {
        val d = ((a - b) % 360.0 + 540.0) % 360.0 - 180.0
        return abs(d)
    }
}
