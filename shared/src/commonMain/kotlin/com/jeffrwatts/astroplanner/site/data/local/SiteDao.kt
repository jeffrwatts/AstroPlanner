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
    suspend fun insertSite(site: ObservingSiteEntity)

    @Query("SELECT * FROM site_settings WHERE id = 0")
    fun observeSettings(): Flow<SiteSettingsEntity?>

    @Query("INSERT OR IGNORE INTO site_settings (id) VALUES (0)")
    suspend fun ensureSettingsRow()

    @Query("UPDATE site_settings SET selectedSiteId = :siteId, updatedAtEpochMillis = :updatedAt WHERE id = 0")
    suspend fun setSelectedSiteIdRow(siteId: String?, updatedAt: Long)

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
    suspend fun deleteSiteRow(siteId: String)

    @Query(
        "UPDATE site_settings SET selectedSiteId = NULL, updatedAtEpochMillis = :updatedAt " +
            "WHERE id = 0 AND selectedSiteId = :siteId",
    )
    suspend fun clearSelectionIf(siteId: String, updatedAt: Long)

    /** Selects a saved site, or the device location when [siteId] is null. */
    @Transaction
    suspend fun selectSite(siteId: String?, updatedAt: Long) {
        ensureSettingsRow()
        setSelectedSiteIdRow(siteId, updatedAt)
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
    suspend fun deleteSite(siteId: String, updatedAt: Long) {
        clearSelectionIf(siteId, updatedAt)
        deleteSiteRow(siteId)
    }
}
