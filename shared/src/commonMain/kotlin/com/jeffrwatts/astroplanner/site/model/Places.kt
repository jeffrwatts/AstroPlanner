package com.jeffrwatts.astroplanner.site.model

import com.jeffrwatts.astroplanner.astro.GeoLocation

/** A place found by name: [title] such as "Mauna Kea", [subtitle] such as "Hawaii, United States". */
data class PlaceSuggestion(
    val title: String,
    val subtitle: String,
    val location: GeoLocation,
)

/**
 * What is known about a point on the map. Each field is null when its lookup failed or found
 * nothing (offline, open ocean), and the user types it instead.
 */
data class PointDetails(
    val name: String?,
    val elevationMeters: Double?,
    val timeZoneId: String?,
)
