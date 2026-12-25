package com.jeffrwatts.astroplanner.mylist.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jeffrwatts.astroplanner.core.database.AstroPlannerDatabase
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSetupEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Instant

/** The repository over the DAO's real SQL, on an in-memory database. */
@RunWith(RobolectricTestRunner::class)
class MyListRepositoryTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(ApplicationProvider.getApplicationContext()).build()
    private val clock = object : Clock {
        var now = Instant.parse("2026-12-24T08:00:00Z")
        override fun now() = now
    }
    private val repository = DefaultMyListRepository(database.myListDao(), clock)
    private val framing = SavedFraming(centerRaDegrees = 209.5, centerDecDegrees = -40.2, cameraAngleDegrees = 135.0, flipHorizontal = true)

    private val testSetup = EquipmentSetupEntity(
        name = "Test", telescope = "Refractor", focalLengthMillimeters = 250.0, reducerFactor = 1.0,
        camera = "Camera", pixelSizeMicrometers = 3.76, widthPixels = 6248, heightPixels = 4176,
    )

    @After
    fun closeDatabase() = database.close()

    @Test
    fun itemsListTheLatestFirstWithTheirFraming() = runTest {
        val saved = assertIs<MyListSave.Saved>(repository.addObject("m51", "Whirlpool Galaxy"))
        clock.now = Instant.parse("2026-12-24T09:00:00Z")
        val framed = assertIs<MyListSave.Saved>(repository.addFraming("ngc5367", "NGC 5367 + CG 12", framing))

        assertEquals(
            listOf(
                MyListItem(framed.id, "NGC 5367 + CG 12", "ngc5367", null, framing, Instant.parse("2026-12-24T09:00:00Z")),
                MyListItem(saved.id, "Whirlpool Galaxy", "m51", null, null, Instant.parse("2026-12-24T08:00:00Z")),
            ),
            repository.observeItems().first(),
        )
        assertEquals(setOf("m51", "ngc5367"), repository.observeObjectIds().first())
    }

    @Test
    fun namesAreUniqueIgnoringCaseAndTrimmed() = runTest {
        assertIs<MyListSave.Saved>(repository.addObject("m51", "  Whirlpool  "))
        assertEquals(MyListSave.NameTaken, repository.addFraming("m51", "whirlpool", framing))
        assertEquals(MyListSave.NameEmpty, repository.addFraming("m51", "   ", framing))
        assertEquals("Whirlpool", repository.observeItems().first().single().name)
    }

    @Test
    fun anObjectIsSavedOnceButFramedAnyNumberOfTimes() = runTest {
        val first = assertIs<MyListSave.Saved>(repository.addObject("m51", "Whirlpool"))
        assertEquals(first, repository.addObject("m51", "Whirlpool again"), "saving it again returns the existing item")
        assertIs<MyListSave.Saved>(repository.addFraming("m51", "Whirlpool wide", framing))
        assertIs<MyListSave.Saved>(repository.addFraming("m51", "Whirlpool tight", framing.copy(cameraAngleDegrees = 90.0)))

        assertEquals(3, repository.observeItems().first().size)
    }

    @Test
    fun renamingKeepsNamesUnique() = runTest {
        val a = assertIs<MyListSave.Saved>(repository.addObject("m51", "Whirlpool"))
        assertIs<MyListSave.Saved>(repository.addObject("m42", "Orion"))

        assertEquals(MyListSave.NameTaken, repository.rename(a.id, "ORION"))
        assertEquals(MyListSave.Saved(a.id), repository.rename(a.id, "whirlpool"), "its own name in another case is fine")
        assertEquals("whirlpool", repository.observeItems().first().first { it.id == a.id }.name)
    }

    @Test
    fun deletingTheSetupKeepsTheItemWithoutIt() = runTest {
        val setupId = database.equipmentDao().insertSetup(
            testSetup,
        )
        val item = assertIs<MyListSave.Saved>(repository.addFraming("ngc5367", "CG 12", framing, equipmentSetupId = setupId))
        assertEquals(setupId, repository.observeItems().first().single().equipmentSetupId)

        database.equipmentDao().deleteSetup(setupId)

        val kept = repository.observeItems().first().single()
        assertEquals(item.id, kept.id)
        assertEquals(null, kept.equipmentSetupId)
        assertEquals(framing, kept.framing)
    }

    @Test
    fun equipmentCanBeSetAndClearedAndItemsRemoved() = runTest {
        val setupId = database.equipmentDao().insertSetup(
            testSetup,
        )
        val item = assertIs<MyListSave.Saved>(repository.addObject("m51", "Whirlpool"))

        repository.setEquipment(item.id, setupId)
        assertEquals(setupId, repository.observeItems().first().single().equipmentSetupId)
        repository.setEquipment(item.id, null)
        assertEquals(null, repository.observeItems().first().single().equipmentSetupId)

        repository.remove(item.id)
        assertEquals(emptyList(), repository.observeItems().first())
    }

    @Test
    fun restorePutsAnItemBackAsItWas() = runTest {
        val setupId = database.equipmentDao().insertSetup(testSetup)
        val saved = assertIs<MyListSave.Saved>(repository.addFraming("ngc5367", "NGC 5367 + CG 12", framing, setupId))
        val item = repository.observeItems().first().single()
        repository.remove(saved.id)

        clock.now = Instant.parse("2026-12-25T08:00:00Z")
        assertIs<MyListSave.Saved>(repository.restore(item))

        assertEquals(item.copy(id = 0), repository.observeItems().first().single().copy(id = 0))
    }

    @Test
    fun updateFramingChangesAFramingButNotAPlainItem() = runTest {
        val setupId = database.equipmentDao().insertSetup(testSetup)
        val plain = assertIs<MyListSave.Saved>(repository.addObject("ngc5367", "NGC 5367"))
        val framed = assertIs<MyListSave.Saved>(repository.addFraming("ngc5367", "NGC 5367 + CG 12", framing))
        val moved = SavedFraming(210.0, -40.0, 90.0, flipVertical = true)

        repository.updateFraming(framed.id, moved, setupId)
        repository.updateFraming(plain.id, moved, setupId)

        val items = repository.observeItems().first().associateBy { it.id }
        assertEquals(moved, items.getValue(framed.id).framing)
        assertEquals(setupId, items.getValue(framed.id).equipmentSetupId)
        assertEquals(null, items.getValue(plain.id).framing)
        assertEquals(null, items.getValue(plain.id).equipmentSetupId)
    }
}
