package com.jeffrwatts.astroplanner.equipment.data.local

import androidx.sqlite.SQLiteConnection

/**
 * Setups every install starts with, from the manufacturers' published specifications. Users can
 * delete them like any other setup. Written as plain SQL because it runs while the database is
 * being created or migrated, before DAOs are usable.
 */
internal val PRESET_EQUIPMENT = listOf(
    EquipmentSetupEntity(
        name = "C8 with 0.63× reducer",
        telescope = "Celestron C8",
        focalLengthMillimeters = 2032.0,
        reducerFactor = 0.63,
        camera = "ZWO ASI 294MC Pro",
        pixelSizeMicrometers = 4.63,
        widthPixels = 4144,
        heightPixels = 2822,
    ),
    EquipmentSetupEntity(
        name = "RedCat 61",
        telescope = "William Optics RedCat 61",
        focalLengthMillimeters = 300.0,
        reducerFactor = 1.0,
        camera = "ZWO ASI 2600MC Duo",
        pixelSizeMicrometers = 3.76,
        widthPixels = 6248,
        heightPixels = 4176,
    ),
    EquipmentSetupEntity(
        name = "Seestar S30 Pro",
        telescope = "ZWO Seestar S30 Pro",
        focalLengthMillimeters = 160.0,
        reducerFactor = 1.0,
        camera = "Sony IMX585 (built in)",
        pixelSizeMicrometers = 2.9,
        widthPixels = 3840,
        heightPixels = 2160,
    ),
)

internal fun insertPresetEquipment(connection: SQLiteConnection) {
    for (setup in PRESET_EQUIPMENT) {
        connection.prepare(
            "INSERT INTO equipment_setups (name, telescope, focalLengthMillimeters, reducerFactor, camera, " +
                "pixelSizeMicrometers, widthPixels, heightPixels) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        ).use { statement ->
            statement.bindText(1, setup.name)
            statement.bindText(2, setup.telescope)
            statement.bindDouble(3, setup.focalLengthMillimeters)
            statement.bindDouble(4, setup.reducerFactor)
            statement.bindText(5, setup.camera)
            statement.bindDouble(6, setup.pixelSizeMicrometers)
            statement.bindLong(7, setup.widthPixels.toLong())
            statement.bindLong(8, setup.heightPixels.toLong())
            statement.step()
        }
    }
}
