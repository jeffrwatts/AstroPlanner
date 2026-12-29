package com.jeffrwatts.astroplanner.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.FieldOfView
import com.jeffrwatts.astroplanner.astro.FieldOfViewMath
import com.jeffrwatts.astroplanner.astro.Optics
import com.jeffrwatts.astroplanner.equipment.data.EquipmentCatalogRepository
import com.jeffrwatts.astroplanner.equipment.data.EquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.CatalogCamera
import com.jeffrwatts.astroplanner.equipment.model.CatalogEntry
import com.jeffrwatts.astroplanner.equipment.model.CatalogReducer
import com.jeffrwatts.astroplanner.equipment.model.CatalogSmartTelescope
import com.jeffrwatts.astroplanner.equipment.model.CatalogTelescope
import com.jeffrwatts.astroplanner.equipment.model.EquipmentKind
import com.jeffrwatts.astroplanner.equipment.model.EquipmentSetup
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the Equipment screen renders. */
data class EquipmentUiState(
    val setups: List<EquipmentSetup> = emptyList(),
    /** The setup framing uses: the selected one, else the first. */
    val activeSetupId: String? = null,
    /** The add-equipment form while it is open, or null. */
    val form: EquipmentForm? = null,
    /** The equipment list, open over the form while the user picks a telescope or camera, or null. */
    val picker: EquipmentPicker? = null,
    val suggestions: EquipmentSuggestions? = null,
)

/**
 * The add-equipment form. Fields are the text as typed; [error] is the first problem found on
 * save. The reducer factor starts at 1 (none). [reducer] names the reducer or Barlow picked or typed;
 * only its factor is saved, and the suggested setup name shows it ("C8 + 0.63× + ASI294MC").
 */
data class EquipmentForm(
    val name: String = "",
    val telescope: String = "",
    val focalLength: String = "",
    val reducer: String = "",
    val reducerFactor: String = "1.0",
    val camera: String = "",
    val pixelSize: String = "",
    val widthPixels: String = "",
    val heightPixels: String = "",
    val error: EquipmentFormError? = null,
    /**
     * Counts picks from the equipment list. A form that keeps its own copy of the text while typing
     * takes the fields again when this changes.
     */
    val fillCount: Int = 0,
) {
    /** The field of view these numbers give, shown while typing; null until they are all valid. */
    val fieldOfView: FieldOfView?
        get() = optics()?.let(FieldOfViewMath::fieldOfView)

    internal fun optics(): Optics? {
        val focal = focalLength.positiveDouble() ?: return null
        val reducer = reducerFactor.positiveDouble() ?: return null
        val pixel = pixelSize.positiveDouble() ?: return null
        val width = widthPixels.positiveInt() ?: return null
        val height = heightPixels.positiveInt() ?: return null
        return Optics(focal, pixel, width, height, reducer)
    }
}

/** The equipment list filtered by [query]: every entry of [kind] when the query is blank. */
data class EquipmentPicker(
    val kind: EquipmentKind,
    val query: String = "",
    val results: List<CatalogEntry> = emptyList(),
)

/**
 * The list entries matching what the user is typing in the telescope, reducer or camera field, shown
 * under that field. Empty when nothing matches, so the typed text simply stays as the user's own.
 */
data class EquipmentSuggestions(
    val kind: EquipmentKind,
    val results: List<CatalogEntry>,
)

enum class EquipmentFormError { NAME_BLANK, FOCAL_LENGTH_INVALID, REDUCER_INVALID, PIXEL_SIZE_INVALID, RESOLUTION_INVALID }

private const val MIN_SUGGESTION_LENGTH = 2
private const val MAX_SUGGESTION_COUNT = 6

private fun String.positiveDouble(): Double? = trim().toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
private fun String.positiveInt(): Int? = trim().toIntOrNull()?.takeIf { it > 0 }

/** State holder for the Equipment screen: the saved setups, the active one, and the add form with its equipment list. */
class EquipmentViewModel(
    private val equipment: EquipmentRepository,
    private val catalog: EquipmentCatalogRepository,
) : ViewModel() {

    private val equipmentForm = MutableStateFlow<EquipmentForm?>(null)
    private val pickerRequest = MutableStateFlow<EquipmentPicker?>(null)
    private val suggestionRequest = MutableStateFlow<Pair<EquipmentKind, String>?>(null)
    /** The setup name the last pick suggested; a pick replaces the name only while it is still this (or blank). */
    private var suggestedName: String? = null

    private val lists = combine(pickerRequest, suggestionRequest, catalog.observeCatalog(), equipmentForm) { request, typed, list, form ->
        val telescope = form?.telescope.orEmpty()
        val picker = request?.copy(results = list.search(request.kind, request.query, telescope))
        val suggestions = typed?.let { (kind, query) ->
            EquipmentSuggestions(kind, list.search(kind, query, telescope).take(MAX_SUGGESTION_COUNT))
        }
        picker to suggestions
    }

    val uiState: StateFlow<EquipmentUiState> = combine(
        equipment.observeSetups(),
        equipment.observeActiveSetup(),
        equipmentForm,
        lists,
    ) { setups, active, form, (picker, suggestions) ->
        EquipmentUiState(setups, active?.id, form, picker, suggestions)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EquipmentUiState())

    fun selectSetup(setupId: String) {
        viewModelScope.launch { equipment.selectSetup(setupId) }
    }

    fun deleteSetup(setupId: String) {
        viewModelScope.launch { equipment.deleteSetup(setupId) }
    }

    fun openEquipmentForm() {
        equipmentForm.value = EquipmentForm()
        suggestedName = null
        suggestionRequest.value = null
        // Fetches the published list if this launch hasn't yet. On failure the bundled list stays
        // in use; the form never shows an error for it.
        viewModelScope.launch { catalog.refresh() }
    }

    /**
     * The user typed [query] in the telescope, reducer or camera field: list matching entries under it, from
     * the second character on. A pick fills the form ([chooseEquipment]); otherwise the text stays.
     */
    fun suggestEquipment(kind: EquipmentKind, query: String) {
        if (equipmentForm.value == null) return
        suggestionRequest.value = if (query.trim().length < MIN_SUGGESTION_LENGTH) null else kind to query
    }

    fun dismissEquipmentSuggestions() {
        suggestionRequest.value = null
    }

    /** Opens the whole equipment list for [kind], to scroll or search. */
    fun openEquipmentPicker(kind: EquipmentKind) {
        if (equipmentForm.value == null) return
        pickerRequest.value = EquipmentPicker(kind)
    }

    fun updateEquipmentPickerQuery(query: String) {
        pickerRequest.value = pickerRequest.value?.copy(query = query)
    }

    fun dismissEquipmentPicker() {
        pickerRequest.value = null
    }

    /**
     * Fills the form from [entry] and closes the list: a telescope sets its name and focal length, a
     * reducer or Barlow its name and factor, a camera its name, pixel size and array, and a smart
     * telescope all of them (with no reducer). The setup name is suggested from the picks unless the
     * user has typed their own.
     */
    fun chooseEquipment(entry: CatalogEntry) {
        val form = equipmentForm.value ?: return
        pickerRequest.value = null
        suggestionRequest.value = null
        val filled = when (entry) {
            is CatalogTelescope -> form.copy(telescope = entry.name, focalLength = entry.focalLengthMillimeters.formField())
            is CatalogCamera -> form.copy(
                camera = entry.name,
                pixelSize = entry.pixelSizeMicrometers.formField(),
                widthPixels = entry.widthPixels.toString(),
                heightPixels = entry.heightPixels.toString(),
            )
            is CatalogReducer -> form.copy(reducer = entry.name, reducerFactor = entry.factor.formField())
            is CatalogSmartTelescope -> form.copy(
                telescope = entry.name,
                focalLength = entry.focalLengthMillimeters.formField(),
                reducer = "",
                reducerFactor = "1.0",
                camera = "${entry.sensor} (built in)",
                pixelSize = entry.pixelSizeMicrometers.formField(),
                widthPixels = entry.widthPixels.toString(),
                heightPixels = entry.heightPixels.toString(),
            )
        }
        val factor = filled.reducerFactor.positiveDouble()?.takeIf { it != 1.0 && filled.reducer.isNotBlank() }
        val suggestion = when (entry) {
            is CatalogSmartTelescope -> entry.name
            else -> listOfNotNull(
                filled.telescope.takeIf { it.isNotBlank() },
                factor?.let { "${it.formField()}×" },
                filled.camera.takeIf { it.isNotBlank() },
            ).joinToString(" + ")
        }
        val name = if (form.name.isBlank() || form.name == suggestedName) suggestion.also { suggestedName = it } else form.name
        equipmentForm.value = filled.copy(name = name, error = null, fillCount = form.fillCount + 1)
    }

    /** The form after an edit. Any shown error is cleared, since the input changed. */
    fun updateEquipmentForm(form: EquipmentForm) {
        if (equipmentForm.value != null) equipmentForm.value = form.copy(error = null)
    }

    fun dismissEquipmentForm() {
        equipmentForm.value = null
        pickerRequest.value = null
        suggestionRequest.value = null
    }

    fun saveEquipmentForm() {
        val form = equipmentForm.value ?: return
        val optics = form.optics()
        val error = when {
            form.name.isBlank() -> EquipmentFormError.NAME_BLANK
            form.focalLength.positiveDouble() == null -> EquipmentFormError.FOCAL_LENGTH_INVALID
            form.reducerFactor.positiveDouble() == null -> EquipmentFormError.REDUCER_INVALID
            form.pixelSize.positiveDouble() == null -> EquipmentFormError.PIXEL_SIZE_INVALID
            optics == null -> EquipmentFormError.RESOLUTION_INVALID
            else -> null
        }
        if (error != null || optics == null) {
            equipmentForm.value = form.copy(error = error)
            return
        }
        equipmentForm.value = null
        suggestionRequest.value = null
        viewModelScope.launch {
            val id = equipment.addSetup(
                NewEquipmentSetup(
                    name = form.name,
                    telescope = form.telescope,
                    focalLengthMillimeters = optics.focalLengthMillimeters,
                    reducerFactor = optics.reducerFactor,
                    camera = form.camera,
                    pixelSizeMicrometers = optics.pixelSizeMicrometers,
                    widthPixels = optics.widthPixels,
                    heightPixels = optics.heightPixels,
                ),
            )
            // A setup just entered is the one about to be used.
            equipment.selectSetup(id)
        }
    }
}

/** "2032" for 2032.0, "3.76" as is: how a person would type the number. */
private fun Double.formField(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()
