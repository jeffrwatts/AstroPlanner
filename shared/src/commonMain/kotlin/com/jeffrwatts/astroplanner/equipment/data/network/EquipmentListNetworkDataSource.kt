package com.jeffrwatts.astroplanner.equipment.data.network

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val EQUIPMENT_LIST_URL = "https://storage.googleapis.com/astroplanner-sky-images/equipment/v1/equipment.json"

/** The equipment list (backend `specs/equipment-v1.md`). Fields the app doesn't read are ignored. */
@Serializable
internal data class NetworkEquipmentList(
    val version: Int,
    val released: String,
    val telescopes: List<NetworkTelescope>,
    val cameras: List<NetworkCamera>,
    val smartTelescopes: List<NetworkSmartTelescope>,
    /** Added within v1 on 2026-12-28; absent from earlier copies. */
    val reducers: List<NetworkReducer> = emptyList(),
)

@Serializable
internal data class NetworkTelescope(
    val id: String,
    val brand: String,
    val model: String,
    val aliases: List<String> = emptyList(),
    val focalLengthMm: Double,
    val apertureMm: Double? = null,
    val design: String,
)

@Serializable
internal data class NetworkCamera(
    val id: String,
    val brand: String,
    val model: String,
    val aliases: List<String> = emptyList(),
    val sensor: String,
    val color: Boolean,
    val pixelSizeUm: Double,
    val widthPx: Int,
    val heightPx: Int,
)

@Serializable
internal data class NetworkSmartTelescope(
    val id: String,
    val brand: String,
    val model: String,
    val aliases: List<String> = emptyList(),
    val focalLengthMm: Double,
    val apertureMm: Double? = null,
    val sensor: String,
    val pixelSizeUm: Double,
    val widthPx: Int,
    val heightPx: Int,
)

@Serializable
internal data class NetworkReducer(
    val id: String,
    val brand: String,
    val model: String,
    val aliases: List<String> = emptyList(),
    val factor: Double,
    val type: String,
    val fits: List<String> = emptyList(),
)

/** Reads the published equipment list from the public bucket. */
internal interface EquipmentListNetworkDataSource {
    suspend fun fetchList(): NetworkEquipmentList
}

internal class KtorEquipmentListNetworkDataSource(
    private val client: HttpClient,
    private val dispatchers: AppDispatchers,
    private val url: String = EQUIPMENT_LIST_URL,
) : EquipmentListNetworkDataSource {
    override suspend fun fetchList(): NetworkEquipmentList = withContext(dispatchers.default) { client.get(url).body() }
}
