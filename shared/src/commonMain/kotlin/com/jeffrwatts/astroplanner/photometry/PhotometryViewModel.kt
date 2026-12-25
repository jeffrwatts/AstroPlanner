package com.jeffrwatts.astroplanner.photometry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.Constellations
import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyPosition
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.photometry.model.typeLabel
import com.jeffrwatts.astroplanner.planning.data.PlanningTimeRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.skyimage.data.FramedPicture
import com.jeffrwatts.astroplanner.skyimage.data.framedPictureUrl
import com.jeffrwatts.astroplanner.skytonight.ComputeSkyTonightUseCase
import com.jeffrwatts.astroplanner.skytonight.NightView
import com.jeffrwatts.astroplanner.skytonight.Nights
import com.jeffrwatts.astroplanner.skytonight.PlanningTimeControls
import com.jeffrwatts.astroplanner.skytonight.everyMinute
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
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
    /** "δ Scuti variable · Monoceros (Mon)", "Landolt standard field · Orion (Ori)". */
    val description: String,
    val kind: PhotometryKind,
    /** The survey thumbnail, framed to the target. */
    val thumbnailUrl: String?,
    /** Where it is at the time shown; null without a location. */
    val position: SkyPosition? = null,
    /** Its transit during the night shown. */
    val transit: Instant? = null,
    /** While it is below the horizon, when it next rises; null if it is up or never rises. */
    val rises: Instant? = null,
) {
    val isUp: Boolean get() = (position?.altitudeDegrees ?: 0.0) > 0.0
}

data class PhotometryUiState(
    /** Up first, highest first, then by when they rise; in the published order without a location. Null until loaded. */
    val rows: List<PhotometryRow>? = null,
    /** Standard fields are listed too, not only variables to time. */
    val showFields: Boolean = false,
    /** IANA id the screen shows times in: the site's. Null until known. */
    val timeZoneId: String? = null,
    /** The date, time and Moon header; null without a location. */
    val nightView: NightView? = null,
) {
    fun eveningDate(zone: TimeZone): LocalDate? = nightView?.eveningDate(zone)
}

/**
 * State holder for the Photometry tab (ADR 0031): the targets, variables only or with the standard
 * fields, where they are at the time shown, and the date, time and Moon header shared with Tonight
 * and My list.
 */
class PhotometryViewModel(
    private val photometry: PhotometryRepository,
    sites: SiteRepository,
    planning: PlanningTimeRepository,
    computeSkyTonight: ComputeSkyTonightUseCase,
    clock: Clock = Clock.System,
    ticks: Flow<Unit> = everyMinute(),
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val controls = PlanningTimeControls(planning, sites, computeSkyTonight, clock, computeDispatcher, viewModelScope)

    private val showFields = MutableStateFlow(false)

    val uiState: StateFlow<PhotometryUiState> = combine(
        sites.observeActiveSite(),
        photometry.observeTargets(),
        showFields,
        controls.shownTime(ticks),
        planning.plannedTime,
    ) { site, targets, fields, at, planned ->
        val shown = targets.filter { fields || it.kind == PhotometryKind.VARIABLE }
        val location = site.location
        val rows = shown.map { rowOf(it, location, at) }
        PhotometryUiState(
            rows = if (location == null) rows else upFirst(rows),
            showFields = fields,
            timeZoneId = site.timeZoneId,
            nightView = location?.let { loc ->
                val night = Nights.around(loc, at)
                NightView(at, planned == null, night, Nights.moonFor(night, loc, at))
            },
        )
    }.flowOn(computeDispatcher).conflate()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhotometryUiState())

    init {
        // The targets are also refreshed with the catalog; this catches a first open after a failed launch refresh.
        viewModelScope.launch { photometry.refresh() }
    }

    /** Lists the standard fields too ([show] true), or only the variables. */
    fun showFields(show: Boolean) {
        showFields.value = show
    }

    fun scrubNight(fraction: Float) = controls.scrubNight(uiState.value.nightView?.night, fraction)

    fun showTonight() = controls.showTonight(uiState.value.nightView?.night)

    fun shiftNights(nights: Int) = controls.shiftNights(nights)

    fun selectNight(date: LocalDate) = controls.selectNight(date, uiState.value.timeZoneId)

    fun returnToNow() = controls.returnToNow()

    internal companion object {
        fun rowOf(target: PhotometryTarget, location: GeoLocation?, at: Instant): PhotometryRow {
            val constellation = Constellations.at(target.rightAscensionHours, target.declinationDegrees)
            val row = PhotometryRow(
                id = target.id,
                name = target.name,
                description = "${target.typeLabel} · ${constellation.name} (${constellation.abbreviation})",
                kind = target.kind,
                thumbnailUrl = framedPictureUrl(EquatorialPosition(target.rightAscensionHours, target.declinationDegrees), target.frameArcmin, FramedPicture.THUMB),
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

        /** Up first, highest first; then the rest by when they rise, those that never rise last. */
        fun upFirst(rows: List<PhotometryRow>): List<PhotometryRow> {
            val (up, down) = rows.partition { it.isUp }
            return up.sortedByDescending { it.position?.altitudeDegrees } + down.sortedWith(compareBy(nullsLast()) { it.rises })
        }
    }
}
