package com.jeffrwatts.astroplanner.catalog.data.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get

internal const val DSO_FEED_URL = "https://jeffrwatts.github.io/AstroPlannerData/mobile/dso.json"

/** Reads the deep-sky object catalog from the network. */
internal interface CatalogNetworkDataSource {
    suspend fun fetchDeepSkyObjects(): List<NetworkDeepSkyObject>
}

internal class KtorCatalogNetworkDataSource(
    private val client: HttpClient,
    private val feedUrl: String = DSO_FEED_URL,
) : CatalogNetworkDataSource {
    override suspend fun fetchDeepSkyObjects(): List<NetworkDeepSkyObject> = client.get(feedUrl).body()
}
