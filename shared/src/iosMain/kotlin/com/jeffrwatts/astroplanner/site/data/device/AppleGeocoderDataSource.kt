package com.jeffrwatts.astroplanner.site.data.device

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.model.PlaceSuggestion
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.CoreLocation.CLGeocoder
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.CoreLocation.CLPlacemark
import platform.MapKit.MKCoordinateRegionMakeWithDistance
import platform.MapKit.MKLocalSearch
import platform.MapKit.MKLocalSearchRequest
import platform.MapKit.MKLocalSearchResultTypeAddress
import platform.MapKit.MKLocalSearchResultTypePointOfInterest
import platform.MapKit.MKMapItem
import platform.MapKit.MKPlacemark
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Apple's geocoding: MapKit local search for places by name, biased to the region around the
 * map, and `CLGeocoder` for a point's name. Both call back on the main thread.
 */
@OptIn(ExperimentalForeignApi::class)
internal class AppleGeocoderDataSource : GeocoderDataSource {

    override suspend fun search(query: String, near: GeoLocation?): List<PlaceSuggestion> = withContext(Dispatchers.Main) {
        if (query.isBlank()) return@withContext emptyList()
        val request = MKLocalSearchRequest().apply {
            naturalLanguageQuery = query
            resultTypes = MKLocalSearchResultTypeAddress or MKLocalSearchResultTypePointOfInterest
            near?.let { setRegion(MKCoordinateRegionMakeWithDistance(CLLocationCoordinate2DMake(it.latitudeDegrees, it.longitudeDegrees), SEARCH_SPAN_METERS, SEARCH_SPAN_METERS)) }
        }
        val search = MKLocalSearch(request)
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { search.cancel() }
            search.startWithCompletionHandler { response, error ->
                if (!continuation.isActive) return@startWithCompletionHandler
                if (response == null) {
                    continuation.resumeWithException(IllegalStateException(error?.localizedDescription ?: "Search failed"))
                } else {
                    continuation.resume(response.mapItems.mapNotNull { (it as? MKMapItem)?.toSuggestion() }.take(MAX_RESULTS))
                }
            }
        }
    }

    override suspend fun placeName(location: GeoLocation): String? = withContext(Dispatchers.Main) {
        val geocoder = CLGeocoder()
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { geocoder.cancelGeocode() }
            geocoder.reverseGeocodeLocation(CLLocation(location.latitudeDegrees, location.longitudeDegrees)) { placemarks, error ->
                if (!continuation.isActive) return@reverseGeocodeLocation
                if (placemarks == null) {
                    continuation.resumeWithException(IllegalStateException(error?.localizedDescription ?: "Reverse geocoding failed"))
                } else {
                    continuation.resume((placemarks.firstOrNull() as? CLPlacemark)?.shortName())
                }
            }
        }
    }

    private fun MKMapItem.toSuggestion(): PlaceSuggestion? {
        val place: MKPlacemark = placemark
        val title = name ?: place.shortName() ?: return null
        val (latitude, longitude) = place.coordinate.useContents { latitude to longitude }
        val subtitle = listOfNotNull(place.locality, place.administrativeArea, place.country).distinct().filter { it != title }.joinToString(", ")
        return PlaceSuggestion(title, subtitle, GeoLocation(latitude, longitude))
    }

    /** A named area (a park, a mountain) when there is one, else the town or region. */
    private fun CLPlacemark.shortName(): String? =
        (areasOfInterest?.firstOrNull() as? String) ?: locality ?: subAdministrativeArea ?: administrativeArea ?: country

    private companion object {
        const val MAX_RESULTS = 6
        const val SEARCH_SPAN_METERS = 500_000.0
    }
}
