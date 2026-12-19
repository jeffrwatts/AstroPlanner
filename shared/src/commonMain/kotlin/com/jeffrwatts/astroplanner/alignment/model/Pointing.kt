package com.jeffrwatts.astroplanner.alignment.model

/** Which way along the phone counts as "where it points". */
enum class PointingAxis {
    /** Out of the back camera: hold the phone up and look through it. */
    CAMERA,

    /** Out of the top edge: lay the phone along the mount or tube, top edge toward the target. */
    TOP_EDGE,
}

/** The platform's own judgement of its orientation fix, worst to best. */
enum class SensorReliability { UNRELIABLE, LOW, MEDIUM, HIGH }

/**
 * Where the phone points in the local sky. [azimuthDegrees] is from true north through east:
 * the compass's magnetic heading corrected by [magneticDeclinationDegrees] (east positive).
 * [headingAccuracyDegrees] is the platform's estimate of the heading error, null if it gives none.
 */
data class Pointing(
    val altitudeDegrees: Double,
    val azimuthDegrees: Double,
    val magneticDeclinationDegrees: Double,
    val headingAccuracyDegrees: Double?,
    val reliability: SensorReliability,
)
