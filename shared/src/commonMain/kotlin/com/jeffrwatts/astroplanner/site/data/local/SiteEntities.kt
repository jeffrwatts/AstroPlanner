package com.jeffrwatts.astroplanner.site.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "observing_sites")
internal data class ObservingSiteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val latitudeDegrees: Double,
    val longitudeDegrees: Double,
    val elevationMeters: Double,
    val timeZoneId: String,
)

/**
 * The single row ([id] = 0) holding the site selection and the last device fix, so both survive
 * restarts. [selectedSiteId] null means the device location is selected. The fix columns are all
 * null until the first fix.
 */
@Entity(tableName = "site_settings")
internal data class SiteSettingsEntity(
    @PrimaryKey val id: Int = 0,
    val selectedSiteId: Long? = null,
    val fixLatitudeDegrees: Double? = null,
    val fixLongitudeDegrees: Double? = null,
    val fixElevationMeters: Double? = null,
    val fixTimeZoneId: String? = null,
    val fixEpochMillis: Long? = null,
    val fixAccuracyMeters: Double? = null,
)
