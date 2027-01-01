package com.jeffrwatts.astroplanner.campaigns.data

import com.jeffrwatts.astroplanner.campaigns.data.local.CampaignDao
import com.jeffrwatts.astroplanner.campaigns.data.local.CampaignsInfoEntity
import com.jeffrwatts.astroplanner.campaigns.data.network.CampaignNetworkDataSource
import com.jeffrwatts.astroplanner.campaigns.model.Campaign
import com.jeffrwatts.astroplanner.campaigns.model.CampaignSummary
import com.jeffrwatts.astroplanner.campaigns.model.CampaignTarget
import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.reportDownloadFailure
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.toDomain
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * AAVSO's current photometry campaigns (ADR 0038), read from the bucket's daily file. The local
 * database is the source of truth; the Photometry tab adds a campaign's stars through
 * `PhotometryRepository.add`, as any other star.
 */
interface CampaignRepository {
    /** Newest first; empty before the first download. */
    fun observeCampaigns(): Flow<List<CampaignSummary>>

    /** One campaign with its targets; null if it isn't in the cached file. */
    fun observeCampaign(id: Int): Flow<Campaign?>

    /** The campaigns asking for each star, by the star's id: for a "Campaign 938" tag on the tab. */
    fun observeCampaignsByTarget(): Flow<Map<String, List<Int>>>

    /** Every campaign's targets, by campaign number, in the campaign's order: for the list's search and when they are up. */
    fun observeCampaignTargets(): Flow<Map<Int, List<CampaignTarget>>>

    /** Downloads the file when none is cached or the cached one is older than [maxAge]. Cached data is kept on failure. */
    suspend fun refresh(maxAge: Duration = CAMPAIGNS_MAX_AGE): RefreshResult
}

/** The backend rebuilds the file daily; half a day keeps a phone at most a day behind. */
val CAMPAIGNS_MAX_AGE = 12.hours

internal class OfflineFirstCampaignRepository(
    private val network: CampaignNetworkDataSource,
    private val dao: CampaignDao,
    private val dispatchers: AppDispatchers,
    private val clock: Clock = Clock.System,
    private val errors: ErrorReporter = ErrorReporter { },
) : CampaignRepository {

    override fun observeCampaigns(): Flow<List<CampaignSummary>> = dao.observeCampaigns().map { rows -> rows.map { it.toDomain() } }.flowOn(dispatchers.default)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeCampaign(id: Int): Flow<Campaign?> =
        combine(dao.observeCampaign(id), dao.observeTargets(id)) { campaign, targets -> campaign to targets }
            .mapLatest { (campaign, targets) ->
                campaign ?: return@mapLatest null
                val entries = dao.entries(targets.mapNotNull { it.targetId }).associateBy { it.targetId }
                Campaign(
                    id = campaign.campaignId, title = campaign.title, abstract = campaign.abstract,
                    startDate = LocalDate.parse(campaign.startDate), endDate = campaign.endDate?.let(LocalDate::parse),
                    requestedDataTypes = campaign.requestedDataTypes, forumUrl = campaign.forumUrl,
                    targets = targets.map { t -> CampaignTarget(t.name, t.targetId?.let { entries[it] }?.toDomain()) },
                )
            }.flowOn(dispatchers.default)

    override fun observeCampaignsByTarget(): Flow<Map<String, List<Int>>> =
        dao.observeResolvedTargets().map { rows -> rows.groupBy({ it.targetId!! }, { it.campaignId }).mapValues { it.value.distinct() } }.flowOn(dispatchers.default)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeCampaignTargets(): Flow<Map<Int, List<CampaignTarget>>> =
        dao.observeAllTargets().mapLatest { targets ->
            val entries = dao.entries(targets.mapNotNull { it.targetId }.distinct()).associateBy { it.targetId }
            targets.groupBy({ it.campaignId }, { t -> CampaignTarget(t.name, t.targetId?.let { entries[it] }?.toDomain()) })
        }.flowOn(dispatchers.default)

    override suspend fun refresh(maxAge: Duration): RefreshResult = try {
        val info = dao.info()
        val now = clock.now().toEpochMilliseconds()
        val count = dao.campaignCount()
        if (info != null && now - info.downloadedAtEpochMillis < maxAge.inWholeMilliseconds) {
            RefreshResult.Success(count)
        } else {
            val file = network.fetchCampaigns()
            dao.replaceCampaigns(
                campaigns = file.campaigns.mapIndexed { i, c -> c.toEntity(i) },
                targets = file.campaigns.flatMap { it.targetEntities() },
                stars = file.campaigns.flatMap { it.targets }.mapNotNull { it.toStarEntity() }.distinctBy { it.targetId },
                info = CampaignsInfoEntity(fetchedAt = file.fetchedAt, downloadedAtEpochMillis = now),
            )
            RefreshResult.Success(file.campaigns.size)
        }
    } catch (e: Exception) {
        val failure = failureOf(e) ?: throw e
        errors.reportDownloadFailure("feed.campaigns", e)
        failure
    }

    /** The expected failures, as the error the UI shows; null for anything else, which is a bug and rethrown. */
    private fun failureOf(e: Exception): RefreshResult.Failure? = when (e) {
        is IOException, is ResponseException -> RefreshResult.Failure(RefreshError.NETWORK)
        is ContentConvertException, is SerializationException, is IllegalArgumentException -> RefreshResult.Failure(RefreshError.INVALID_DATA)
        else -> null
    }
}
