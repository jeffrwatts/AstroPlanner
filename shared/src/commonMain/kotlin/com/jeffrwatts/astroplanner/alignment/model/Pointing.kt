package com.jeffrwatts.astroplanner.alignment.model

/** The platform's own judgement of its orientation fix, worst to best. */
enum class SensorReliability { UNRELIABLE, LOW, MEDIUM, HIGH }

/**
 * Where the phone's back camera points in the local sky. [azimuthDegrees] is from true north through east:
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
