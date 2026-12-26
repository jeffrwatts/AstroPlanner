package com.jeffrwatts.astroplanner.photometry.data.network

import com.jeffrwatts.astroplanner.core.appcheck.AppCheckTokenSource
import com.jeffrwatts.astroplanner.lookup.data.network.APP_CHECK_HEADER
import com.jeffrwatts.astroplanner.lookup.data.network.INSTALL_ID_HEADER
import com.jeffrwatts.astroplanner.lookup.data.network.LOOKUP_SERVICE_URL
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

enum class PreparationAnswer {
    /** Queued, queued already, or prepared already: its file is or will be in the bucket. */
    ACCEPTED,

    /** The service's daily quota of new stars is used up. */
    DAILY_LIMIT,
}

/** The service answers the daily quota with hours to wait, the per-install limit with less than one. */
internal const val DAILY_LIMIT_RETRY_SECONDS = 3600L

/** Asks the lookup service to prepare a star the bucket doesn't have yet (ADR 0033). */
internal interface PreparationNetworkDataSource {
    /** Throws for a network failure or any other refusal; the caller retries later. */
    suspend fun requestPreparation(id: String): PreparationAnswer
}

/**
 * `POST /v1/prepare/{id}`, answered 202 with no body: the star itself is read from the bucket, never
 * from the service. Sends a random per-launch install id and an App Check token, as lookups do.
 */
@OptIn(ExperimentalUuidApi::class)
internal class KtorPreparationNetworkDataSource(
    private val client: HttpClient,
    private val appCheck: AppCheckTokenSource,
    private val baseUrl: String = LOOKUP_SERVICE_URL,
    private val installId: String = Uuid.random().toString(),
) : PreparationNetworkDataSource {
    override suspend fun requestPreparation(id: String): PreparationAnswer {
        val token = appCheck.token()
        return try {
            client.post("$baseUrl/v1/prepare/$id") {
                header(INSTALL_ID_HEADER, installId)
                if (token != null) header(APP_CHECK_HEADER, token)
            }
            PreparationAnswer.ACCEPTED
        } catch (e: ClientRequestException) {
            // A 429 is the daily quota only with a long Retry-After; a short one is the per-install limit, retried later.
            val retryAfter = e.response.headers[HttpHeaders.RetryAfter]?.toLongOrNull() ?: 0
            if (e.response.status == HttpStatusCode.TooManyRequests && retryAfter >= DAILY_LIMIT_RETRY_SECONDS) PreparationAnswer.DAILY_LIMIT else throw e
        }
    }
}
