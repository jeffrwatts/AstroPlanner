package com.jeffrwatts.astroplanner.skytonight

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.hidden.data.HiddenObjectRepository
import com.jeffrwatts.astroplanner.image.data.ObjectImageRepository
import com.jeffrwatts.astroplanner.skyimage.data.thumbnailsWithSurveyPictures
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Everything the Sky Tonight screen renders. */
data class SkyTonightUiState(
    /** The site name, or null for the device location. */
    val siteName: String? = null,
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
     * Objects shown: those above the horizon and not hidden, or, while [searchQuery] is set, every
     * object whose name or catalog id contains it, wherever it is, hidden ones included (marked by
     * [hiddenIds]) so they can be unhidden.
     */
    val objects: List<SkyObject>? = null,
    /** Ids of the objects the user hid (ADR 0027). */
    val hiddenIds: Set<String> = emptySet(),
    val searchQuery: String = "",
    /** Object id → thumbnail URL: the owner's photo, else the survey picture framed to the object. */
    val thumbnails: Map<String, String> = emptyMap(),
    val isRefreshing: Boolean = false,
    /** The last catalog refresh failure, until the UI reports it has been shown. */
    val refreshError: RefreshError? = null,
)

/**
 * State holder for Sky Tonight. Recomputes the sky whenever the site, the catalog or the time
 * changes; the calculation runs on [computeDispatcher], and only the latest result is kept while
 * the time is being dragged.
 *
 * Time is either live (now, every minute) or a planning time: a point in a night chosen with the
 * slider, a night stepped to by days or picked by date, or the start of tonight.
 */
class SkyTonightViewModel(
    private val deepSkyObjects: DeepSkyObjectRepository,
    private val images: ObjectImageRepository,
    private val sites: SiteRepository,
    private val hidden: HiddenObjectRepository,
    private val computeSkyTonight: ComputeSkyTonightUseCase,
    private val clock: Clock = Clock.System,
    private val ticks: Flow<Unit> = everyMinute(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val planningTime = MutableStateFlow<Instant?>(null)
    private val searchQuery = MutableStateFlow("")
    private val isRefreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<RefreshError?>(null)

    private val time: Flow<Instant> = combine(planningTime, ticks.onStart { emit(Unit) }) { planned, _ -> planned ?: clock.now() }

    private val sky: Flow<SkyResult> = combine(sites.observeActiveSite(), deepSkyObjects.observeDeepSkyObjects(), time) { site, objects, at ->
        val location = site.location
        SkyResult(site, at, location?.let { computeSkyTonight(objects, it, at) })
    }.flowOn(computeDispatcher).conflate()

    private val thumbnails: Flow<Map<String, String>> =
        combine(deepSkyObjects.observeDeepSkyObjects(), images.observeThumbnailUrls(), ::thumbnailsWithSurveyPictures)

    private val skyAndThumbnails = combine(sky, thumbnails, hidden.observeHiddenIds(), ::SkyAndThumbnails)

    val uiState: StateFlow<SkyTonightUiState> = combine(skyAndThumbnails, planningTime, searchQuery, isRefreshing, refreshError) { (result, thumbnails, hiddenIds), planned, query, refreshing, error ->
        SkyTonightUiState(
            siteName = (result.site as? ActiveSite.Saved)?.site?.name,
            timeZoneId = result.site.timeZoneId,
            needsLocation = result.site.location == null,
            time = result.at,
            isLive = planned == null,
            nightProgress = result.sky?.night?.let { night ->
                if (result.at < night.darkStart || result.at > night.darkEnd) null
                else ((result.at - night.darkStart) / (night.darkEnd - night.darkStart)).toFloat()
            },
            sky = result.sky,
            objects = result.sky?.objects?.let { objects -> filterObjects(objects, query, hiddenIds) },
            hiddenIds = hiddenIds,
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
     * Downloads the catalog again; the list updates from the database. The photo list is
     * refreshed alongside it; photos are optional, so a failure there isn't reported.
     */
    fun refresh() {
        if (isRefreshing.value) return
        viewModelScope.launch { images.refresh() }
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

    /** Hides [objectId] from the list (ADR 0027); [unhide] undoes it. */
    fun hide(objectId: String) {
        viewModelScope.launch { hidden.hide(objectId) }
    }

    fun unhide(objectId: String) {
        viewModelScope.launch { hidden.unhide(objectId) }
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    /** Moves within the night shown: [fraction] 0 is dusk, 1 is dawn. */
    fun scrubNight(fraction: Float) {
        val night = uiState.value.sky?.night ?: return
        planningTime.value = night.darkStart + (night.darkEnd - night.darkStart) * fraction.coerceIn(0f, 1f).toDouble()
    }

    /** Shows the start of the coming night (used during the day). */
    fun showTonight() {
        planningTime.value = uiState.value.sky?.night?.darkStart ?: return
    }

    /**
     * Moves the shown time by whole days (negative for earlier). A time that lands in daylight
     * moves to the start of that evening's night, so the list always shows a night.
     */
    fun shiftNights(nights: Int) {
        val target = shownTime() + nights.days
        viewModelScope.launch { planningTime.value = snapToNight(target) }
    }

    /** Shows the start of the night that begins on the evening of [date], in the site's zone. */
    fun selectNight(date: LocalDate) {
        val zone = uiState.value.timeZoneId?.let { TimeZone.of(it) } ?: return
        val noon = date.atTime(LocalTime(NOON, 0)).toInstant(zone)
        viewModelScope.launch { planningTime.value = snapToNight(noon) }
    }

    private suspend fun snapToNight(target: Instant): Instant {
        val location = sites.observeActiveSite().first().location ?: return target
        val night = withContext(computeDispatcher) { computeSkyTonight.nightAround(location, target) } ?: return target
        return if (target < night.darkStart) night.darkStart else target
    }

    fun returnToNow() {
        planningTime.value = null
    }

    private fun filterObjects(objects: List<SkyObject>, query: String, hiddenIds: Set<String>): List<SkyObject> {
        val q = query.trim()
        if (q.isEmpty()) return objects.filter { it.position.altitudeDegrees > 0 && it.id !in hiddenIds }
        return objects.filter { it.name.contains(q, ignoreCase = true) || it.id.contains(q, ignoreCase = true) }
    }

    private fun shownTime(): Instant = planningTime.value ?: clock.now()

    private data class SkyAndThumbnails(val result: SkyResult, val thumbnails: Map<String, String>, val hiddenIds: Set<String>)

    private data class SkyResult(val site: ActiveSite, val at: Instant, val sky: SkyTonight?)

    private companion object {
        const val NOON = 12
    }
}

/** Emits once a minute, aligned to the start of each minute. */
private fun everyMinute(clock: Clock = Clock.System): Flow<Unit> = flow {
    while (true) {
        val millisIntoMinute = clock.now().toEpochMilliseconds() % 60_000
        delay(1.minutes.inWholeMilliseconds - millisIntoMinute)
        emit(Unit)
    }
}
