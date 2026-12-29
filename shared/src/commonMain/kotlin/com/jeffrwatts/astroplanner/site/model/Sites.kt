package com.jeffrwatts.astroplanner.site.model

import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/**
 * A saved place to observe from. Times for the site are shown in [timeZoneId] (an IANA id such
 * as `Pacific/Honolulu`), wherever the phone is.
 */
data class ObservingSite(
    val id: String,
    val name: String,
    val location: GeoLocation,
    val timeZoneId: String,
)

/**
 * A position reported by the device, with the device's time zone when it was recorded.
 * [accuracyMeters] is the provider's estimated error radius, or null if it gave none.
 */
data class LocationFix(
    val location: GeoLocation,
    val timeZoneId: String,
    val recordedAt: Instant,
    val accuracyMeters: Double?,
)

/** The site that observing calculations use: a saved site, or wherever the device is. */
sealed interface ActiveSite {
    /** Null only while the device location is selected and no fix has been recorded yet. */
    val location: GeoLocation?
    val timeZoneId: String?

    data class Saved(val site: ObservingSite) : ActiveSite {
        override val location get() = site.location
        override val timeZoneId get() = site.timeZoneId
    }

    /** The device's position; [lastFix] is the most recent one, kept across app restarts. */
    data class DeviceLocation(val lastFix: LocationFix?) : ActiveSite {
        override val location get() = lastFix?.location
        override val timeZoneId get() = lastFix?.timeZoneId
    }
}

/** Outcome of asking the device for its current position. */
sealed interface LocationRefreshResult {
    data class Updated(val fix: LocationFix) : LocationRefreshResult
    /**
     * The new position was much less precise than a recent fix, so the recent fix was kept.
     * [accuracyMeters] is the new position's estimated error.
     */
    data class IgnoredImprecise(val accuracyMeters: Double, val kept: LocationFix) : LocationRefreshResult
    /** The app may not read the location; the UI should ask for the permission. */
    data object PermissionDenied : LocationRefreshResult
    /** Location services are off or returned nothing; the last fix, if any, is kept. */
    data object Unavailable : LocationRefreshResult
}

/** A site to save: checked here so invalid input never reaches the database. */
data class NewSite(
    val name: String,
    val location: GeoLocation,
    val timeZoneId: String,
) {
    init {
        require(name.isNotBlank()) { "Site name is blank" }
        require(location.latitudeDegrees in -90.0..90.0) { "Latitude out of range: ${location.latitudeDegrees}" }
        require(location.longitudeDegrees in -180.0..180.0) { "Longitude out of range: ${location.longitudeDegrees}" }
        require(isValidTimeZoneId(timeZoneId)) { "Unknown time zone: $timeZoneId" }
    }
}

/** True if [id] is an IANA time zone id this platform knows, such as `Pacific/Honolulu`. */
fun isValidTimeZoneId(id: String): Boolean = try {
    TimeZone.of(id)
    true
} catch (e: IllegalTimeZoneException) {
    false
}
