package com.jeffrwatts.astroplanner.site.data.local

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

/** A new database starts with the preloaded sites, and none of them is selected. */
@RunWith(RobolectricTestRunner::class)
class PreloadedSitesTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(ApplicationProvider.getApplicationContext())
        .addCallback(PreloadDefaults())
        .build()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun newDatabaseHasPreloadedSites() = runTest {
        val sites = database.siteDao().observeSites().first()

        assertEquals(listOf("Mauna Kea Visitor Center"), sites.map { it.name })
        assertEquals("Pacific/Honolulu", sites.single().timeZoneId)
        assertEquals(2804.0, sites.single().elevationMeters)
        assertEquals("preloaded-mauna-kea-visitor-center", sites.single().id)
        assertNull(database.siteDao().observeSettings().first())
    }
}
