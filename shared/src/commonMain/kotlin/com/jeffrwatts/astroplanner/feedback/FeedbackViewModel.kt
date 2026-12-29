package com.jeffrwatts.astroplanner.feedback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.equipment.data.EquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.EquipmentSetup
import com.jeffrwatts.astroplanner.feedback.data.Feedback
import com.jeffrwatts.astroplanner.feedback.data.FeedbackRepository
import com.jeffrwatts.astroplanner.feedback.data.FeedbackResult
import com.jeffrwatts.astroplanner.objectdetails.ComputeObjectNightUseCase
import com.jeffrwatts.astroplanner.photometry.PhotometryDetails
import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import com.jeffrwatts.astroplanner.photometry.details
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.PendingState
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.planning.data.PlanningTimeRepository
import com.jeffrwatts.astroplanner.plans.data.ObjectPlanRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * What the feedback is about: the app in general, or an object whose details screen it was sent
 * from, at the time that screen showed. One value so it can be passed to the ViewModel's factory.
 */
data class FeedbackTopic(val objectId: String? = null, val timeEpochMillis: Long? = null)

enum class FeedbackStatus { EDITING, SENT, NOT_SENT_IN_DEVELOPMENT }

data class FeedbackUiState(
    /** The photometry target the feedback is about, by name; null for general feedback. */
    val subjectName: String? = null,
    val text: String = "",
    /** What is sent along with the text, in words, so the person can see it before sending. */
    val attached: List<AttachedInfo> = listOf(AttachedInfo.APP_AND_SCREENS, AttachedInfo.SITE_TIME),
    val status: FeedbackStatus = FeedbackStatus.EDITING,
) {
    val canSend: Boolean get() = text.isNotBlank() && status == FeedbackStatus.EDITING
}

/** Each kind of fact sent with feedback, for the platform to describe. */
enum class AttachedInfo {
    /** App version, phone model and the screens opened before. */
    APP_AND_SCREENS,

    /** The site's time zone and the time shown; never the site's position or name. */
    SITE_TIME,

    /** A star's chart, comparison stars and the predicted maxima or minima shown. */
    STAR_DETAILS,

    /** The field of view of the setup chosen for the star. */
    FIELD_OF_VIEW,
}

/**
 * Sends feedback typed in the app (Tools › Send feedback, or Report a problem from a photometry
 * target's details), with what the app knew. For a photometry target that is what its details
 * screen showed: chart, comparison stars and the predicted events for the night, recomputed here
 * for the same site and time.
 */
class FeedbackViewModel(
    private val topic: FeedbackTopic,
    private val feedback: FeedbackRepository,
    photometry: PhotometryRepository,
    sites: SiteRepository,
    equipment: EquipmentRepository,
    plans: ObjectPlanRepository,
    planning: PlanningTimeRepository,
    private val computeObjectNight: ComputeObjectNightUseCase,
    private val clock: Clock = Clock.System,
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val input = MutableStateFlow(Input())

    private val objectId = topic.objectId
    private val target = if (objectId == null) flowOf(null) else combine(
        photometry.observeTarget(objectId),
        photometry.observeComparisonStars(objectId),
        photometry.observeAddedIds(),
        photometry.observePending(),
    ) { target, stars, added, pending ->
        target?.let { StarInputs(it, stars, if (it.id in added) pending[it.id] ?: PendingState.DOWNLOADING else PendingState.NOT_ADDED) }
    }

    private val setup = combine(plans.observePlans(), equipment.observeSetups()) { plans, setups ->
        val chosen = plans.firstOrNull { it.objectId == objectId }?.equipmentSetupId
        setups.firstOrNull { it.id == chosen }
    }

    /** The facts sent with the text, worked out as the screen opens and kept up to date. */
    private val context: StateFlow<Context?> = combine(target, sites.observeActiveSite(), setup, planning.plannedTime) { star, site, setup, planned ->
        val time = topic.timeEpochMillis?.let(Instant::fromEpochMilliseconds) ?: planned ?: clock.now()
        Context(star, siteContext(site, time) + (star?.let { starContext(it, site, time, setup) }.orEmpty()), setup)
    }.flowOn(computeDispatcher).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val uiState: StateFlow<FeedbackUiState> = combine(input, context) { input, context ->
        FeedbackUiState(
            subjectName = context?.star?.target?.name,
            text = input.text,
            attached = listOfNotNull(
                AttachedInfo.APP_AND_SCREENS,
                AttachedInfo.SITE_TIME,
                AttachedInfo.STAR_DETAILS.takeIf { context?.star != null },
                AttachedInfo.FIELD_OF_VIEW.takeIf { context?.star != null && context.setup != null },
            ),
            status = input.status,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedbackUiState())

    fun edit(text: String) = input.update { if (it.status == FeedbackStatus.EDITING) it.copy(text = text.take(MAX_LENGTH)) else it }

    fun send() {
        val current = input.value
        if (current.text.isBlank() || current.status != FeedbackStatus.EDITING) return
        val context = context.value
        val result = feedback.send(
            Feedback(
                message = current.text.trim(),
                about = if (context?.star != null) "photometry_star" else "general",
                subject = context?.star?.target?.id ?: objectId,
                context = context?.facts.orEmpty(),
            ),
        )
        input.update {
            it.copy(status = if (result == FeedbackResult.SENT) FeedbackStatus.SENT else FeedbackStatus.NOT_SENT_IN_DEVELOPMENT)
        }
    }

    private fun starContext(star: StarInputs, site: ActiveSite, time: Instant, setup: EquipmentSetup?): Map<String, String> {
        val location = site.location
        val night = location?.let {
            computeObjectNight(SkyTarget.Fixed(star.target.rightAscensionHours, star.target.declinationDegrees), it, time)
        }
        val details = star.target.details(star.stars, night?.chartStart, night?.chartEnd, location, star.pending)
        return starFacts(star.target, details, night?.chartStart, night?.chartEnd, site.timeZoneId, setup)
    }

    private data class Input(val text: String = "", val status: FeedbackStatus = FeedbackStatus.EDITING)

    private data class StarInputs(val target: PhotometryTarget, val stars: List<ComparisonStar>, val pending: PendingState)

    private data class Context(val star: StarInputs?, val facts: Map<String, String>, val setup: EquipmentSetup?)

    private companion object {
        const val MAX_LENGTH = 2_000
    }
}

/** The site's kind and time zone and the time shown: never its position or name. */
internal fun siteContext(site: ActiveSite, time: Instant): Map<String, String> = buildMap {
    put("shownTime", time.toString())
    put("site.kind", if (site is ActiveSite.Saved) "saved" else "device_location")
    site.timeZoneId?.let { put("site.timeZone", it) }
}

/** A photometry target as its details screen showed it, as text for whoever reads the feedback. */
internal fun starFacts(
    target: PhotometryTarget,
    details: PhotometryDetails,
    nightStart: Instant?,
    nightEnd: Instant?,
    timeZoneId: String?,
    setup: EquipmentSetup?,
): Map<String, String> = buildMap {
    put("star.id", target.id)
    put("star.name", target.name)
    put("star.kind", target.kind.name.lowercase())
    target.auid?.let { put("star.auid", it) }
    target.variableType?.let { put("star.type", it) }
    details.rangeText?.let { put("star.range", it) }
    details.periodText?.let { put("star.period", it) }
    target.ephemeris?.let { put("star.ephemeris", it.toString()) }
    put("star.chart", target.chartId.ifBlank { "none yet" })
    put("star.comparisons", "${details.starCount} stars, bands ${details.bands.joinToString(" ").ifEmpty { "none" }}")
    details.pending?.let { put("star.state", it.name.lowercase()) }
    if (nightStart != null && nightEnd != null) put("night", "$nightStart to $nightEnd")
    val zone = timeZoneId?.let { runCatching { TimeZone.of(it) }.getOrNull() }
    val kind = details.eventKind?.name?.lowercase() ?: "event"
    put(
        "star.events",
        details.events.joinToString("; ") { event ->
            val local = zone?.let { z -> " (${event.time.toLocalDateTime(z).time} local)" }.orEmpty()
            "$kind ${event.time}$local ${event.uncertaintyText} at ${event.altitudeDegrees.roundToInt()}°"
        }.ifEmpty { "none shown" },
    )
    setup?.fieldOfView?.let { fov ->
        put("setup.fieldOfView", "${(fov.widthDegrees * 60).roundToInt()}′ × ${(fov.heightDegrees * 60).roundToInt()}′, ${(fov.arcsecondsPerPixel * 100).roundToInt() / 100.0}″/px")
    }
}
