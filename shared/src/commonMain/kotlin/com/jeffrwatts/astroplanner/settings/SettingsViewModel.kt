package com.jeffrwatts.astroplanner.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.GeoLocation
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

enum class SiteFormError { NAME_BLANK, LATITUDE_INVALID, LONGITUDE_INVALID, ELEVATION_INVALID, TIME_ZONE_UNKNOWN }

/**
 * State holder for the Settings screen: the active site, saved sites and the add-site form.
 * The permission prompt itself is the platform UI's job; this ViewModel reports when it is
 * needed ([LocationStatus.PermissionNeeded]) and is told to try again when it is granted.
 */
class SettingsViewModel(
    private val sites: SiteRepository,
    private val deviceTimeZoneId: () -> String = { TimeZone.currentSystemDefault().id },
) : ViewModel() {

    private val locationStatus = MutableStateFlow<LocationStatus>(LocationStatus.Idle)
    private val siteForm = MutableStateFlow<SiteForm?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        sites.observeActiveSite(),
        sites.observeSavedSites(),
        sites.observeLastDeviceFix(),
        locationStatus,
        siteForm,
    ) { active, saved, fix, status, form ->
        SettingsUiState(active, saved, fix, status, form)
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
        val latitude = form.latitude.trim().toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
        val longitude = form.longitude.trim().toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
        val elevation = form.elevation.trim().ifEmpty { "0" }.toDoubleOrNull()
        val timeZoneId = form.timeZoneId.trim()
        val error = when {
            form.name.isBlank() -> SiteFormError.NAME_BLANK
            latitude == null -> SiteFormError.LATITUDE_INVALID
            longitude == null -> SiteFormError.LONGITUDE_INVALID
            elevation == null -> SiteFormError.ELEVATION_INVALID
            !isValidTimeZoneId(timeZoneId) -> SiteFormError.TIME_ZONE_UNKNOWN
            else -> null
        }
        if (error != null || latitude == null || longitude == null || elevation == null) {
            siteForm.value = form.copy(error = error)
            return
        }
        siteForm.value = null
        viewModelScope.launch {
            sites.addSite(NewSite(form.name, GeoLocation(latitude, longitude, elevation), timeZoneId))
        }
    }
}
