package com.jeffrwatts.astroplanner.site.data.device

import com.jeffrwatts.astroplanner.astro.GeoLocation

/** Reads the device's current position (the platform's location services). */
internal interface DeviceLocationDataSource {
    suspend fun currentLocation(): DeviceLocationResult
}

internal sealed interface DeviceLocationResult {
    /** [accuracyMeters]: estimated error radius, null if the platform gives none. */
    data class Fix(val location: GeoLocation, val accuracyMeters: Double?) : DeviceLocationResult
    data object PermissionDenied : DeviceLocationResult
    data object Unavailable : DeviceLocationResult
}
