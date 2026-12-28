package com.jeffrwatts.astroplanner.campaigns

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.campaigns.data.CampaignRepository
import com.jeffrwatts.astroplanner.campaigns.model.CampaignSummary
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** One row of the campaign list. */
data class CampaignListItem(
    /** AAVSO's campaign number. */
    val id: Int,
    val title: String,
    /** "13 May 2026 – 30 Apr 2027", or "Since 13 May 2026" when open-ended. */
    val dates: String,
    /** "3 targets · Photometry, Spectroscopy". */
    val summary: String,
)

data class CampaignsUiState(
    /** Newest first; null until loaded. */
    val campaigns: List<CampaignListItem>? = null,
    val status: CampaignsStatus = CampaignsStatus.LOADING,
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
 * State holder for the campaign list (ADR 0038): AAVSO's current photometry campaigns, newest
 * first, from the phone, downloaded again when half a day old.
 */
class CampaignsViewModel(private val campaigns: CampaignRepository) : ViewModel() {

    private val status = MutableStateFlow(CampaignsStatus.LOADING)

    val uiState: StateFlow<CampaignsUiState> = combine(campaigns.observeCampaigns(), status) { list, status ->
        val shown = when {
            list.isNotEmpty() -> CampaignsStatus.READY
            else -> status
        }
        CampaignsUiState(campaigns = list.map { it.toItem() }.takeIf { shown != CampaignsStatus.LOADING }, status = shown)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CampaignsUiState())

    init {
        viewModelScope.launch {
            status.value = when (campaigns.refresh()) {
                is RefreshResult.Success -> CampaignsStatus.READY
                is RefreshResult.Failure -> CampaignsStatus.UNAVAILABLE
            }
        }
    }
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
