package com.jeffrwatts.astroplanner.alignment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.alignment.data.PointingRepository
import com.jeffrwatts.astroplanner.alignment.model.Pointing
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The two halves of the alignment screen. */
enum class AlignmentTab {
    /** Point the mount roughly at the pole with the camera and compass. */
    POINT,

    /** Where Polaris sits around the pole right now, for a polar scope or finder reticle. */
    POLARIS_CLOCK,
}

/** Everything the polar alignment screen renders. */
data class PolarAlignmentUiState(
    val tab: AlignmentTab = AlignmentTab.POINT,
    val time: Instant? = null,
    val timeZoneId: String? = null,
    val siteName: String? = null,
    val needsLocation: Boolean = false,
    // Point tab
    /** Null until the first sensor reading, and while the clock tab shows. */
    val pointing: Pointing? = null,
    /** The visible celestial pole, the target; null without a location. */
    val pole: HorizontalDirection? = null,
    /** Polaris in the sky; null in the southern hemisphere or without a location. */
    val polaris: HorizontalDirection? = null,
    /** From where the phone points to the pole; null until both are known. */
    val correction: Correction? = null,
    val onTarget: Boolean = false,
    val sensorUnavailable: Boolean = false,
    // Clock tab
    /** Null in the southern hemisphere or without a location. */
    val polarisPosition: PolarisPosition? = null,
    val clock: ClockPosition? = null,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
) {
    val isSouthern: Boolean get() = pole?.azimuthDegrees == 180.0
}

/**
 * State holder for polar alignment: rough pointing with the phone's sensors, and Polaris's clock
 * position for a polar scope or finder. The sensor runs only while the point tab is showing and
 * the screen collects [uiState]; [ticks] keep the clock current.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PolarAlignmentViewModel(
    sites: SiteRepository,
    private val pointing: PointingRepository,
    ticks: Flow<Instant> = everyTenSeconds(),
) : ViewModel() {

    private val tab = MutableStateFlow(AlignmentTab.POINT)
    private val flips = MutableStateFlow(false to false)
    private val activeSite = sites.observeActiveSite()

    // Re-subscribed only when the location or tab changes, so the clock's ticks never restart the sensor.
    private val readings: Flow<Pointing?> = combine(activeSite.map { it.location }.distinctUntilChanged(), tab) { location, tab -> location to tab }
        .flatMapLatest { (location, tab) ->
            if (tab != AlignmentTab.POINT || !pointing.isSensorAvailable) {
                flowOf(null)
            } else {
                pointing.observePointing(location).map<Pointing, Pointing?> { it }.onStart { emit(null) }
            }
        }

    val uiState: StateFlow<PolarAlignmentUiState> = combine(activeSite, tab, flips, ticks, readings) { site, tab, flips, now, reading ->
        buildState(site, tab, flips, now, reading)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PolarAlignmentUiState())

    fun selectTab(newTab: AlignmentTab) {
        tab.value = newTab
    }

    fun flipHorizontal() = flips.value.let { flips.value = !it.first to it.second }

    fun flipVertical() = flips.value.let { flips.value = it.first to !it.second }

    private fun buildState(site: ActiveSite, tab: AlignmentTab, flips: Pair<Boolean, Boolean>, now: Instant, reading: Pointing?): PolarAlignmentUiState {
        val location = site.location
        val north = location?.takeIf { it.latitudeDegrees >= 0 }
        val pole = location?.let { PointingMath.celestialPole(it.latitudeDegrees) }
        val polaris = north?.let { Sky.position(POLARIS, now, it) }?.let { HorizontalDirection(it.altitudeDegrees, it.azimuthDegrees) }
        val polarisPosition = north?.let {
            PolarisPosition(
                hourAngleHours = Sky.hourAngle(POLARIS, now, it),
                distanceFromPoleDegrees = 90.0 - Sky.apparentEquatorial(POLARIS, now, it).declinationDegrees,
            )
        }
        val correction = if (reading != null && pole != null) {
            PointingMath.correction(HorizontalDirection(reading.altitudeDegrees, reading.azimuthDegrees), pole)
                .takeIf { it.turnDegrees.isFinite() && it.raiseDegrees.isFinite() }
        } else {
            null
        }
        return PolarAlignmentUiState(
            tab = tab,
            time = now,
            timeZoneId = site.timeZoneId,
            siteName = (site as? ActiveSite.Saved)?.site?.name,
            needsLocation = location == null,
            pointing = reading,
            pole = pole,
            polaris = polaris,
            correction = correction,
            onTarget = correction?.isWithin(ON_TARGET_DEGREES) == true,
            sensorUnavailable = !pointing.isSensorAvailable,
            polarisPosition = polarisPosition,
            clock = polarisPosition?.let { PolarisClockMath.clockPosition(it.hourAngleHours, flips.first, flips.second) },
            flipHorizontal = flips.first,
            flipVertical = flips.second,
        )
    }

    companion object {
        /** Polaris (α UMi), J2000. */
        val POLARIS = SkyTarget.Fixed(rightAscensionHours = 2.530301028, declinationDegrees = 89.264109444)

        /**
         * Close enough for a rough alignment: phone compasses are good to a few degrees at best,
         * and the mount's polar alignment finishes the job.
         */
        const val ON_TARGET_DEGREES = 1.0

        /** Polaris turns around the pole 0.04° in ten seconds, so the clock never visibly lags. */
        fun everyTenSeconds(): Flow<Instant> = flow {
            while (true) {
                emit(Clock.System.now())
                delay(10.seconds)
            }
        }
    }
}
