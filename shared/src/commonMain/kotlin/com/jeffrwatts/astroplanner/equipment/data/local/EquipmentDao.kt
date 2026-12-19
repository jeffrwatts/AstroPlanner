package com.jeffrwatts.astroplanner.equipment.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Saved equipment setups and the single selection row. */
@Dao
internal interface EquipmentDao {
    /** In the order they were added, so the preset setups come first. */
    @Query("SELECT * FROM equipment_setups ORDER BY id")
    fun observeSetups(): Flow<List<EquipmentSetupEntity>>

    @Insert
    suspend fun insertSetup(setup: EquipmentSetupEntity): Long

    @Query("SELECT selectedSetupId FROM equipment_settings WHERE id = 0")
    fun observeSelectedSetupId(): Flow<Long?>

    @Query("INSERT OR REPLACE INTO equipment_settings (id, selectedSetupId) VALUES (0, :setupId)")
    suspend fun selectSetup(setupId: Long)

    @Query("DELETE FROM equipment_setups WHERE id = :setupId")
    suspend fun deleteSetupRow(setupId: Long)

    @Query("UPDATE equipment_settings SET selectedSetupId = NULL WHERE id = 0 AND selectedSetupId = :setupId")
    suspend fun clearSelectionIf(setupId: Long)

    /** Deletes a setup; if it was selected, the selection falls back to the first setup. */
    @Transaction
    suspend fun deleteSetup(setupId: Long) {
        clearSelectionIf(setupId)
        deleteSetupRow(setupId)
    }
}
