package com.jeffrwatts.astroplanner.plans.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.UnconfinedDispatchers
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.core.database.AstroPlannerDatabase
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSetupEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/** The repository over the DAO's real SQL, on an in-memory database. */
@RunWith(RobolectricTestRunner::class)
class ObjectPlanRepositoryTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(ApplicationProvider.getApplicationContext()).build()
    private var now = Instant.parse("2026-12-27T08:00:00Z")
    private val repository = DefaultObjectPlanRepository(database.objectPlanDao(), UnconfinedDispatchers, object : Clock { override fun now() = now })
    private val framing = SavedFraming(centerRaDegrees = 209.5, centerDecDegrees = -40.2, cameraAngleDegrees = 135.0)

    private val testSetup = EquipmentSetupEntity(
        id = "setup-test", name = "Test", telescope = "Refractor", focalLengthMillimeters = 250.0, reducerFactor = 1.0,
        camera = "Camera", pixelSizeMicrometers = 3.76, widthPixels = 6248, heightPixels = 4176, updatedAtEpochMillis = 0,
    )

    private suspend fun insertTestSetup(): String {
        database.equipmentDao().insertSetup(testSetup)
        return testSetup.id
    }

    @After
    fun closeDatabase() = database.close()

    private suspend fun plan(id: String) = repository.observePlans().first().firstOrNull { it.objectId == id }

    /** ADR 0041: the mapping behind each Flow runs off the collector's thread, which in the app is the main thread. */
    @Test
    fun flowsMapOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        val mainSafe = DefaultObjectPlanRepository(database.objectPlanDao(), recordingDispatchers(recording))
        val before1 = recording.dispatches
        mainSafe.observePlans().first()
        assertTrue(recording.dispatches > before1, "observePlans mapped on the collector's thread")
    }

    @Test
    fun bookmarkSetupAndFramingAreIndependent() = runTest {
        val setupId = insertTestSetup()

        repository.bookmark("m51")
        repository.setEquipment("ngc5367", setupId)
        repository.saveFraming("ngc5367", framing, null)

        assertEquals(ObjectPlan("m51", bookmarkedAt = now), plan("m51"))
        assertEquals(ObjectPlan("ngc5367", equipmentSetupId = setupId, framing = framing), plan("ngc5367"), "a null setup keeps the chosen one")
    }

    @Test
    fun removingTheBookmarkKeepsTheRestAndUndoRestoresTheDate() = runTest {
        repository.bookmark("m51", Instant.parse("2026-01-01T00:00:00Z"))
        repository.saveFraming("m51", framing, null)

        repository.removeBookmark("m51")
        assertEquals(ObjectPlan("m51", framing = framing), plan("m51"))

        repository.bookmark("m51", Instant.parse("2026-01-01T00:00:00Z"))
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), plan("m51")?.bookmarkedAt)
    }

    @Test
    fun aPlanWithNothingLeftIsDeleted() = runTest {
        val setupId = insertTestSetup()
        repository.bookmark("m51")
        repository.removeBookmark("m51")
        repository.saveFraming("m42", framing, setupId)
        repository.clearFraming("m42")
        assertEquals(listOf(ObjectPlan("m42", equipmentSetupId = setupId)), repository.observePlans().first())

        repository.setEquipment("m42", null)
        assertTrue(repository.observePlans().first().isEmpty())
    }

    @Test
    fun deletingASetupKeepsTheFraming() = runTest {
        val setupId = insertTestSetup()
        repository.saveFraming("m51", framing, setupId)

        database.equipmentDao().deleteSetup(setupId, updatedAt = 99)

        assertEquals(ObjectPlan("m51", framing = framing), plan("m51"))
        assertEquals(99, database.objectPlanDao().observeAll().first().single().updatedAtEpochMillis, "the plan changed")
    }

    @Test
    fun forgetRemovesEverything() = runTest {
        repository.bookmark("custom-arp-274")
        repository.saveFraming("custom-arp-274", framing, null)

        repository.forget("custom-arp-274")

        assertTrue(repository.observePlans().first().isEmpty())
    }

    @Test
    fun everyWriteMovesTheLastChangedTime() = runTest {
        suspend fun updatedAt() = database.objectPlanDao().observeAll().first().single().updatedAtEpochMillis
        val setupId = insertTestSetup()

        repository.bookmark("m51", Instant.parse("2026-01-01T00:00:00Z"))
        assertEquals(now.toEpochMilliseconds(), updatedAt(), "the time of the change, not the bookmark's date")

        now = Instant.parse("2026-12-28T08:00:00Z")
        repository.setEquipment("m51", setupId)
        assertEquals(now.toEpochMilliseconds(), updatedAt())

        now = Instant.parse("2026-12-29T08:00:00Z")
        repository.saveFraming("m51", framing, null)
        assertEquals(now.toEpochMilliseconds(), updatedAt())

        now = Instant.parse("2026-12-30T08:00:00Z")
        repository.removeBookmark("m51")
        assertEquals(now.toEpochMilliseconds(), updatedAt())
    }
}
