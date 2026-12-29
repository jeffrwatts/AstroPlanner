package com.jeffrwatts.astroplanner.backup.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectEntity
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSettingsEntity
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSetupEntity
import com.jeffrwatts.astroplanner.photometry.data.local.AddedTargetEntity
import com.jeffrwatts.astroplanner.plans.data.local.ObjectPlanEntity
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesEntity
import com.jeffrwatts.astroplanner.site.data.local.ObservingSiteEntity
import com.jeffrwatts.astroplanner.site.data.local.SiteSettingsEntity

/** A selection (site or setup) with its last-changed time; a null [id] is the default choice. */
internal data class SelectionRow(val id: String?, val updatedAtEpochMillis: Long)

/** Everything the user entered, as rows of the user-data tables (ADR 0039). */
internal data class UserDataRows(
    val sites: List<ObservingSiteEntity> = emptyList(),
    val selectedSite: SelectionRow? = null,
    val setups: List<EquipmentSetupEntity> = emptyList(),
    val selectedSetup: SelectionRow? = null,
    val preferences: ObservingPreferencesEntity? = null,
    val plans: List<ObjectPlanEntity> = emptyList(),
    val savedObjects: List<CustomObjectEntity> = emptyList(),
    val photometryTargets: List<AddedTargetEntity> = emptyList(),
)

/**
 * Reads and writes all of the user's data at once, for Export / Import (#163). Each write is one
 * transaction, so a failed import leaves the data as it was. The device's last position in
 * `site_settings` is never read or written here: it belongs to the device.
 */
@Dao
internal interface UserDataDao {
    @Query("SELECT * FROM observing_sites ORDER BY rowid") suspend fun sites(): List<ObservingSiteEntity>
    @Query("SELECT * FROM site_settings WHERE id = 0") suspend fun siteSettings(): SiteSettingsEntity?
    @Query("SELECT * FROM equipment_setups ORDER BY rowid") suspend fun setups(): List<EquipmentSetupEntity>
    @Query("SELECT * FROM equipment_settings WHERE id = 0") suspend fun equipmentSettings(): EquipmentSettingsEntity?
    @Query("SELECT * FROM observing_preferences WHERE id = 0") suspend fun preferences(): ObservingPreferencesEntity?
    @Query("SELECT * FROM object_plans") suspend fun plans(): List<ObjectPlanEntity>
    @Query("SELECT * FROM custom_objects") suspend fun savedObjects(): List<CustomObjectEntity>
    @Query("SELECT * FROM added_targets ORDER BY addedAtEpochMillis") suspend fun photometryTargets(): List<AddedTargetEntity>

    @Upsert suspend fun upsertSites(rows: List<ObservingSiteEntity>)
    @Upsert suspend fun upsertSetups(rows: List<EquipmentSetupEntity>)
    @Upsert suspend fun upsertPreferences(row: ObservingPreferencesEntity)
    @Upsert suspend fun upsertPlans(rows: List<ObjectPlanEntity>)
    @Upsert suspend fun upsertSavedObjects(rows: List<CustomObjectEntity>)
    @Upsert suspend fun upsertPhotometryTargets(rows: List<AddedTargetEntity>)

    @Query("INSERT OR IGNORE INTO site_settings (id) VALUES (0)") suspend fun ensureSiteSettingsRow()
    @Query("UPDATE site_settings SET selectedSiteId = :id, updatedAtEpochMillis = :updatedAt WHERE id = 0")
    suspend fun setSelectedSite(id: String?, updatedAt: Long)
    @Query("INSERT OR REPLACE INTO equipment_settings (id, selectedSetupId, updatedAtEpochMillis) VALUES (0, :id, :updatedAt)")
    suspend fun setSelectedSetup(id: String?, updatedAt: Long)

    @Query("DELETE FROM object_plans") suspend fun deletePlans()
    @Query("DELETE FROM observing_sites") suspend fun deleteSites()
    @Query("DELETE FROM equipment_setups") suspend fun deleteSetups()
    @Query("DELETE FROM observing_preferences") suspend fun deletePreferences()
    @Query("DELETE FROM custom_objects") suspend fun deleteSavedObjects()
    @Query("UPDATE site_settings SET selectedSiteId = NULL, updatedAtEpochMillis = 0 WHERE id = 0") suspend fun clearSelectedSite()
    @Query("DELETE FROM equipment_settings") suspend fun deleteEquipmentSettings()

    /** Not a plain delete-all: a target kept by the import keeps its downloaded chart (`target_details` cascades). */
    @Query("DELETE FROM added_targets WHERE targetId NOT IN (:keep)")
    suspend fun deletePhotometryTargetsExcept(keep: List<String>)

    @Transaction
    suspend fun readAll(): UserDataRows {
        val siteSettings = siteSettings()
        val equipmentSettings = equipmentSettings()
        return UserDataRows(
            sites = sites(),
            selectedSite = siteSettings?.let { SelectionRow(it.selectedSiteId, it.updatedAtEpochMillis) },
            setups = setups(),
            selectedSetup = equipmentSettings?.let { SelectionRow(it.selectedSetupId, it.updatedAtEpochMillis) },
            preferences = preferences(),
            plans = plans(),
            savedObjects = savedObjects(),
            photometryTargets = photometryTargets(),
        )
    }

    /** Makes the user's data exactly [rows]. */
    @Transaction
    suspend fun replaceAll(rows: UserDataRows) {
        deletePlans()
        deleteSites()
        deleteSetups()
        deletePreferences()
        deleteSavedObjects()
        clearSelectedSite()
        deleteEquipmentSettings()
        deletePhotometryTargetsExcept(rows.photometryTargets.map { it.targetId })
        write(withValidReferences(rows, siteIds = rows.sites.map { it.id }.toSet(), setupIds = rows.setups.map { it.id }.toSet()))
    }

    /**
     * Adds what [incoming] has and this device lacks, and replaces a record or choice where
     * [incoming]'s copy changed later. Nothing here is deleted. Returns what was written.
     */
    @Transaction
    suspend fun merge(incoming: UserDataRows): UserDataRows {
        val existing = readAll()
        val newer = newerThan(existing, incoming)
        val siteIds = (existing.sites + newer.sites).map { it.id }.toSet()
        val setupIds = (existing.setups + newer.setups).map { it.id }.toSet()
        val checked = withValidReferences(newer, siteIds, setupIds)
        write(checked)
        return checked
    }

    private suspend fun write(rows: UserDataRows) {
        upsertSites(rows.sites)
        upsertSetups(rows.setups)
        upsertPlans(rows.plans)
        upsertSavedObjects(rows.savedObjects)
        upsertPhotometryTargets(rows.photometryTargets)
        rows.preferences?.let { upsertPreferences(it) }
        rows.selectedSite?.let {
            ensureSiteSettingsRow()
            setSelectedSite(it.id, it.updatedAtEpochMillis)
        }
        rows.selectedSetup?.let { setSelectedSetup(it.id, it.updatedAtEpochMillis) }
    }
}

/** The records and choices of [incoming] that this device lacks or has an older copy of. */
internal fun newerThan(existing: UserDataRows, incoming: UserDataRows): UserDataRows {
    fun <T> List<T>.newer(existingRows: List<T>, key: (T) -> String, time: (T) -> Long): List<T> {
        val times = existingRows.associate { key(it) to time(it) }
        return filter { row -> times[key(row)]?.let { time(row) > it } ?: true }
    }
    fun SelectionRow?.newer(existingRow: SelectionRow?): SelectionRow? =
        this?.takeIf { existingRow == null || it.updatedAtEpochMillis > existingRow.updatedAtEpochMillis }
    return UserDataRows(
        sites = incoming.sites.newer(existing.sites, { it.id }, { it.updatedAtEpochMillis }),
        selectedSite = incoming.selectedSite.newer(existing.selectedSite),
        setups = incoming.setups.newer(existing.setups, { it.id }, { it.updatedAtEpochMillis }),
        selectedSetup = incoming.selectedSetup.newer(existing.selectedSetup),
        preferences = incoming.preferences?.takeIf { p ->
            existing.preferences.let { it == null || p.updatedAtEpochMillis > it.updatedAtEpochMillis }
        },
        plans = incoming.plans.newer(existing.plans, { it.objectId }, { it.updatedAtEpochMillis }),
        savedObjects = incoming.savedObjects.newer(existing.savedObjects, { it.objectId }, { it.updatedAtEpochMillis }),
        photometryTargets = incoming.photometryTargets.newer(existing.photometryTargets, { it.targetId }, { it.updatedAtEpochMillis }),
    )
}

/** A plan's setup or a selection that names a record not in [siteIds] / [setupIds] falls back to none. */
internal fun withValidReferences(rows: UserDataRows, siteIds: Set<String>, setupIds: Set<String>): UserDataRows = rows.copy(
    plans = rows.plans.map { plan ->
        if (plan.equipmentSetupId != null && plan.equipmentSetupId !in setupIds) plan.copy(equipmentSetupId = null) else plan
    },
    selectedSite = rows.selectedSite?.let { if (it.id != null && it.id !in siteIds) it.copy(id = null) else it },
    selectedSetup = rows.selectedSetup?.let { if (it.id != null && it.id !in setupIds) it.copy(id = null) else it },
)
