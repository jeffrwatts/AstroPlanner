package com.jeffrwatts.astroplanner.photometry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.TargetMatch
import com.jeffrwatts.astroplanner.planning.data.PlanningTimeRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Instant

data class AddPhotometryTargetsUiState(
    /** Variable stars are searched by name; standard fields, few enough to list, are browsed. */
    val kind: PhotometryKind,
    /** What the user typed to find a variable star; unused for fields. */
    val query: String = "",
    /** Variables matching [query], best first; or every standard field, up at the time shown first, highest first. */
    val matches: List<TargetMatch> = emptyList(),
    /** Whether the index can be searched yet. */
    val listStatus: VariableListStatus = VariableListStatus.LOADING,
) {
    val isSearching: Boolean get() = query.isNotBlank()
}

/**
 * State holder for adding to the Photometry tab from the index: the variable-star search, or the list of
 * standard fields, by [kind]. Campaigns, the third way, have their own list ([com.jeffrwatts.astroplanner.campaigns.CampaignsViewModel]).
 * A result is added in place, or opened in the details screen, which can add it too.
 */
class AddPhotometryTargetsViewModel(
    kind: PhotometryKind,
    private val photometry: PhotometryRepository,
    sites: SiteRepository,
    planning: PlanningTimeRepository,
    private val clock: Clock = Clock.System,
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val query = MutableStateFlow("")

    private val listStatus = MutableStateFlow(VariableListStatus.LOADING)

    /** Searched again when the query, the added targets, the index, the site or the time shown change; a newer query cancels an older search. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val matches = combine(query, photometry.observeAddedIds(), listStatus, sites.observeActiveSite(), planning.plannedTime) { text, added, _, site, planned ->
        Search(text, added, site.location, planned)
    }.mapLatest { (text, added, location, planned) ->
        if (kind == PhotometryKind.STANDARD_FIELD) {
            PhotometryViewModel.fieldMatches(photometry.standardFields(), added, location, planned ?: clock.now())
        } else {
            photometry.search(text, kind)
        }
    }.flowOn(computeDispatcher)

    val uiState: StateFlow<AddPhotometryTargetsUiState> = combine(query, matches, listStatus) { text, found, status ->
        AddPhotometryTargetsUiState(kind = kind, query = text, matches = found, listStatus = status)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddPhotometryTargetsUiState(kind))

    init {
        // The tab downloads the index when it opens; this screen only waits for it, or tries again if that failed.
        viewModelScope.launch {
            listStatus.value = when {
                photometry.cachedIndexCount() > 0 -> VariableListStatus.READY
                photometry.refresh() is RefreshResult.Success -> VariableListStatus.READY
                photometry.cachedIndexCount() > 0 -> VariableListStatus.READY
                else -> VariableListStatus.UNAVAILABLE
            }
        }
    }

    /** Searches the variable stars for [text]; blank shows none. */
    fun search(text: String) {
        query.value = text
    }

    /** Adds a result to the tab without opening it; its chart arrives with its file (ADR 0033). */
    fun add(id: String) {
        viewModelScope.launch { photometry.add(id) }
    }

    private data class Search(
        val text: String,
        val added: Set<String>,
        val location: GeoLocation?,
        val planned: Instant?,
    )
}
