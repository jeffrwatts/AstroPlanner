package com.jeffrwatts.astroplanner.lookup.data.network

import com.jeffrwatts.astroplanner.core.appcheck.AppCheckTokenSource
import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.withContext

internal const val INSTALL_ID_HEADER = "X-Install-Id"
internal const val APP_CHECK_HEADER = "X-Firebase-AppCheck"

internal const val LOOKUP_SERVICE_URL = "https://lookup-662528039437.us-west1.run.app"

/** Looks up objects by name with AstroPlanner's lookup service. */
internal interface ObjectLookupNetworkDataSource {
    /** Throws `ResponseException` for a non-2xx reply; 404 means not found (see the API spec). */
    suspend fun resolve(name: String): NetworkResolveResponse
}

/**
 * Sends `X-Install-Id`, the service's key for its per-install limit. The id is random and new
 * each time the app starts, so it can't follow a person across launches; the service stores
 * nothing about it. Also sends an App Check token in `X-Firebase-AppCheck` when one can be had
 * (ADR 0025); without one the request still goes, and the service decides.
 */
@OptIn(ExperimentalUuidApi::class)
internal class KtorObjectLookupNetworkDataSource(
    private val client: HttpClient,
    private val dispatchers: AppDispatchers,
    private val appCheck: AppCheckTokenSource,
    private val baseUrl: String = LOOKUP_SERVICE_URL,
    private val installId: String = Uuid.random().toString(),
) : ObjectLookupNetworkDataSource {
    override suspend fun resolve(name: String): NetworkResolveResponse {
        val token = appCheck.token()
        // Decoded off the main thread: Ktor decodes a reply on the caller's thread (ADR 0041).
        return withContext(dispatchers.default) {
            client.get("$baseUrl/v1/objects/resolve") {
                parameter("name", name)
                header(INSTALL_ID_HEADER, installId)
                if (token != null) header(APP_CHECK_HEADER, token)
            }.body()
        }
    }
}
