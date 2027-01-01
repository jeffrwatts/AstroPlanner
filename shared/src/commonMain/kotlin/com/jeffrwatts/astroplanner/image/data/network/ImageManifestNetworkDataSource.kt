package com.jeffrwatts.astroplanner.image.data.network

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val IMAGE_MANIFEST_URL = "https://res.cloudinary.com/jeffrwatts/raw/upload/island-skies-astro/images.json"
internal const val IMAGE_BASE_URL = "https://res.cloudinary.com/jeffrwatts/image/upload"

/** One photograph in the manifest. Only the fields the app reads; the rest are ignored. */
@Serializable
internal data class NetworkImage(
    val objectId: String? = null,
    /** Set when the photo is a part of the object (e.g. one region of a large nebula). */
    val region: String? = null,
    val cloudinaryId: String,
    /** Thumbnail framings within this photo: for other objects in it, or a closer one of its own. */
    val thumbnailCrops: List<NetworkThumbnailCrop> = emptyList(),
)

/**
 * A square region of a photo to use as an object's thumbnail: center [x], [y] as fractions of the
 * photo's width and height, [size] (the square's side) as a fraction of its width.
 */
@Serializable
internal data class NetworkThumbnailCrop(val objectId: String, val x: Double, val y: Double, val size: Double)

/** Reads the photo manifest (`images.json`) from the image host. */
internal interface ImageManifestNetworkDataSource {
    suspend fun fetchImages(): List<NetworkImage>
}

internal class KtorImageManifestNetworkDataSource(
    private val client: HttpClient,
    private val dispatchers: AppDispatchers,
    private val manifestUrl: String = IMAGE_MANIFEST_URL,
) : ImageManifestNetworkDataSource {
    override suspend fun fetchImages(): List<NetworkImage> = withContext(dispatchers.default) { client.get(manifestUrl).body() }
}
