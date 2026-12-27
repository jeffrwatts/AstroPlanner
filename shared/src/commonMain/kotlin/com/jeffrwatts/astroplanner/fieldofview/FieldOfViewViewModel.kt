package com.jeffrwatts.astroplanner.fieldofview

import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.core.domain.ObserveObjectsUseCase
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.astro.FieldOfViewMath
import com.jeffrwatts.astroplanner.astro.SkyOffset

import com.jeffrwatts.astroplanner.equipment.data.EquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.EquipmentSetup
import com.jeffrwatts.astroplanner.plans.data.ObjectPlanRepository
import com.jeffrwatts.astroplanner.plans.data.SavedFraming
import com.jeffrwatts.astroplanner.skyimage.data.SkyImage
import com.jeffrwatts.astroplanner.skyimage.data.SkyImageSource
import com.jeffrwatts.astroplanner.skyimage.data.fieldDegreesFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Everything the field-of-view screen renders. */
data class FieldOfViewUiState(
    val name: String = "",
    val catalogId: String? = null,
    /** The survey image, centred on the object; null until the object is found. */
    val image: SkyImage? = null,
    val setups: List<EquipmentSetup> = emptyList(),
    /** The frame drawn: the active setup. Null when every setup has been deleted. */
    val activeSetup: EquipmentSetup? = null,
    val framing: Framing? = null,
    /** The sky position under the frame's centre (J2000). */
    val frameCenter: EquatorialPosition? = null,
    /**
     * How far the device darkens the survey's sky background: 0 shows the image as served, 1
     * darkens it almost to black. The served image is flat grey, so it opens part way.
     */
    val contrast: Float = FieldOfViewViewModel.DEFAULT_CONTRAST,
    /** The object is not a catalog deep-sky object (or was removed by a refresh). */
    val notFound: Boolean = false,
    /** A save just finished; the screen confirms it, then calls `savedShown`. */
    val justSaved: Boolean = false,
    /**
     * A photometry target's variable and its chart's comparison or standard stars (ADR 0031),
     * circled and labeled over the image; empty for other objects.
     */
    val markers: List<FieldMarker> = emptyList(),
    /** The markers are drawn; the user can turn them off to see the field plainly. */
    val showMarkers: Boolean = true,
    /**
     * A photometry target outside the Photometry tab: its picture is made only once it is added, so
     * a missing one says so and is not tried again. Otherwise a missing picture is on its way, and
     * the screen tries again while it shows (ADR 0033).
     */
    val addToGetPicture: Boolean = false,
    /**
     * An object saved before lookups asked for pictures (backend ADR 0006): none is coming until it
     * is looked up again, so a missing one says so and is not tried again.
     */
    val lookUpAgainForPicture: Boolean = false,
)

/** A star circled over the field: where it is from the image centre, and its label. */
data class FieldMarker(val offset: SkyOffset, val label: String, val kind: FieldMarkerKind)

/**
 * The markers inside a north-up picture centred on [center] and reaching [halfWidthDegrees] east and
 * west and [halfHeightDegrees] north and south of it: the variable (a standard field's centre is not
 * a star, so it gets none) and each chart star, faintest first so the brighter ones draw on top.
 */
fun photometryMarkers(
    target: PhotometryTarget,
    stars: List<ComparisonStar>,
    center: EquatorialPosition,
    halfWidthDegrees: Double,
    halfHeightDegrees: Double,
): List<FieldMarker> {
    fun offset(ra: Double, dec: Double) = FieldOfViewMath.offsetOf(EquatorialPosition(ra, dec), center)
        ?.takeIf { abs(it.eastDegrees) <= halfWidthDegrees && abs(it.northDegrees) <= halfHeightDegrees }
    val comparisons = stars.sortedByDescending { it.v ?: Double.MAX_VALUE }.mapNotNull { star ->
        offset(star.rightAscensionHours, star.declinationDegrees)?.let { FieldMarker(it, star.label, FieldMarkerKind.COMPARISON) }
    }
    val variable = if (target.kind == PhotometryKind.VARIABLE) {
        offset(target.rightAscensionHours, target.declinationDegrees)?.let { FieldMarker(it, target.name, FieldMarkerKind.TARGET) }
    } else {
        null
    }
    return comparisons + listOfNotNull(variable)
}

enum class FieldMarkerKind {
    /** The variable being measured, labeled with its name. */
    TARGET,

    /** A comparison or standard star, labeled as on the AAVSO chart (V × 10: "89" is 8.9). */
    COMPARISON,
}

/**
 * State holder for one object's field-of-view preview: a survey image under the active setup's
 * camera frame. If the object's plan has a framing or a setup, it opens on them; Save writes the
 * framing and the setup to the plan, and Reset clears the framing (ADR 0029). Gestures change [Framing] here, synchronously, and never fetch: one image per
 * object (ADR 0018) and field size, 5° or 10° to suit the active frame. The state is a single [MutableStateFlow] so a drag updates it within the
 * same frame.
 */
class FieldOfViewViewModel(
    private val objectId: String,
    objects: ObserveObjectsUseCase,
    private val equipment: EquipmentRepository,
    private val skyImages: SkyImageSource,
    private val plans: ObjectPlanRepository,
    photometry: PhotometryRepository,
) : ViewModel() {

    /** This object as a photometry target, with its chart's stars; null for other objects. */
    private val photometryTarget = combine(photometry.observeTarget(objectId), photometry.observeComparisonStars(objectId)) { target, stars ->
        target?.let { it to stars }
    }

    private val state = MutableStateFlow(FieldOfViewUiState())
    val uiState: StateFlow<FieldOfViewUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            // A saved framing waits for the image, then replaces the fitted framing once.
            val plan = plans.observePlans().first().firstOrNull { it.objectId == objectId }
            var pending = plan?.framing
            plan?.equipmentSetupId?.let { equipment.selectSetup(it) }
            combine(
                objects(objectId),
                equipment.observeSetups(),
                equipment.observeActiveSetup(),
                photometryTarget,
                photometry.observeAddedIds(),
            ) { objects, setups, active, target, added ->
                Loaded(objects.firstOrNull { it.id == objectId }, setups, active, target, target != null && objectId !in added)
            }
                .collect { (dso, setups, active, target, addToGetPicture) ->
                    state.update { current ->
                        if (dso == null) return@update current.copy(notFound = true, image = null, framing = null)
                        // The field size suits the active frame: a frame too big to turn in 5° gets 10°.
                        val field = fieldDegreesFor(active?.fieldOfView?.widthDegrees, active?.fieldOfView?.heightDegrees)
                        val image = current.image?.takeIf { it.sizeDegrees == field.toDouble() }
                            ?: skyImages.imageAround(EquatorialPosition(dso.rightAscensionHours, dso.declinationDegrees), field)
                        // A new setup re-fits the zoom to its frame; where the frame points is kept.
                        val framing = when {
                            active == null -> current.framing?.takeIf { it.imageSizeDegrees == image.sizeDegrees }
                                ?: Framing(image.sizeDegrees, image.sizeDegrees)
                            current.framing == null || active.id != current.activeSetup?.id ->
                                Framing.fitting(active.fieldOfView.widthDegrees, image.sizeDegrees).let { fitted ->
                                    current.framing?.let { fitted.keepingPointingOf(it) } ?: fitted
                                }
                            else -> current.framing
                        }
                        val shown = pending?.let { saved -> framing.restoring(saved, image.center).also { pending = null } } ?: framing
                        current.copy(
                            name = dso.name,
                            catalogId = dso.id,
                            image = image,
                            setups = setups,
                            activeSetup = active,
                            notFound = false,
                            markers = target?.let { (t, stars) -> markersFor(t, stars, image) }.orEmpty(),
                            addToGetPicture = addToGetPicture,
                            lookUpAgainForPicture = dso.isCustom && dso.frameArcmin == null,
                        ).withFraming(shown)
                    }
                }
        }
    }

    /** One step of a drag, pinch or twist: pan in screen pixels, zoom factor, clockwise degrees. */
    fun onGesture(panX: Float, panY: Float, zoom: Float, rotationDegrees: Float, viewWidthPixels: Float) {
        if (viewWidthPixels <= 0f) return
        updateFraming { it.panBy(panX, panY, viewWidthPixels).zoomBy(zoom).rotateBy(rotationDegrees) }
    }

    fun flipHorizontal() = updateFraming { it.copy(flipHorizontal = !it.flipHorizontal) }

    fun flipVertical() = updateFraming { it.copy(flipVertical = !it.flipVertical) }

    /**
     * Frame back on the object, unturned, zoomed to fit the frame, and the saved framing forgotten,
     * so the object opens this way next time too. Flips are kept: they are how the picture is shown.
     */
    fun resetView() {
        updateFraming { current ->
            val width = state.value.activeSetup?.fieldOfView?.widthDegrees ?: current.imageSizeDegrees
            Framing.fitting(width, current.imageSizeDegrees).copy(flipHorizontal = current.flipHorizontal, flipVertical = current.flipVertical)
        }
        viewModelScope.launch { plans.clearFraming(objectId) }
    }

    /** Draws the variable and comparison-star markers ([show] true), or hides them. */
    fun showMarkers(show: Boolean) = state.update { it.copy(showMarkers = show) }

    fun setContrast(contrast: Float) = state.update { it.copy(contrast = contrast.coerceIn(MIN_CONTRAST, MAX_CONTRAST)) }

    /** Makes [setupId] the active setup everywhere, as choosing it in Settings would. */
    fun selectSetup(setupId: Long) {
        viewModelScope.launch { equipment.selectSetup(setupId) }
    }

    /** Writes where the frame points, and the active setup, to the object's plan. It is not bookmarked. */
    fun save() {
        val framing = savedFraming() ?: return
        val setupId = state.value.activeSetup?.id
        viewModelScope.launch {
            plans.saveFraming(objectId, framing, setupId)
            state.update { it.copy(justSaved = true) }
        }
    }

    fun savedShown() = state.update { it.copy(justSaved = false) }

    /** Where the frame on screen points: its centre in degrees and the camera angle. */
    private fun savedFraming(): SavedFraming? {
        val current = state.value
        val framing = current.framing ?: return null
        val center = current.frameCenter ?: return null
        return SavedFraming(center.rightAscensionHours * 15.0, center.declinationDegrees, framing.cameraAngleDegrees)
    }

    private fun updateFraming(change: (Framing) -> Framing) = state.update { current ->
        current.framing?.let { current.withFraming(change(it)) } ?: current
    }

    private fun FieldOfViewUiState.withFraming(framing: Framing) =
        copy(framing = framing, frameCenter = image?.let { framing.frameCenter(it.center) })

    private data class Loaded(
        val dso: DeepSkyObject?,
        val setups: List<EquipmentSetup>,
        val active: EquipmentSetup?,
        val target: Pair<PhotometryTarget, List<ComparisonStar>>?,
        val addToGetPicture: Boolean,
    )

    companion object {
        /** The markers inside [image], a square field centred on its [SkyImage.center]. */
        internal fun markersFor(target: PhotometryTarget, stars: List<ComparisonStar>, image: SkyImage): List<FieldMarker> =
            photometryMarkers(target, stars, image.center, image.sizeDegrees / 2, image.sizeDegrees / 2)

        /**
         * The zoom stays as fitted to the setup and the flips as shown; where the frame points and
         * its angle come from [saved].
         */
        internal fun Framing.restoring(saved: SavedFraming, imageCenter: EquatorialPosition): Framing {
            val center = EquatorialPosition(saved.centerRaDegrees / 15.0, saved.centerDecDegrees)
            val offset = FieldOfViewMath.offsetOf(center, imageCenter) ?: SkyOffset(0.0, 0.0)
            // The inverse of Framing.cameraAngleDegrees, for the flips on screen.
            val mirrored = flipHorizontal != flipVertical
            val rotation = ((if (mirrored) -saved.cameraAngleDegrees else saved.cameraAngleDegrees) - if (flipVertical) 180.0 else 0.0).mod(360.0)
            val half = imageSizeDegrees / 2
            return copy(
                frameOffset = SkyOffset(offset.eastDegrees.coerceIn(-half, half), offset.northDegrees.coerceIn(-half, half)),
                rotationDegrees = rotation,
            )
        }

        const val MIN_CONTRAST = 0f
        const val MAX_CONTRAST = 1f
        const val DEFAULT_CONTRAST = 0.75f
    }
}
