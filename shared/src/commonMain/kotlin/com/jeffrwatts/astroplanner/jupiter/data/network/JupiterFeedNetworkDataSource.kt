package com.jeffrwatts.astroplanner.jupiter.data.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.Serializable

internal const val JUPITER_FEED_URL = "https://jeffrwatts.github.io/AstroPlannerData/mobile/jupiter.json"

/** The feed (`jupiter.json`). Only the fields the app reads; the rest are ignored. */
@Serializable
internal data class NetworkJupiterFeed(val greatRedSpot: NetworkRedSpot)

@Serializable
internal data class NetworkRedSpot(
    val systemIILongitudeDegrees: Double,
    /** ISO date the longitude was measured, "2026-06-01". */
    val epoch: String,
    val driftDegreesPerMonth: Double,
)

/** Reads the Jupiter data feed from the data site. */
internal interface JupiterFeedNetworkDataSource {
    suspend fun fetchFeed(): NetworkJupiterFeed
}

internal class KtorJupiterFeedNetworkDataSource(
    private val client: HttpClient,
    private val feedUrl: String = JUPITER_FEED_URL,
) : JupiterFeedNetworkDataSource {
    override suspend fun fetchFeed(): NetworkJupiterFeed = client.get(feedUrl).body()
}
