package com.jeffrwatts.astroplanner.site.data.device

import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLLocationAccuracyHundredMeters
import platform.Foundation.NSError
import platform.darwin.NSObject
import kotlin.time.Duration.Companion.seconds

/**
 * One position from Core Location, asking for "while using the app" permission the first time.
 * Hundred-metre accuracy is plenty for the sky and comes quickly. Runs on the main thread, where
 * Core Location delivers its callbacks.
 */
internal class CoreLocationDeviceLocationDataSource : DeviceLocationDataSource {

    override suspend fun currentLocation(): DeviceLocationResult = withContext(Dispatchers.Main) {
        val manager = CLLocationManager()
        val delegate = Delegate()
        manager.delegate = delegate
        manager.desiredAccuracy = kCLLocationAccuracyHundredMeters

        if (manager.authorizationStatus == kCLAuthorizationStatusNotDetermined) {
            manager.requestWhenInUseAuthorization()
            delegate.authorizationDecided.await()
        }
        if (!manager.isAuthorized()) return@withContext DeviceLocationResult.PermissionDenied

        manager.requestLocation()
        val location = withTimeoutOrNull(30.seconds) { delegate.location.await() }
        manager.delegate = null
        location?.toFix() ?: DeviceLocationResult.Unavailable(delegate.errorCode?.let { "core_location_$it" } ?: "timeout")
    }

    private fun CLLocationManager.isAuthorized() =
        authorizationStatus == kCLAuthorizationStatusAuthorizedWhenInUse ||
            authorizationStatus == kCLAuthorizationStatusAuthorizedAlways

    @OptIn(ExperimentalForeignApi::class)
    private fun CLLocation.toFix(): DeviceLocationResult.Fix {
        val (latitude, longitude) = coordinate.useContents { latitude to longitude }
        return DeviceLocationResult.Fix(
            location = GeoLocation(latitude, longitude, altitude.takeIf { verticalAccuracy >= 0 } ?: 0.0),
            accuracyMeters = horizontalAccuracy.takeIf { it >= 0 },
        )
    }

    private class Delegate : NSObject(), CLLocationManagerDelegateProtocol {
        val authorizationDecided = CompletableDeferred<Unit>()
        /** Null when Core Location reports an error (no fix available). */
        val location = CompletableDeferred<CLLocation?>()

        /** Core Location's error code, when it reported one. */
        var errorCode: Long? = null

        override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
            if (manager.authorizationStatus != kCLAuthorizationStatusNotDetermined) authorizationDecided.complete(Unit)
        }

        override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
            location.complete(didUpdateLocations.lastOrNull() as? CLLocation)
        }

        override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
            errorCode = didFailWithError.code
            location.complete(null)
        }
    }
}
