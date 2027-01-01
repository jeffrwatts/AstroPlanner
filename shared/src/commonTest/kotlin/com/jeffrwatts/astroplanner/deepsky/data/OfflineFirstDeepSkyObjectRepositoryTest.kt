package com.jeffrwatts.astroplanner.deepsky.data

import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.UnconfinedDispatchers
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectEntity
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectEntity
import com.jeffrwatts.astroplanner.deepsky.data.network.DeepSkyObjectNetworkDataSource
import com.jeffrwatts.astroplanner.deepsky.data.network.NetworkDeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OfflineFirstDeepSkyObjectRepositoryTest {

    private val network = FakeNetworkDataSource()
    private val dao = FakeDeepSkyObjectDao()
    private val customDao = FakeCustomObjectDao()
    private val repository = OfflineFirstDeepSkyObjectRepository(network, dao, customDao, UnconfinedDispatchers)

    private val arp273 = FoundObject("UGC 1810", listOf("Arp 273"), 2.358, 39.38, ObjectType.GALAXY, "Interacting Galaxies", "Andromeda", "sesame", null, frameArcmin = 30)

    /** ADR 0041: the mapping behind each Flow runs off the collector's thread, which in the app is the main thread. */
    @Test
    fun flowsMapOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        val mainSafe = OfflineFirstDeepSkyObjectRepository(network, dao, customDao, recordingDispatchers(recording))
        val before1 = recording.dispatches
        mainSafe.observeDeepSkyObjects().first()
        assertTrue(recording.dispatches > before1, "observeDeepSkyObjects mapped on the collector's thread")
    }

    @Test
    fun savedObjectsJoinTheCatalogAndSurviveARefresh() = runTest {
        network.result = { listOf(feedEntry("m31", "Andromeda Galaxy", type = "galaxy")) }
        repository.refresh()

        val id = repository.saveCustomObject(arp273, "  Rose Galaxy ")
        repository.refresh()

        assertEquals("custom-ugc1810", id)
        val objects = repository.observeDeepSkyObjects().first()
        assertEquals(listOf("Andromeda Galaxy", "Rose Galaxy"), objects.map { it.name })
        val saved = objects.single { it.isCustom }
        assertEquals("UGC 1810", saved.designation)
        assertEquals(ObjectType.GALAXY, saved.type)
        assertEquals("And", saved.constellationAbbreviation)
        assertEquals(30, saved.frameArcmin, "its pictures are found by the naming rule, as a catalog object's")
    }

    @Test
    fun savingAgainRenamesAndABlankNameFallsBackToTheDesignation() = runTest {
        repository.saveCustomObject(arp273, "Rose Galaxy")
        repository.saveCustomObject(arp273, " ")
        assertEquals(listOf("UGC 1810"), repository.observeDeepSkyObjects().first().map { it.name })
    }

    @Test
    fun onlySavedObjectsCanBeRemoved() = runTest {
        network.result = { listOf(feedEntry("m31", "Andromeda Galaxy")) }
        repository.refresh()
        val id = repository.saveCustomObject(arp273, "Rose Galaxy")

        repository.removeCustomObject("m31")
        repository.removeCustomObject(id)

        assertEquals(listOf("m31"), repository.observeDeepSkyObjects().first().map { it.id })
        assertTrue(customDao.deleted.none { it == "m31" })
    }

    @Test
    fun refreshStoresFeedAndEmitsDomainModels() = runTest {
        network.result = { listOf(feedEntry("m31", "Andromeda Galaxy", type = "galaxy")) }

        val result = repository.refresh()

        assertEquals(RefreshResult.Success(itemCount = 1), result)
        val objects = repository.observeDeepSkyObjects().first()
        assertEquals("Andromeda Galaxy", objects.single().name)
        assertEquals(ObjectType.GALAXY, objects.single().type)
    }

    @Test
    fun refreshReplacesPreviousObjects() = runTest {
        network.result = { listOf(feedEntry("a", "A"), feedEntry("b", "B")) }
        repository.refresh()
        network.result = { listOf(feedEntry("c", "C")) }

        repository.refresh()

        assertEquals(listOf("c"), repository.observeDeepSkyObjects().first().map { it.id })
    }

    @Test
    fun networkFailureKeepsCachedObjects() = runTest {
        network.result = { listOf(feedEntry("m42", "Orion Nebula")) }
        repository.refresh()
        network.result = { throw IOException("offline") }

        val result = repository.refresh()

        assertEquals(RefreshResult.Failure(RefreshError.NETWORK), result)
        assertEquals(listOf("m42"), repository.observeDeepSkyObjects().first().map { it.id })
    }

    @Test
    fun unreadableFeedIsInvalidData() = runTest {
        network.result = { throw SerializationException("bad json") }

        assertEquals(RefreshResult.Failure(RefreshError.INVALID_DATA), repository.refresh())
    }

    @Test
    fun unknownFeedTypeMapsToOther() = runTest {
        network.result = { listOf(feedEntry("q", "Quasar", type = "quasar")) }
        repository.refresh()

        assertEquals(ObjectType.OTHER, repository.observeDeepSkyObjects().first().single().type)
    }

    private fun feedEntry(id: String, name: String, type: String = "nebula") = NetworkDeepSkyObject(
        id = id,
        name = name,
        raHours = 5.5,
        decDegrees = -5.0,
        type = type,
        subType = "Test",
    )
}

private class FakeNetworkDataSource : DeepSkyObjectNetworkDataSource {
    var result: () -> List<NetworkDeepSkyObject> = { emptyList() }
    override suspend fun fetchDeepSkyObjects() = result()
}

private class FakeDeepSkyObjectDao : DeepSkyObjectDao {
    private val rows = MutableStateFlow<List<DeepSkyObjectEntity>>(emptyList())

    override fun observeAll(): Flow<List<DeepSkyObjectEntity>> = rows
    override suspend fun insertAll(entities: List<DeepSkyObjectEntity>) {
        rows.value = (rows.value + entities).sortedBy { it.displayName.lowercase() }
    }
    override suspend fun deleteAll() {
        rows.value = emptyList()
    }
    override suspend fun replaceAll(entities: List<DeepSkyObjectEntity>) {
        rows.value = entities.sortedBy { it.displayName.lowercase() }
    }
}

private class FakeCustomObjectDao : CustomObjectDao {
    private val rows = MutableStateFlow<List<CustomObjectEntity>>(emptyList())
    val deleted = mutableListOf<String>()

    override fun observeAll(): Flow<List<CustomObjectEntity>> = rows
    override suspend fun upsert(entity: CustomObjectEntity) {
        rows.value = rows.value.filterNot { it.objectId == entity.objectId } + entity
    }
    override suspend fun delete(objectId: String) {
        deleted += objectId
        rows.value = rows.value.filterNot { it.objectId == objectId }
    }
}
