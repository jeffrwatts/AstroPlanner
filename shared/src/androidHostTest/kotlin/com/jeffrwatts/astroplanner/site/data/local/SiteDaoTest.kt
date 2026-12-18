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
        val id = dao.insertSite(site("Mauna Kea"))
        dao.selectSite(id)
        dao.recordFix(47.6, -122.3, 50.0, "America/Los_Angeles", 1_000L, accuracy = 800.0)

        val settings = dao.observeSettings().first()!!
        assertEquals(id, settings.selectedSiteId)
        assertEquals("America/Los_Angeles", settings.fixTimeZoneId)
    }

    @Test
    fun deletingSelectedSiteClearsSelection() = runTest {
        val id = dao.insertSite(site("Mauna Kea"))
        dao.selectSite(id)

        dao.deleteSite(id)

        assertNull(dao.observeSettings().first()!!.selectedSiteId)
        assertEquals(emptyList(), dao.observeSites().first())
    }

    @Test
    fun deletingAnotherSiteKeepsSelection() = runTest {
        val keep = dao.insertSite(site("Mauna Kea"))
        val other = dao.insertSite(site("Backyard"))
        dao.selectSite(keep)

        dao.deleteSite(other)

        assertEquals(keep, dao.observeSettings().first()!!.selectedSiteId)
    }

    @Test
    fun sitesAreSortedByNameIgnoringCase() = runTest {
        dao.insertSite(site("mauna Kea"))
        dao.insertSite(site("Backyard"))

        assertEquals(listOf("Backyard", "mauna Kea"), dao.observeSites().first().map { it.name })
    }

    private fun site(name: String) = ObservingSiteEntity(
        name = name,
        latitudeDegrees = 19.82,
        longitudeDegrees = -155.47,
        elevationMeters = 4205.0,
        timeZoneId = "Pacific/Honolulu",
    )
}
