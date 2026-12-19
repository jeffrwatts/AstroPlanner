package com.jeffrwatts.astroplanner.alignment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.alignment.data.PointingRepository
import com.jeffrwatts.astroplanner.alignment.model.Pointing
import com.jeffrwatts.astroplanner.alignment.model.PointingAxis
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlin.time.Clock
import kotlin.time.Instant

/** Everything the polar alignment screen renders. */
data class PolarAlignmentUiState(
    val axis: PointingAxis = PointingAxis.CAMERA,
    /** Null until the first sensor reading. */
    val pointing: Pointing? = null,
    /** The visible celestial pole, the target; null without a location. */
    val pole: HorizontalDirection? = null,
    /** Polaris, about 0.6° from the north pole; null in the southern hemisphere or without a location. */
    val polaris: HorizontalDirection? = null,
    /** From where the phone points to the pole; null until both are known. */
    val correction: Correction? = null,
    val onTarget: Boolean = false,
    val siteName: String? = null,
    val needsLocation: Boolean = false,
    val sensorUnavailable: Boolean = false,
)

/**
 * State holder for rough polar alignment: point the mount's polar axis at the celestial pole
 * using the phone's orientation sensors. Sensors run only while the screen collects [uiState].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PolarAlignmentViewModel(
    sites: SiteRepository,
    private val pointing: PointingRepository,
    private val now: () -> Instant = { Clock.System.now() },
) : ViewModel() {

    private val axis = MutableStateFlow(PointingAxis.CAMERA)

    val uiState: StateFlow<PolarAlignmentUiState> = combine(sites.observeActiveSite(), axis) { site, axis -> site to axis }
        .flatMapLatest { (site, axis) ->
            val location = site.location
            val base = PolarAlignmentUiState(
                axis = axis,
                pole = location?.let { PointingMath.celestialPole(it.latitudeDegrees) },
                // Polaris circles the pole about once a day, 0.17° an hour: once per opening is enough.
                polaris = location?.takeIf { it.latitudeDegrees >= 0 }?.let {
                    val p = Sky.position(POLARIS, now(), it)
                    HorizontalDirection(p.altitudeDegrees, p.azimuthDegrees)
                },
                siteName = (site as? ActiveSite.Saved)?.site?.name,
                needsLocation = location == null,
                sensorUnavailable = !pointing.isSensorAvailable,
            )
            if (!pointing.isSensorAvailable) return@flatMapLatest flowOf(base)
            pointing.observePointing(axis, location)
                .map { reading ->
                    val here = HorizontalDirection(reading.altitudeDegrees, reading.azimuthDegrees)
                    val correction = base.pole?.let { PointingMath.correction(here, it) }
                    base.copy(
                        pointing = reading,
                        correction = correction,
                        onTarget = correction?.isWithin(ON_TARGET_DEGREES) == true,
                    )
                }
                .onStart { emit(base) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PolarAlignmentUiState())

    fun selectAxis(newAxis: PointingAxis) {
        axis.value = newAxis
    }

    companion object {
        /** Polaris (α UMi), J2000. */
        val POLARIS = SkyTarget.Fixed(rightAscensionHours = 2.530301028, declinationDegrees = 89.264109444)

        /**
         * Close enough for a rough alignment: phone compasses are good to a few degrees at best,
         * and a drift alignment or plate-solving polar alignment finishes the job.
         */
        const val ON_TARGET_DEGREES = 1.0
    }
}
