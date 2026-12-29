package com.jeffrwatts.astroplanner.equipment.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A saved setup. [id] is a random UUID, or a fixed id for a preset (ADR 0039).
 * [updatedAtEpochMillis] moves on every write, so a merge can keep the newer copy.
 */
@Entity(tableName = "equipment_setups")
internal data class EquipmentSetupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val telescope: String,
    val focalLengthMillimeters: Double,
    val reducerFactor: Double,
    val camera: String,
    val pixelSizeMicrometers: Double,
    val widthPixels: Int,
    val heightPixels: Int,
    val updatedAtEpochMillis: Long,
)

/**
 * The single row ([id] = 0) holding which setup is selected, so the choice survives restarts.
 * Null, or a setup that no longer exists, means the first setup is used.
 */
@Entity(tableName = "equipment_settings")
internal data class EquipmentSettingsEntity(
    @PrimaryKey val id: Int = 0,
    val selectedSetupId: String? = null,
    @ColumnInfo(defaultValue = "0") val updatedAtEpochMillis: Long = 0,
)
