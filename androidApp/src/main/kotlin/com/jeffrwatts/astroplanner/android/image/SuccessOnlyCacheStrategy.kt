package com.jeffrwatts.astroplanner.android.image

import coil3.annotation.ExperimentalCoilApi
import coil3.network.CacheStrategy
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.request.Options

/**
 * Coil's disk cache keeps only images. Coil's default strategy also stores error answers: the bucket's
 * 404 for a sky image not made yet was kept under the image's URL and replayed on every later view,
 * so a star opened before its image existed showed the SkyView fallback for good. Here an error
 * answer is never stored, and one stored by an earlier version is ignored and fetched again.
 * A stored image is used as it is, without checking freshness headers, as Coil's default does:
 * sky images never change at their URL.
 */
@OptIn(ExperimentalCoilApi::class)
class SuccessOnlyCacheStrategy : CacheStrategy {
    override suspend fun read(cacheResponse: NetworkResponse, networkRequest: NetworkRequest, options: Options): CacheStrategy.ReadResult =
        if (cacheResponse.code.isSuccess()) CacheStrategy.ReadResult(cacheResponse) else CacheStrategy.ReadResult(networkRequest)

    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ): CacheStrategy.WriteResult =
        if (networkResponse.code.isSuccess()) CacheStrategy.WriteResult(networkResponse) else CacheStrategy.WriteResult.DISABLED

    private fun Int.isSuccess() = this in 200..299
}
