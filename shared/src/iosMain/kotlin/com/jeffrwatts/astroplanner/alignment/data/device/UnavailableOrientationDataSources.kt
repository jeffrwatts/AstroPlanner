package com.jeffrwatts.astroplanner.alignment.data.device

import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.time.Instant

/** Placeholder until the iOS app exists (Stage 3); Core Motion and Core Location replace it. */
internal class UnavailableDeviceOrientationDataSource : DeviceOrientationDataSource {
    override val isAvailable: Boolean = false
    override fun readings(): Flow<OrientationReading> = emptyFlow()
}

/** Placeholder until the iOS app exists; Core Location gives true headings directly. */
internal class ZeroMagneticDeclinationDataSource : MagneticDeclinationDataSource {
    override fun declinationDegrees(location: GeoLocation, at: Instant): Double = 0.0
}
