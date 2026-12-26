package com.jeffrwatts.astroplanner.photometry.data.network

import com.jeffrwatts.astroplanner.core.appcheck.AppCheckTokenSource
import com.jeffrwatts.astroplanner.lookup.data.network.APP_CHECK_HEADER
import com.jeffrwatts.astroplanner.lookup.data.network.INSTALL_ID_HEADER
import com.jeffrwatts.astroplanner.lookup.data.network.LOOKUP_SERVICE_URL
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerializationException
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** The backend's answer to adding a star. */
internal sealed interface PreparedStarReply {
    data class Ready(val file: NetworkStarFile) : PreparedStarReply

    /** Queued for AAVSO; ask again after [retryAfterSeconds]. */
    data class Preparing(val retryAfterSeconds: Int) : PreparedStarReply
}

/** Asks AstroPlanner's lookup service for a star of the variable list, prepared (backend ADR 0008). */
internal interface PreparedStarNetworkDataSource {
    /** Throws `ResponseException` for a non-2xx reply: 404 not on the list, 429 too many, 503 try later. */
    suspend fun requestStar(id: String): PreparedStarReply
}

/** The same headers as the object lookup: a per-launch install id and an App Check token when one can be had. */
@OptIn(ExperimentalUuidApi::class)
internal class KtorPreparedStarNetworkDataSource(
    private val client: HttpClient,
    private val appCheck: AppCheckTokenSource,
    private val baseUrl: String = LOOKUP_SERVICE_URL,
    private val installId: String = Uuid.random().toString(),
) : PreparedStarNetworkDataSource {
    override suspend fun requestStar(id: String): PreparedStarReply {
        val token = appCheck.token()
        val response = client.post("$baseUrl/v1/photometry/stars/$id") {
            header(INSTALL_ID_HEADER, installId)
            if (token != null) header(APP_CHECK_HEADER, token)
        }
        if (response.status == HttpStatusCode.Accepted) return PreparedStarReply.Preparing(response.body<NetworkPreparing>().retryAfterSeconds)
        val file = response.body<NetworkStarFile>()
        if (file.version != 1) throw SerializationException("Star file version ${file.version}")
        return PreparedStarReply.Ready(file)
    }
}
