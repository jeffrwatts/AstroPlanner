package com.jeffrwatts.astroplanner.alignment

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

/** A direction in world coordinates: x east, y north, z up. */
internal data class WorldVector(val east: Double, val north: Double, val up: Double) {
    fun normalized(): WorldVector {
        val length = sqrt(east * east + north * north + up * up)
        // A NaN or infinite length (from a bad sensor sample) becomes the zero vector, not NaN components.
        return when {
            !length.isFinite() -> ZERO
            length == 0.0 -> this
            else -> WorldVector(east / length, north / length, up / length)
        }
    }

    val isFinite: Boolean get() = east.isFinite() && north.isFinite() && up.isFinite()

    companion object {
        val ZERO = WorldVector(0.0, 0.0, 0.0)
    }
}

/** Altitude and azimuth (from north through east) of a direction, in degrees. */
data class HorizontalDirection(val altitudeDegrees: Double, val azimuthDegrees: Double)

/** How far to move from where the phone points to a target, in the mount's two adjustments. */
data class Correction(
    /** Positive: turn east (clockwise seen from above; right, facing north). */
    val turnDegrees: Double,
    /** Positive: raise. */
    val raiseDegrees: Double,
) {
    fun isWithin(toleranceDegrees: Double) =
        kotlin.math.abs(turnDegrees) <= toleranceDegrees && kotlin.math.abs(raiseDegrees) <= toleranceDegrees
}

/** Direction and correction math for pointing the phone; the UI uses [celestialPole] and [correction]. */
object PointingMath {

    /**
     * The world direction the back camera looks along (the phone's -z axis), given the phone's
     * rotation matrix (see `OrientationReading`).
     */
    internal fun cameraDirection(rotationMatrix: List<Double>): WorldVector {
        require(rotationMatrix.size == 9) { "rotation matrix must have 9 entries" }
        val m = rotationMatrix
        return WorldVector(east = -m[2], north = -m[5], up = -m[8]).normalized()
    }

    /**
     * Altitude and azimuth of [v]. Computed from the direction itself, not Euler angles, so it
     * holds at any tilt; azimuth is meaningless only when pointing straight up or down.
     */
    internal fun horizontal(v: WorldVector): HorizontalDirection {
        val n = v.normalized()
        val altitude = asin(n.up.coerceIn(-1.0, 1.0)) * 180.0 / PI
        val azimuth = (atan2(n.east, n.north) * 180.0 / PI).mod(360.0)
        return HorizontalDirection(altitude, azimuth)
    }

    /**
     * Exponential smoothing of directions, which steadies hand tremor and sensor noise. Done on
     * vectors rather than angles, so azimuth's wrap at north is not a jump.
     */
    internal fun smooth(previous: WorldVector?, next: WorldVector, alpha: Double): WorldVector =
        if (!next.isFinite) previous ?: next else if (previous == null || !previous.isFinite) next else WorldVector(
            east = previous.east + alpha * (next.east - previous.east),
            north = previous.north + alpha * (next.north - previous.north),
            up = previous.up + alpha * (next.up - previous.up),
        ).normalized()

    /**
     * The visible celestial pole: due north at an altitude equal to the latitude, or due south
     * at minus the latitude in the southern hemisphere. Refraction (a few arcminutes) is ignored.
     */
    fun celestialPole(latitudeDegrees: Double): HorizontalDirection =
        if (latitudeDegrees >= 0) HorizontalDirection(latitudeDegrees, 0.0) else HorizontalDirection(-latitudeDegrees, 180.0)

    fun correction(from: HorizontalDirection, to: HorizontalDirection): Correction = Correction(
        turnDegrees = ((to.azimuthDegrees - from.azimuthDegrees + 540.0).mod(360.0)) - 180.0,
        raiseDegrees = to.altitudeDegrees - from.altitudeDegrees,
    )
}
