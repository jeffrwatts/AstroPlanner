package com.jeffrwatts.astroplanner.hidden.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jeffrwatts.astroplanner.core.database.AstroPlannerDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

/** The repository over the DAO's real SQL, on an in-memory database. */
@RunWith(RobolectricTestRunner::class)
class HiddenObjectRepositoryTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(ApplicationProvider.getApplicationContext()).build()
    private val clock = object : Clock {
        var now = Instant.parse("2026-12-24T08:00:00Z")
        override fun now() = now
    }
    private val repository = DefaultHiddenObjectRepository(database.hiddenObjectDao(), clock)

    @After
    fun closeDatabase() = database.close()

    @Test
    fun hiddenObjectsListTheLatestFirst() = runTest {
        repository.hide("m40")
        clock.now = Instant.parse("2026-12-24T09:00:00Z")
        repository.hide("jupiter")

        assertEquals(
            listOf(HiddenObject("jupiter", Instant.parse("2026-12-24T09:00:00Z")), HiddenObject("m40", Instant.parse("2026-12-24T08:00:00Z"))),
            repository.observeHidden().first(),
        )
        assertEquals(setOf("m40", "jupiter"), repository.observeHiddenIds().first())
    }

    @Test
    fun hidingAgainKeepsTheFirstTime() = runTest {
        repository.hide("m40")
        clock.now = Instant.parse("2026-12-25T08:00:00Z")
        repository.hide("m40")

        assertEquals(listOf(HiddenObject("m40", Instant.parse("2026-12-24T08:00:00Z"))), repository.observeHidden().first())
    }

    @Test
    fun unhidingOneLeavesTheRestAndUnhideAllClears() = runTest {
        repository.hide("m40")
        repository.hide("ngc5218")
        repository.hide("custom-ugc1810")

        repository.unhide("ngc5218")
        assertEquals(setOf("m40", "custom-ugc1810"), repository.observeHiddenIds().first())

        repository.unhideAll()
        assertEquals(emptySet(), repository.observeHiddenIds().first())
    }
}
