package com.jeffrwatts.astroplanner.astro

import io.github.cosinekitty.astronomy.Body
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.helioVector
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * A periodic variable's ephemeris, as VSX publishes it: events (maxima for pulsating stars, minima
 * for eclipsing binaries) at [epochHjd] + n × [periodDays]. [periodUncertaintyDays] is how much the
 * period may be off; the error in a prediction grows with the cycles since the epoch.
 */
data class Ephemeris(val epochHjd: Double, val periodDays: Double, val periodUncertaintyDays: Double = 0.0) {
    init {
        require(periodDays > 0) { "The period must be positive" }
    }
}

/** A predicted maximum or minimum: when it is seen from Earth, [cycle] periods from the epoch, give or take [uncertainty]. */
data class PredictedEvent(val time: Instant, val cycle: Long, val uncertainty: Duration)

object VariableStars {

    /**
     * The events of a star at [raHours], [decDegrees] (J2000) seen from Earth from [start] to [end]
     * inclusive, in time order. VSX's epochs are heliocentric (when the light would reach the Sun),
     * so each is moved by the light time between the Sun and Earth along the star's direction, up to
     * 8.3 minutes either way.
     */
    fun eventsBetween(ephemeris: Ephemeris, raHours: Double, decDegrees: Double, start: Instant, end: Instant): List<PredictedEvent> {
        if (end < start) return emptyList()
        val period = ephemeris.periodDays
        // The correction changes by under a second an hour, so one value finds the cycles to try.
        val startHjd = julianDate(start) + heliocentricCorrection(raHours, decDegrees, start).inDays
        var cycle = ceil((startHjd - ephemeris.epochHjd) / period).toLong() - 1
        return buildList {
            while (true) {
                val hjd = ephemeris.epochHjd + cycle * period
                val approximate = instantOf(hjd)
                val seen = approximate - heliocentricCorrection(raHours, decDegrees, approximate)
                if (seen > end) break
                if (seen >= start) add(PredictedEvent(seen, cycle, (abs(cycle) * ephemeris.periodUncertaintyDays).days))
                cycle++
            }
        }
    }

    /**
     * HJD − JD at [at] for a star at [raHours], [decDegrees] (J2000): positive when Earth is nearer
     * the star than the Sun is, so its light arrives here first.
     */
    fun heliocentricCorrection(raHours: Double, decDegrees: Double, at: Instant): Duration {
        val earth = helioVector(Body.Earth, Time.fromMillisecondsSince1970(at.toEpochMilliseconds()))
        val ra = raHours * 15.0 * DEGREES
        val dec = decDegrees * DEGREES
        // Earth's position from the Sun, in AU, along the unit vector to the star (both J2000 equatorial).
        val towardStarAu = earth.x * cos(dec) * cos(ra) + earth.y * cos(dec) * sin(ra) + earth.z * sin(dec)
        return (towardStarAu / LIGHT_TIME_AU_PER_DAY).days
    }

    /** Julian Date of [at] on the UTC timescale, as VSX's epochs are given. */
    fun julianDate(at: Instant): Double = at.toEpochMilliseconds() / 86_400_000.0 + UNIX_EPOCH_JD

    private fun instantOf(julianDate: Double): Instant =
        Instant.fromEpochMilliseconds(((julianDate - UNIX_EPOCH_JD) * 86_400_000.0).toLong())

    private val Duration.inDays: Double get() = inWholeMilliseconds / 86_400_000.0

    private const val UNIX_EPOCH_JD = 2440587.5
    private const val LIGHT_TIME_AU_PER_DAY = 173.1446327
    private const val DEGREES = kotlin.math.PI / 180.0
}
