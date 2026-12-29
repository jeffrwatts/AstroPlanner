package com.jeffrwatts.astroplanner.campaigns.data

import com.jeffrwatts.astroplanner.campaigns.model.Campaign
import com.jeffrwatts.astroplanner.campaigns.model.CampaignSummary
import com.jeffrwatts.astroplanner.campaigns.model.CampaignTarget
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlin.time.Duration

/** Campaigns held in memory; [refresh] only counts its calls. */
class FakeCampaignRepository(campaigns: List<Campaign> = emptyList()) : CampaignRepository {
    val campaigns = MutableStateFlow(campaigns)
    var refreshes = 0
        private set

    override fun observeCampaigns(): Flow<List<CampaignSummary>> = campaigns.map { list ->
        list.map { CampaignSummary(it.id, it.title, it.startDate, it.endDate, it.requestedDataTypes, it.targets.size) }
    }

    override fun observeCampaign(id: Int): Flow<Campaign?> = campaigns.map { list -> list.firstOrNull { it.id == id } }

    override fun observeCampaignsByTarget(): Flow<Map<String, List<Int>>> = campaigns.map { list ->
        list.flatMap { c -> c.targets.mapNotNull { t -> t.target?.id?.let { it to c.id } } }
            .groupBy({ it.first }, { it.second })
    }

    override fun observeCampaignTargets(): Flow<Map<Int, List<CampaignTarget>>> =
        campaigns.map { list -> list.associate { it.id to it.targets } }

    override suspend fun refresh(maxAge: Duration): RefreshResult {
        refreshes++
        return RefreshResult.Success(campaigns.value.size)
    }
}
