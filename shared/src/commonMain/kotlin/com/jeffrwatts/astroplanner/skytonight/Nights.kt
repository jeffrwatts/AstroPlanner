package com.jeffrwatts.astroplanner.skytonight

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Night
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.astro.SolarSystemBody
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Which night a time belongs to, and the Moon for that night. Shared by the observing screens. */
internal object Nights {

    /**
     * The night in progress at [at] (dusk to dawn inclusive), otherwise the next one. Starts from
     * the first night beginning in the last day and steps forward, so a time exactly at dusk
     * belongs to the night it starts.
     */
    fun around(location: GeoLocation, at: Instant): Night? {
        var night = Sky.nextNight(location, at - 24.hours) ?: return Sky.nextNight(location, at)
        repeat(2) {
            if (at <= night.darkEnd) return night
            night = Sky.nextNight(location, night.darkEnd) ?: return null
        }
        return night
    }

    fun moonFor(night: Night?, location: GeoLocation, at: Instant): MoonSummary {
        val moon = SkyTarget.SolarSystem(SolarSystemBody.MOON)
        // With no astronomical darkness (high-latitude summer), the next 12 hours stand in.
        val start = night?.darkStart ?: at
        val end = night?.darkEnd ?: (at + 12.hours)
        return MoonSummary(
            phase = Sky.moonPhase(start),
            riseDuringNight = Sky.nextRise(moon, start, location)?.takeIf { it <= end },
            setDuringNight = Sky.nextSet(moon, start, location)?.takeIf { it <= end },
            upAtDusk = Sky.position(moon, start, location).altitudeDegrees > 0,
        )
    }

    /**
     * The transit that belongs to [night]: the one nearest the middle of the dark period, so
     * every screen shows the same transit for the night it is about, even in the daytime. With
     * no dark period (high-latitude summer), the transit nearest [at].
     */
    fun transitFor(target: SkyTarget, night: Night?, location: GeoLocation, at: Instant): Instant {
        val middle = night?.let { it.darkStart + (it.darkEnd - it.darkStart) / 2 } ?: at
        return Sky.nextTransit(target, middle - 12.hours, location)
    }
}

/** The Moon and planets the app lists, with their ids and display names. The Sun is left out. */
internal object SolarSystemObjects {
    val all = listOf(
        SolarSystemBody.MOON to "Moon",
        SolarSystemBody.MERCURY to "Mercury",
        SolarSystemBody.VENUS to "Venus",
        SolarSystemBody.MARS to "Mars",
        SolarSystemBody.JUPITER to "Jupiter",
        SolarSystemBody.SATURN to "Saturn",
        SolarSystemBody.URANUS to "Uranus",
        SolarSystemBody.NEPTUNE to "Neptune",
    )

    fun idOf(body: SolarSystemBody): String = body.name.lowercase()

    fun byId(id: String): Pair<SolarSystemBody, String>? = all.firstOrNull { idOf(it.first) == id }
}
