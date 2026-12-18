package com.jeffrwatts.astroplanner.skytonight

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.MoonPhase
import com.jeffrwatts.astroplanner.astro.Night
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyPosition
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.astro.SolarSystemBody
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The sky at one place and time: the night around it, the Moon, and every object. */
data class SkyTonight(
    /** The dark period containing [at], or the next one; null if the Sun never gets 18° down. */
    val night: Night?,
    val moon: MoonSummary,
    /** Every object, highest first. */
    val objects: List<SkyObject>,
)

/**
 * The Moon for the night, not the instant, so it stays put while the time is moved within the
 * night: the phase at dusk, and a rise and a set only if they happen during the dark period.
 */
data class MoonSummary(
    val phase: MoonPhase,
    val riseDuringNight: Instant?,
    val setDuringNight: Instant?,
    /** Whether the Moon is up at dusk; with no rise or set, it is up or down all night. */
    val upAtDusk: Boolean,
)

enum class SkyObjectKind { DEEP_SKY, PLANET, MOON }

/** One row of the list. Times are absolute; the UI shows them in the site's time zone. */
data class SkyObject(
    val id: String,
    val name: String,
    /** "Emission Nebula · Orion (Ori)" for deep-sky objects; null for Solar System bodies. */
    val description: String?,
    val kind: SkyObjectKind,
    val position: SkyPosition,
    /** The transit nearest [SkyTonight]'s time, within 12 hours before or after it. */
    val transit: Instant,
    /**
     * The next horizon crossing: a set while the object is up, a rise while it is down. Null if
     * there is none within a day (circumpolar, or never rises).
     */
    val nextHorizonCrossing: Instant?,
)

/**
 * Computes [SkyTonight] (domain layer: combines catalog data with the `:astro` calculations).
 * Pure and synchronous: the caller chooses the thread. About a millisecond per deep-sky object
 * and a few per Solar System body.
 */
class ComputeSkyTonightUseCase {

    operator fun invoke(deepSkyObjects: List<DeepSkyObject>, location: GeoLocation, at: Instant): SkyTonight {
        val bodies = SOLAR_SYSTEM.map { (body, name) ->
            skyObject(
                id = body.name.lowercase(),
                name = name,
                description = null,
                kind = if (body == SolarSystemBody.MOON) SkyObjectKind.MOON else SkyObjectKind.PLANET,
                target = SkyTarget.SolarSystem(body),
                location = location,
                at = at,
            )
        }
        val deepSky = deepSkyObjects.map { dso ->
            skyObject(
                id = dso.id,
                name = dso.name,
                description = listOfNotNull(dso.subType.takeIf { it.isNotBlank() }, constellationLabel(dso)).joinToString(" · "),
                kind = SkyObjectKind.DEEP_SKY,
                target = SkyTarget.Fixed(dso.rightAscensionHours, dso.declinationDegrees),
                location = location,
                at = at,
            )
        }
        val night = nightAround(location, at)
        return SkyTonight(
            night = night,
            moon = moonFor(night, location, at),
            objects = (bodies + deepSky).sortedByDescending { it.position.altitudeDegrees },
        )
    }

    /**
     * The night in progress at [at] (dusk to dawn inclusive), otherwise the next one. Starts from
     * the first night beginning in the last day and steps forward, so a time exactly at dusk
     * belongs to the night it starts.
     */
    fun nightAround(location: GeoLocation, at: Instant): Night? {
        var night = Sky.nextNight(location, at - 24.hours) ?: return Sky.nextNight(location, at)
        repeat(2) {
            if (at <= night.darkEnd) return night
            night = Sky.nextNight(location, night.darkEnd) ?: return null
        }
        return night
    }

    private fun moonFor(night: Night?, location: GeoLocation, at: Instant): MoonSummary {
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

    private fun skyObject(
        id: String,
        name: String,
        description: String?,
        kind: SkyObjectKind,
        target: SkyTarget,
        location: GeoLocation,
        at: Instant,
    ): SkyObject {
        val position = Sky.position(target, at, location)
        val crossing = if (position.altitudeDegrees > 0) Sky.nextSet(target, at, location) else Sky.nextRise(target, at, location)
        val transit = Sky.nextTransit(target, at - 12.hours, location)
        return SkyObject(id, name, description, kind, position, transit, crossing)
    }

    private fun constellationLabel(dso: DeepSkyObject): String? {
        val name = dso.constellation ?: return null
        return dso.constellationAbbreviation?.let { "$name ($it)" } ?: name
    }

    private companion object {
        val SOLAR_SYSTEM = listOf(
            SolarSystemBody.MOON to "Moon",
            SolarSystemBody.MERCURY to "Mercury",
            SolarSystemBody.VENUS to "Venus",
            SolarSystemBody.MARS to "Mars",
            SolarSystemBody.JUPITER to "Jupiter",
            SolarSystemBody.SATURN to "Saturn",
            SolarSystemBody.URANUS to "Uranus",
            SolarSystemBody.NEPTUNE to "Neptune",
        )
    }
}
