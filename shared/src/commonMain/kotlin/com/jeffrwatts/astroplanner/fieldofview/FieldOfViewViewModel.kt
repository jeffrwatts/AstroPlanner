package com.jeffrwatts.astroplanner.fieldofview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.astro.FieldOfViewMath
import com.jeffrwatts.astroplanner.astro.SkyOffset
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.equipment.data.EquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.EquipmentSetup
import com.jeffrwatts.astroplanner.mylist.NameProblem
import com.jeffrwatts.astroplanner.mylist.data.MyListRepository
import com.jeffrwatts.astroplanner.mylist.data.MyListSave
import com.jeffrwatts.astroplanner.mylist.data.SavedFraming
import com.jeffrwatts.astroplanner.mylist.problem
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
    /**
     * The My list framing on screen, once opened from the list or saved here; null for a fresh
     * look at the object. Save changes writes to it; Save as new makes another.
     */
    val framingName: String? = null,
    /** The name offered for Save as new. */
    val suggestedName: String = "",
    /** Why the last save or rename was refused; cleared by the next attempt. */
    val nameProblem: NameProblem? = null,
    /** A save just finished; the screen confirms it, then calls `savedShown`. */
    val justSaved: Boolean = false,
)

/**
 * State holder for one object's field-of-view preview: a survey image under the active setup's
 * camera frame. Opened with a My list framing ([framingItemId] not 0), it restores that framing
 * and selects its setup, and saves back to it (ADR 0029). Gestures change [Framing] here, synchronously, and never fetch: one image per
 * object (ADR 0018) and field size, 5° or 10° to suit the active frame. The state is a single [MutableStateFlow] so a drag updates it within the
 * same frame.
 */
class FieldOfViewViewModel(
    private val objectId: String,
    framingItemId: Long,
    deepSkyObjects: DeepSkyObjectRepository,
    private val equipment: EquipmentRepository,
    private val skyImages: SkyImageSource,
    private val myList: MyListRepository,
) : ViewModel() {

    private val state = MutableStateFlow(FieldOfViewUiState())
    val uiState: StateFlow<FieldOfViewUiState> = state.asStateFlow()

    /** The framing item Save changes writes to. */
    private var editingId: Long? = null

    init {
        viewModelScope.launch {
            // A saved framing waits for the image, then replaces the fitted framing once.
            val item = if (framingItemId != 0L) myList.observeItems().first().firstOrNull { it.id == framingItemId && it.framing != null } else null
            var pending = item?.framing
            if (item != null) {
                editingId = item.id
                state.update { it.copy(framingName = item.name) }
                item.equipmentSetupId?.let { equipment.selectSetup(it) }
            }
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
                            suggestedName = "${dso.name} framing",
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

    /** Saves what is on screen as a new My list framing named [name]; it becomes the one edited. */
    fun saveAsNew(name: String) {
        val framing = savedFraming() ?: return
        viewModelScope.launch {
            val result = myList.addFraming(objectId, name, framing, state.value.activeSetup?.id)
            if (result is MyListSave.Saved) editingId = result.id
            state.update { it.copy(nameProblem = result.problem(), justSaved = result is MyListSave.Saved, framingName = if (result is MyListSave.Saved) name.trim() else it.framingName) }
        }
    }

    /** Writes what is on screen, and the active setup, to the framing being edited. */
    fun saveChanges() {
        val id = editingId ?: return
        val framing = savedFraming() ?: return
        viewModelScope.launch {
            myList.updateFraming(id, framing, state.value.activeSetup?.id)
            state.update { it.copy(justSaved = true) }
        }
    }

    /** Renames the framing being edited. */
    fun rename(name: String) {
        val id = editingId ?: return
        viewModelScope.launch {
            val result = myList.rename(id, name)
            state.update { it.copy(nameProblem = result.problem(), framingName = if (result is MyListSave.Saved) name.trim() else it.framingName) }
        }
    }

    fun savedShown() = state.update { it.copy(justSaved = false) }

    fun nameProblemShown() = state.update { it.copy(nameProblem = null) }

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
