package com.jeffrwatts.astroplanner.site.data

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.data.device.GeocoderDataSource
import com.jeffrwatts.astroplanner.site.data.network.PointDetailsNetworkDataSource
import com.jeffrwatts.astroplanner.site.model.PlaceSuggestion
import com.jeffrwatts.astroplanner.site.model.PointDetails
import com.jeffrwatts.astroplanner.site.model.isValidTimeZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Lookups that help add a site: places by name, and the name, elevation and time zone of a point.
 * Nothing is stored. A failed lookup gives an empty or null answer, never an error: every value it
 * would fill can be typed instead.
 */
interface PlaceLookupRepository {
    suspend fun search(query: String, near: GeoLocation?): List<PlaceSuggestion>

    suspend fun describe(location: GeoLocation): PointDetails
}

internal class DefaultPlaceLookupRepository(
    private val geocoder: GeocoderDataSource,
    private val network: PointDetailsNetworkDataSource,
) : PlaceLookupRepository {

    override suspend fun search(query: String, near: GeoLocation?): List<PlaceSuggestion> =
        orNull { geocoder.search(query.trim(), near) }.orEmpty()

    override suspend fun describe(location: GeoLocation): PointDetails = coroutineScope {
        val name = async { orNull { geocoder.placeName(location) }?.trim()?.ifEmpty { null } }
        val details = async { orNull { network.fetchDetails(location.latitudeDegrees, location.longitudeDegrees) } }
        PointDetails(
            name = name.await(),
            elevationMeters = details.await()?.elevation?.takeIf { it.isFinite() },
            timeZoneId = details.await()?.timezone?.takeIf { isValidTimeZoneId(it) },
        )
    }

    // Any failure (offline, service refused, bad data) leaves the value for the user to type.
    private inline fun <T> orNull(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
