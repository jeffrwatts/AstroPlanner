package com.jeffrwatts.astroplanner.site.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Saved sites and the single settings row. */
@Dao
internal interface SiteDao {
    @Query("SELECT * FROM observing_sites ORDER BY name COLLATE NOCASE")
    fun observeSites(): Flow<List<ObservingSiteEntity>>

    @Insert
    suspend fun insertSite(site: ObservingSiteEntity): Long

    @Query("SELECT * FROM site_settings WHERE id = 0")
    fun observeSettings(): Flow<SiteSettingsEntity?>

    @Query("INSERT OR IGNORE INTO site_settings (id) VALUES (0)")
    suspend fun ensureSettingsRow()

    @Query("UPDATE site_settings SET selectedSiteId = :siteId WHERE id = 0")
    suspend fun setSelectedSiteIdRow(siteId: Long?)

    @Query(
        "UPDATE site_settings SET fixLatitudeDegrees = :latitude, fixLongitudeDegrees = :longitude, " +
            "fixElevationMeters = :elevation, fixTimeZoneId = :timeZoneId, fixEpochMillis = :epochMillis, " +
            "fixAccuracyMeters = :accuracy WHERE id = 0",
    )
    suspend fun setFixRow(
        latitude: Double,
        longitude: Double,
        elevation: Double,
        timeZoneId: String,
        epochMillis: Long,
        accuracy: Double?,
    )

    @Query("DELETE FROM observing_sites WHERE id = :siteId")
    suspend fun deleteSiteRow(siteId: Long)

    @Query("UPDATE site_settings SET selectedSiteId = NULL WHERE id = 0 AND selectedSiteId = :siteId")
    suspend fun clearSelectionIf(siteId: Long)

    /** Selects a saved site, or the device location when [siteId] is null. */
    @Transaction
    suspend fun selectSite(siteId: Long?) {
        ensureSettingsRow()
        setSelectedSiteIdRow(siteId)
    }

    @Transaction
    suspend fun recordFix(
        latitude: Double,
        longitude: Double,
        elevation: Double,
        timeZoneId: String,
        epochMillis: Long,
        accuracy: Double?,
    ) {
        ensureSettingsRow()
        setFixRow(latitude, longitude, elevation, timeZoneId, epochMillis, accuracy)
    }

    /** Deletes a site; if it was selected, the selection falls back to the device location. */
    @Transaction
    suspend fun deleteSite(siteId: Long) {
        clearSelectionIf(siteId)
        deleteSiteRow(siteId)
    }
}
