package com.jeffrwatts.astroplanner.site.data

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.model.PlaceSuggestion
import com.jeffrwatts.astroplanner.site.model.PointDetails

/** [PlaceLookupRepository] answering from fixed values, counting what was asked. */
internal class FakePlaceLookupRepository : PlaceLookupRepository {
    var places: List<PlaceSuggestion> = emptyList()
    var details: (GeoLocation) -> PointDetails = { PointDetails(null, null, null) }
    val searches = mutableListOf<String>()
    val described = mutableListOf<GeoLocation>()

    override suspend fun search(query: String, near: GeoLocation?): List<PlaceSuggestion> {
        searches += query
        return places.filter { it.title.contains(query.trim(), ignoreCase = true) }
    }

    override suspend fun describe(location: GeoLocation): PointDetails {
        described += location
        return details(location)
    }
}
