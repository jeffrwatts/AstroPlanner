package com.jeffrwatts.astroplanner.catalog.data.local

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

/**
 * Runs the DAO's real SQL against an in-memory database. Uses the platform SQLite that Robolectric
 * provides: the bundled driver ships native code built for Android devices only, not for the
 * machine running host tests.
 */
@RunWith(RobolectricTestRunner::class)
class DeepSkyObjectDaoTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(
        ApplicationProvider.getApplicationContext(),
    ).build()
    private val dao = database.deepSkyObjectDao()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun observeAllSortsByNameIgnoringCase() = runTest {
        dao.insertAll(listOf(entity("b", "beta"), entity("a", "Alpha"), entity("c", "Gamma")))

        assertEquals(listOf("Alpha", "beta", "Gamma"), dao.observeAll().first().map { it.displayName })
    }

    @Test
    fun replaceAllRemovesObjectsMissingFromNewCatalog() = runTest {
        dao.insertAll(listOf(entity("old", "Old")))

        dao.replaceAll(listOf(entity("new", "New", constellation = null)))

        val rows = dao.observeAll().first()
        assertEquals(listOf("new"), rows.map { it.objectId })
        assertEquals(null, rows.single().constellation)
    }

    private fun entity(id: String, name: String, constellation: String? = "Orion") = DeepSkyObjectEntity(
        objectId = id,
        displayName = name,
        raHours = 5.5,
        decDegrees = -5.4,
        type = "nebula",
        subType = "Emission Nebula",
        constellation = constellation,
    )
}
