package com.jeffrwatts.astroplanner.astro

import kotlin.time.Instant

/** A place on Earth: geodetic latitude and longitude in degrees (north and east positive). */
data class GeoLocation(
    val latitudeDegrees: Double,
    val longitudeDegrees: Double,
    val elevationMeters: Double = 0.0,
)

/** Something to point a telescope at. */
sealed interface SkyTarget {
    /** A target with a fixed catalog position: J2000 right ascension (hours) and declination. */
    data class Fixed(val rightAscensionHours: Double, val declinationDegrees: Double) : SkyTarget

    /** A Solar System body, whose position is computed for the requested time. */
    data class SolarSystem(val body: SolarSystemBody) : SkyTarget
}

enum class SolarSystemBody { SUN, MOON, MERCURY, VENUS, MARS, JUPITER, SATURN, URANUS, NEPTUNE }

/**
 * Right ascension (hours) and declination (degrees). [Sky.apparentEquatorial] returns them on the
 * equator of date as seen from the observer; the field-of-view functions take any frame, J2000 for
 * catalog positions and survey images.
 */
data class EquatorialPosition(val rightAscensionHours: Double, val declinationDegrees: Double)

/**
 * Where a target appears in the local sky.
 *
 * [altitudeDegrees] includes standard atmospheric refraction. [azimuthDegrees] is measured from
 * north through east. [isRising] is true while the target is east of the meridian, that is,
 * climbing towards its highest point.
 */
data class SkyPosition(
    val altitudeDegrees: Double,
    val azimuthDegrees: Double,
    val isRising: Boolean,
)

/** Astronomical darkness: from the end of evening twilight to the start of morning twilight. */
data class Night(
    val darkStart: Instant,
    val darkEnd: Instant,
)

/** [illuminatedFraction] is 0.0 (new) to 1.0 (full); [isWaxing] is true from new to full. */
data class MoonPhase(
    val illuminatedFraction: Double,
    val isWaxing: Boolean,
)
