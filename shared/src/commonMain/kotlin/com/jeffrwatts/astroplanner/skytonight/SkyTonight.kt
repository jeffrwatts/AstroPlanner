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

data class MoonSummary(
    val phase: MoonPhase,
    val nextRise: Instant?,
    val nextSet: Instant?,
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
        val moon = SkyTarget.SolarSystem(SolarSystemBody.MOON)
        return SkyTonight(
            night = nightAround(location, at),
            moon = MoonSummary(Sky.moonPhase(at), Sky.nextRise(moon, at, location), Sky.nextSet(moon, at, location)),
            objects = (bodies + deepSky).sortedByDescending { it.position.altitudeDegrees },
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

    /** The night in progress at [at] if it is dark, otherwise the next one. */
    private fun nightAround(location: GeoLocation, at: Instant): Night? {
        val recent = Sky.nextNight(location, at - 24.hours)
        if (recent != null && recent.darkStart <= at && at < recent.darkEnd) return recent
        return Sky.nextNight(location, at)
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
