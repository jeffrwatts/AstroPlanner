package com.jeffrwatts.astroplanner.campaigns.data.network

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.photometry.data.network.PHOTOMETRY_BASE_URL
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable

/** The format this app reads. A later, incompatible format is published at a new path. */
internal const val CAMPAIGNS_VERSION = 1

/** Reads AAVSO's current photometry campaigns from the bucket (backend `specs/photometry-campaigns-v1.md`). */
internal interface CampaignNetworkDataSource {
    /** About 30 KB, rebuilt daily. */
    suspend fun fetchCampaigns(): NetworkCampaignsFile
}

internal class KtorCampaignNetworkDataSource(
    private val client: HttpClient,
    private val dispatchers: AppDispatchers,
    private val baseUrl: String = PHOTOMETRY_BASE_URL,
) : CampaignNetworkDataSource {
    override suspend fun fetchCampaigns(): NetworkCampaignsFile {
        val file: NetworkCampaignsFile = withContext(dispatchers.default) { client.get("$baseUrl/campaigns.json").body() }
        if (file.version != CAMPAIGNS_VERSION) throw SerializationException("campaigns format ${file.version}, expected $CAMPAIGNS_VERSION")
        return file
    }
}

@Serializable
internal data class NetworkCampaignsFile(
    val version: Int,
    val fetchedAt: String,
    val campaigns: List<NetworkCampaign>,
)

@Serializable
internal data class NetworkCampaign(
    val id: Int,
    val title: String,
    val abstract: String = "",
    val startDate: String,
    val endDate: String? = null,
    val requestedDataTypes: String,
    val forumUrl: String? = null,
    val targets: List<NetworkCampaignTarget> = emptyList(),
)

/** Only [name] is always there; the rest is VSX's, when the backend resolved the name. */
@Serializable
internal data class NetworkCampaignTarget(
    val name: String,
    val id: String? = null,
    val vsxName: String? = null,
    val inIndex: Boolean? = null,
    val raHours: Double? = null,
    val decDegrees: Double? = null,
    val vsxOid: Long? = null,
    val variableType: String? = null,
    val magnitudeBright: Double? = null,
    val magnitudeFaint: Double? = null,
    val magnitudeBand: String? = null,
)
