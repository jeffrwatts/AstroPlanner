package com.jeffrwatts.astroplanner.objectdetails

import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Night
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyPosition
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.astro.SolarSystemBody
import com.jeffrwatts.astroplanner.skytonight.MoonSummary
import com.jeffrwatts.astroplanner.skytonight.Nights
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** One object over one night: what the details screen shows and charts. */
data class ObjectNight(
    /** The dark period charted; null if there is none (the chart then covers 12 hours). */
    val night: Night?,
    val chartStart: Instant,
    val chartEnd: Instant,
    val moon: MoonSummary,
    /** Where the object is at the time shown. */
    val position: SkyPosition,
    /** Apparent RA/Dec of date at the time shown (used for the Moon and planets). */
    val apparentEquatorial: EquatorialPosition,
    /** The transit nearest the middle of the night, and the altitude there. */
    val transit: Instant,
    val transitAltitudeDegrees: Double,
    /** The rise before that transit and the set after it; null if circumpolar or never up. */
    val rise: Instant?,
    val set: Instant?,
    /** Altitude of the object and the Moon across the chart, every [SAMPLE_INTERVAL]. */
    val samples: List<AltitudeSample>,
    /** The user's minimum imaging altitude (see `ObservingPreferencesRepository`). */
    val minimumAltitudeDegrees: Double = 30.0,
    /** When the object crosses [minimumAltitudeDegrees] within the chart, in time order. */
    val minimumAltitudeCrossings: List<AltitudeCrossing> = emptyList(),
) {
    /** The transit, if it falls within the chart. */
    val transitInChart: Instant? get() = transit.takeIf { it in chartStart..chartEnd }

    companion object {
        val SAMPLE_INTERVAL: Duration = 10.minutes
    }
}

data class AltitudeSample(val time: Instant, val objectAltitudeDegrees: Double, val moonAltitudeDegrees: Double)

/** The object passing an altitude: climbing above it if [isRising], else sinking below it. */
data class AltitudeCrossing(val time: Instant, val isRising: Boolean)

/** Computes [ObjectNight] for one target, place and time (domain layer). Pure and synchronous. */
class ComputeObjectNightUseCase {

    operator fun invoke(
        target: SkyTarget,
        location: GeoLocation,
        at: Instant,
        minimumAltitudeDegrees: Double = 30.0,
    ): ObjectNight {
        val night = Nights.around(location, at)
        val start = night?.darkStart ?: (at - 6.hours)
        val end = night?.darkEnd ?: (at + 6.hours)
        val moon = SkyTarget.SolarSystem(SolarSystemBody.MOON)

        val samples = buildList {
            var t = start
            while (t < end) {
                add(sample(target, moon, location, t))
                t += ObjectNight.SAMPLE_INTERVAL
            }
            add(sample(target, moon, location, end))
        }
        val middle = start + (end - start) / 2
        val transit = Sky.nextTransit(target, middle - 12.hours, location)
        return ObjectNight(
            night = night,
            chartStart = start,
            chartEnd = end,
            moon = Nights.moonFor(night, location, at),
            position = Sky.position(target, at, location),
            apparentEquatorial = Sky.apparentEquatorial(target, at, location),
            transit = transit,
            transitAltitudeDegrees = Sky.position(target, transit, location).altitudeDegrees,
            rise = Sky.nextRise(target, transit - 12.hours, location)?.takeIf { it < transit },
            set = Sky.nextSet(target, transit, location),
            samples = samples,
            minimumAltitudeDegrees = minimumAltitudeDegrees,
            minimumAltitudeCrossings = crossings(target, location, samples, minimumAltitudeDegrees),
        )
    }

    /**
     * Where consecutive samples straddle [altitude], the crossing between them, found by
     * bisection to within a few seconds (8 halvings of the 10-minute interval).
     */
    private fun crossings(target: SkyTarget, location: GeoLocation, samples: List<AltitudeSample>, altitude: Double): List<AltitudeCrossing> =
        samples.zipWithNext().mapNotNull { (a, b) ->
            val rising = a.objectAltitudeDegrees < altitude && b.objectAltitudeDegrees >= altitude
            val setting = a.objectAltitudeDegrees >= altitude && b.objectAltitudeDegrees < altitude
            if (!rising && !setting) return@mapNotNull null
            var low = a.time
            var high = b.time
            repeat(8) {
                val mid = low + (high - low) / 2
                val above = Sky.position(target, mid, location).altitudeDegrees >= altitude
                if (above == rising) high = mid else low = mid
            }
            AltitudeCrossing(low + (high - low) / 2, isRising = rising)
        }

    private fun sample(target: SkyTarget, moon: SkyTarget, location: GeoLocation, t: Instant) = AltitudeSample(
        time = t,
        objectAltitudeDegrees = Sky.position(target, t, location).altitudeDegrees,
        moonAltitudeDegrees = Sky.position(moon, t, location).altitudeDegrees,
    )
}
