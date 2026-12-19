package com.jeffrwatts.astroplanner.image.data.local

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

/** Runs the DAO's real SQL against an in-memory database (see DeepSkyObjectDaoTest on the driver). */
@RunWith(RobolectricTestRunner::class)
class ObjectImageDaoTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(
        ApplicationProvider.getApplicationContext(),
    ).build()
    private val dao = database.objectImageDao()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun observeFindsOneObjectsPhotoOrNull() = runTest {
        dao.insertAll(listOf(entity("m42"), entity("m31")))

        assertEquals("https://example.test/m31.jpg", dao.observe("m31").first()?.imageUrl)
        assertNull(dao.observe("m1").first())
    }

    @Test
    fun replaceAllRemovesPhotosMissingFromNewList() = runTest {
        dao.insertAll(listOf(entity("old"), entity("kept")))

        dao.replaceAll(listOf(entity("kept", thumbnail = "https://example.test/new-thumb.jpg"), entity("new")))

        val rows = dao.observeAll().first().sortedBy { it.objectId }
        assertEquals(listOf("kept", "new"), rows.map { it.objectId })
        assertEquals("https://example.test/new-thumb.jpg", rows.first().thumbnailUrl)
    }

    private fun entity(id: String, thumbnail: String = "https://example.test/$id-thumb.jpg") =
        ObjectImageEntity(objectId = id, imageUrl = "https://example.test/$id.jpg", thumbnailUrl = thumbnail)
}
