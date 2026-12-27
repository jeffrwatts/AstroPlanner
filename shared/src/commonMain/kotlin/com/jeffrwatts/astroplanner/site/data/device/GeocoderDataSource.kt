package com.jeffrwatts.astroplanner.site.data.device

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.model.PlaceSuggestion

/**
 * The platform's geocoder: places by name, and a name for a point. Android uses
 * `android.location.Geocoder`; iOS uses MapKit search and `CLGeocoder`. Both may throw when the
 * service is unreachable; the repository maps that.
 */
internal interface GeocoderDataSource {
    /** Places matching [query], those near [near] first where the platform supports it. */
    suspend fun search(query: String, near: GeoLocation?): List<PlaceSuggestion>

    /** A short name for [location], such as a park, town or region; null if there is none. */
    suspend fun placeName(location: GeoLocation): String?
}
