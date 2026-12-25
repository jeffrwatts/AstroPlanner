package com.jeffrwatts.astroplanner.astro

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class VariableStarsTest {
    // A star on the ecliptic at longitude 90° (RA 6h, Dec +23.44°) and one at the north ecliptic pole.
    private val solsticeRa = 6.0
    private val solsticeDec = 23.4393
    private val poleRa = 18.0
    private val poleDec = 66.5607

    @Test
    fun inDecemberEarthIsNearerAStarOppositeTheSun() {
        // Earth sits between the Sun and the star, 0.983 AU from the Sun: light arrives 491 s early.
        val correction = VariableStars.heliocentricCorrection(solsticeRa, solsticeDec, Instant.parse("2026-12-21T12:00:00Z"))
        assertEquals(490.7, correction.inWholeMilliseconds / 1000.0, 3.0)
    }

    @Test
    fun inJuneTheSameStarsLightArrivesLate() {
        // The Sun is between, Earth 1.016 AU away: light arrives 507 s after it passes the Sun.
        val correction = VariableStars.heliocentricCorrection(solsticeRa, solsticeDec, Instant.parse("2026-06-21T12:00:00Z"))
        assertEquals(-507.4, correction.inWholeMilliseconds / 1000.0, 3.0)
    }

    @Test
    fun aStarAtTheEclipticPoleNeedsNoCorrection() {
        val correction = VariableStars.heliocentricCorrection(poleRa, poleDec, Instant.parse("2026-03-20T00:00:00Z"))
        assertTrue(abs(correction.inWholeMilliseconds) < 2_000, "was $correction")
    }

    @Test
    fun eventsFallEveryPeriodFromTheEpoch() {
        val ephemeris = Ephemeris(epochHjd = 2461000.25, periodDays = 0.1, periodUncertaintyDays = 1e-7)
        val epoch = Instant.parse("2025-11-20T18:00:00Z") // JD 2461000.25
        assertEquals(2461000.25, VariableStars.julianDate(epoch), 1e-9)
        // At the pole the heliocentric shift is under two seconds, so events are where the arithmetic puts them.
        val events = VariableStars.eventsBetween(ephemeris, poleRa, poleDec, epoch + 0.95.days, epoch + 1.25.days)
        assertEquals(listOf(10L, 11L, 12L), events.map { it.cycle })
        events.forEach { e -> assertTrue(abs((e.time - (epoch + (0.1 * e.cycle).days)).inWholeMilliseconds) < 2_000) }
        assertEquals((10 * 1e-7).days, events.first().uncertainty)
    }

    @Test
    fun eventsAreSeenEarlyWhenEarthIsNearerTheStar() {
        val epoch = Instant.parse("2026-12-21T12:00:00Z")
        val ephemeris = Ephemeris(epochHjd = VariableStars.julianDate(epoch), periodDays = 0.5)
        val event = VariableStars.eventsBetween(ephemeris, solsticeRa, solsticeDec, epoch - 1.days, epoch + 1.minutes).last()
        assertEquals(0L, event.cycle)
        assertEquals(-490.7, (event.time - epoch).inWholeMilliseconds / 1000.0, 3.0)
    }

    @Test
    fun boundsAreInclusiveAndEmptyWindowsGiveNothing() {
        val epoch = Instant.parse("2026-03-20T00:00:00Z")
        val ephemeris = Ephemeris(VariableStars.julianDate(epoch), 1.0)
        val exact = VariableStars.eventsBetween(ephemeris, poleRa, poleDec, epoch, epoch + 1.days + 5.seconds)
        assertTrue(exact.size in 1..2)
        assertEquals(emptyList(), VariableStars.eventsBetween(ephemeris, poleRa, poleDec, epoch + 2.days, epoch + 1.days))
    }

    @Test
    fun mpUmaHasSixOrSevenMaximaInANight() {
        // VSX: MP UMa, DSCT, P = 0.0712805 d, max at HJD 2456824.769.
        val mp = Ephemeris(2456824.769, 0.0712805, 5e-8)
        val dusk = Instant.parse("2027-01-10T05:00:00Z")
        val events = VariableStars.eventsBetween(mp, 11.3438, 39.3502, dusk, dusk + 660.minutes)
        assertTrue(events.size in 6..7, "${events.size}")
        events.zipWithNext().forEach { (a, b) -> assertEquals(0.0712805 * 1440, (b.time - a.time).inWholeSeconds / 60.0, 0.1) }
        assertTrue(events.all { it.uncertainty in 4.minutes..6.minutes })
    }
}
