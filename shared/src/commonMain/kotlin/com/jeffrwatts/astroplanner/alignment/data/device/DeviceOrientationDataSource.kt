package com.jeffrwatts.astroplanner.alignment.data.device

import com.jeffrwatts.astroplanner.alignment.model.SensorReliability
import kotlinx.coroutines.flow.Flow

/** The phone's orientation from the platform's fused motion sensors, while collected. */
internal interface DeviceOrientationDataSource {
    /** False when the device has no orientation sensor; [readings] then emits nothing. */
    val isAvailable: Boolean

    fun readings(): Flow<OrientationReading>
}

/**
 * [rotationMatrix]: 3×3, row-major, taking phone coordinates (x right, y up the screen, z out of
 * the screen) to world coordinates (x east, y magnetic north, z up).
 */
internal data class OrientationReading(
    val rotationMatrix: List<Double>,
    val headingAccuracyDegrees: Double?,
    val reliability: SensorReliability,
)
