package com.jeffrwatts.astroplanner.site.data.network

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val OPEN_METEO_FORECAST_URL = "https://api.open-meteo.com/v1/forecast"

/**
 * Open-Meteo's answer for a point with no forecast variables requested: its IANA time zone and
 * terrain elevation (90 m digital elevation model). Other fields are ignored.
 */
@Serializable
internal data class NetworkPointDetails(
    val timezone: String? = null,
    val elevation: Double? = null,
)

/** Time zone and elevation for a point, from Open-Meteo (free for non-commercial use, CC BY 4.0). */
internal interface PointDetailsNetworkDataSource {
    suspend fun fetchDetails(latitude: Double, longitude: Double): NetworkPointDetails
}

internal class OpenMeteoPointDetailsNetworkDataSource(
    private val client: HttpClient,
    private val dispatchers: AppDispatchers,
    private val url: String = OPEN_METEO_FORECAST_URL,
) : PointDetailsNetworkDataSource {
    override suspend fun fetchDetails(latitude: Double, longitude: Double): NetworkPointDetails =
        withContext(dispatchers.default) {
            client.get(url) {
                parameter("latitude", latitude)
                parameter("longitude", longitude)
                parameter("timezone", "auto")
            }.body()
        }
}
