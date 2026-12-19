package com.jeffrwatts.astroplanner.equipment.data

import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentDao
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSetupEntity
import com.jeffrwatts.astroplanner.equipment.model.EquipmentSetup
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Equipment setups (telescope + camera) and which one framing calculations use. */
interface EquipmentRepository {
    /** Saved setups in the order they were added, and again whenever they change. */
    fun observeSetups(): Flow<List<EquipmentSetup>>

    /** The selected setup, else the first one; null only when every setup has been deleted. */
    fun observeActiveSetup(): Flow<EquipmentSetup?>

    suspend fun selectSetup(setupId: Long)

    /** Saves [setup] and returns its id. */
    suspend fun addSetup(setup: NewEquipmentSetup): Long

    /** Deletes a setup; if it was active, the first remaining setup becomes active. */
    suspend fun deleteSetup(setupId: Long)
}

internal class DefaultEquipmentRepository(private val dao: EquipmentDao) : EquipmentRepository {

    override fun observeSetups(): Flow<List<EquipmentSetup>> =
        dao.observeSetups().map { setups -> setups.map { it.toDomain() } }

    override fun observeActiveSetup(): Flow<EquipmentSetup?> =
        combine(observeSetups(), dao.observeSelectedSetupId()) { setups, selectedId ->
            setups.firstOrNull { it.id == selectedId } ?: setups.firstOrNull()
        }

    override suspend fun selectSetup(setupId: Long) = dao.selectSetup(setupId)

    override suspend fun addSetup(setup: NewEquipmentSetup): Long = dao.insertSetup(
        EquipmentSetupEntity(
            name = setup.name.trim(),
            telescope = setup.telescope.trim(),
            focalLengthMillimeters = setup.focalLengthMillimeters,
            reducerFactor = setup.reducerFactor,
            camera = setup.camera.trim(),
            pixelSizeMicrometers = setup.pixelSizeMicrometers,
            widthPixels = setup.widthPixels,
            heightPixels = setup.heightPixels,
        ),
    )

    override suspend fun deleteSetup(setupId: Long) = dao.deleteSetup(setupId)
}

private fun EquipmentSetupEntity.toDomain() = EquipmentSetup(
    id = id,
    name = name,
    telescope = telescope,
    focalLengthMillimeters = focalLengthMillimeters,
    reducerFactor = reducerFactor,
    camera = camera,
    pixelSizeMicrometers = pixelSizeMicrometers,
    widthPixels = widthPixels,
    heightPixels = heightPixels,
)
