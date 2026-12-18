package com.jeffrwatts.astroplanner.skytonight

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.DateTimeUnit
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
    /** Null until the first calculation finishes. */
    val sky: SkyTonight? = null,
    /** Objects shown: above the horizon only, unless [showBelowHorizon]. */
    val objects: List<SkyObject>? = null,
    val showBelowHorizon: Boolean = false,
    val isRefreshing: Boolean = false,
    /** The last catalog refresh failure, until the UI reports it has been shown. */
    val refreshError: RefreshError? = null,
)

/**
 * State holder for Sky Tonight. Recomputes the sky whenever the site, the catalog or the time
 * changes; the calculation runs on [computeDispatcher].
 *
 * Time is either live (now, every minute) or a planning time. Planning moves by whole nights or
 * to a time of night; times before noon belong to the night that started the previous evening.
 */
class SkyTonightViewModel(
    private val deepSkyObjects: DeepSkyObjectRepository,
    private val sites: SiteRepository,
    private val computeSkyTonight: ComputeSkyTonightUseCase,
    private val clock: Clock = Clock.System,
    private val ticks: Flow<Unit> = everyMinute(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val planningTime = MutableStateFlow<Instant?>(null)
    private val showBelowHorizon = MutableStateFlow(false)
    private val isRefreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<RefreshError?>(null)

    private val time: Flow<Instant> = combine(planningTime, ticks.onStart { emit(Unit) }) { planned, _ -> planned ?: clock.now() }

    private val sky: Flow<SkyResult> = combine(sites.observeActiveSite(), deepSkyObjects.observeDeepSkyObjects(), time) { site, objects, at ->
        val location = site.location
        SkyResult(site, at, location?.let { computeSkyTonight(objects, it, at) })
    }.flowOn(computeDispatcher)

    val uiState: StateFlow<SkyTonightUiState> = combine(sky, planningTime, showBelowHorizon, isRefreshing, refreshError) { result, planned, showAll, refreshing, error ->
        SkyTonightUiState(
            siteName = (result.site as? ActiveSite.Saved)?.site?.name,
            timeZoneId = result.site.timeZoneId,
            needsLocation = result.site.location == null,
            time = result.at,
            isLive = planned == null,
            sky = result.sky,
            objects = result.sky?.objects?.filter { showAll || it.position.altitudeDegrees > 0 },
            showBelowHorizon = showAll,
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

    /** Downloads the catalog again; the list updates from the database. */
    fun refresh() {
        if (isRefreshing.value) return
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

    fun setShowBelowHorizon(show: Boolean) {
        showBelowHorizon.value = show
    }

    /** Moves the shown time by whole nights (negative for earlier). */
    fun shiftNights(nights: Int) {
        planningTime.value = shownTime() + nights.days
    }

    /**
     * Shows [hour]:[minute] in the site's time zone, during the night currently shown. Before
     * noon means the morning after that night's evening.
     */
    fun setTimeOfNight(hour: Int, minute: Int) {
        val zone = uiState.value.timeZoneId?.let { TimeZone.of(it) } ?: return
        val shown = shownTime().toLocalDateTime(zone)
        val evening = if (shown.hour < NOON) shown.date.plus(-1, DateTimeUnit.DAY) else shown.date
        val date = if (hour < NOON) evening.plus(1, DateTimeUnit.DAY) else evening
        planningTime.value = date.atTime(LocalTime(hour, minute)).toInstant(zone)
    }

    fun returnToNow() {
        planningTime.value = null
    }

    private fun shownTime(): Instant = planningTime.value ?: clock.now()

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
