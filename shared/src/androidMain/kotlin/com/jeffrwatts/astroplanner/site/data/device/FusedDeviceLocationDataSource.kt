package com.jeffrwatts.astroplanner.site.data.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlinx.coroutines.tasks.await

/**
 * One fresh position from Google Play's fused provider.
 *
 * With precise permission it asks for high accuracy: the provider answers from Wi-Fi or cell
 * towers in about a second where they exist, and from satellites at remote sites with no
 * signal (up to [TIMEOUT_MILLIS] for a cold start). With approximate permission only, it asks
 * for a balanced, network-based position. The caller shows the last stored fix meanwhile.
 */
internal class FusedDeviceLocationDataSource(private val context: Context) : DeviceLocationDataSource {

    private val client = LocationServices.getFusedLocationProviderClient(context)

    // The permission is checked first; the provider can still throw if it is revoked meanwhile.
    @SuppressLint("MissingPermission")
    override suspend fun currentLocation(): DeviceLocationResult {
        val priority = when {
            isGranted(Manifest.permission.ACCESS_FINE_LOCATION) -> Priority.PRIORITY_HIGH_ACCURACY
            isGranted(Manifest.permission.ACCESS_COARSE_LOCATION) -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
            else -> return DeviceLocationResult.PermissionDenied
        }
        val request = CurrentLocationRequest.Builder()
            .setPriority(priority)
            .setDurationMillis(TIMEOUT_MILLIS)
            .setMaxUpdateAgeMillis(MAX_AGE_MILLIS)
            .build()
        val location = try {
            client.getCurrentLocation(request, null).await()
        } catch (e: SecurityException) {
            return DeviceLocationResult.PermissionDenied
        } catch (e: ApiException) {
            return DeviceLocationResult.Unavailable("play_services_${e.statusCode}")
        }
        // No fix within the request's duration.
        location ?: return DeviceLocationResult.Unavailable("timeout")
        val elevation = if (location.hasAltitude()) location.altitude else 0.0
        val accuracy = if (location.hasAccuracy()) location.accuracy.toDouble() else null
        return DeviceLocationResult.Fix(GeoLocation(location.latitude, location.longitude, elevation), accuracy)
    }

    private fun isGranted(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        /** Long enough for a satellite fix without cell assistance. */
        const val TIMEOUT_MILLIS = 90_000L

        /** A position the system already has from the last minute is fresh enough. */
        const val MAX_AGE_MILLIS = 60_000L
    }
}
