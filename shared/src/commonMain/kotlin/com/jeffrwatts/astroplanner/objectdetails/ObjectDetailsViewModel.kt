package com.jeffrwatts.astroplanner.objectdetails

import com.jeffrwatts.astroplanner.campaigns.data.CampaignRepository
import com.jeffrwatts.astroplanner.fieldofview.FieldMarker
import com.jeffrwatts.astroplanner.fieldofview.photometryMarkers
import com.jeffrwatts.astroplanner.photometry.PhotometryDetails
import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import com.jeffrwatts.astroplanner.photometry.details
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.PendingState
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.core.retry.retryWithBackoff
import com.jeffrwatts.astroplanner.core.domain.ObserveObjectsUseCase
import com.jeffrwatts.astroplanner.image.data.photosByObjectId
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.astro.SolarSystemBody
import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.equipment.data.EquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.EquipmentSetup
import com.jeffrwatts.astroplanner.hidden.data.HiddenObjectRepository
import com.jeffrwatts.astroplanner.plans.data.ObjectPlan
import com.jeffrwatts.astroplanner.plans.data.ObjectPlanRepository
import com.jeffrwatts.astroplanner.image.data.ObjectImageRepository
import com.jeffrwatts.astroplanner.skyimage.data.FramedPicture
import com.jeffrwatts.astroplanner.skyimage.data.framedPictureUrl
import com.jeffrwatts.astroplanner.preferences.data.ObservingPreferencesRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
import com.jeffrwatts.astroplanner.skytonight.SolarSystemObjects
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import com.jeffrwatts.astroplanner.core.format.formatAngularSize
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Instant

/** Everything the object details screen renders. */
data class ObjectDetailsUiState(
    val name: String = "",
    /** The owner's photo of the object, else its survey picture; null for neither. */
    val imageUrl: String? = null,
    /** [imageUrl] is a survey picture (Digitized Sky Survey), which the screen credits. */
    val imageIsSurvey: Boolean = false,
    /** What kind of object it is, for the drawn picture shown when there is no photo. */
    val kind: SkyObjectKind? = null,
    val deepSkyType: ObjectType? = null,
    /** Catalog id for deep-sky objects ("ngc6888"); null for the Moon and planets. */
    val catalogId: String? = null,
    /** True for an object the user saved from a lookup; it can be removed. */
    val isCustom: Boolean = false,
    /**
     * The name shown beside the type: the best catalog designation ("NGC 2237"), or for saved
     * objects the source's name ("UGC 1810"). Null for the Moon and planets.
     */
    val designation: String? = null,
    /** Every other name the object goes by, common names first ("Caldwell 49", "Sh2-275"). */
    val otherNames: List<String> = emptyList(),
    /** Angular size, "1.33° × 1.00°", where the catalog has one. */
    val sizeText: String? = null,
    /** "Emission Nebula · Cygnus (Cyg)" for deep-sky objects, "Planet" or "Moon" otherwise. */
    val description: String? = null,
    /**
     * Coordinates to show. For deep-sky objects the catalog's J2000 position; for the Moon and
     * planets the apparent position of date at [time], since they move.
     */
    val coordinates: Coordinates? = null,
    val siteName: String? = null,
    val timeZoneId: String? = null,
    val time: Instant? = null,
    /** Null until computed, or when there is no location. */
    val night: ObjectNight? = null,
    val needsLocation: Boolean = false,
    /** The object is no longer in the catalog (removed by a refresh). */
    val notFound: Boolean = false,
    /** The object is Jupiter, which has a moons and Red Spot planner. */
    val isJupiter: Boolean = false,
    /** The object can be hidden from Tonight: not a photometry target, which Tonight never lists. */
    val canHide: Boolean = true,
    /** The user hid it from their lists (ADR 0027); the screen offers Unhide. */
    val isHidden: Boolean = false,
    /** The object is bookmarked on My list (ADR 0029). The screen offers Remove from list instead of Hide. */
    val isOnMyList: Boolean = false,
    /** The object was just taken off My list; the screen offers Undo, then calls `removalShown`. */
    val removedFromMyList: Boolean = false,
    /** The setup chosen for the object, bookmarked or not; null for none. */
    val equipmentSetupId: Long? = null,
    /** The setups the user can choose from, in the order Settings lists them. */
    val equipmentSetups: List<SetupOption> = emptyList(),
    /** AstroBin's image search for the object, to see how others have photographed it; null for photometry targets. */
    val astroBinUrl: String? = null,
    /** A photometry target's predicted events, chart and stars (ADR 0031); null for other objects. */
    val photometry: PhotometryDetails? = null,
    /** The survey picture's height in degrees (its width is 16/9 of that); null without one. */
    val heroHeightDegrees: Double? = null,
    /**
     * A photometry target's variable and chart stars inside the survey picture, circled and
     * labeled over it as in field of view; empty for other objects.
     */
    val heroMarkers: List<FieldMarker> = emptyList(),
    /**
     * An entry of the photometry index, a variable star or a standard field (ADR 0032), which can be
     * added to the Photometry tab; [isInPhotometry] when the user added it.
     */
    val isPhotometryTarget: Boolean = false,
    val isInPhotometry: Boolean = false,
    /** The AAVSO campaigns asking for this star (ADR 0038), newest first; each opens its campaign page. */
    val campaigns: List<CampaignLink> = emptyList(),
) {
    /**
     * A survey picture that fails to load is tried again while the screen shows (ADR 0033): it may
     * not be made yet. Not for a photometry target outside the tab, whose picture is made only once
     * it is added.
     */
    val retryPicture: Boolean get() = imageIsSurvey && photometry?.pending != PendingState.NOT_ADDED

    /**
     * The bookmark is offered: not for a photometry target until it is added to Photometry, since
     * My list shows only objects the app keeps (the whole index is not one of them).
     */
    val canSaveToMyList: Boolean get() = !isPhotometryTarget || isInPhotometry || isOnMyList

    /** The More menu has something to offer; an unsaved photometry target has nothing to hide or delete. */
    val hasMoreActions: Boolean get() = isOnMyList || isHidden || canHide || isCustom
}

/** A campaign that asks for the object: AAVSO's number and the campaign's title. */
data class CampaignLink(val id: Int, val title: String)

/** An equipment setup as a choice: its id and the name the user gave it. */
data class SetupOption(val id: Long, val name: String)

data class Coordinates(val rightAscensionHours: Double, val declinationDegrees: Double, val isJ2000: Boolean)

/**
 * State holder for one object's details, for the night containing [time] (the time Sky Tonight
 * was showing). Recomputes if the site or the catalog changes.
 */
class ObjectDetailsViewModel(
    private val objectId: String,
    private val time: Instant,
    private val deepSkyObjects: DeepSkyObjectRepository,
    objects: ObserveObjectsUseCase,
    images: ObjectImageRepository,
    sites: SiteRepository,
    preferences: ObservingPreferencesRepository,
    private val hidden: HiddenObjectRepository,
    private val plans: ObjectPlanRepository,
    equipment: EquipmentRepository,
    private val computeObjectNight: ComputeObjectNightUseCase,
    photometry: PhotometryRepository,
    private val campaigns: CampaignRepository,
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    init {
        // The campaign list is otherwise read only when the Campaigns screen opens; a photometry
        // target's details bring it up to date (at most every 12 hours) so its campaigns show here.
        viewModelScope.launch { if (photometry.observeTarget(objectId).first() != null) campaigns.refresh() }
    }

    /** The campaigns asking for this object, newest first as the campaign list orders them. */
    private val campaignLinks = combine(campaigns.observeCampaigns(), campaigns.observeCampaignsByTarget()) { all, byTarget ->
        val ids = byTarget[objectId].orEmpty().toSet()
        all.filter { it.id in ids }.map { CampaignLink(it.id, it.title) }
    }

    /** The user's choices about this object: hidden, its plan, and the setups to pick from. */
    private val curation = combine(hidden.observeHiddenIds(), plans.observePlans(), equipment.observeSetups()) { hiddenIds, plans, setups ->
        Curation(objectId in hiddenIds, plans.firstOrNull { it.objectId == objectId }, setups)
    }

    /** When the object was bookmarked, kept after [removeFromMyList] for Undo until the screen has shown it. */
    private val removedBookmark = MutableStateFlow<Instant?>(null)

    /** This object as a photometry target, with its chart's stars; null for other objects. */
    private val photometryRepository = photometry

    private val photometryTarget = combine(photometry.observeTarget(objectId), photometry.observeComparisonStars(objectId)) { target, stars ->
        target?.let { it to stars }
    }

    val uiState: StateFlow<ObjectDetailsUiState> = combine(
        sites.observeActiveSite(),
        objects(objectId),
        images.observeImageUrls(),
        preferences.observeMinimumAltitude(),
        curation,
    ) { site, objects, photos, minimumAltitude, curation ->
        val imageUrl = photosByObjectId(objects, photos)[objectId]
        val body = SolarSystemObjects.byId(objectId)
        val dso = if (body == null) objects.firstOrNull { it.id == objectId } else null
        val target = when {
            body != null -> SkyTarget.SolarSystem(body.first)
            dso != null -> SkyTarget.Fixed(dso.rightAscensionHours, dso.declinationDegrees)
            else -> return@combine ObjectDetailsUiState(notFound = true)
        }
        val location = site.location
        val night = location?.let { computeObjectNight(target, it, time, minimumAltitude) }
        val surveyPicture = if (imageUrl == null && dso != null) {
            framedPictureUrl(EquatorialPosition(dso.rightAscensionHours, dso.declinationDegrees), dso.frameArcmin, FramedPicture.HERO)
        } else {
            null
        }
        ObjectDetailsUiState(
            name = body?.second ?: dso!!.name,
            imageUrl = imageUrl ?: surveyPicture,
            imageIsSurvey = surveyPicture != null,
            heroHeightDegrees = dso?.frameArcmin?.takeIf { surveyPicture != null }?.let { it / 60.0 },
            kind = when {
                dso != null -> SkyObjectKind.DEEP_SKY
                body?.first == SolarSystemBody.MOON -> SkyObjectKind.MOON
                else -> SkyObjectKind.PLANET
            },
            deepSkyType = dso?.type,
            canHide = dso?.type?.isPhotometry != true,
            catalogId = dso?.id,
            isCustom = dso?.isCustom == true,
            designation = dso?.let { it.designation ?: it.designations.firstOrNull() ?: it.id },
            otherNames = dso?.let { d -> (d.aliases + d.designations).distinct().filter { it != d.name && it != d.designations.firstOrNull() } }.orEmpty(),
            sizeText = dso?.size?.let(::formatAngularSize),
            description = when {
                dso != null -> listOfNotNull(dso.subType.takeIf { it.isNotBlank() }, constellationLabel(dso.constellation, dso.constellationAbbreviation))
                    .joinToString(" · ").ifEmpty { null }
                body?.first == SolarSystemBody.MOON -> null
                else -> "Planet"
            },
            coordinates = when {
                dso != null -> Coordinates(dso.rightAscensionHours, dso.declinationDegrees, isJ2000 = true)
                night != null -> Coordinates(night.apparentEquatorial.rightAscensionHours, night.apparentEquatorial.declinationDegrees, isJ2000 = false)
                else -> null
            },
            siteName = (site as? ActiveSite.Saved)?.site?.name,
            timeZoneId = site.timeZoneId,
            time = time,
            night = night,
            needsLocation = location == null,
            isJupiter = body?.first == SolarSystemBody.JUPITER,
            isHidden = curation.isHidden,
            isOnMyList = curation.plan?.isBookmarked == true,
            equipmentSetupId = curation.plan?.equipmentSetupId,
            equipmentSetups = curation.setups.map { SetupOption(it.id, it.name) },
            // Photometry targets are measured, not imaged for show: an AstroBin search has nothing to offer.
            astroBinUrl = if (dso?.type?.isPhotometry == true) {
                null
            } else {
                AstroBinLink.searchUrl(AstroBinLink.searchTerm(body?.second ?: dso!!.name, dso))
            },
        )
    }.combine(combine(photometryTarget, sites.observeActiveSite(), photometry.observeAddedIds(), photometry.observePending(), ::PhotometryInputs)) { state, inputs ->
        val (target, site, added, pending) = inputs
        target ?: return@combine state
        val (t, stars) = target
        val pendingState = if (t.id in added) pending[t.id] ?: PendingState.DOWNLOADING else PendingState.NOT_ADDED
        val heroMarkers = state.heroHeightDegrees?.let { height ->
            photometryMarkers(t, stars, EquatorialPosition(t.rightAscensionHours, t.declinationDegrees), height * HERO_ASPECT / 2, height / 2)
        }.orEmpty()
        state.copy(
            photometry = t.details(stars, state.night?.chartStart, state.night?.chartEnd, site.location, pendingState),
            heroMarkers = heroMarkers,
            isPhotometryTarget = true,
            isInPhotometry = t.id in added,
        )
    }.flowOn(computeDispatcher)
        .combine(campaignLinks) { state, links -> state.copy(campaigns = links) }
        .combine(removedBookmark) { state, removed -> state.copy(removedFromMyList = removed != null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ObjectDetailsUiState())

    private val removed = MutableStateFlow(false)

    /** True once [remove] has finished; the screen closes on it. */
    val isRemoved: StateFlow<Boolean> = removed

    /** Removes the object if the user saved it. Catalog objects are left alone. */
    fun remove() {
        if (!uiState.value.isCustom) return
        viewModelScope.launch {
            deepSkyObjects.removeCustomObject(objectId)
            hidden.unhide(objectId)
            plans.forget(objectId)
            removed.value = true
        }
    }

    /** Adds this variable star or standard field to the Photometry tab; its chart arrives with its file. */
    fun addToPhotometry() {
        viewModelScope.launch { photometryRepository.add(objectId) }
    }

    fun removeFromPhotometry() {
        viewModelScope.launch { photometryRepository.remove(objectId) }
    }

    private var fetchingPending: Job? = null

    /**
     * The screen is showing (ADR 0033): keep trying, with backoff, for this target's file while any is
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
        photometryRepository.observeAddedIds()
            .combine(photometryRepository.observeTarget(objectId)) { added, target -> objectId in added && target != null && target.chartId.isBlank() }
            .distinctUntilChanged()
            .collectLatest { waiting -> if (waiting) retryWithBackoff { photometryRepository.fetchPending(setOf(objectId)) } }
    }

    /**
     * Hides the object from the user's lists (ADR 0027); it stays open here. A saved object is
     * not hidden: it is taken off My list first ([removeFromMyList]).
     */
    fun hide() {
        viewModelScope.launch {
            if (plan()?.isBookmarked != true) hidden.hide(objectId)
        }
    }

    /** Bookmarks the object on My list, and unhides it: bookmarking says the user wants it. */
    fun saveToMyList() {
        val state = uiState.value
        if (state.notFound || state.kind == null || state.isOnMyList) return
        viewModelScope.launch {
            hidden.unhide(objectId)
            plans.bookmark(objectId)
        }
    }

    /** Takes the object off My list; its setup and framing stay. [undoRemoveFromMyList] puts it back. */
    fun removeFromMyList() {
        viewModelScope.launch {
            val at = plan()?.bookmarkedAt ?: return@launch
            plans.removeBookmark(objectId)
            removedBookmark.value = at
        }
    }

    fun undoRemoveFromMyList() {
        val at = removedBookmark.value ?: return
        removedBookmark.value = null
        viewModelScope.launch { plans.bookmark(objectId, at) }
    }

    fun removalShown() {
        removedBookmark.value = null
    }

    /** Chooses the object's equipment setup, or none ([setupId] null), bookmarked or not. */
    fun setEquipment(setupId: Long?) {
        viewModelScope.launch { plans.setEquipment(objectId, setupId) }
    }

    private suspend fun plan(): ObjectPlan? = plans.observePlans().first().firstOrNull { it.objectId == objectId }

    fun unhide() {
        viewModelScope.launch { hidden.unhide(objectId) }
    }

    private class Curation(val isHidden: Boolean, val plan: ObjectPlan?, val setups: List<EquipmentSetup>)

    private fun constellationLabel(name: String?, abbreviation: String?): String? {
        name ?: return null
        return abbreviation?.let { "$name ($it)" } ?: name
    }
}

/** The survey picture's width over its height (`specs/sky-images.md`). */
private const val HERO_ASPECT = 16.0 / 9.0

/** What the details screen needs from the photometry side, in one value for `combine`. */
private data class PhotometryInputs(
    val target: Pair<PhotometryTarget, List<ComparisonStar>>?,
    val site: ActiveSite,
    val added: Set<String>,
    val pending: Map<String, PendingState>,
)
