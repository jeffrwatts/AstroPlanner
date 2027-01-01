package com.jeffrwatts.astroplanner.astro

import io.github.cosinekitty.astronomy.Aberration
import io.github.cosinekitty.astronomy.Body
import io.github.cosinekitty.astronomy.Direction
import io.github.cosinekitty.astronomy.EquatorEpoch
import io.github.cosinekitty.astronomy.Observer
import io.github.cosinekitty.astronomy.Refraction
import io.github.cosinekitty.astronomy.Spherical
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.atmosphere
import io.github.cosinekitty.astronomy.equator
import io.github.cosinekitty.astronomy.horizon
import io.github.cosinekitty.astronomy.illumination
import io.github.cosinekitty.astronomy.moonPhase
import io.github.cosinekitty.astronomy.rotationEqjEqd
import io.github.cosinekitty.astronomy.searchAltitude
import io.github.cosinekitty.astronomy.searchHourAngle
import io.github.cosinekitty.astronomy.searchRiseSet
import io.github.cosinekitty.astronomy.siderealTime
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * Observing calculations for a place and time. Stateless and safe to call from any thread.
 *
 * Everything works in absolute time ([Instant]); converting to a site's local time and choosing
 * which night is "tonight" is up to the caller. Built on the vendored Astronomy Engine (ADR 0012).
 */
object Sky {

    /** Where [target] appears from [location] at [at]. */
    fun position(target: SkyTarget, at: Instant, location: GeoLocation): SkyPosition {
        val time = at.toTime()
        val observer = location.toObserver()
        val (raHours, decDegrees) = apparentEquatorial(target, time, observer)
        val hor = horizon(time, observer, raHours, decDegrees, Refraction.Normal)
        val hourAngle = normalizeHours(siderealTime(time) + location.longitudeDegrees / 15.0 - raHours)
        return SkyPosition(hor.altitude, hor.azimuth, isRising = hourAngle > 12.0)
    }

    /**
     * Apparent right ascension and declination of date from [location] at [at]: aberration
     * and light time included, and topocentric, which matters for the Moon (up to about 1°).
     */
    fun apparentEquatorial(target: SkyTarget, at: Instant, location: GeoLocation): EquatorialPosition {
        val (raHours, decDegrees) = apparentEquatorial(target, at.toTime(), location.toObserver())
        return EquatorialPosition(raHours, decDegrees)
    }

    /**
     * Local hour angle of [target] from [location] at [at], in hours, 0 to 24: how long since it
     * last crossed the meridian at its highest point, in sidereal time. Uses the apparent position
     * of date, which matters near the pole: precession has moved Polaris's right ascension by
     * about half an hour since J2000.
     */
    fun hourAngle(target: SkyTarget, at: Instant, location: GeoLocation): Double {
        val time = at.toTime()
        val raHours = apparentEquatorial(target, time, location.toObserver()).first
        return normalizeHours(siderealTime(time) + location.longitudeDegrees / 15.0 - raHours)
    }

    /** The first time after [after] that [target] crosses the meridian at its highest point. */
    fun nextTransit(target: SkyTarget, after: Instant, location: GeoLocation): Instant {
        val time = after.toTime()
        val observer = location.toObserver()
        return when (target) {
            is SkyTarget.SolarSystem ->
                searchHourAngle(target.body.toBody(), observer, 0.0, time).time.toInstant()
            is SkyTarget.Fixed -> {
                val raHours = apparentEquatorial(target, time, observer).first
                val hourAngle = normalizeHours(siderealTime(time) + location.longitudeDegrees / 15.0 - raHours)
                after + siderealToSolar(normalizeHours(-hourAngle))
            }
        }
    }

    /** The first rise after [after], or null if [target] does not rise within [withinDays]. */
    fun nextRise(target: SkyTarget, after: Instant, location: GeoLocation, withinDays: Double = 1.0): Instant? =
        nextHorizonCrossing(target, after, location, withinDays, Direction.Rise)

    /** The first set after [after], or null if [target] does not set within [withinDays]. */
    fun nextSet(target: SkyTarget, after: Instant, location: GeoLocation, withinDays: Double = 1.0): Instant? =
        nextHorizonCrossing(target, after, location, withinDays, Direction.Set)

    /**
     * The first astronomical night (Sun more than 18° below the horizon) that starts after
     * [after], or null if the Sun does not get that low within a day, as in summer at high
     * latitudes.
     */
    fun nextNight(location: GeoLocation, after: Instant): Night? {
        val observer = location.toObserver()
        val dusk = searchAltitude(Body.Sun, observer, Direction.Set, after.toTime(), 1.0, ASTRONOMICAL_TWILIGHT)
            ?: return null
        val dawn = searchAltitude(Body.Sun, observer, Direction.Rise, dusk, 1.0, ASTRONOMICAL_TWILIGHT)
            ?: return null
        return Night(dusk.toInstant(), dawn.toInstant())
    }

    /**
     * The Sun's lowest point (hour angle 12 h) within 12 hours of [near]. Unlike the midpoint of
     * sunset and sunrise, it exists under the midnight sun, when the Sun never sets.
     */
    fun solarMidnight(location: GeoLocation, near: Instant): Instant =
        searchHourAngle(Body.Sun, location.toObserver(), 12.0, (near - 12.hours).toTime()).time.toInstant()

    fun moonPhase(at: Instant): MoonPhase {
        val time = at.toTime()
        return MoonPhase(
            illuminatedFraction = illumination(Body.Moon, time).phaseFraction,
            isWaxing = moonPhase(time) < 180.0,
        )
    }

    private fun nextHorizonCrossing(
        target: SkyTarget,
        after: Instant,
        location: GeoLocation,
        withinDays: Double,
        direction: Direction,
    ): Instant? = when (target) {
        is SkyTarget.SolarSystem ->
            searchRiseSet(target.body.toBody(), location.toObserver(), direction, after.toTime(), withinDays)
                ?.toInstant()
        is SkyTarget.Fixed -> fixedHorizonCrossing(target, after, location, withinDays, direction)
    }

    /**
     * Rise or set of a fixed target, from its transit and the hour angle at which its apparent
     * altitude is zero. Uses the same horizon as Astronomy Engine's searchRiseSet: standard
     * refraction scaled by the air density at the observer's elevation.
     */
    private fun fixedHorizonCrossing(
        target: SkyTarget.Fixed,
        after: Instant,
        location: GeoLocation,
        withinDays: Double,
        direction: Direction,
    ): Instant? {
        val (_, decDegrees) = apparentEquatorial(target, after.toTime(), location.toObserver())
        val horizonAltitude = -REFRACTION_NEAR_HORIZON * atmosphere(location.elevationMeters).density
        val lat = location.latitudeDegrees.toRadians()
        val dec = decDegrees.toRadians()
        val cosH0 = (sin(horizonAltitude.toRadians()) - sin(lat) * sin(dec)) / (cos(lat) * cos(dec))
        if (cosH0 !in -1.0..1.0) return null // never rises, or never sets
        val semiArc = siderealToSolar(acos(cosH0) * 12.0 / PI)
        val siderealDay = siderealToSolar(24.0)

        val transit = nextTransit(target, after, location)
        val candidates = when (direction) {
            Direction.Rise -> listOf(transit - semiArc, transit + siderealDay - semiArc)
            Direction.Set -> listOf(transit - siderealDay + semiArc, transit + semiArc)
        }
        val limit = after + (withinDays * 24.0).hours
        return candidates.firstOrNull { it > after && it <= limit }
    }

    /** Apparent right ascension (hours) and declination of date, as [horizon] expects. */
    private fun apparentEquatorial(target: SkyTarget, time: Time, observer: Observer): Pair<Double, Double> =
        when (target) {
            is SkyTarget.SolarSystem -> {
                val eq = equator(target.body.toBody(), time, observer, EquatorEpoch.OfDate, Aberration.Corrected)
                eq.ra to eq.dec
            }
            is SkyTarget.Fixed -> {
                // Catalog positions are J2000; precess and nutate them to the equator of date.
                val j2000 = Spherical(target.declinationDegrees, target.rightAscensionHours * 15.0, 1.0)
                val ofDate = rotationEqjEqd(time).rotate(j2000.toVector(time)).toEquatorial()
                ofDate.ra to ofDate.dec
            }
        }

    private const val ASTRONOMICAL_TWILIGHT = -18.0
    private const val REFRACTION_NEAR_HORIZON = 34.0 / 60.0
    private const val SIDEREAL_PER_SOLAR = 1.00273790935

    private fun siderealToSolar(siderealHours: Double): Duration = (siderealHours / SIDEREAL_PER_SOLAR).hours
    private fun normalizeHours(h: Double): Double = ((h % 24.0) + 24.0) % 24.0
    private fun Double.toRadians() = this * PI / 180.0

    private fun Instant.toTime(): Time = Time.fromMillisecondsSince1970(toEpochMilliseconds())
    private fun Time.toInstant(): Instant = Instant.fromEpochMilliseconds(toMillisecondsSince1970())
    private fun GeoLocation.toObserver() = Observer(latitudeDegrees, longitudeDegrees, elevationMeters)

    private fun SolarSystemBody.toBody(): Body = when (this) {
        SolarSystemBody.SUN -> Body.Sun
        SolarSystemBody.MOON -> Body.Moon
        SolarSystemBody.MERCURY -> Body.Mercury
        SolarSystemBody.VENUS -> Body.Venus
        SolarSystemBody.MARS -> Body.Mars
        SolarSystemBody.JUPITER -> Body.Jupiter
        SolarSystemBody.SATURN -> Body.Saturn
        SolarSystemBody.URANUS -> Body.Uranus
        SolarSystemBody.NEPTUNE -> Body.Neptune
    }
}
