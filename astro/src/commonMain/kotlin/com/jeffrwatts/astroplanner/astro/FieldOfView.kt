package com.jeffrwatts.astroplanner.astro

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A telescope and camera: what sets the field of view.
 *
 * [reducerFactor] multiplies the focal length: below 1 for a focal reducer (0.63×), above 1 for
 * a Barlow (2×), 1 for neither. [pixelSizeMicrometers] and the resolution describe the sensor.
 */
data class Optics(
    val focalLengthMillimeters: Double,
    val pixelSizeMicrometers: Double,
    val widthPixels: Int,
    val heightPixels: Int,
    val reducerFactor: Double = 1.0,
) {
    init {
        require(focalLengthMillimeters > 0 && reducerFactor > 0) { "focal length and reducer must be positive" }
        require(pixelSizeMicrometers > 0 && widthPixels > 0 && heightPixels > 0) { "sensor sizes must be positive" }
    }
}

/** The camera's field: its width and height on the sky in degrees, and the sky per pixel. */
data class FieldOfView(
    val widthDegrees: Double,
    val heightDegrees: Double,
    val arcsecondsPerPixel: Double,
)

/**
 * An offset on the sky from a centre, in degrees, on the plane tangent to the sky at that centre:
 * [eastDegrees] towards increasing right ascension, [northDegrees] towards the north celestial
 * pole. Small offsets are ordinary angular distances; larger ones follow the gnomonic (TAN)
 * projection, the one survey images such as SkyView's use, so an offset maps linearly to pixels
 * in such an image.
 */
data class SkyOffset(val eastDegrees: Double, val northDegrees: Double)

object FieldOfViewMath {

    /**
     * The field of view of [optics]: `2·atan(sensor / 2·focalLength)` for each side, with the
     * sensor's size from pixel size × pixel count and the focal length after the reducer.
     */
    fun fieldOfView(optics: Optics): FieldOfView {
        val focal = optics.focalLengthMillimeters * optics.reducerFactor
        fun side(pixels: Int): Double {
            val sensorMillimeters = optics.pixelSizeMicrometers * pixels / 1000.0
            return 2.0 * atan(sensorMillimeters / (2.0 * focal)) * RAD_TO_DEG
        }
        return FieldOfView(
            widthDegrees = side(optics.widthPixels),
            heightDegrees = side(optics.heightPixels),
            arcsecondsPerPixel = optics.pixelSizeMicrometers / focal * 206.264806,
        )
    }

    /**
     * Where [target] lies relative to [center] on the tangent plane (gnomonic projection). Null
     * when the target is 90° or more from the centre, where the projection does not reach.
     */
    fun offsetOf(target: EquatorialPosition, center: EquatorialPosition): SkyOffset? {
        val ra = target.rightAscensionHours * HOURS_TO_RAD
        val dec = target.declinationDegrees * DEG_TO_RAD
        val ra0 = center.rightAscensionHours * HOURS_TO_RAD
        val dec0 = center.declinationDegrees * DEG_TO_RAD
        val cosC = sin(dec0) * sin(dec) + cos(dec0) * cos(dec) * cos(ra - ra0)
        if (cosC <= 0.0) return null
        val xi = cos(dec) * sin(ra - ra0) / cosC
        val eta = (cos(dec0) * sin(dec) - sin(dec0) * cos(dec) * cos(ra - ra0)) / cosC
        return SkyOffset(eastDegrees = xi * RAD_TO_DEG, northDegrees = eta * RAD_TO_DEG)
    }

    /** The position at [offset] from [center] on the tangent plane: the inverse of [offsetOf]. */
    fun positionAt(offset: SkyOffset, center: EquatorialPosition): EquatorialPosition {
        val xi = offset.eastDegrees * DEG_TO_RAD
        val eta = offset.northDegrees * DEG_TO_RAD
        val ra0 = center.rightAscensionHours * HOURS_TO_RAD
        val dec0 = center.declinationDegrees * DEG_TO_RAD
        val rho = sqrt(xi * xi + eta * eta)
        if (rho == 0.0) return center
        val c = atan(rho)
        val dec = asin(cos(c) * sin(dec0) + eta * sin(c) * cos(dec0) / rho)
        val ra = ra0 + atan2(xi * sin(c), rho * cos(dec0) * cos(c) - eta * sin(dec0) * sin(c))
        val hours = (ra / HOURS_TO_RAD).mod(24.0)
        return EquatorialPosition(hours, dec * RAD_TO_DEG)
    }

    /**
     * [offset] turned by [angleDegrees] counterclockwise as drawn with north up and east left
     * (north towards east): the frame's corners when the camera is rotated by that position angle.
     */
    fun rotate(offset: SkyOffset, angleDegrees: Double): SkyOffset {
        val a = angleDegrees * DEG_TO_RAD
        return SkyOffset(
            eastDegrees = offset.eastDegrees * cos(a) + offset.northDegrees * sin(a),
            northDegrees = -offset.eastDegrees * sin(a) + offset.northDegrees * cos(a),
        )
    }

    private const val DEG_TO_RAD = PI / 180.0
    private const val RAD_TO_DEG = 180.0 / PI
    private const val HOURS_TO_RAD = PI / 12.0
}
