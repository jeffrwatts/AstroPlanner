package com.jeffrwatts.astroplanner.deepsky.data.network

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

internal const val CATALOG_URL = "https://storage.googleapis.com/astroplanner-sky-images/catalog/v2/catalog.json"

/** The catalog format this app reads. A later, incompatible format is published at a new path. */
internal const val CATALOG_VERSION = 2

/** Reads deep-sky objects from the network (the published catalog). */
internal interface DeepSkyObjectNetworkDataSource {
    suspend fun fetchDeepSkyObjects(): List<NetworkDeepSkyObject>
}

internal class KtorDeepSkyObjectNetworkDataSource(
    private val client: HttpClient,
    private val dispatchers: AppDispatchers,
    private val catalogUrl: String = CATALOG_URL,
) : DeepSkyObjectNetworkDataSource {
    override suspend fun fetchDeepSkyObjects(): List<NetworkDeepSkyObject> {
        val catalog: NetworkCatalog = withContext(dispatchers.default) { client.get(catalogUrl).body() }
        if (catalog.version != CATALOG_VERSION) throw SerializationException("catalog format ${catalog.version}, expected $CATALOG_VERSION")
        return catalog.objects
    }
}
