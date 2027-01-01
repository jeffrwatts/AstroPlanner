package com.jeffrwatts.astroplanner.image.data

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.reportDownloadFailure
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.image.data.local.ObjectImageDao
import com.jeffrwatts.astroplanner.image.data.local.ObjectImageEntity
import com.jeffrwatts.astroplanner.image.data.network.IMAGE_BASE_URL
import com.jeffrwatts.astroplanner.image.data.network.ImageManifestNetworkDataSource
import com.jeffrwatts.astroplanner.image.data.network.NetworkImage
import com.jeffrwatts.astroplanner.image.data.network.NetworkThumbnailCrop
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

/** Photos of catalog objects. The local database holds which photo goes with which object. */
interface ObjectImageRepository {
    /**
     * Emits photo id → photo URL for every photo, and again when they change. A photo id is the
     * owner's (`ic2118`) and need not be the catalog id: see [photosByObjectId].
     */
    fun observeImageUrls(): Flow<Map<String, String>>

    /** Emits photo id → square thumbnail URL for every photo. */
    fun observeThumbnailUrls(): Flow<Map<String, String>>

    /** Downloads the latest photo list and replaces the cached copy. Cached data is kept on failure. */
    suspend fun refresh(): RefreshResult
}

internal class OfflineFirstObjectImageRepository(
    private val network: ImageManifestNetworkDataSource,
    private val dao: ObjectImageDao,
    private val dispatchers: AppDispatchers,
    private val errors: ErrorReporter = ErrorReporter { },
) : ObjectImageRepository {

    override fun observeImageUrls(): Flow<Map<String, String>> =
        dao.observeAll().map { rows -> rows.associate { it.objectId to it.imageUrl } }.flowOn(dispatchers.default)

    override fun observeThumbnailUrls(): Flow<Map<String, String>> =
        dao.observeAll().map { rows -> rows.associate { it.objectId to it.thumbnailUrl } }.flowOn(dispatchers.default)

    override suspend fun refresh(): RefreshResult {
        val images = try {
            network.fetchImages()
        } catch (e: IOException) {
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ResponseException) {
            errors.reportDownloadFailure("feed.images", e)
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ContentConvertException) {
            errors.reportDownloadFailure("feed.images", e)
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        } catch (e: SerializationException) {
            errors.reportDownloadFailure("feed.images", e)
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        }
        val entities = choosePhotos(images).map { (id, photo) ->
            ObjectImageEntity(id, imageUrl = photoUrl(photo.cloudinaryId), thumbnailUrl = thumbnailUrl(photo))
        }
        dao.replaceAll(entities)
        return RefreshResult.Success(entities.size)
    }
}

/** The photo chosen for an object, and the square to crop for its thumbnail (null: the centre). */
internal data class ChosenPhoto(val cloudinaryId: String, val crop: NetworkThumbnailCrop? = null)

/**
 * One photo per object: its first whole-object photo, else its first photo of a region. An
 * object with no photo of its own takes a thumbnail crop of a photo it appears in (the Pelican
 * from the North America Nebula frame); a crop naming the photo's own object reframes that
 * object's thumbnail. The full image is always the whole photo.
 */
internal fun choosePhotos(images: List<NetworkImage>): Map<String, ChosenPhoto> {
    val chosen = linkedMapOf<String, ChosenPhoto>()
    images.sortedBy { it.region != null }.forEach { image ->
        image.objectId?.let { chosen.getOrPut(it) { ChosenPhoto(image.cloudinaryId) } }
    }
    images.forEach { image ->
        image.thumbnailCrops.forEach { crop ->
            val existing = chosen[crop.objectId]
            if (existing == null || existing.cloudinaryId == image.cloudinaryId) {
                chosen[crop.objectId] = ChosenPhoto(image.cloudinaryId, crop)
            }
        }
    }
    return chosen
}

/** A 1080-pixel-wide JPEG; the host scales and compresses on request. */
internal fun photoUrl(cloudinaryId: String) = "$IMAGE_BASE_URL/w_1080,q_auto,f_jpg/$cloudinaryId"

/**
 * A 240-pixel square: the crop if there is one (the host crops before resizing), else the centre.
 * The centre square is taken from a copy first shrunk to 1080 pixels wide: the host refuses a
 * request whose intermediate image is over 25 megapixels, which the full-size square of a large
 * photo can be (Markarian's Chain, 6500 × 5500: a 30-megapixel square).
 */
internal fun thumbnailUrl(photo: ChosenPhoto): String {
    val crop = photo.crop?.let { "c_crop,g_xy_center,x_${it.x},y_${it.y},w_${it.size},ar_1:1/" } ?: "c_limit,w_1080/c_fill,ar_1:1,g_center/"
    return "$IMAGE_BASE_URL/${crop}w_240,q_auto,f_jpg/${photo.cloudinaryId}"
}
