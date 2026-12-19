package com.jeffrwatts.astroplanner.equipment.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "equipment_setups")
internal data class EquipmentSetupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val telescope: String,
    val focalLengthMillimeters: Double,
    val reducerFactor: Double,
    val camera: String,
    val pixelSizeMicrometers: Double,
    val widthPixels: Int,
    val heightPixels: Int,
)

/**
 * The single row ([id] = 0) holding which setup is selected, so the choice survives restarts.
 * Null, or a setup that no longer exists, means the first setup is used.
 */
@Entity(tableName = "equipment_settings")
internal data class EquipmentSettingsEntity(
    @PrimaryKey val id: Int = 0,
    val selectedSetupId: Long? = null,
)
