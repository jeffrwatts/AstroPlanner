package com.jeffrwatts.astroplanner.equipment.data

import com.jeffrwatts.astroplanner.equipment.model.EquipmentSetup
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/** In-memory equipment for ViewModel tests, with the same active-setup fallback as the real one. */
internal class FakeEquipmentRepository : EquipmentRepository {
    val setups = MutableStateFlow<List<EquipmentSetup>>(emptyList())
    private val selectedId = MutableStateFlow<String?>(null)
    private var nextId = 1L

    override fun observeSetups(): Flow<List<EquipmentSetup>> = setups

    override fun observeActiveSetup(): Flow<EquipmentSetup?> =
        combine(setups, selectedId) { all, id -> all.firstOrNull { it.id == id } ?: all.firstOrNull() }

    override suspend fun selectSetup(setupId: String) {
        selectedId.value = setupId
    }

    override suspend fun addSetup(setup: NewEquipmentSetup): String {
        val id = (nextId++).toString()
        setups.value += EquipmentSetup(
            id, setup.name, setup.telescope, setup.focalLengthMillimeters, setup.reducerFactor, setup.camera,
            setup.pixelSizeMicrometers, setup.widthPixels, setup.heightPixels,
        )
        return id
    }

    override suspend fun deleteSetup(setupId: String) {
        if (selectedId.value == setupId) selectedId.value = null
        setups.value = setups.value.filterNot { it.id == setupId }
    }
}
