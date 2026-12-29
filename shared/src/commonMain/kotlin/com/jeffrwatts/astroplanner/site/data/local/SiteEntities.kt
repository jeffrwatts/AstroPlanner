package com.jeffrwatts.astroplanner.site.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A saved site. [id] is a random UUID, or a fixed id for a preloaded site (ADR 0039).
 * [updatedAtEpochMillis] moves on every write, so a merge can keep the newer copy.
 */
@Entity(tableName = "observing_sites")
internal data class ObservingSiteEntity(
    @PrimaryKey val id: String,
    val name: String,
    val latitudeDegrees: Double,
    val longitudeDegrees: Double,
    val elevationMeters: Double,
    val timeZoneId: String,
    val updatedAtEpochMillis: Long,
)

/**
 * The single row ([id] = 0) holding the site selection and the last device fix, so both survive
 * restarts. [selectedSiteId] null means the device location is selected. The fix columns are all
 * null until the first fix. [updatedAtEpochMillis] moves when the selection changes, not with a
 * fix: the fix belongs to this device.
 */
@Entity(tableName = "site_settings")
internal data class SiteSettingsEntity(
    @PrimaryKey val id: Int = 0,
    val selectedSiteId: String? = null,
    val fixLatitudeDegrees: Double? = null,
    val fixLongitudeDegrees: Double? = null,
    val fixElevationMeters: Double? = null,
    val fixTimeZoneId: String? = null,
    val fixEpochMillis: Long? = null,
    val fixAccuracyMeters: Double? = null,
    @ColumnInfo(defaultValue = "0") val updatedAtEpochMillis: Long = 0,
)
