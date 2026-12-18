package com.jeffrwatts.astroplanner.site.data.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlinx.coroutines.tasks.await

/**
 * The device position from Google Play's fused location provider, at city-block accuracy
 * (coarse permission), which is far more than astronomy calculations need.
 */
internal class FusedDeviceLocationDataSource(private val context: Context) : DeviceLocationDataSource {

    private val client = LocationServices.getFusedLocationProviderClient(context)

    // The permission is checked first; the provider can still throw if it is revoked meanwhile.
    @SuppressLint("MissingPermission")
    override suspend fun currentLocation(): DeviceLocationResult {
        if (!hasLocationPermission()) return DeviceLocationResult.PermissionDenied
        val location = try {
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
        } catch (e: SecurityException) {
            return DeviceLocationResult.PermissionDenied
        } catch (e: ApiException) {
            return DeviceLocationResult.Unavailable
        }
        location ?: return DeviceLocationResult.Unavailable
        val elevation = if (location.hasAltitude()) location.altitude else 0.0
        val accuracy = if (location.hasAccuracy()) location.accuracy.toDouble() else null
        return DeviceLocationResult.Fix(GeoLocation(location.latitude, location.longitude, elevation), accuracy)
    }

    private fun hasLocationPermission(): Boolean =
        listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            .any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
}
