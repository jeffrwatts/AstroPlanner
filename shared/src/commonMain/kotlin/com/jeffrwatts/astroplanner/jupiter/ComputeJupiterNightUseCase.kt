package com.jeffrwatts.astroplanner.jupiter

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Jupiter
import com.jeffrwatts.astroplanner.astro.JupiterEvent
import com.jeffrwatts.astroplanner.astro.Night
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.astro.SolarSystemBody
import com.jeffrwatts.astroplanner.jupiter.model.RedSpot
import com.jeffrwatts.astroplanner.skytonight.Nights
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** An event of the night, and whether Jupiter is too low to observe it. */
data class JupiterNightEvent(val event: JupiterEvent, val isBelowMinimumAltitude: Boolean)

/**
 * The events of one night at one place (domain layer: combines the Red Spot's position with the
 * `:astro` Jupiter calculations). Pure and synchronous: the caller chooses the thread. A night
 * takes a few tens of milliseconds.
 */
class ComputeJupiterNightUseCase {

    /** The night in progress at [at], otherwise the next; null if the Sun never gets 18° down. */
    fun nightAround(location: GeoLocation, at: Instant): Night? = Nights.around(location, at)

    /**
     * Events from [from] to [to], in time order. With no dark period (high-latitude summer), the
     * caller passes the next 12 hours.
     */
    fun events(
        from: Instant,
        to: Instant,
        location: GeoLocation,
        redSpot: RedSpot,
        minimumAltitudeDegrees: Double,
    ): List<JupiterNightEvent> =
        Jupiter.events(from, to, redSpot::longitudeAt).map { event ->
            val altitude = Sky.position(SkyTarget.SolarSystem(SolarSystemBody.JUPITER), event.time, location).altitudeDegrees
            JupiterNightEvent(event, isBelowMinimumAltitude = altitude < minimumAltitudeDegrees)
        }

    /** The window to list events for: the night, or the next 12 hours when there is none. */
    fun window(night: Night?, at: Instant): Pair<Instant, Instant> =
        if (night != null) night.darkStart to night.darkEnd else at to at + 12.hours
}
