package com.jeffrwatts.astroplanner.campaigns

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.campaigns.data.CampaignRepository
import com.jeffrwatts.astroplanner.campaigns.model.CampaignSummary
import com.jeffrwatts.astroplanner.campaigns.model.CampaignTarget
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.PhotometryViewModel
import com.jeffrwatts.astroplanner.planning.data.PlanningTimeRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.skytonight.Nights
import com.jeffrwatts.astroplanner.skytonight.everyMinute
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

/** One row of the campaign list. */
data class CampaignListItem(
    /** AAVSO's campaign number. */
    val id: Int,
    val title: String,
    /** "13 May 2026 – 30 Apr 2027", or "Since 13 May 2026" when open-ended. */
    val dates: String,
    /** "3 targets · Photometry, Spectroscopy". */
    val summary: String,
    /** How many of its stars are above the horizon at the time shown; 0 without a location. */
    val upCount: Int = 0,
    /** With none up, when the first of its stars rises before dawn of the night shown; null otherwise. */
    val nextRise: Instant? = null,
)

data class CampaignsUiState(
    /**
     * Those with stars up at the time shown first, then those with one rising later in the night,
     * then the rest; newest first within each. Only those matching [query]. Null until loaded.
     */
    val campaigns: List<CampaignListItem>? = null,
    val status: CampaignsStatus = CampaignsStatus.LOADING,
    /** Filters by campaign title or star name. */
    val query: String = "",
    /** IANA id rise times are shown in: the site's. Null without a location. */
    val timeZoneId: String? = null,
)

enum class CampaignsStatus {
    /** Downloading the list the first time. */
    LOADING,

    /** Shown from the phone; up to a day old. */
    READY,

    /** Never downloaded, and the download failed; tried again when the screen next opens. */
    UNAVAILABLE,
}

/**
 * State holder for the campaign list, one of the three ways to find a star in Photometry's search
 * (ADR 0038): AAVSO's current photometry campaigns, downloaded again when half a day old, each with
 * when its stars are up at the active site and the time shown in the date header.
 */
class CampaignsViewModel(
    private val campaigns: CampaignRepository,
    sites: SiteRepository,
    planning: PlanningTimeRepository,
    private val clock: Clock = Clock.System,
    ticks: Flow<Unit> = everyMinute(),
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val status = MutableStateFlow(CampaignsStatus.LOADING)

    private val query = MutableStateFlow("")

    private val shownTime: Flow<Instant> =
        combine(planning.plannedTime, ticks.onStart { emit(Unit) }) { planned, _ -> planned ?: clock.now() }

    private val placed: Flow<Placed> = combine(
        campaigns.observeCampaigns(),
        campaigns.observeCampaignTargets(),
        sites.observeActiveSite(),
        shownTime,
    ) { list, targets, site, at ->
        val location = site.location
        val night = location?.let { Nights.around(it, at) }
        val items = list.map { summary ->
            val stars = targets[summary.id].orEmpty()
            val item = summary.toItem()
            if (location == null) return@map Entry(item, stars)
            val rows = stars.mapNotNull { it.target }.map { PhotometryViewModel.rowOf(it, location, at) }
            val up = rows.count { it.isUp }
            val rise = if (up > 0) null else rows.mapNotNull { it.rises }.filter { night == null || it <= night.darkEnd }.minOrNull()
            Entry(item.copy(upCount = up, nextRise = rise), stars)
        }
        Placed(items, site.timeZoneId)
    }.flowOn(computeDispatcher).conflate()

    val uiState: StateFlow<CampaignsUiState> = combine(placed, status, query) { placed, status, text ->
        val shown = if (placed.entries.isNotEmpty()) CampaignsStatus.READY else status
        val items = placed.entries.filter { it.matches(text) }.map { it.item }
            .sortedBy { when { it.upCount > 0 -> 0; it.nextRise != null -> 1; else -> 2 } }
        CampaignsUiState(
            campaigns = items.takeIf { shown != CampaignsStatus.LOADING },
            status = shown,
            query = text,
            timeZoneId = placed.timeZoneId,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CampaignsUiState())

    init {
        viewModelScope.launch {
            status.value = when (campaigns.refresh()) {
                is RefreshResult.Success -> CampaignsStatus.READY
                is RefreshResult.Failure -> CampaignsStatus.UNAVAILABLE
            }
        }
    }

    /** Filters the list by campaign title or star name; blank shows every campaign. */
    fun filter(text: String) {
        query.value = text
    }

    private data class Entry(val item: CampaignListItem, val stars: List<CampaignTarget>) {
        fun matches(text: String): Boolean {
            val q = text.trim()
            return q.isEmpty() || item.title.contains(q, ignoreCase = true) ||
                stars.any { it.name.contains(q, ignoreCase = true) || it.target?.name?.contains(q, ignoreCase = true) == true }
        }
    }

    private data class Placed(val entries: List<Entry>, val timeZoneId: String?)
}

internal fun CampaignSummary.toItem() = CampaignListItem(
    id = id,
    title = title,
    dates = campaignDates(startDate, endDate),
    summary = listOf(if (targetCount == 1) "1 target" else "$targetCount targets", requestedDataTypes).joinToString(" · "),
)

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "13 May 2026". */
internal fun shortDate(date: LocalDate) = "${date.day} ${MONTHS[date.month.ordinal]} ${date.year}"

/** "13 May 2026 – 30 Apr 2027", or "Since 13 May 2026" for an open-ended campaign. */
internal fun campaignDates(start: LocalDate, end: LocalDate?) =
    if (end == null) "Since ${shortDate(start)}" else "${shortDate(start)} – ${shortDate(end)}"
