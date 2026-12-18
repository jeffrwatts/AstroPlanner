package com.jeffrwatts.astroplanner.site.data.device

/** Placeholder until the iOS app exists (Stage 3): reports no location, so saved sites are used. */
internal class UnavailableDeviceLocationDataSource : DeviceLocationDataSource {
    override suspend fun currentLocation(): DeviceLocationResult = DeviceLocationResult.Unavailable
}
