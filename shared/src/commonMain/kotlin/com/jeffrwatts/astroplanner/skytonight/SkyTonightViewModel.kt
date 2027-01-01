package com.jeffrwatts.astroplanner.skytonight

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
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
import com.jeffrwatts.astroplanner.site.model.LocationRefreshResult
import com.jeffrwatts.astroplanner.tools.LocationStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

/** Everything the Sky Tonight screen renders. */
data class SkyTonightUiState(
    /** IANA id the screen shows times in: the site's, not the phone's. Null until known. */
    val timeZoneId: String? = null,
    /** True when the device location is selected and there is no fix yet. */
    val needsLocation: Boolean = false,
    /** The latest attempt to read the device position, for the screen shown while [needsLocation]. */
    val locationStatus: LocationStatus = LocationStatus.Idle,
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
 * changes; the calculation runs on the injected default dispatcher, and only the latest result is kept while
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
    private val dispatchers: AppDispatchers,
) : ViewModel() {

    private val controls = PlanningTimeControls(planning, sites, computeSkyTonight, clock, dispatchers.default, viewModelScope)
    private val planningTime = planning.plannedTime
    private val searchQuery = MutableStateFlow("")
    private val isRefreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<RefreshError?>(null)
    private val locationStatus = MutableStateFlow<LocationStatus>(LocationStatus.Idle)
    private val errorAndLocation = combine(refreshError, locationStatus, ::Pair)

    private val time: Flow<Instant> = controls.shownTime(ticks)

    /** The catalog, collected once for the sky and the thumbnails. */
    private val catalog: Flow<List<DeepSkyObject>> =
        deepSkyObjects.observeDeepSkyObjects().shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private val sky: Flow<SkyResult> = combine(sites.observeActiveSite(), catalog, time) { site, objects, at ->
        val location = site.location
        SkyResult(site, at, location?.let { computeSkyTonight(objects, it, at) })
    }.flowOn(dispatchers.default).conflate()

    private val thumbnails: Flow<Map<String, String>> =
        combine(catalog, images.observeThumbnailUrls(), ::thumbnailsWithSurveyPictures).flowOn(dispatchers.default)

    private val skyAndThumbnails = combine(sky, thumbnails, ::SkyAndThumbnails)

    val uiState: StateFlow<SkyTonightUiState> = combine(skyAndThumbnails, planningTime, searchQuery, isRefreshing, errorAndLocation) { (result, thumbnails), planned, query, refreshing, (error, location) ->
        SkyTonightUiState(
            timeZoneId = result.site.timeZoneId,
            needsLocation = result.site.location == null,
            locationStatus = location,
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
            if (sites.observeActiveSite().first() is ActiveSite.DeviceLocation) useDeviceLocation()
        }
    }

    /**
     * Asks for a fresh device position: at start, from the "Use my location" button, and once the
     * permission is granted. The prompt itself is the platform UI's job, as on the Sites screen.
     */
    fun useDeviceLocation() {
        if (locationStatus.value == LocationStatus.Locating) return
        locationStatus.value = LocationStatus.Locating
        viewModelScope.launch {
            locationStatus.value = when (val result = sites.refreshDeviceLocation()) {
                is LocationRefreshResult.Updated -> LocationStatus.Idle
                is LocationRefreshResult.IgnoredImprecise -> LocationStatus.TooImprecise(result.accuracyMeters)
                LocationRefreshResult.PermissionDenied -> LocationStatus.PermissionNeeded
                LocationRefreshResult.Unavailable -> LocationStatus.Unavailable
            }
        }
    }

    /** The user declined the permission prompt. */
    fun locationPermissionDenied() {
        locationStatus.value = LocationStatus.PermissionNeeded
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

    private fun filterObjects(objects: List<SkyObject>, query: String): List<SkyObject> {
        val q = query.trim()
        if (q.isEmpty()) return objects.filter { it.position.altitudeDegrees > 0 }
        return objects.filter { it.name.contains(q, ignoreCase = true) || it.id.contains(q, ignoreCase = true) }
    }

    private data class SkyAndThumbnails(val result: SkyResult, val thumbnails: Map<String, String>)

    private data class SkyResult(val site: ActiveSite, val at: Instant, val sky: SkyTonight?)
}
