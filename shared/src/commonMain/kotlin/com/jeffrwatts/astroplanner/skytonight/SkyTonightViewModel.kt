package com.jeffrwatts.astroplanner.skytonight

import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.image.data.ObjectImageRepository
import com.jeffrwatts.astroplanner.planning.data.PlanningTimeRepository
import com.jeffrwatts.astroplanner.skyimage.data.thumbnailsWithSurveyPictures
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.ObservingSite
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

/** Everything the Sky Tonight screen renders. */
data class SkyTonightUiState(
    /** The site name, or null for the device location. */
    val siteName: String? = null,
    /** The saved sites, offered with the device location when the user taps the site name. */
    val savedSites: List<ObservingSite> = emptyList(),
    /** The saved site in use, or null for the device location. */
    val activeSiteId: Long? = null,
    /** IANA id the screen shows times in: the site's, not the phone's. Null until known. */
    val timeZoneId: String? = null,
    /** True when the device location is selected and there is no fix yet. */
    val needsLocation: Boolean = false,
    /** The moment shown: now (updated every minute) or a time chosen for planning. */
    val time: Instant? = null,
    val isLive: Boolean = true,
    /**
     * Where [time] falls in the night, from 0 (dusk) to 1 (dawn), or null outside the dark
     * period. Drives the time slider.
     */
    val nightProgress: Float? = null,
    /** Null until the first calculation finishes. */
    val sky: SkyTonight? = null,
    /**
     * Objects shown: those above the horizon, or, while [searchQuery] is set, every object whose
     * name or catalog id contains it, wherever it is.
     */
    val objects: List<SkyObject>? = null,
    val searchQuery: String = "",
    /** Object id → thumbnail URL: the owner's photo, else the survey picture framed to the object. */
    val thumbnails: Map<String, String> = emptyMap(),
    val isRefreshing: Boolean = false,
    /** The last catalog refresh failure, until the UI reports it has been shown. */
    val refreshError: RefreshError? = null,
) {
    /** The header's date, time and Moon; null until the first calculation finishes. */
    val nightView: NightView? get() = sky?.let { s -> time?.let { NightView(it, isLive, s.night, s.moon) } }
}

/**
 * State holder for Sky Tonight. Recomputes the sky whenever the site, the catalog or the time
 * changes; the calculation runs on [computeDispatcher], and only the latest result is kept while
 * the time is being dragged.
 *
 * Time is either live (now, every minute) or the planned time, shared with My list
 * ([PlanningTimeControls]).
 */
class SkyTonightViewModel(
    private val deepSkyObjects: DeepSkyObjectRepository,
    private val images: ObjectImageRepository,
    private val photometry: PhotometryRepository,
    private val sites: SiteRepository,
    planning: PlanningTimeRepository,
    computeSkyTonight: ComputeSkyTonightUseCase,
    clock: Clock = Clock.System,
    ticks: Flow<Unit> = everyMinute(),
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val controls = PlanningTimeControls(planning, sites, computeSkyTonight, clock, computeDispatcher, viewModelScope)
    private val planningTime = planning.plannedTime
    private val searchQuery = MutableStateFlow("")
    private val isRefreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<RefreshError?>(null)

    private val time: Flow<Instant> = controls.shownTime(ticks)

    private val sky: Flow<SkyResult> = combine(sites.observeActiveSite(), deepSkyObjects.observeDeepSkyObjects(), time) { site, objects, at ->
        val location = site.location
        SkyResult(site, at, location?.let { computeSkyTonight(objects, it, at) })
    }.flowOn(computeDispatcher).conflate()

    private val thumbnails: Flow<Map<String, String>> =
        combine(deepSkyObjects.observeDeepSkyObjects(), images.observeThumbnailUrls(), ::thumbnailsWithSurveyPictures)

    private val skyAndThumbnails = combine(sky, thumbnails, sites.observeSavedSites(), ::SkyAndThumbnails)

    val uiState: StateFlow<SkyTonightUiState> = combine(skyAndThumbnails, planningTime, searchQuery, isRefreshing, refreshError) { (result, thumbnails, savedSites), planned, query, refreshing, error ->
        val saved = (result.site as? ActiveSite.Saved)?.site
        SkyTonightUiState(
            siteName = saved?.name,
            savedSites = savedSites,
            activeSiteId = saved?.id,
            timeZoneId = result.site.timeZoneId,
            needsLocation = result.site.location == null,
            time = result.at,
            isLive = planned == null,
            nightProgress = result.sky?.night?.let { NightView.progressThrough(it, result.at) },
            sky = result.sky,
            objects = result.sky?.objects?.let { objects -> filterObjects(objects, query) },
            searchQuery = query,
            thumbnails = thumbnails,
            isRefreshing = refreshing,
            refreshError = error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SkyTonightUiState(isRefreshing = true))

    init {
        refresh()
        // A fresh position if the device location is in use; the stored fix is shown meanwhile.
        viewModelScope.launch {
            if (sites.observeActiveSite().first() is ActiveSite.DeviceLocation) sites.refreshDeviceLocation()
        }
    }

    /**
     * Downloads the catalog again; the list updates from the database. The photo list, the
     * photometry index and the added photometry targets' files are refreshed alongside it, so they
     * are cached for offline use without opening their screens; a failure there isn't reported here.
     */
    fun refresh() {
        if (isRefreshing.value) return
        viewModelScope.launch { images.refresh() }
        viewModelScope.launch { photometry.refresh() }
        isRefreshing.value = true
        refreshError.value = null
        viewModelScope.launch {
            try {
                val result = deepSkyObjects.refresh()
                if (result is RefreshResult.Failure) refreshError.value = result.error
            } finally {
                isRefreshing.value = false
            }
        }
    }

    fun refreshErrorShown() {
        refreshError.value = null
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    /** Moves within the night shown: [fraction] 0 is dusk, 1 is dawn. */
    fun scrubNight(fraction: Float) = controls.scrubNight(uiState.value.sky?.night, fraction)

    /** Shows the start of the coming night (used during the day). */
    fun showTonight() = controls.showTonight(uiState.value.sky?.night)

    /** Moves the shown time by whole days (negative for earlier), landing in a night. */
    fun shiftNights(nights: Int) = controls.shiftNights(nights)

    /** Shows the start of the night that begins on the evening of [date], in the site's zone. */
    fun selectNight(date: LocalDate) = controls.selectNight(date, uiState.value.timeZoneId)

    fun returnToNow() = controls.returnToNow()

    /** Switches to a saved site; the sky recomputes for it. */
    fun selectSite(siteId: Long) {
        viewModelScope.launch { sites.selectSavedSite(siteId) }
    }

    /**
     * Switches to the device location and asks for a fresh position. Without the permission or a
     * fix, the screen shows [SkyTonightUiState.needsLocation], which leads to the Sites screen.
     */
    fun selectDeviceLocation() {
        viewModelScope.launch {
            sites.selectDeviceLocation()
            sites.refreshDeviceLocation()
        }
    }

    private fun filterObjects(objects: List<SkyObject>, query: String): List<SkyObject> {
        val q = query.trim()
        if (q.isEmpty()) return objects.filter { it.position.altitudeDegrees > 0 }
        return objects.filter { it.name.contains(q, ignoreCase = true) || it.id.contains(q, ignoreCase = true) }
    }

    private data class SkyAndThumbnails(val result: SkyResult, val thumbnails: Map<String, String>, val savedSites: List<ObservingSite>)

    private data class SkyResult(val site: ActiveSite, val at: Instant, val sky: SkyTonight?)
}
