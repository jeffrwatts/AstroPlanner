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

/** The DAO's real SQL against an in-memory database (platform SQLite from Robolectric). */
@RunWith(RobolectricTestRunner::class)
class PhotometryDaoTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(ApplicationProvider.getApplicationContext()).build()
    private val dao = database.photometryDao()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun replaceAllKeepsThePublishedOrderAndDropsWhatIsGone() = runTest {
        dao.replaceAll(listOf(target("old", 0)), listOf(star("old", "000-AAA-001", 0)))

        dao.replaceAll(
            listOf(target("sa98", 1), target("mpuma", 0)),
            listOf(star("sa98", "000-BBB-002", 1), star("sa98", "000-BBB-001", 0), star("mpuma", "000-BBB-001", 0)),
        )

        assertEquals(listOf("mpuma", "sa98"), dao.observeTargets().first().map { it.targetId })
        assertEquals(listOf("000-BBB-001", "000-BBB-002"), dao.observeComparisonStars("sa98").first().map { it.auid })
        assertEquals(emptyList(), dao.observeComparisonStars("old").first())
    }

    private fun target(id: String, position: Int) = PhotometryTargetEntity(
        targetId = id, displayName = id, kind = "variable", raHours = 1.0, decDegrees = 2.0, frameArcmin = 30,
        auid = null, vsxOid = null, variableType = null, magnitudeBright = null, magnitudeFaint = null, magnitudeBand = null,
        periodDays = null, periodUncertaintyDays = null, epochHjd = null, epochKind = null, chartId = "X1", position = position,
    )

    private fun star(targetId: String, auid: String, position: Int) =
        ComparisonStarEntity(targetId, auid, 1.0, 2.0, "100", "[]", position)
}
