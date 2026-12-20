package com.jeffrwatts.astroplanner.alignment.data

import com.jeffrwatts.astroplanner.alignment.data.device.DeviceOrientationDataSource
import com.jeffrwatts.astroplanner.alignment.data.device.MagneticDeclinationDataSource
import com.jeffrwatts.astroplanner.alignment.data.device.OrientationReading
import com.jeffrwatts.astroplanner.alignment.model.SensorReliability
import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class DefaultPointingRepositoryTest {

    // Held upright, camera looking at magnetic north on the horizon.
    private val upright = listOf(1.0, 0.0, 0.0, 0.0, 0.0, -1.0, 0.0, 1.0, 0.0)
    private val maunaKea = GeoLocation(19.76, -155.46, 2800.0)

    @Test
    fun azimuthIsCorrectedToTrueNorth() = runTest {
        val repository = DefaultPointingRepository(FakeOrientation(OrientationReading(upright, 4.0, SensorReliability.HIGH)), FixedDeclination(9.5), { Instant.parse("2026-12-19T00:00:00Z") })

        val pointing = repository.observePointing(maunaKea).toList().single()

        assertEquals(9.5, pointing.azimuthDegrees, 1e-6)
        assertEquals(0.0, pointing.altitudeDegrees, 1e-6)
        assertEquals(9.5, pointing.magneticDeclinationDegrees)
        assertEquals(4.0, pointing.headingAccuracyDegrees)
        assertEquals(SensorReliability.HIGH, pointing.reliability)
    }

    @Test
    fun withoutALocationTheAzimuthStaysMagnetic() = runTest {
        val repository = DefaultPointingRepository(FakeOrientation(OrientationReading(upright, null, SensorReliability.LOW)), FixedDeclination(9.5))

        val pointing = repository.observePointing(null).toList().single()

        assertEquals(0.0, pointing.azimuthDegrees, 1e-6)
        assertEquals(0.0, pointing.magneticDeclinationDegrees)
    }

    @Test
    fun readingsAreSmoothed() = runTest {
        // Camera on the horizon at magnetic north, then a reading with the phone face down, camera straight up.
        val lookingUp = listOf(1.0, 0.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0, -1.0)
        val repository = DefaultPointingRepository(
            FakeOrientation(OrientationReading(upright, null, SensorReliability.HIGH), OrientationReading(lookingUp, null, SensorReliability.HIGH)),
            FixedDeclination(0.0),
        )

        val (first, second) = repository.observePointing(null).toList()

        assertEquals(0.0, first.altitudeDegrees, 1e-6)
        // A fifth of the way toward straight up (atan(0.2 / 0.8)), not all of it.
        assertEquals(14.04, second.altitudeDegrees, 0.01)
    }

    @Test
    fun nonFiniteReadingsAreSkippedAndLaterOnesRecover() = runTest {
        val broken = List(9) { Double.NaN }
        val repository = DefaultPointingRepository(
            FakeOrientation(
                OrientationReading(upright, null, SensorReliability.HIGH),
                OrientationReading(broken, null, SensorReliability.HIGH),
                OrientationReading(upright, null, SensorReliability.HIGH),
            ),
            FixedDeclination(0.0),
        )

        val all = repository.observePointing(null).toList()

        assertEquals(2, all.size)
        all.forEach { assertTrue(it.altitudeDegrees.isFinite() && it.azimuthDegrees.isFinite(), "was $it") }
    }
}

private class FakeOrientation(private vararg val readings: OrientationReading) : DeviceOrientationDataSource {
    override val isAvailable = true
    override fun readings(): Flow<OrientationReading> = flowOf(*readings)
}

private class FixedDeclination(private val degrees: Double) : MagneticDeclinationDataSource {
    override fun declinationDegrees(location: GeoLocation, at: Instant) = degrees
}
