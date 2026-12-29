package com.jeffrwatts.astroplanner.photometry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyPosition
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.campaigns.data.CampaignRepository
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.core.retry.retryWithBackoff
import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import com.jeffrwatts.astroplanner.photometry.model.TargetMatch
import com.jeffrwatts.astroplanner.photometry.data.fieldSummary
import com.jeffrwatts.astroplanner.core.format.formatDecimal
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.photometry.model.objectType
import com.jeffrwatts.astroplanner.photometry.model.typeLabel
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.planning.data.PlanningTimeRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.skytonight.ComputeSkyTonightUseCase
import com.jeffrwatts.astroplanner.skytonight.NightView
import com.jeffrwatts.astroplanner.skytonight.Nights
import com.jeffrwatts.astroplanner.skytonight.PlanningTimeControls
import com.jeffrwatts.astroplanner.skytonight.everyMinute
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/** One row of the Photometry tab. */
data class PhotometryRow(
    val id: String,
    val name: String,
    /** The target's type: "δ Scuti variable", "Landolt standard field". */
    val description: String,
    /** Which drawn picture the row shows: survey thumbnails of star fields are nearly black at row size. */
    val kind: PhotometryKind,
    /** The object type it shows as, for the drawn picture. */
    val objectType: ObjectType = kind.objectType,
    /** Where it is at the time shown; null without a location. */
    val position: SkyPosition? = null,
    /** Its transit during the night shown. */
    val transit: Instant? = null,
    /** While it is below the horizon, when it next rises; null if it is up or never rises. */
    val rises: Instant? = null,
    /** An AAVSO campaign asks for it (ADR 0038). */
    val inCampaign: Boolean = false,
) {
    val isUp: Boolean get() = (position?.altitudeDegrees ?: 0.0) > 0.0
}

data class PhotometryUiState(
    /**
     * The targets the user added (ADR 0032): up first, highest first, then by when they rise; in the
     * order added without a location. Empty until the user adds one; null until loaded.
     */
    val rows: List<PhotometryRow>? = null,
    /** IANA id the screen shows times in: the site's. Null until known. */
    val timeZoneId: String? = null,
    /** The date, time and Moon header; null without a location. */
    val nightView: NightView? = null,
    /** What the user typed to find a target to add; blank shows the targets, or every field when browsing fields. */
    val query: String = "",
    /** What the search looks for: variable stars, or standard fields. */
    val searchKind: PhotometryKind = PhotometryKind.VARIABLE,
    /**
     * The search shows AAVSO's campaigns instead ([com.jeffrwatts.astroplanner.campaigns.CampaignsViewModel]),
     * the third way to find a star.
     */
    val showsCampaigns: Boolean = false,
    /**
     * Entries of the index matching [query], best first. For standard fields with a blank query,
     * every field: up first, highest first.
     */
    val matches: List<TargetMatch> = emptyList(),
    /** Whether the index can be searched yet. */
    val listStatus: VariableListStatus = VariableListStatus.LOADING,
) {
    val isSearching: Boolean get() = query.isNotBlank()

    /** Nothing added yet: the tab offers search and the fields browser instead. */
    val isEmpty: Boolean get() = rows?.isEmpty() == true

    fun eveningDate(zone: TimeZone): LocalDate? = nightView?.eveningDate(zone)
}

enum class VariableListStatus {
    /** Downloading the index the first time. */
    LOADING,

    /** Cached on the phone: search works offline. */
    READY,

    /** Never downloaded, and the download failed (no connection); tried again when the tab next opens. */
    UNAVAILABLE,
}

/**
 * State holder for the Photometry tab (ADR 0031, ADR 0032): the targets the user added, where they
 * are at the time shown, and the date, time and Moon header shared with Tonight and My list. A
 * search over the index finds variable stars to add; the fields browser lists every standard field.
 */
class PhotometryViewModel(
    private val photometry: PhotometryRepository,
    campaigns: CampaignRepository,
    sites: SiteRepository,
    planning: PlanningTimeRepository,
    computeSkyTonight: ComputeSkyTonightUseCase,
    private val clock: Clock = Clock.System,
    ticks: Flow<Unit> = everyMinute(),
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val controls = PlanningTimeControls(planning, sites, computeSkyTonight, clock, computeDispatcher, viewModelScope)

    private val query = MutableStateFlow("")

    private val searchKind = MutableStateFlow(PhotometryKind.VARIABLE)

    private val showsCampaigns = MutableStateFlow(false)

    private val listStatus = MutableStateFlow(VariableListStatus.LOADING)

    /**
     * Searched again when the query, the kind, the added targets or the index change; a newer query
     * cancels an older search. Standard fields with a blank query are every field, where they are now.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val matches = combine(combine(query, searchKind, ::Pair), photometry.observeAddedIds(), listStatus, sites.observeActiveSite()) { q, added, _, site -> Triple(q, added, site) }
        .mapLatest { (q, added, site) ->
            val (text, kind) = q
            if (kind == PhotometryKind.STANDARD_FIELD && text.isBlank()) {
                fieldMatches(photometry.standardFields(), added, site.location, clock.now())
            } else {
                photometry.search(text, kind)
            }
        }

    private val targetsState = combine(
        sites.observeActiveSite(),
        combine(photometry.observeTargets(), campaigns.observeCampaignsByTarget(), ::Pair),
        controls.shownTime(ticks),
        planning.plannedTime,
    ) { site, (targets, byTarget), at, planned ->
        val location = site.location
        val rows = targets.map { rowOf(it, location, at).copy(inCampaign = it.id in byTarget) }
        PhotometryUiState(
            rows = if (location == null) rows else upFirst(rows),
            timeZoneId = site.timeZoneId,
            nightView = location?.let { loc ->
                val night = Nights.around(loc, at)
                NightView(at, planned == null, night, Nights.moonFor(night, loc, at))
            },
        )
    }.flowOn(computeDispatcher).conflate()

    val uiState: StateFlow<PhotometryUiState> = combine(targetsState, combine(query, searchKind, showsCampaigns, ::Triple), matches, listStatus) { state, (text, kind, campaignsShown), found, status ->
        val browsing = kind == PhotometryKind.STANDARD_FIELD
        state.copy(
            query = text,
            searchKind = kind,
            showsCampaigns = campaignsShown,
            matches = if (text.isBlank() && !browsing) emptyList() else found,
            listStatus = status,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhotometryUiState())

    init {
        // The index when due, and the files of added targets that have none yet. Also run at launch,
        // with the catalog; this catches a first open after a failed launch refresh.
        viewModelScope.launch {
            listStatus.value = when (photometry.refresh()) {
                is RefreshResult.Success -> VariableListStatus.READY
                // An index cached earlier still searches; only a phone that never had one can't.
                is RefreshResult.Failure -> if (photometry.cachedIndexCount() > 0) VariableListStatus.READY else VariableListStatus.UNAVAILABLE
            }
        }
    }

    private var fetchingPending: Job? = null

    /**
     * The screen is showing (ADR 0033): keep trying, with backoff, for the files of added targets while any is
     * added and has none. Retries stop at [stopFetchingPending]; nothing runs in the background.
     */
    fun startFetchingPending() {
        if (fetchingPending?.isActive == true) return
        fetchingPending = viewModelScope.launch { keepFetchingPending() }
    }

    /** The screen stopped showing: no more attempts until it shows again. */
    fun stopFetchingPending() {
        fetchingPending?.cancel()
        fetchingPending = null
    }

    private suspend fun keepFetchingPending() {
        photometry.observeTargets()
            .map { targets -> targets.any { it.chartId.isBlank() } }
            .distinctUntilChanged()
            .collectLatest { waiting -> if (waiting) retryWithBackoff { photometry.fetchPending() } }
    }

    /** Searches the index for [text]; blank goes back to the targets, or to every field when browsing fields. */
    fun search(text: String) {
        query.value = text
    }

    /** Searches variable stars, or browses standard fields. */
    fun searchKind(kind: PhotometryKind) {
        searchKind.value = kind
        showsCampaigns.value = false
    }

    /** Shows AAVSO's campaigns in the search instead. */
    fun showCampaigns() {
        showsCampaigns.value = true
    }

    fun scrubNight(fraction: Float) = controls.scrubNight(uiState.value.nightView?.night, fraction)

    fun showTonight() = controls.showTonight(uiState.value.nightView?.night)

    fun shiftNights(nights: Int) = controls.shiftNights(nights)

    fun selectNight(date: LocalDate) = controls.selectNight(date, uiState.value.timeZoneId)

    fun returnToNow() = controls.returnToNow()

    internal companion object {
        fun rowOf(target: PhotometryTarget, location: GeoLocation?, at: Instant): PhotometryRow {
            val row = PhotometryRow(
                id = target.id,
                name = target.name,
                description = target.typeLabel,
                kind = target.kind,
            )
            location ?: return row
            val sky = SkyTarget.Fixed(target.rightAscensionHours, target.declinationDegrees)
            val position = Sky.position(sky, at, location)
            val night = Nights.around(location, at)
            return row.copy(
                position = position,
                transit = Nights.transitFor(sky, night, location, at),
                rises = if (position.altitudeDegrees > 0) null else Sky.nextRise(sky, at, location),
            )
        }

        /** Every standard field as a result: up first, highest first, with where it is now in its summary. */
        fun fieldMatches(fields: List<PhotometryTarget>, added: Set<String>, location: GeoLocation?, at: Instant): List<TargetMatch> {
            val placed = fields.map { f ->
                f to location?.let { Sky.position(SkyTarget.Fixed(f.rightAscensionHours, f.declinationDegrees), at, it).altitudeDegrees }
            }
            val ordered = if (location == null) placed.sortedBy { it.first.rightAscensionHours } else placed.sortedByDescending { it.second }
            return ordered.map { (f, altitude) ->
                val where = when {
                    altitude == null -> null
                    altitude > 0 -> "up ${formatDecimal(altitude, 0)}°"
                    else -> "below the horizon"
                }
                TargetMatch(
                    id = f.id, name = f.name, kind = f.kind, typeLabel = f.typeLabel,
                    summary = listOfNotNull(fieldSummary(f), where).joinToString(" · "),
                    inPhotometry = f.id in added,
                )
            }
        }

        /** Up first, highest first; then the rest by when they rise, those that never rise last. */
        fun upFirst(rows: List<PhotometryRow>): List<PhotometryRow> {
            val (up, down) = rows.partition { it.isUp }
            return up.sortedByDescending { it.position?.altitudeDegrees } + down.sortedWith(compareBy(nullsLast()) { it.rises })
        }
    }
}
