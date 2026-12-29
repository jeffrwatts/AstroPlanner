package com.jeffrwatts.astroplanner.equipment.data

import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentDao
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSetupEntity
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class DefaultEquipmentRepositoryTest {

    private val dao = FakeEquipmentDao()
    private val repository = DefaultEquipmentRepository(dao)

    private fun setup(name: String, focal: Double = 300.0) =
        NewEquipmentSetup(name, " Scope ", focal, 1.0, " Camera ", 3.76, 6248, 4176)

    @Test
    fun firstSetupIsActiveUntilAnotherIsSelected() = runTest {
        val first = repository.addSetup(setup("First"))
        val second = repository.addSetup(setup("Second"))

        assertEquals(first, repository.observeActiveSetup().first()?.id)

        repository.selectSetup(second)
        assertEquals(second, repository.observeActiveSetup().first()?.id)
    }

    @Test
    fun deletingTheActiveSetupFallsBackToTheFirst() = runTest {
        val first = repository.addSetup(setup("First"))
        val second = repository.addSetup(setup("Second"))
        repository.selectSetup(second)

        repository.deleteSetup(second)

        assertEquals(first, repository.observeActiveSetup().first()?.id)
        repository.deleteSetup(first)
        assertNull(repository.observeActiveSetup().first())
    }

    @Test
    fun savedSetupIsTrimmedAndComputesItsField() = runTest {
        repository.addSetup(setup("  RedCat  "))

        val saved = repository.observeSetups().first().single()
        assertEquals("RedCat", saved.name)
        assertEquals("Scope", saved.telescope)
        assertEquals("Camera", saved.camera)
        // 3.76 µm × 6248 px = 23.5 mm across at 300 mm: about 4.5°.
        assertEquals(4.48, saved.fieldOfView.widthDegrees, 0.01)
    }

    @Test
    fun invalidSetupsAreRejectedBeforeSaving() {
        assertFailsWith<IllegalArgumentException> { setup(" ") }
        assertFailsWith<IllegalArgumentException> { setup("Zero focal", focal = 0.0) }
    }
}

private class FakeEquipmentDao : EquipmentDao {
    private val setups = MutableStateFlow<List<EquipmentSetupEntity>>(emptyList())
    private val selected = MutableStateFlow<String?>(null)

    override fun observeSetups(): Flow<List<EquipmentSetupEntity>> = setups
    override suspend fun insertSetup(setup: EquipmentSetupEntity) {
        setups.value += setup
    }
    override fun observeSelectedSetupId(): Flow<String?> = selected
    override suspend fun selectSetup(setupId: String, updatedAt: Long) {
        selected.value = setupId
    }
    override suspend fun deleteSetupRow(setupId: String) {
        setups.value = setups.value.filterNot { it.id == setupId }
    }
    override suspend fun clearSelectionIf(setupId: String, updatedAt: Long) {
        if (selected.value == setupId) selected.value = null
    }
    override suspend fun clearFromPlans(setupId: String, updatedAt: Long) = Unit
    override suspend fun deleteSetup(setupId: String, updatedAt: Long) {
        clearSelectionIf(setupId, updatedAt)
        deleteSetupRow(setupId)
    }
}
