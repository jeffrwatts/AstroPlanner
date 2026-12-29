package com.jeffrwatts.astroplanner.site.data.local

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
import kotlin.test.assertNull

/** The DAO's real SQL, including the settings-row upserts and the delete fallback. */
@RunWith(RobolectricTestRunner::class)
class SiteDaoTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(
        ApplicationProvider.getApplicationContext(),
    ).build()
    private val dao = database.siteDao()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun settingsRowIsCreatedOnFirstWrite() = runTest {
        assertNull(dao.observeSettings().first())

        dao.recordFix(47.6, -122.3, 50.0, "America/Los_Angeles", 1_000L, accuracy = 800.0)

        val settings = dao.observeSettings().first()!!
        assertEquals(47.6, settings.fixLatitudeDegrees)
        assertEquals(800.0, settings.fixAccuracyMeters)
        assertNull(settings.selectedSiteId)
    }

    @Test
    fun selectionAndFixAreIndependent() = runTest {
        val id = dao.insertSite("Mauna Kea")
        dao.selectSite(id, updatedAt = 5)
        dao.recordFix(47.6, -122.3, 50.0, "America/Los_Angeles", 1_000L, accuracy = 800.0)

        val settings = dao.observeSettings().first()!!
        assertEquals(id, settings.selectedSiteId)
        assertEquals("America/Los_Angeles", settings.fixTimeZoneId)
        assertEquals(5, settings.updatedAtEpochMillis, "a fix is this device's own; it does not move the last-changed time")
    }

    @Test
    fun deletingSelectedSiteClearsSelection() = runTest {
        val id = dao.insertSite("Mauna Kea")
        dao.selectSite(id, updatedAt = 1)

        dao.deleteSite(id, updatedAt = 2)

        assertNull(dao.observeSettings().first()!!.selectedSiteId)
        assertEquals(2, dao.observeSettings().first()!!.updatedAtEpochMillis)
        assertEquals(emptyList(), dao.observeSites().first())
    }

    @Test
    fun deletingAnotherSiteKeepsSelection() = runTest {
        val keep = dao.insertSite("Mauna Kea")
        val other = dao.insertSite("Backyard")
        dao.selectSite(keep, updatedAt = 1)

        dao.deleteSite(other, updatedAt = 2)

        assertEquals(keep, dao.observeSettings().first()!!.selectedSiteId)
        assertEquals(1, dao.observeSettings().first()!!.updatedAtEpochMillis)
    }

    @Test
    fun sitesAreSortedByNameIgnoringCase() = runTest {
        dao.insertSite("mauna Kea")
        dao.insertSite("Backyard")

        assertEquals(listOf("Backyard", "mauna Kea"), dao.observeSites().first().map { it.name })
    }

    private suspend fun SiteDao.insertSite(name: String): String {
        val id = "site-$name"
        insertSite(
            ObservingSiteEntity(
                id = id,
                name = name,
                latitudeDegrees = 19.82,
                longitudeDegrees = -155.47,
                elevationMeters = 4205.0,
                timeZoneId = "Pacific/Honolulu",
                updatedAtEpochMillis = 0,
            ),
        )
        return id
    }
}
