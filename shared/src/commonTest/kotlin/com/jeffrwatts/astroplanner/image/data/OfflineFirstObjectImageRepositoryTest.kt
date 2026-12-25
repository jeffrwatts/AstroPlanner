package com.jeffrwatts.astroplanner.image.data

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.image.data.local.ObjectImageDao
import com.jeffrwatts.astroplanner.image.data.local.ObjectImageEntity
import com.jeffrwatts.astroplanner.image.data.network.ImageManifestNetworkDataSource
import com.jeffrwatts.astroplanner.image.data.network.NetworkImage
import com.jeffrwatts.astroplanner.image.data.network.NetworkThumbnailCrop
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OfflineFirstObjectImageRepositoryTest {

    private val network = FakeImageManifestNetworkDataSource()
    private val dao = FakeObjectImageDao()
    private val repository = OfflineFirstObjectImageRepository(network, dao)

    @Test
    fun refreshStoresPhotoAndThumbnailUrls() = runTest {
        network.result = {
            listOf(
                NetworkImage(objectId = "ngc7000", cloudinaryId = "na", thumbnailCrops = listOf(NetworkThumbnailCrop("ic5070", 0.8, 0.5, 0.2))),
                NetworkImage(objectId = "m42", cloudinaryId = "orion"),
            )
        }

        val result = repository.refresh()

        assertEquals(RefreshResult.Success(itemCount = 3), result)
        assertEquals(photoUrl("orion"), repository.observeImageUrls().first()["m42"])
        assertEquals(photoUrl("na"), repository.observeImageUrls().first()["ic5070"], "the full image is the whole photo")
        assertEquals(
            mapOf(
                "ngc7000" to thumbnailUrl(ChosenPhoto("na")),
                "ic5070" to thumbnailUrl(ChosenPhoto("na", NetworkThumbnailCrop("ic5070", 0.8, 0.5, 0.2))),
                "m42" to thumbnailUrl(ChosenPhoto("orion")),
            ),
            repository.observeThumbnailUrls().first(),
        )
    }

    @Test
    fun refreshReplacesPreviousPhotos() = runTest {
        network.result = { listOf(NetworkImage(objectId = "a", cloudinaryId = "a1")) }
        repository.refresh()
        network.result = { listOf(NetworkImage(objectId = "b", cloudinaryId = "b1")) }

        repository.refresh()

        assertNull(repository.observeImageUrls().first()["a"])
        assertEquals(setOf("b"), repository.observeThumbnailUrls().first().keys)
    }

    @Test
    fun networkFailureKeepsCachedPhotos() = runTest {
        network.result = { listOf(NetworkImage(objectId = "m42", cloudinaryId = "orion")) }
        repository.refresh()
        network.result = { throw IOException("offline") }

        val result = repository.refresh()

        assertEquals(RefreshResult.Failure(RefreshError.NETWORK), result)
        assertEquals(photoUrl("orion"), repository.observeImageUrls().first()["m42"])
    }

    @Test
    fun unreadableManifestIsInvalidDataAndKeepsCachedPhotos() = runTest {
        network.result = { listOf(NetworkImage(objectId = "m42", cloudinaryId = "orion")) }
        repository.refresh()
        network.result = { throw SerializationException("bad json") }

        assertEquals(RefreshResult.Failure(RefreshError.INVALID_DATA), repository.refresh())
        assertEquals(setOf("m42"), repository.observeThumbnailUrls().first().keys)
    }
}

private class FakeImageManifestNetworkDataSource : ImageManifestNetworkDataSource {
    var result: () -> List<NetworkImage> = { emptyList() }
    override suspend fun fetchImages() = result()
}

private class FakeObjectImageDao : ObjectImageDao {
    private val rows = MutableStateFlow<List<ObjectImageEntity>>(emptyList())

    override fun observe(objectId: String): Flow<ObjectImageEntity?> = rows.map { all -> all.firstOrNull { it.objectId == objectId } }
    override fun observeAll(): Flow<List<ObjectImageEntity>> = rows
    override suspend fun insertAll(entities: List<ObjectImageEntity>) {
        rows.value = rows.value + entities
    }
    override suspend fun deleteAll() {
        rows.value = emptyList()
    }
    override suspend fun replaceAll(entities: List<ObjectImageEntity>) {
        rows.value = entities
    }
}
