package com.jeffrwatts.astroplanner.site.data.device

import com.jeffrwatts.astroplanner.astro.GeoLocation

/** Reads one fresh device position from the platform's location services. */
internal interface DeviceLocationDataSource {
    suspend fun currentLocation(): DeviceLocationResult
}

internal sealed interface DeviceLocationResult {
    /** [accuracyMeters]: estimated error radius, null if the platform gives none. */
    data class Fix(val location: GeoLocation, val accuracyMeters: Double?) : DeviceLocationResult
    data object PermissionDenied : DeviceLocationResult
    /** No position: [reason] is a short code such as `timeout` or the platform's error code, for crash reporting. */
    data class Unavailable(val reason: String) : DeviceLocationResult
}
