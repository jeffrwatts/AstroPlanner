package com.jeffrwatts.astroplanner.alignment.data.device

import com.jeffrwatts.astroplanner.alignment.model.SensorReliability
import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import platform.CoreMotion.CMAttitudeReferenceFrameXTrueNorthZVertical
import platform.CoreMotion.CMMagneticFieldCalibrationAccuracyHigh
import platform.CoreMotion.CMMagneticFieldCalibrationAccuracyLow
import platform.CoreMotion.CMMagneticFieldCalibrationAccuracyMedium
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSOperationQueue
import kotlin.time.Instant

/**
 * Core Motion's device motion, referenced to true north (it applies the magnetic declination
 * itself, from the device location). Updates run only while [readings] is collected.
 */
internal class CoreMotionDeviceOrientationDataSource : DeviceOrientationDataSource {

    private val manager = CMMotionManager().apply { deviceMotionUpdateInterval = 1.0 / 30 }

    override val isAvailable: Boolean
        get() = manager.deviceMotionAvailable &&
            (CMMotionManager.availableAttitudeReferenceFrames() and CMAttitudeReferenceFrameXTrueNorthZVertical) != 0uL

    @OptIn(ExperimentalForeignApi::class)
    override fun readings(): Flow<OrientationReading> = callbackFlow {
        if (!isAvailable) {
            close()
            return@callbackFlow
        }
        manager.startDeviceMotionUpdatesUsingReferenceFrame(CMAttitudeReferenceFrameXTrueNorthZVertical, NSOperationQueue.mainQueue) { motion, _ ->
            if (motion != null) {
                val matrix = motion.attitude.rotationMatrix.useContents { toWorld(m11, m12, m13, m21, m22, m23, m31, m32, m33) }
                val reliability = motion.magneticField.useContents { accuracy }.toReliability()
                trySend(OrientationReading(matrix, headingAccuracyDegrees = null, reliability = reliability))
            }
        }
        awaitClose { manager.stopDeviceMotionUpdates() }
    }.conflate()

    private fun Int.toReliability() = when (this) {
        CMMagneticFieldCalibrationAccuracyHigh -> SensorReliability.HIGH
        CMMagneticFieldCalibrationAccuracyMedium -> SensorReliability.MEDIUM
        CMMagneticFieldCalibrationAccuracyLow -> SensorReliability.LOW
        else -> SensorReliability.UNRELIABLE
    }
}

/**
 * Core Motion's attitude matrix M takes the reference frame (x true north, y west, z up) to the
 * phone's frame. [OrientationReading] wants the opposite direction, phone to world, with world
 * axes x east, y north, z up: Mᵀ, then east = −west. Row-major.
 */
internal fun toWorld(
    m11: Double, m12: Double, m13: Double,
    m21: Double, m22: Double, m23: Double,
    m31: Double, m32: Double, m33: Double,
): List<Double> = listOf(
    -m12, -m22, -m32,
    m11, m21, m31,
    m13, m23, m33,
)

/** Core Motion's headings are already true, so no correction is added. */
internal class TrueNorthMagneticDeclinationDataSource : MagneticDeclinationDataSource {
    override fun declinationDegrees(location: GeoLocation, at: Instant): Double = 0.0
}
