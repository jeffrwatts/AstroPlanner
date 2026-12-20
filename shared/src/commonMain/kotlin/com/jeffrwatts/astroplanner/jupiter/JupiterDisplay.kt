package com.jeffrwatts.astroplanner.jupiter

import com.jeffrwatts.astroplanner.astro.JupiterMoon
import com.jeffrwatts.astroplanner.astro.JupiterMoonState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Display logic for the Jupiter screen, kept out of the platform UIs so Android and iOS draw the
 * same thing (ADR 0022).
 */
object JupiterDisplay {

    /** System II latitude of the Great Red Spot, in degrees (south is negative). */
    const val RED_SPOT_LATITUDE_DEGREES = -22.0

    /**
     * How much like daytime the sky is: 0 with the Sun below -12° (nautical twilight or darker),
     * 1 with the Sun up, and a straight line between.
     */
    fun daylight(sunAltitudeDegrees: Double): Float = when {
        sunAltitudeDegrees <= NAUTICAL_TWILIGHT -> 0f
        sunAltitudeDegrees >= 0.0 -> 1f
        else -> ((sunAltitudeDegrees - NAUTICAL_TWILIGHT) / -NAUTICAL_TWILIGHT).toFloat()
    }

    fun moonName(moon: JupiterMoon): String = when (moon) {
        JupiterMoon.IO -> "Io"
        JupiterMoon.EUROPA -> "Europa"
        JupiterMoon.GANYMEDE -> "Ganymede"
        JupiterMoon.CALLISTO -> "Callisto"
    }

    /** Whether a moon is drawn, or hidden behind Jupiter or in its shadow (and so not drawn). */
    fun moonStatus(moon: JupiterMoonState): MoonStatus = when {
        moon.isOcculted -> MoonStatus.BEHIND_JUPITER
        moon.isEclipsed -> MoonStatus.ECLIPSED
        else -> MoonStatus.VISIBLE
    }

    /**
     * Where a point on Jupiter's surface falls on the disk, in units of the equatorial radius.
     * [longitudeFromCentralMeridianDegrees] is how far the central meridian has turned past the
     * point (negative: it is still to come, on the east side); [latitudeDegrees] is its
     * planetocentric latitude; [earthLatitudeDegrees] tilts the globe towards or away from us.
     *
     * [x] is positive towards the west limb (the right side with north up and east on the left),
     * [y] towards the north. [isVisible] is false on the far side.
     */
    fun surfacePoint(
        longitudeFromCentralMeridianDegrees: Double,
        latitudeDegrees: Double,
        earthLatitudeDegrees: Double,
    ): SurfacePoint {
        val lon = longitudeFromCentralMeridianDegrees * PI / 180.0
        val lat = latitudeDegrees * PI / 180.0
        val tilt = earthLatitudeDegrees * PI / 180.0
        val x = cos(lat) * sin(lon)
        val y = sin(lat) * cos(tilt) - cos(lat) * cos(lon) * sin(tilt)
        val towardsUs = sin(lat) * sin(tilt) + cos(lat) * cos(lon) * cos(tilt)
        return SurfacePoint(x, y, isVisible = towardsUs > 0)
    }

    private const val NAUTICAL_TWILIGHT = -12.0
}

data class SurfacePoint(val x: Double, val y: Double, val isVisible: Boolean)

enum class MoonStatus { VISIBLE, BEHIND_JUPITER, ECLIPSED }
