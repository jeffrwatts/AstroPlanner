package com.jeffrwatts.astroplanner.deepsky.data

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectEntity
import com.jeffrwatts.astroplanner.deepsky.data.network.DeepSkyObjectNetworkDataSource
import com.jeffrwatts.astroplanner.deepsky.data.network.NetworkDeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals

class OfflineFirstDeepSkyObjectRepositoryTest {

    private val network = FakeNetworkDataSource()
    private val dao = FakeDeepSkyObjectDao()
    private val repository = OfflineFirstDeepSkyObjectRepository(network, dao)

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
        objectId = id,
        displayName = name,
        ra = 1.0,
        dec = 2.0,
        type = type,
        subType = "Test",
        constellation = "Orion",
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
