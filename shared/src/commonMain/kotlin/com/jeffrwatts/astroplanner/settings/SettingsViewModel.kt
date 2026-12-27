package com.jeffrwatts.astroplanner.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.FieldOfView
import com.jeffrwatts.astroplanner.astro.FieldOfViewMath
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Optics
import com.jeffrwatts.astroplanner.equipment.data.EquipmentCatalogRepository
import com.jeffrwatts.astroplanner.equipment.data.EquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.CatalogCamera
import com.jeffrwatts.astroplanner.equipment.model.CatalogEntry
import com.jeffrwatts.astroplanner.equipment.model.CatalogSmartTelescope
import com.jeffrwatts.astroplanner.equipment.model.CatalogTelescope
import com.jeffrwatts.astroplanner.equipment.model.EquipmentKind
import com.jeffrwatts.astroplanner.preferences.data.ObservingPreferencesRepository
import com.jeffrwatts.astroplanner.equipment.model.EquipmentSetup
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.LocationFix
import com.jeffrwatts.astroplanner.site.model.LocationRefreshResult
import com.jeffrwatts.astroplanner.site.model.NewSite
import com.jeffrwatts.astroplanner.site.model.ObservingSite
import com.jeffrwatts.astroplanner.site.model.isValidTimeZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/** Everything the Settings screen renders. */
data class SettingsUiState(
    /** Null until the database has answered for the first time. */
    val activeSite: ActiveSite? = null,
    val savedSites: List<ObservingSite> = emptyList(),
    /** The last device fix, shown even while a saved site is selected. */
    val lastDeviceFix: LocationFix? = null,
    val locationStatus: LocationStatus = LocationStatus.Idle,
    /** The add-site form while it is open, or null. */
    val siteForm: SiteForm? = null,
    val equipmentSetups: List<EquipmentSetup> = emptyList(),
    /** The setup framing uses: the selected one, else the first. */
    val activeSetupId: Long? = null,
    /** The add-equipment form while it is open, or null. */
    val equipmentForm: EquipmentForm? = null,
    /** The equipment list, open over the form while the user picks a telescope or camera, or null. */
    val equipmentPicker: EquipmentPicker? = null,
    val equipmentSuggestions: EquipmentSuggestions? = null,
    /** Altitude below which the user does not image; marked on the full-screen night chart. */
    val minimumAltitudeDegrees: Double = ObservingPreferencesRepository.DEFAULT_MINIMUM_ALTITUDE,
)

/** The latest attempt to read the device position. */
sealed interface LocationStatus {
    data object Idle : LocationStatus
    /** A request is running; a satellite fix can take up to a minute and a half. */
    data object Locating : LocationStatus
    /** The UI should offer to ask for the location permission. */
    data object PermissionNeeded : LocationStatus
    data object Unavailable : LocationStatus
    data class TooImprecise(val accuracyMeters: Double) : LocationStatus
}

/** The add-site form. Fields are the text as typed; [error] is the first problem found on save. */
data class SiteForm(
    val name: String = "",
    val latitude: String = "",
    val longitude: String = "",
    val elevation: String = "0",
    val timeZoneId: String,
    val error: SiteFormError? = null,
)

/**
 * The add-equipment form. Fields are the text as typed; [error] is the first problem found on
 * save. The reducer factor starts at 1 (none).
 */
data class EquipmentForm(
    val name: String = "",
    val telescope: String = "",
    val focalLength: String = "",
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
 * The list entries matching what the user is typing in the telescope or camera field, shown under
 * that field. Empty when nothing matches, so the typed text simply stays as the user's own.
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

enum class SiteFormError { NAME_BLANK, LATITUDE_INVALID, LONGITUDE_INVALID, ELEVATION_INVALID, TIME_ZONE_UNKNOWN }

internal sealed interface SiteFormCheck {
    data class Valid(val site: NewSite) : SiteFormCheck
    data class Invalid(val error: SiteFormError) : SiteFormCheck
}

/** The site these fields describe, or the first problem with them. A blank elevation counts as 0. */
internal fun SiteForm.check(): SiteFormCheck {
    val latitude = latitude.trim().toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
    val longitude = longitude.trim().toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
    val elevation = elevation.trim().ifEmpty { "0" }.toDoubleOrNull()?.takeIf { it.isFinite() }
    val timeZoneId = timeZoneId.trim()
    return when {
        name.isBlank() -> SiteFormCheck.Invalid(SiteFormError.NAME_BLANK)
        latitude == null -> SiteFormCheck.Invalid(SiteFormError.LATITUDE_INVALID)
        longitude == null -> SiteFormCheck.Invalid(SiteFormError.LONGITUDE_INVALID)
        elevation == null -> SiteFormCheck.Invalid(SiteFormError.ELEVATION_INVALID)
        !isValidTimeZoneId(timeZoneId) -> SiteFormCheck.Invalid(SiteFormError.TIME_ZONE_UNKNOWN)
        else -> SiteFormCheck.Valid(NewSite(name.trim(), GeoLocation(latitude, longitude, elevation), timeZoneId))
    }
}

/**
 * State holder for the Settings screen: the active site, saved sites and the add-site form, and
 * the equipment setups with their add form.
 * The permission prompt itself is the platform UI's job; this ViewModel reports when it is
 * needed ([LocationStatus.PermissionNeeded]) and is told to try again when it is granted.
 */
class SettingsViewModel(
    private val sites: SiteRepository,
    private val equipment: EquipmentRepository,
    private val preferences: ObservingPreferencesRepository,
    private val catalog: EquipmentCatalogRepository,
    private val deviceTimeZoneId: () -> String = { TimeZone.currentSystemDefault().id },
) : ViewModel() {

    private val locationStatus = MutableStateFlow<LocationStatus>(LocationStatus.Idle)
    private val siteForm = MutableStateFlow<SiteForm?>(null)
    private val equipmentForm = MutableStateFlow<EquipmentForm?>(null)
    private val pickerRequest = MutableStateFlow<EquipmentPicker?>(null)
    private val suggestionRequest = MutableStateFlow<Pair<EquipmentKind, String>?>(null)
    /** The setup name the last pick suggested; a pick replaces the name only while it is still this (or blank). */
    private var suggestedName: String? = null

    private val lists = combine(pickerRequest, suggestionRequest, catalog.observeCatalog()) { request, typed, list ->
        val picker = request?.copy(results = list.search(request.kind, request.query))
        val suggestions = typed?.let { (kind, query) ->
            EquipmentSuggestions(kind, list.search(kind, query).take(MAX_SUGGESTION_COUNT))
        }
        picker to suggestions
    }

    private val equipmentFormState = combine(equipmentForm, lists) { form, (picker, suggestions) -> Triple(form, picker, suggestions) }

    private val siteState = combine(
        sites.observeActiveSite(),
        sites.observeSavedSites(),
        sites.observeLastDeviceFix(),
        locationStatus,
        siteForm,
    ) { active, saved, fix, status, form ->
        SettingsUiState(active, saved, fix, status, form)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        siteState,
        equipment.observeSetups(),
        equipment.observeActiveSetup(),
        equipmentFormState,
        preferences.observeMinimumAltitude(),
    ) { state, setups, active, (form, picker, suggestions), minimumAltitude ->
        state.copy(
            equipmentSetups = setups,
            activeSetupId = active?.id,
            equipmentForm = form,
            equipmentPicker = picker,
            equipmentSuggestions = suggestions,
            minimumAltitudeDegrees = minimumAltitude,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        // A fresh position when the screen opens, if the device location is in use.
        viewModelScope.launch {
            if (sites.observeActiveSite().first() is ActiveSite.DeviceLocation) refreshLocation()
        }
    }

    fun selectDeviceLocation() {
        viewModelScope.launch {
            sites.selectDeviceLocation()
            refreshLocation()
        }
    }

    fun selectSite(siteId: Long) {
        locationStatus.value = LocationStatus.Idle
        viewModelScope.launch { sites.selectSavedSite(siteId) }
    }

    fun deleteSite(siteId: Long) {
        viewModelScope.launch { sites.deleteSite(siteId) }
    }

    /** Asks for a fresh device position. Also called by the UI once the permission is granted. */
    fun refreshLocation() {
        if (locationStatus.value == LocationStatus.Locating) return
        locationStatus.value = LocationStatus.Locating
        viewModelScope.launch {
            locationStatus.value = when (val result = sites.refreshDeviceLocation()) {
                is LocationRefreshResult.Updated -> LocationStatus.Idle
                is LocationRefreshResult.IgnoredImprecise -> LocationStatus.TooImprecise(result.accuracyMeters)
                LocationRefreshResult.PermissionDenied -> LocationStatus.PermissionNeeded
                LocationRefreshResult.Unavailable -> LocationStatus.Unavailable
            }
        }
    }

    /** The user declined the permission prompt. */
    fun locationPermissionDenied() {
        locationStatus.value = LocationStatus.PermissionNeeded
    }

    fun openSiteForm() {
        siteForm.value = SiteForm(timeZoneId = deviceTimeZoneId())
    }

    /** The form after an edit. Any shown error is cleared, since the input changed. */
    fun updateSiteForm(form: SiteForm) {
        if (siteForm.value != null) siteForm.value = form.copy(error = null)
    }

    /** Fills the coordinates and time zone from the last device fix, to save where you stand. */
    fun fillSiteFormFromDevice() {
        val form = siteForm.value ?: return
        val fix = uiState.value.lastDeviceFix ?: return
        siteForm.value = form.copy(
            latitude = fix.location.latitudeDegrees.toString(),
            longitude = fix.location.longitudeDegrees.toString(),
            elevation = fix.location.elevationMeters.toString(),
            timeZoneId = fix.timeZoneId,
            error = null,
        )
    }

    fun dismissSiteForm() {
        siteForm.value = null
    }

    fun saveSiteForm() {
        val form = siteForm.value ?: return
        val site = when (val checked = form.check()) {
            is SiteFormCheck.Invalid -> {
                siteForm.value = form.copy(error = checked.error)
                return
            }
            is SiteFormCheck.Valid -> checked.site
        }
        siteForm.value = null
        viewModelScope.launch { sites.addSite(site) }
    }

    fun selectSetup(setupId: Long) {
        viewModelScope.launch { equipment.selectSetup(setupId) }
    }

    fun deleteSetup(setupId: Long) {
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
     * The user typed [query] in the telescope or camera field: list matching entries under it, from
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
     * camera its name, pixel size and array, and a smart telescope all of them. The setup name is
     * suggested from the picks unless the user has typed their own.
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
            is CatalogSmartTelescope -> form.copy(
                telescope = entry.name,
                focalLength = entry.focalLengthMillimeters.formField(),
                reducerFactor = "1.0",
                camera = "${entry.sensor} (built in)",
                pixelSize = entry.pixelSizeMicrometers.formField(),
                widthPixels = entry.widthPixels.toString(),
                heightPixels = entry.heightPixels.toString(),
            )
        }
        val suggestion = when {
            entry is CatalogSmartTelescope -> entry.name
            filled.telescope.isNotBlank() && filled.camera.isNotBlank() -> "${filled.telescope} + ${filled.camera}"
            else -> filled.telescope.ifBlank { filled.camera }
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

    /** One step of the minimum-altitude stepper: [deltaDegrees] up or down, within the allowed range. */
    fun changeMinimumAltitude(deltaDegrees: Double) {
        viewModelScope.launch { preferences.setMinimumAltitude(uiState.value.minimumAltitudeDegrees + deltaDegrees) }
    }
}

/** "2032" for 2032.0, "3.76" as is: how a person would type the number. */
private fun Double.formField(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()
