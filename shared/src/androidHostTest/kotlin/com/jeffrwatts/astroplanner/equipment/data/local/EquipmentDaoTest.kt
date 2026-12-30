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

/** The DAO's real SQL on an in-memory database that starts as a new install does: with no setups. */
@RunWith(RobolectricTestRunner::class)
class EquipmentDaoTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(ApplicationProvider.getApplicationContext())
        .addCallback(PreloadDefaults())
        .build()
    private val dao = database.equipmentDao()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun newDatabaseHasNoSetupsAndNoSelection() = runTest {
        assertEquals(emptyList(), dao.observeSetups().first())
        assertNull(dao.observeSelectedSetupId().first())
    }

    @Test
    fun selectingAndDeletingTheSelectedSetupClearsTheSelection() = runTest {
        listOf("setup-c8" to "C8", "setup-redcat" to "RedCat 61", "setup-seestar" to "Seestar").forEach { (id, name) ->
            dao.insertSetup(EquipmentSetupEntity(id, name, name, 500.0, 1.0, "Camera", 3.76, 4000, 3000, updatedAtEpochMillis = 0))
        }
        val redCat = "setup-redcat"

        dao.selectSetup(redCat, updatedAt = 1)
        assertEquals(redCat, dao.observeSelectedSetupId().first())

        dao.deleteSetup(redCat, updatedAt = 2)
        assertNull(dao.observeSelectedSetupId().first())
        assertEquals(2, dao.observeSetups().first().size)
    }
}
