package com.jeffrwatts.astroplanner.addsite

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.model.NewSite
import com.jeffrwatts.astroplanner.site.model.isValidTimeZoneId

/** A site's fields as the user sees and edits them; [error] is the first problem found on save. */
data class SiteForm(
    val name: String = "",
    val latitude: String = "",
    val longitude: String = "",
    val elevation: String = "0",
    val timeZoneId: String,
    val error: SiteFormError? = null,
)

enum class SiteFormError { NAME_BLANK, LATITUDE_INVALID, LONGITUDE_INVALID, ELEVATION_INVALID, TIME_ZONE_UNKNOWN }

internal sealed interface SiteFormCheck {
    data class Valid(val site: NewSite) : SiteFormCheck
    data class Invalid(val error: SiteFormError) : SiteFormCheck
}

/** The site these fields describe, or the first problem with them. A blank elevation counts as 0. */
internal fun SiteForm.check(): SiteFormCheck {
    val latitude = latitude.trim().toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
    val longitude = longitude.trim().toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
    val elevation = elevation.trim().ifEmpty { "0" }.toDoubleOrNull()?.takeIf { it.isFinite() }
    val timeZoneId = timeZoneId.trim()
    return when {
        name.isBlank() -> SiteFormCheck.Invalid(SiteFormError.NAME_BLANK)
        latitude == null -> SiteFormCheck.Invalid(SiteFormError.LATITUDE_INVALID)
        longitude == null -> SiteFormCheck.Invalid(SiteFormError.LONGITUDE_INVALID)
        elevation == null -> SiteFormCheck.Invalid(SiteFormError.ELEVATION_INVALID)
        !isValidTimeZoneId(timeZoneId) -> SiteFormCheck.Invalid(SiteFormError.TIME_ZONE_UNKNOWN)
        else -> SiteFormCheck.Valid(NewSite(name.trim(), GeoLocation(latitude, longitude, elevation), timeZoneId))
    }
}
