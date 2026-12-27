package com.jeffrwatts.astroplanner.mylist

import com.jeffrwatts.astroplanner.core.domain.ObserveObjectsUseCase
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Night
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyPosition
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.astro.SolarSystemBody

import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.equipment.data.EquipmentRepository
import com.jeffrwatts.astroplanner.image.data.ObjectImageRepository
import com.jeffrwatts.astroplanner.plans.data.ObjectPlan
import com.jeffrwatts.astroplanner.plans.data.ObjectPlanRepository
import com.jeffrwatts.astroplanner.planning.data.PlanningTimeRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.skyimage.data.thumbnailsWithSurveyPictures
import com.jeffrwatts.astroplanner.skytonight.ComputeSkyTonightUseCase
import com.jeffrwatts.astroplanner.skytonight.NightView
import com.jeffrwatts.astroplanner.skytonight.Nights
import com.jeffrwatts.astroplanner.skytonight.PlanningTimeControls
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
import com.jeffrwatts.astroplanner.skytonight.SolarSystemObjects
import com.jeffrwatts.astroplanner.skytonight.everyMinute
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/** One row of My list. */
data class MyListRow(
    val objectId: String,
    /** The object's name; its id if it has left the catalog. */
    val name: String,
    /** "NGC 2237 · Emission Nebula" for deep-sky objects, "Planet" or "Moon" otherwise. */
    val description: String?,
    val kind: SkyObjectKind,
    /** For the drawn picture when there is no thumbnail; null for the Moon and planets. */
    val deepSkyType: ObjectType?,
    /** The owner's photo, else the survey picture; null for neither. */
    val thumbnailUrl: String?,
    /** The chosen equipment setup's name, if any. */
    val setupName: String?,
    /** The object has a saved framing. */
    val isFraming: Boolean,
    /** Where it is at the time shown; null without a location or for an object no longer in the catalog. */
    val position: SkyPosition? = null,
    /** Its transit during the night shown. */
    val transit: Instant? = null,
    /** While it is below the horizon, when it next rises; null if it is up or never rises. */
    val rises: Instant? = null,
) {
    /** Above the horizon at the time shown. */
    val isUp: Boolean get() = (position?.altitudeDegrees ?: 0.0) > 0.0
}

data class MyListUiState(
    /**
     * Up first, highest first, then those below the horizon by when they rise. Without a
     * location, most recently added first. Null until loaded.
     */
    val rows: List<MyListRow>? = null,
    /** The name of the object just removed, while Undo is offered. */
    val removedName: String? = null,
    /** IANA id the screen shows times in: the site's. Null until known. */
    val timeZoneId: String? = null,
    /** The date, time and Moon header; null without a location. */
    val nightView: NightView? = null,
) {
    /** The date of the evening shown, for the header and the date picker. */
    fun eveningDate(zone: TimeZone): LocalDate? = nightView?.eveningDate(zone)
}

/**
 * State holder for the My list tab (ADR 0029): the bookmarked objects, with their pictures and
 * setups, where they are at the time shown, and the same date, time and Moon header as Tonight. The
 * time is shared with Tonight ([PlanningTimeControls]). An object that left the catalog keeps its
 * row, under its id.
 */
class MyListViewModel(
    private val plans: ObjectPlanRepository,
    objects: ObserveObjectsUseCase,
    images: ObjectImageRepository,
    equipment: EquipmentRepository,
    sites: SiteRepository,
    planning: PlanningTimeRepository,
    computeSkyTonight: ComputeSkyTonightUseCase,
    clock: Clock = Clock.System,
    ticks: Flow<Unit> = everyMinute(),
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val controls = PlanningTimeControls(planning, sites, computeSkyTonight, clock, computeDispatcher, viewModelScope)

    /** The row just removed and when its object was bookmarked, for Undo. */
    private val removed = MutableStateFlow<Pair<MyListRow, ObjectPlan>?>(null)

    /** Bookmarked plans, most recently bookmarked first. */
    private val bookmarked: Flow<List<ObjectPlan>> =
        plans.observePlans().map { all -> all.filter { it.isBookmarked }.sortedByDescending { it.bookmarkedAt } }

    private val thumbnails = combine(objects(), images.observeThumbnailUrls(), ::thumbnailsWithSurveyPictures)

    /** The sky for the items at the time shown; recomputed on every tick and time change, latest kept. */
    private val sky: Flow<ListSky> = combine(
        sites.observeActiveSite(),
        bookmarked,
        objects(),
        controls.shownTime(ticks),
        planning.plannedTime,
    ) { site, items, objects, at, planned ->
        val byId = objects.associateBy { it.id }
        ListSky(site, items, byId, skyAt(site.location, items, byId, at, isLive = planned == null))
    }.flowOn(computeDispatcher).conflate()

    val uiState: StateFlow<MyListUiState> = combine(
        sky,
        thumbnails,
        equipment.observeSetups(),
        removed,
    ) { (site, items, byId, computed), thumbnails, setups, removed ->
        val setupNames = setups.associate { it.id to it.name }
        val rows = items.map { item ->
                val solar = SolarSystemObjects.byId(item.objectId)
                val body = solar?.first
                val dso = byId[item.objectId]
                val name = solar?.second ?: dso?.name ?: item.objectId
                MyListRow(
                    objectId = item.objectId,
                    name = name,
                    description = when {
                        body == SolarSystemBody.MOON -> "Moon"
                        body != null -> "Planet"
                        dso != null -> listOfNotNull(
                            (dso.designation ?: dso.designations.firstOrNull())?.takeIf { it != name },
                            dso.subType.takeIf { it.isNotBlank() },
                        ).joinToString(" · ").ifEmpty { null }
                        else -> null
                    },
                    kind = when {
                        body == SolarSystemBody.MOON -> SkyObjectKind.MOON
                        body != null -> SkyObjectKind.PLANET
                        else -> SkyObjectKind.DEEP_SKY
                    },
                    deepSkyType = dso?.type,
                    thumbnailUrl = thumbnails[item.objectId],
                    setupName = item.equipmentSetupId?.let(setupNames::get),
                    isFraming = item.framing != null,
                    position = computed?.rows?.get(item.objectId)?.position,
                    transit = computed?.rows?.get(item.objectId)?.transit,
                    rises = computed?.rows?.get(item.objectId)?.rises,
                )
            }
        MyListUiState(
            rows = if (computed == null) rows else upFirst(rows),
            removedName = removed?.first?.name,
            timeZoneId = site.timeZoneId,
            nightView = computed?.nightView,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MyListUiState())

    /** Moves within the night shown: [fraction] 0 is dusk, 1 is dawn. */
    fun scrubNight(fraction: Float) = controls.scrubNight(uiState.value.nightView?.night, fraction)

    /** Shows the start of the coming night (used during the day). */
    fun showTonight() = controls.showTonight(uiState.value.nightView?.night)

    /** Moves the shown time by whole days (negative for earlier), landing in a night. */
    fun shiftNights(nights: Int) = controls.shiftNights(nights)

    /** Shows the start of the night that begins on the evening of [date], in the site's zone. */
    fun selectNight(date: LocalDate) = controls.selectNight(date, uiState.value.timeZoneId)

    fun returnToNow() = controls.returnToNow()

    /** Takes an object off My list; [undoRemove] puts it back until the next removal or [removalShown]. */
    fun remove(objectId: String) {
        viewModelScope.launch {
            val row = uiState.value.rows?.firstOrNull { it.objectId == objectId } ?: return@launch
            val plan = bookmarked.first().firstOrNull { it.objectId == objectId } ?: return@launch
            plans.removeBookmark(objectId)
            removed.value = row to plan
        }
    }

    fun undoRemove() {
        val (_, plan) = removed.value ?: return
        removed.value = null
        viewModelScope.launch { plans.bookmark(plan.objectId, plan.bookmarkedAt) }
    }

    /** The screen has finished offering Undo. */
    fun removalShown() {
        removed.value = null
    }

    private data class ListSky(val site: ActiveSite, val items: List<ObjectPlan>, val objects: Map<String, DeepSkyObject>, val computed: ComputedSky?)

    internal class ComputedSky(val nightView: NightView, val rows: Map<String, RowSky>)

    internal class RowSky(val position: SkyPosition, val transit: Instant, val rises: Instant?)

    internal companion object {
        /** Up first, highest first; then the rest by when they rise, those that never rise last. */
        fun upFirst(rows: List<MyListRow>): List<MyListRow> {
            val (up, down) = rows.partition { it.isUp }
            return up.sortedByDescending { it.position?.altitudeDegrees } +
                down.sortedWith(compareBy(nullsLast()) { it.rises })
        }

        /**
         * Where each item is at [at]: its position, its transit during the night, and, below the
         * horizon, its next rise. A handful of items, so rises are searched for here, unlike on
         * Tonight. Null without a location.
         */
        fun skyAt(location: GeoLocation?, items: List<ObjectPlan>, objects: Map<String, DeepSkyObject>, at: Instant, isLive: Boolean): ComputedSky? {
            location ?: return null
            val night: Night? = Nights.around(location, at)
            val rows = items.mapNotNull { item ->
                val target = targetOf(item.objectId, objects) ?: return@mapNotNull null
                val position = Sky.position(target, at, location)
                val rises = if (position.altitudeDegrees > 0) null else Sky.nextRise(target, at, location)
                item.objectId to RowSky(position, Nights.transitFor(target, night, location, at), rises)
            }.toMap()
            return ComputedSky(NightView(at, isLive, night, Nights.moonFor(night, location, at)), rows)
        }

        private fun targetOf(objectId: String, objects: Map<String, DeepSkyObject>): SkyTarget? {
            SolarSystemObjects.byId(objectId)?.let { return SkyTarget.SolarSystem(it.first) }
            val dso = objects[objectId] ?: return null
            return SkyTarget.Fixed(dso.rightAscensionHours, dso.declinationDegrees)
        }
    }
}
