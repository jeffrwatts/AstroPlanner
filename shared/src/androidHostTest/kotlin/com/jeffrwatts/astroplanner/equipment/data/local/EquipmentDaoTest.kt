package com.jeffrwatts.astroplanner.equipment.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jeffrwatts.astroplanner.core.database.AstroPlannerDatabase
import com.jeffrwatts.astroplanner.core.database.PreloadDefaults
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The DAO's real SQL on an in-memory database that starts as a new install does. */
@RunWith(RobolectricTestRunner::class)
class EquipmentDaoTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(ApplicationProvider.getApplicationContext())
        .addCallback(PreloadDefaults())
        .build()
    private val dao = database.equipmentDao()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun newDatabaseHasThePresetSetupsInOrderAndNoSelection() = runTest {
        val setups = dao.observeSetups().first()

        assertEquals(listOf("C8 with 0.63× reducer", "RedCat 61", "Seestar S30 Pro"), setups.map { it.name })
        assertEquals(0.63, setups.first().reducerFactor)
        assertEquals(listOf(3840, 2160), setups.last().let { listOf(it.widthPixels, it.heightPixels) })
        assertNull(dao.observeSelectedSetupId().first())
        assertEquals(listOf("preset-c8-reducer", "preset-redcat-61", "preset-seestar-s30-pro"), setups.map { it.id })
    }

    @Test
    fun selectingAndDeletingTheSelectedSetupClearsTheSelection() = runTest {
        val redCat = dao.observeSetups().first()[1].id

        dao.selectSetup(redCat, updatedAt = 1)
        assertEquals(redCat, dao.observeSelectedSetupId().first())

        dao.deleteSetup(redCat, updatedAt = 2)
        assertNull(dao.observeSelectedSetupId().first())
        assertEquals(2, dao.observeSetups().first().size)
    }
}
