package com.jeffrwatts.astroplanner.image.data

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.image.data.local.ObjectImageDao
import com.jeffrwatts.astroplanner.image.data.local.ObjectImageEntity
import com.jeffrwatts.astroplanner.image.data.network.IMAGE_BASE_URL
import com.jeffrwatts.astroplanner.image.data.network.ImageManifestNetworkDataSource
import com.jeffrwatts.astroplanner.image.data.network.NetworkImage
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

/** Photos of catalog objects. The local database holds which photo goes with which object. */
interface ObjectImageRepository {
    /** Emits the photo URL for [objectId], or null if there is none, and again when it changes. */
    fun observeImageUrl(objectId: String): Flow<String?>

    /** Downloads the latest photo list and replaces the cached copy. Cached data is kept on failure. */
    suspend fun refresh(): RefreshResult
}

internal class OfflineFirstObjectImageRepository(
    private val network: ImageManifestNetworkDataSource,
    private val dao: ObjectImageDao,
) : ObjectImageRepository {

    override fun observeImageUrl(objectId: String): Flow<String?> = dao.observe(objectId).map { it?.imageUrl }

    override suspend fun refresh(): RefreshResult {
        val images = try {
            network.fetchImages()
        } catch (e: IOException) {
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ResponseException) {
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ContentConvertException) {
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        } catch (e: SerializationException) {
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        }
        val entities = choosePhotos(images).map { (id, cloudinaryId) -> ObjectImageEntity(id, photoUrl(cloudinaryId)) }
        dao.replaceAll(entities)
        return RefreshResult.Success(entities.size)
    }
}

/**
 * One photo per object: its first whole-object photo, else its first photo of a region; an
 * object with no photo of its own gets the first photo it appears in.
 */
internal fun choosePhotos(images: List<NetworkImage>): Map<String, String> {
    val chosen = linkedMapOf<String, String>()
    images.sortedBy { it.region != null }.forEach { image ->
        image.objectId?.let { chosen.getOrPut(it) { image.cloudinaryId } }
    }
    images.forEach { image ->
        image.thumbnailCrops.forEach { chosen.getOrPut(it.objectId) { image.cloudinaryId } }
    }
    return chosen
}

/** A 1080-pixel-wide JPEG; the host scales and compresses on request. */
internal fun photoUrl(cloudinaryId: String) = "$IMAGE_BASE_URL/w_1080,q_auto,f_jpg/$cloudinaryId"
