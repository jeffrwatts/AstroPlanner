package com.jeffrwatts.astroplanner.jupiter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Jupiter
import com.jeffrwatts.astroplanner.astro.JupiterView
import com.jeffrwatts.astroplanner.astro.Night
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.astro.SolarSystemBody
import com.jeffrwatts.astroplanner.jupiter.data.RedSpotRepository
import com.jeffrwatts.astroplanner.jupiter.model.RedSpot
import com.jeffrwatts.astroplanner.preferences.data.ObservingPreferencesRepository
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
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Everything the Jupiter screen renders. */
data class JupiterUiState(
    val siteName: String? = null,
    /** IANA id the screen shows times in: the site's, not the phone's. Null until known. */
    val timeZoneId: String? = null,
    val needsLocation: Boolean = false,
    /** The moment shown. */
    val time: Instant? = null,
    val isLive: Boolean = false,
    /** Where [time] falls in the night, from 0 (dusk) to 1 (dawn), or null outside the dark period. */
    val nightProgress: Float? = null,
    /** The night the slider covers; null with no dark period. */
    val night: Night? = null,
    /** Null until the first calculation finishes. */
    val view: JupiterView? = null,
    /**
     * How far the central meridian has turned past the Great Red Spot, -180 to 180: negative while
     * the spot is still to cross it. See [JupiterDisplay.surfacePoint].
     */
    val redSpotFromCentralMeridianDegrees: Double? = null,
    val jupiterAltitudeDegrees: Double? = null,
    val sunAltitudeDegrees: Double? = null,
    /** 0 (night sky) to 1 (daylight); see [JupiterDisplay.daylight]. */
    val daylight: Float = 0f,
    val isDaytime: Boolean = false,
    val isJupiterBelowHorizon: Boolean = false,
    /** The night's events in time order. */
    val events: List<JupiterNightEvent> = emptyList(),
)

/**
 * State holder for the Jupiter screen: Jupiter, its moons and shadows at one moment, and the
 * night's events. Opens at [initialTime] (the time the details screen was showing); [returnToNow]
 * switches to the live clock.
 *
 * The night's events are found once per night (or when the site, Red Spot or minimum altitude
 * change), not on every move of the time slider.
 */
class JupiterViewModel(
    initialTime: Instant,
    private val sites: SiteRepository,
    private val redSpot: RedSpotRepository,
    preferences: ObservingPreferencesRepository,
    private val computeNight: ComputeJupiterNightUseCase,
    private val clock: Clock = Clock.System,
    ticks: Flow<Unit> = everyMinute(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val planningTime = MutableStateFlow<Instant?>(initialTime)

    private val time: Flow<Instant> = combine(planningTime, ticks.onStart { emit(Unit) }) { planned, _ -> planned ?: clock.now() }

    private var cachedEvents: CachedEvents? = null

    val uiState: StateFlow<JupiterUiState> = combine(
        sites.observeActiveSite(), redSpot.observeRedSpot(), preferences.observeMinimumAltitude(), time, planningTime,
    ) { site, spot, minimumAltitude, at, planned ->
        compute(site, spot, minimumAltitude, at, isLive = planned == null)
    }.flowOn(computeDispatcher).conflate()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JupiterUiState())

    init {
        // The built-in position is shown meanwhile; a failure keeps the stored one.
        viewModelScope.launch { redSpot.refresh() }
    }

    private fun compute(site: ActiveSite, spot: RedSpot, minimumAltitude: Double, at: Instant, isLive: Boolean): JupiterUiState {
        val siteName = (site as? ActiveSite.Saved)?.site?.name
        val location = site.location ?: return JupiterUiState(siteName = siteName, timeZoneId = site.timeZoneId, needsLocation = true, time = at, isLive = isLive)

        val night = computeNight.nightAround(location, at)
        val (from, to) = computeNight.window(night, at)
        val events = eventsFor(from, to, location, spot, minimumAltitude)

        val view = Jupiter.view(at)
        val sunAltitude = Sky.position(SkyTarget.SolarSystem(SolarSystemBody.SUN), at, location).altitudeDegrees
        val jupiterAltitude = Sky.position(SkyTarget.SolarSystem(SolarSystemBody.JUPITER), at, location).altitudeDegrees
        return JupiterUiState(
            siteName = siteName,
            timeZoneId = site.timeZoneId,
            time = at,
            isLive = isLive,
            nightProgress = night?.takeIf { at >= it.darkStart && at <= it.darkEnd }?.let { ((at - it.darkStart) / (it.darkEnd - it.darkStart)).toFloat() },
            night = night,
            view = view,
            redSpotFromCentralMeridianDegrees = ((view.centralMeridianSystemII - spot.longitudeAt(at) + 540.0) % 360.0 + 360.0) % 360.0 - 180.0,
            jupiterAltitudeDegrees = jupiterAltitude,
            sunAltitudeDegrees = sunAltitude,
            daylight = JupiterDisplay.daylight(sunAltitude),
            isDaytime = sunAltitude > 0,
            isJupiterBelowHorizon = jupiterAltitude < 0,
            events = events,
        )
    }

    private fun eventsFor(from: Instant, to: Instant, location: GeoLocation, spot: RedSpot, minimumAltitude: Double): List<JupiterNightEvent> {
        val key = EventsKey(from, to, location, spot, minimumAltitude)
        cachedEvents?.takeIf { it.key == key }?.let { return it.events }
        return computeNight.events(from, to, location, spot, minimumAltitude).also { cachedEvents = CachedEvents(key, it) }
    }

    /** Moves within the night shown: [fraction] 0 is dusk, 1 is dawn. */
    fun scrubNight(fraction: Float) {
        val night = uiState.value.night ?: return
        planningTime.value = night.darkStart + (night.darkEnd - night.darkStart) * fraction.coerceIn(0f, 1f).toDouble()
    }

    /** Shows [time], for instance an event's. */
    fun goTo(time: Instant) {
        planningTime.value = time
    }

    /** Shows dusk of the next ([nights] = 1) or previous (-1) night. */
    fun shiftNights(nights: Int) {
        viewModelScope.launch {
            val location = sites.observeActiveSite().first().location
            val shown = planningTime.value ?: clock.now()
            val target = location?.let {
                withContext(computeDispatcher) { duskOfNeighbouringNight(it, shown, nights) }
            }
            planningTime.value = target ?: (shown + nights.days)
        }
    }

    private fun duskOfNeighbouringNight(location: GeoLocation, shown: Instant, direction: Int): Instant? {
        val current = computeNight.nightAround(location, shown) ?: return null
        return if (direction > 0) {
            Sky.nextNight(location, current.darkEnd)?.darkStart
        } else {
            Sky.nextNight(location, current.darkStart - 30.hours)?.darkStart?.takeIf { it < current.darkStart }
        }
    }

    fun returnToNow() {
        planningTime.value = null
    }

    private data class EventsKey(val from: Instant, val to: Instant, val location: GeoLocation, val redSpot: RedSpot, val minimumAltitude: Double)
    private class CachedEvents(val key: EventsKey, val events: List<JupiterNightEvent>)
}

/** Emits once a minute, aligned to the start of each minute. */
private fun everyMinute(clock: Clock = Clock.System): Flow<Unit> = flow {
    while (true) {
        val millisIntoMinute = clock.now().toEpochMilliseconds() % 60_000
        delay(1.minutes.inWholeMilliseconds - millisIntoMinute)
        emit(Unit)
    }
}
