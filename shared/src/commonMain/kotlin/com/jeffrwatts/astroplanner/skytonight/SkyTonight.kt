package com.jeffrwatts.astroplanner.skytonight

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.MoonPhase
import com.jeffrwatts.astroplanner.astro.Night
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyPosition
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.astro.SolarSystemBody
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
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
    /** Catalog id and constellation, "ngc7331 · Pegasus (Peg)", for deep-sky objects; null for Solar System bodies. */
    val description: String?,
    val kind: SkyObjectKind,
    val position: SkyPosition,
    /** The transit during [SkyTonight]'s night (nearest its middle); see `Nights.transitFor`. */
    val transit: Instant,
    /**
     * The next horizon crossing: a set while the object is up, a rise while it is down. Null if
     * there is none within a day (circumpolar, or never rises).
     */
    val nextHorizonCrossing: Instant?,
    /** The deep-sky object's type, for a default picture; null for the Moon and planets. */
    val deepSkyType: ObjectType? = null,
)

/**
 * Computes [SkyTonight] (domain layer: combines catalog data with the `:astro` calculations).
 * Pure and synchronous: the caller chooses the thread. About a millisecond per deep-sky object
 * and a few per Solar System body.
 */
class ComputeSkyTonightUseCase {

    operator fun invoke(deepSkyObjects: List<DeepSkyObject>, location: GeoLocation, at: Instant): SkyTonight {
        val night = nightAround(location, at)
        val bodies = SolarSystemObjects.all.map { (body, name) ->
            skyObject(
                id = SolarSystemObjects.idOf(body),
                name = name,
                description = null,
                kind = if (body == SolarSystemBody.MOON) SkyObjectKind.MOON else SkyObjectKind.PLANET,
                target = SkyTarget.SolarSystem(body),
                location = location,
                at = at,
                night = night,
            )
        }
        val deepSky = deepSkyObjects.map { dso ->
            skyObject(
                id = dso.id,
                name = dso.name,
                description = listOfNotNull(dso.id, constellationLabel(dso)).joinToString(" · "),
                kind = SkyObjectKind.DEEP_SKY,
                target = SkyTarget.Fixed(dso.rightAscensionHours, dso.declinationDegrees),
                location = location,
                at = at,
                night = night,
            ).copy(deepSkyType = dso.type)
        }
        return SkyTonight(
            night = night,
            moon = Nights.moonFor(night, location, at),
            objects = (bodies + deepSky).sortedByDescending { it.position.altitudeDegrees },
        )
    }

    /** The night in progress at [at] (dusk to dawn inclusive), otherwise the next one. */
    fun nightAround(location: GeoLocation, at: Instant): Night? = Nights.around(location, at)

    private fun skyObject(
        id: String,
        name: String,
        description: String?,
        kind: SkyObjectKind,
        target: SkyTarget,
        location: GeoLocation,
        at: Instant,
        night: Night?,
    ): SkyObject {
        val position = Sky.position(target, at, location)
        val crossing = if (position.altitudeDegrees > 0) Sky.nextSet(target, at, location) else Sky.nextRise(target, at, location)
        val transit = Nights.transitFor(target, night, location, at)
        return SkyObject(id, name, description, kind, position, transit, crossing)
    }

    private fun constellationLabel(dso: DeepSkyObject): String? {
        val name = dso.constellation ?: return null
        return dso.constellationAbbreviation?.let { "$name ($it)" } ?: name
    }
}
