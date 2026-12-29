package com.jeffrwatts.astroplanner.equipment.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Saved equipment setups and the single selection row. */
@Dao
internal interface EquipmentDao {
    /** In the order they were added (SQLite's rowid), so the preset setups come first. */
    @Query("SELECT * FROM equipment_setups ORDER BY rowid")
    fun observeSetups(): Flow<List<EquipmentSetupEntity>>

    @Insert
    suspend fun insertSetup(setup: EquipmentSetupEntity)

    @Query("SELECT selectedSetupId FROM equipment_settings WHERE id = 0")
    fun observeSelectedSetupId(): Flow<String?>

    @Query(
        "INSERT OR REPLACE INTO equipment_settings (id, selectedSetupId, updatedAtEpochMillis) " +
            "VALUES (0, :setupId, :updatedAt)",
    )
    suspend fun selectSetup(setupId: String, updatedAt: Long)

    @Query("DELETE FROM equipment_setups WHERE id = :setupId")
    suspend fun deleteSetupRow(setupId: String)

    @Query(
        "UPDATE equipment_settings SET selectedSetupId = NULL, updatedAtEpochMillis = :updatedAt " +
            "WHERE id = 0 AND selectedSetupId = :setupId",
    )
    suspend fun clearSelectionIf(setupId: String, updatedAt: Long)

    /** Plans that used the setup lose it, and say so in their last-changed time. */
    @Query(
        "UPDATE object_plans SET equipmentSetupId = NULL, updatedAtEpochMillis = :updatedAt " +
            "WHERE equipmentSetupId = :setupId",
    )
    suspend fun clearFromPlans(setupId: String, updatedAt: Long)

    /**
     * Deletes a setup; if it was selected, the selection falls back to the first setup. Plans that
     * used it keep their bookmark and framing.
     */
    @Transaction
    suspend fun deleteSetup(setupId: String, updatedAt: Long) {
        clearSelectionIf(setupId, updatedAt)
        clearFromPlans(setupId, updatedAt)
        deleteSetupRow(setupId)
    }
}
