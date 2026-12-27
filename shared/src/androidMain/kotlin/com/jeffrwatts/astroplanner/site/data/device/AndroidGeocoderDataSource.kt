package com.jeffrwatts.astroplanner.site.data.device

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.model.PlaceSuggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Android's built-in [Geocoder], backed by Google Play services on most phones. From Android 13
 * it answers through a listener; before that the call blocks, so it runs on the IO dispatcher.
 * Devices without a geocoder return no results.
 */
internal class AndroidGeocoderDataSource(context: Context) : GeocoderDataSource {

    private val geocoder = Geocoder(context.applicationContext)

    override suspend fun search(query: String, near: GeoLocation?): List<PlaceSuggestion> {
        if (!Geocoder.isPresent() || query.isBlank()) return emptyList()
        return fromName(query).mapNotNull { it.toSuggestion() }
    }

    override suspend fun placeName(location: GeoLocation): String? {
        if (!Geocoder.isPresent()) return null
        return fromLocation(location).firstOrNull()?.shortName()
    }

    private suspend fun fromName(query: String): List<Address> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listen { geocoder.getFromLocationName(query, MAX_RESULTS, it) }
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(query, MAX_RESULTS).orEmpty()
            }
        }

    private suspend fun fromLocation(location: GeoLocation): List<Address> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listen { geocoder.getFromLocation(location.latitudeDegrees, location.longitudeDegrees, 1, it) }
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(location.latitudeDegrees, location.longitudeDegrees, 1).orEmpty()
            }
        }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun listen(start: (Geocoder.GeocodeListener) -> Unit): List<Address> =
        suspendCancellableCoroutine { continuation ->
            start(object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                    if (continuation.isActive) continuation.resume(addresses)
                }

                override fun onError(errorMessage: String?) {
                    if (continuation.isActive) continuation.resumeWithException(IOException(errorMessage ?: "Geocoder failed"))
                }
            })
        }

    private fun Address.toSuggestion(): PlaceSuggestion? {
        if (!hasLatitude() || !hasLongitude()) return null
        val title = shortName() ?: getAddressLine(0) ?: return null
        val subtitle = listOfNotNull(locality, adminArea, countryName).distinct().filter { it != title }.joinToString(", ")
        return PlaceSuggestion(title, subtitle, GeoLocation(latitude, longitude))
    }

    /** A feature's own name (a park, a mountain) when it has one, else the town or region. */
    private fun Address.shortName(): String? =
        featureName?.takeIf { name -> name.any { it.isLetter() } && name != thoroughfare && name != subThoroughfare }
            ?: locality ?: subAdminArea ?: adminArea ?: countryName

    private companion object {
        const val MAX_RESULTS = 6
    }
}
