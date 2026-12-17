package com.jeffrwatts.astroplanner.deepsky.data.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get

internal const val DSO_FEED_URL = "https://jeffrwatts.github.io/AstroPlannerData/mobile/dso.json"

/** Reads deep-sky objects from the network (the `dso.json` feed). */
internal interface DeepSkyObjectNetworkDataSource {
    suspend fun fetchDeepSkyObjects(): List<NetworkDeepSkyObject>
}

internal class KtorDeepSkyObjectNetworkDataSource(
    private val client: HttpClient,
    private val feedUrl: String = DSO_FEED_URL,
) : DeepSkyObjectNetworkDataSource {
    override suspend fun fetchDeepSkyObjects(): List<NetworkDeepSkyObject> = client.get(feedUrl).body()
}
