package com.jeffrwatts.astroplanner.site.data

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import com.jeffrwatts.astroplanner.core.crashreporting.reportDownloadFailure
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
    private val errors: ErrorReporter = ErrorReporter { },
) : PlaceLookupRepository {

    override suspend fun search(query: String, near: GeoLocation?): List<PlaceSuggestion> =
        orNull("site.place_search") { geocoder.search(query.trim(), near) }.orEmpty()

    override suspend fun describe(location: GeoLocation): PointDetails = coroutineScope {
        val name = async { orNull("site.place_name") { geocoder.placeName(location) }?.trim()?.ifEmpty { null } }
        val details = async { orNull("site.point_details") { network.fetchDetails(location.latitudeDegrees, location.longitudeDegrees) } }
        val timeZone = details.await()?.timezone
        // A zone this phone doesn't know (older time zone data than the service's) leaves every time on the site wrong.
        if (timeZone != null && !isValidTimeZoneId(timeZone)) {
            errors.report(HandledFailure("site.point_details", "unknown_time_zone", details = mapOf("timeZone" to timeZone)))
        }
        PointDetails(
            name = name.await(),
            elevationMeters = details.await()?.elevation?.takeIf { it.isFinite() },
            timeZoneId = timeZone?.takeIf { isValidTimeZoneId(it) },
        )
    }

    // Any failure (offline, service refused, bad data) leaves the value for the user to type. All
    // but a lost connection are reported: the coordinates are not, only what went wrong.
    private inline fun <T> orNull(feature: String, block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        errors.reportDownloadFailure(feature, e)
        null
    }
}
