package com.jeffrwatts.astroplanner.alignment.data

import com.jeffrwatts.astroplanner.alignment.PointingMath
import com.jeffrwatts.astroplanner.alignment.WorldVector
import com.jeffrwatts.astroplanner.alignment.data.device.DeviceOrientationDataSource
import com.jeffrwatts.astroplanner.alignment.data.device.MagneticDeclinationDataSource
import com.jeffrwatts.astroplanner.alignment.model.Pointing
import com.jeffrwatts.astroplanner.alignment.model.SensorReliability
import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.drop
import kotlin.time.Clock
import kotlin.time.Instant

/** Where the phone's back camera points, as true altitude and azimuth, while collected. */
interface PointingRepository {
    /** False when the device has no orientation sensor. */
    val isSensorAvailable: Boolean

    /**
     * Smoothed readings. [location] sets the magnetic declination; without one the azimuth is
     * magnetic (declination 0).
     */
    fun observePointing(location: GeoLocation?): Flow<Pointing>
}

internal class DefaultPointingRepository(
    private val orientation: DeviceOrientationDataSource,
    private val declination: MagneticDeclinationDataSource,
    private val now: () -> Instant = { Clock.System.now() },
) : PointingRepository {

    override val isSensorAvailable: Boolean get() = orientation.isAvailable

    override fun observePointing(location: GeoLocation?): Flow<Pointing> {
        // The field changes over years; one value per collection is plenty.
        val declinationDegrees = location?.let { declination.declinationDegrees(it, now()) } ?: 0.0
        return orientation.readings()
            // A degenerate sensor sample can carry NaN; drop it so it never reaches the smoothing state.
            .filter { reading -> reading.rotationMatrix.all { it.isFinite() } }
            .scan(null as Smoothed?) { previous, reading ->
                val direction = PointingMath.smooth(previous?.direction, PointingMath.cameraDirection(reading.rotationMatrix), SMOOTHING)
                Smoothed(direction, reading.headingAccuracyDegrees, reading.reliability)
            }
            .drop(1)
            .map { smoothed ->
                val magnetic = PointingMath.horizontal(smoothed!!.direction)
                Pointing(
                    altitudeDegrees = magnetic.altitudeDegrees,
                    azimuthDegrees = (magnetic.azimuthDegrees + declinationDegrees).mod(360.0),
                    magneticDeclinationDegrees = declinationDegrees,
                    headingAccuracyDegrees = smoothed.headingAccuracyDegrees,
                    reliability = smoothed.reliability,
                )
            }
    }

    private data class Smoothed(
        val direction: WorldVector,
        val headingAccuracyDegrees: Double?,
        val reliability: SensorReliability,
    )

    companion object {
        /** Weight of each new reading. At about 15 readings a second, settles in about half a second. */
        const val SMOOTHING = 0.2
    }
}
