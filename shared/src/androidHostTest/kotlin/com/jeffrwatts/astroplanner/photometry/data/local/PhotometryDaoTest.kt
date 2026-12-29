package com.jeffrwatts.astroplanner.photometry.data.local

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

/** The DAO's real SQL against an in-memory database (platform SQLite from Robolectric), foreign keys on. */
@RunWith(RobolectricTestRunner::class)
class PhotometryDaoTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(ApplicationProvider.getApplicationContext()).build()
    private val dao = database.photometryDao()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun theTabListsAddedEntriesInTheOrderAddedWithDetailsOnceFetched() = runTest {
        dao.replaceIndex(listOf(entry("vsx1"), entry("sa95", "standard_field"), entry("vsx2")), PhotometryIndexInfoEntity(vsxVersion = "v", downloadedAtEpochMillis = 1))
        dao.insertAdded(AddedTargetEntity("sa95", 2, updatedAtEpochMillis = 2))
        dao.insertAdded(AddedTargetEntity("vsx1", 1, updatedAtEpochMillis = 1))

        dao.replaceDetails(TargetDetailsEntity("vsx1", "X1", "000-AAA-001", "2027-01-15"), listOf(star("vsx1", "000-BBB-002", 1), star("vsx1", "000-BBB-001", 0)))

        val added = dao.observeAdded().first()
        assertEquals(listOf("vsx1", "sa95"), added.map { it.entry.targetId })
        assertEquals("X1", added[0].chartId)
        assertNull(added[1].chartId)
        assertEquals(listOf("000-BBB-001", "000-BBB-002"), dao.observeComparisonStars("vsx1").first().map { it.auid })
        assertNull(dao.observeEntry("vsx2").first()!!.chartId, "an entry not added opens without details")
    }

    @Test
    fun removingATargetTakesItsDetailsAndStars() = runTest {
        dao.replaceIndex(listOf(entry("vsx1")), PhotometryIndexInfoEntity(vsxVersion = "v", downloadedAtEpochMillis = 1))
        dao.insertAdded(AddedTargetEntity("vsx1", 1, updatedAtEpochMillis = 1))
        dao.replaceDetails(TargetDetailsEntity("vsx1", "X1", null, "2027-01-15"), listOf(star("vsx1", "000-BBB-001", 0)))

        dao.deleteAdded("vsx1")

        assertEquals(emptyList(), dao.observeComparisonStars("vsx1").first())
        assertNull(dao.observeEntry("vsx1").first()!!.chartId)
    }

    @Test
    fun detailsForATargetRemovedMeanwhileAreDropped() = runTest {
        dao.replaceDetails(TargetDetailsEntity("vsx1", "X1", null, "2027-01-15"), listOf(star("vsx1", "000-BBB-001", 0)))

        assertEquals(emptyList(), dao.observeComparisonStars("vsx1").first())
    }

    @Test
    fun aNewIndexKeepsAddedTargetsAndTheirDetails() = runTest {
        dao.replaceIndex(listOf(entry("vsx1")), PhotometryIndexInfoEntity(vsxVersion = "v1", downloadedAtEpochMillis = 1))
        dao.insertAdded(AddedTargetEntity("vsx1", 1, updatedAtEpochMillis = 1))
        dao.replaceDetails(TargetDetailsEntity("vsx1", "X1", null, "2027-01-15"), emptyList())

        dao.replaceIndex(listOf(entry("vsx1"), entry("vsx3")), PhotometryIndexInfoEntity(vsxVersion = "v2", downloadedAtEpochMillis = 2))

        assertEquals("X1", dao.observeAdded().first().single().chartId)
        assertEquals("v2", dao.indexInfo()?.vsxVersion)
    }

    @Test
    fun searchFiltersByKindAndPutsNamesStartingWithTheKeyFirst() = runTest {
        dao.replaceIndex(
            listOf(entry("vsx1", name = "XY Sa95"), entry("sa95", "standard_field", name = "SA 95"), entry("sa950", "standard_field", name = "SA 950")),
            PhotometryIndexInfoEntity(vsxVersion = "v", downloadedAtEpochMillis = 1),
        )

        assertEquals(listOf("sa95", "sa950", "vsx1"), dao.search("sa95", null, 10).map { it.targetId })
        assertEquals(listOf("vsx1"), dao.search("sa95", "variable", 10).map { it.targetId })
        assertEquals(listOf("sa95", "sa950"), dao.entriesOfKind("standard_field").map { it.targetId }.sorted())
    }

    private fun entry(id: String, kind: String = "variable", name: String = id) = PhotometryIndexEntity(
        targetId = id, kind = kind, displayName = name, searchKey = name.lowercase().filter { it.isLetterOrDigit() },
        raHours = 1.0, decDegrees = 2.0, frameArcmin = 30, vsxOid = null, variableType = null, magnitudeBright = null,
        magnitudeFaint = null, magnitudeBand = null, periodDays = null, periodUncertaintyDays = null, epochHjd = null, epochKind = null,
    )

    private fun star(targetId: String, auid: String, position: Int) = ComparisonStarEntity(targetId, auid, 1.0, 2.0, "100", "[]", position)
}
