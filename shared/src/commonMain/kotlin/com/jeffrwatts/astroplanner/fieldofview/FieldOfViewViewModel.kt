package com.jeffrwatts.astroplanner.fieldofview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.astro.FieldOfViewMath
import com.jeffrwatts.astroplanner.astro.SkyOffset
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.equipment.data.EquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.EquipmentSetup
import com.jeffrwatts.astroplanner.mylist.data.MyListRepository
import com.jeffrwatts.astroplanner.mylist.data.MyListSave
import com.jeffrwatts.astroplanner.mylist.data.SavedFraming
import com.jeffrwatts.astroplanner.mylist.myListNames
import com.jeffrwatts.astroplanner.mylist.saveUnderAFreeName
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

/** Everything the field-of-view screen renders. */
data class FieldOfViewUiState(
    val name: String = "",
    val catalogId: String? = null,
    /** The object's best catalog designation, to tell it apart if its name is taken on My list. */
    val designation: String? = null,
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
)

/**
 * State holder for one object's field-of-view preview: a survey image under the active setup's
 * camera frame. If the object is on My list with a framing, it opens on that framing and selects
 * the item's setup; Save writes the framing to the object's item, saving the object first if it
 * is not on the list (ADR 0029). Gestures change [Framing] here, synchronously, and never fetch: one image per
 * object (ADR 0018) and field size, 5° or 10° to suit the active frame. The state is a single [MutableStateFlow] so a drag updates it within the
 * same frame.
 */
class FieldOfViewViewModel(
    private val objectId: String,
    deepSkyObjects: DeepSkyObjectRepository,
    private val equipment: EquipmentRepository,
    private val skyImages: SkyImageSource,
    private val myList: MyListRepository,
) : ViewModel() {

    private val state = MutableStateFlow(FieldOfViewUiState())
    val uiState: StateFlow<FieldOfViewUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            // A saved framing waits for the image, then replaces the fitted framing once.
            val item = myList.observeItems().first().filter { it.objectId == objectId }.minByOrNull { it.id }
            var pending = item?.framing
            item?.equipmentSetupId?.let { equipment.selectSetup(it) }
            combine(
                deepSkyObjects.observeDeepSkyObjects(),
                equipment.observeSetups(),
                equipment.observeActiveSetup(),
            ) { objects, setups, active -> Triple(objects.firstOrNull { it.id == objectId }, setups, active) }
                .collect { (dso, setups, active) ->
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
                            designation = dso.designation ?: dso.designations.firstOrNull(),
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

    /** Frame back on the object, unturned, zoomed to fit the frame. Flips are kept. */
    fun resetView() = updateFraming { current ->
        val width = state.value.activeSetup?.fieldOfView?.widthDegrees ?: current.imageSizeDegrees
        Framing.fitting(width, current.imageSizeDegrees).copy(flipHorizontal = current.flipHorizontal, flipVertical = current.flipVertical)
    }

    fun setContrast(contrast: Float) = state.update { it.copy(contrast = contrast.coerceIn(MIN_CONTRAST, MAX_CONTRAST)) }

    /** Makes [setupId] the active setup everywhere, as choosing it in Settings would. */
    fun selectSetup(setupId: Long) {
        viewModelScope.launch { equipment.selectSetup(setupId) }
    }

    /**
     * Writes what is on screen, and the active setup, to the object's My list item, saving the
     * object first under its name if it is not on the list.
     */
    fun save() {
        val framing = savedFraming() ?: return
        val current = state.value
        viewModelScope.launch {
            val result = saveUnderAFreeName(myListNames(current.name, current.designation, objectId)) { name ->
                myList.saveFraming(objectId, name, framing, current.activeSetup?.id)
            }
            if (result is MyListSave.Saved) state.update { it.copy(justSaved = true) }
        }
    }

    fun savedShown() = state.update { it.copy(justSaved = false) }

    /** The frame on screen as My list stores it: centre in degrees, camera angle and flips. */
    private fun savedFraming(): SavedFraming? {
        val current = state.value
        val framing = current.framing ?: return null
        val center = current.frameCenter ?: return null
        return SavedFraming(center.rightAscensionHours * 15.0, center.declinationDegrees, framing.cameraAngleDegrees, framing.flipHorizontal, framing.flipVertical)
    }

    private fun updateFraming(change: (Framing) -> Framing) = state.update { current ->
        current.framing?.let { current.withFraming(change(it)) } ?: current
    }

    private fun FieldOfViewUiState.withFraming(framing: Framing) =
        copy(framing = framing, frameCenter = image?.let { framing.frameCenter(it.center) })

    companion object {
        /** The zoom stays as fitted to the setup; where the frame points, its angle and flips come from [saved]. */
        internal fun Framing.restoring(saved: SavedFraming, imageCenter: EquatorialPosition): Framing {
            val center = EquatorialPosition(saved.centerRaDegrees / 15.0, saved.centerDecDegrees)
            val offset = FieldOfViewMath.offsetOf(center, imageCenter) ?: SkyOffset(0.0, 0.0)
            // The inverse of Framing.cameraAngleDegrees.
            val mirrored = saved.flipHorizontal != saved.flipVertical
            val rotation = ((if (mirrored) -saved.cameraAngleDegrees else saved.cameraAngleDegrees) - if (saved.flipVertical) 180.0 else 0.0).mod(360.0)
            return keepingPointingOf(copy(frameOffset = offset, rotationDegrees = rotation, flipHorizontal = saved.flipHorizontal, flipVertical = saved.flipVertical))
        }

        const val MIN_CONTRAST = 0f
        const val MAX_CONTRAST = 1f
        const val DEFAULT_CONTRAST = 0.75f
    }
}
