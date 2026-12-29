package com.jeffrwatts.astroplanner.campaigns

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.campaigns.data.CampaignRepository
import com.jeffrwatts.astroplanner.photometry.PhotometryRow
import com.jeffrwatts.astroplanner.photometry.PhotometryViewModel
import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.variableSummary
import com.jeffrwatts.astroplanner.planning.data.PlanningTimeRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.skytonight.everyMinute
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** A campaign's target on its page. */
data class CampaignTargetRow(
    /** As the campaign writes it. */
    val name: String,
    /**
     * The star the user can open and add, with where it is at the time shown; null when the name couldn't be
     * matched to a star (shown by name only).
     */
    val row: PhotometryRow?,
    /** "14.30–19.00 V": the star's range, when VSX gives one; empty otherwise. */
    val range: String,
    /** Already in the Photometry tab. */
    val inPhotometry: Boolean,
)

/** A campaign's page. */
data class CampaignDetail(
    val id: Int,
    val title: String,
    /** "13 May 2026 – 30 Apr 2027", or "Since 13 May 2026". */
    val dates: String,
    val requestedDataTypes: String,
    /** Plain text from AAVSO; can be several paragraphs. */
    val abstract: String,
    /** The campaign's forum thread, where cadence, filters and updates are posted. */
    val forumUrl: String?,
    val targets: List<CampaignTargetRow>,
)

data class CampaignUiState(
    /** Null until loaded, and when the campaign isn't in the list any more ([isMissing]). */
    val campaign: CampaignDetail? = null,
    val isMissing: Boolean = false,
    /** IANA id the screen shows times in: the site's. */
    val timeZoneId: String? = null,
)

/**
 * State holder for one campaign's page (ADR 0038): its abstract, dates and forum link, and each
 * target with where it is at the active site and the time shown in the date header. A target is added in
 * place, or opened in the details screen, which can add it too.
 */
class CampaignViewModel(
    campaignId: Int,
    campaigns: CampaignRepository,
    private val photometry: PhotometryRepository,
    sites: SiteRepository,
    planning: PlanningTimeRepository,
    private val clock: Clock = Clock.System,
    ticks: Flow<Unit> = everyMinute(),
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    val uiState: StateFlow<CampaignUiState> = combine(
        campaigns.observeCampaign(campaignId),
        photometry.observeAddedIds(),
        sites.observeActiveSite(),
        combine(planning.plannedTime, ticks.onStart { emit(Unit) }) { planned, _ -> planned },
    ) { campaign, added, site, planned ->
        campaign ?: return@combine CampaignUiState(isMissing = true, timeZoneId = site.timeZoneId)
        val at = planned ?: clock.now()
        CampaignUiState(
            campaign = CampaignDetail(
                id = campaign.id,
                title = campaign.title,
                dates = campaignDates(campaign.startDate, campaign.endDate),
                requestedDataTypes = campaign.requestedDataTypes,
                abstract = campaign.abstract.trim(),
                forumUrl = campaign.forumUrl,
                targets = campaign.targets.map { t ->
                    val target = t.target
                    CampaignTargetRow(
                        name = t.name,
                        row = target?.let { PhotometryViewModel.rowOf(it, site.location, at) },
                        range = target?.takeIf { it.kind == PhotometryKind.VARIABLE }
                            ?.let { variableSummary(it.magnitudeBright, it.magnitudeFaint, it.magnitudeBand, it.ephemeris?.periodDays) }
                            .orEmpty(),
                        inPhotometry = target != null && target.id in added,
                    )
                },
            ),
            timeZoneId = site.timeZoneId,
        )
    }.flowOn(computeDispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CampaignUiState())

    /** Adds a matched target to the Photometry tab without opening it; its chart arrives with its file (ADR 0033). */
    fun add(id: String) {
        viewModelScope.launch { photometry.add(id) }
    }
}
