package com.jeffrwatts.astroplanner.equipment.data.local

import androidx.sqlite.SQLiteConnection

/**
 * Setups every install starts with, from the manufacturers' published specifications. Users can
 * delete them like any other setup. Each has a fixed id, so the same preset on two devices is one
 * record when their data is merged (ADR 0039). Written as plain SQL because it runs while the
 * database is being created, before DAOs are usable.
 */
internal val PRESET_EQUIPMENT = listOf(
    EquipmentSetupEntity(
        id = "preset-c8-reducer",
        name = "C8 with 0.63× reducer",
        telescope = "Celestron C8",
        focalLengthMillimeters = 2032.0,
        reducerFactor = 0.63,
        camera = "ZWO ASI 294MC Pro",
        pixelSizeMicrometers = 4.63,
        widthPixels = 4144,
        heightPixels = 2822,
        updatedAtEpochMillis = 0,
    ),
    EquipmentSetupEntity(
        id = "preset-redcat-61",
        name = "RedCat 61",
        telescope = "William Optics RedCat 61",
        focalLengthMillimeters = 300.0,
        reducerFactor = 1.0,
        camera = "ZWO ASI 2600MC Duo",
        pixelSizeMicrometers = 3.76,
        widthPixels = 6248,
        heightPixels = 4176,
        updatedAtEpochMillis = 0,
    ),
    EquipmentSetupEntity(
        id = "preset-seestar-s30-pro",
        name = "Seestar S30 Pro",
        telescope = "ZWO Seestar S30 Pro",
        focalLengthMillimeters = 160.0,
        reducerFactor = 1.0,
        camera = "Sony IMX585 (built in)",
        pixelSizeMicrometers = 2.9,
        widthPixels = 3840,
        heightPixels = 2160,
        updatedAtEpochMillis = 0,
    ),
)

internal fun insertPresetEquipment(connection: SQLiteConnection) {
    for (setup in PRESET_EQUIPMENT) {
        connection.prepare(
            "INSERT INTO equipment_setups (id, name, telescope, focalLengthMillimeters, reducerFactor, camera, " +
                "pixelSizeMicrometers, widthPixels, heightPixels, updatedAtEpochMillis) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        ).use { statement ->
            statement.bindText(1, setup.id)
            statement.bindText(2, setup.name)
            statement.bindText(3, setup.telescope)
            statement.bindDouble(4, setup.focalLengthMillimeters)
            statement.bindDouble(5, setup.reducerFactor)
            statement.bindText(6, setup.camera)
            statement.bindDouble(7, setup.pixelSizeMicrometers)
            statement.bindLong(8, setup.widthPixels.toLong())
            statement.bindLong(9, setup.heightPixels.toLong())
            statement.bindLong(10, setup.updatedAtEpochMillis)
            statement.step()
        }
    }
}
