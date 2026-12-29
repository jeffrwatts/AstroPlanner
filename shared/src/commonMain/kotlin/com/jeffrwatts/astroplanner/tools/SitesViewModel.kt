package com.jeffrwatts.astroplanner.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.preferences.data.ObservingPreferencesRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.LocationFix
import com.jeffrwatts.astroplanner.site.model.LocationRefreshResult
import com.jeffrwatts.astroplanner.site.model.ObservingSite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the Sites screen renders. */
data class SitesUiState(
    /** Null until the database has answered for the first time. */
    val activeSite: ActiveSite? = null,
    val savedSites: List<ObservingSite> = emptyList(),
    /** The last device fix, shown even while a saved site is selected. */
    val lastDeviceFix: LocationFix? = null,
    val locationStatus: LocationStatus = LocationStatus.Idle,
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

/**
 * State holder for the Sites screen: the device location with its permission and fix, the saved
 * sites, and the minimum altitude (the horizon a site leaves open).
 * The permission prompt itself is the platform UI's job; this ViewModel reports when it is
 * needed ([LocationStatus.PermissionNeeded]) and is told to try again when it is granted.
 */
class SitesViewModel(
    private val sites: SiteRepository,
    private val preferences: ObservingPreferencesRepository,
) : ViewModel() {

    private val locationStatus = MutableStateFlow<LocationStatus>(LocationStatus.Idle)

    val uiState: StateFlow<SitesUiState> = combine(
        sites.observeActiveSite(),
        sites.observeSavedSites(),
        sites.observeLastDeviceFix(),
        locationStatus,
        preferences.observeMinimumAltitude(),
    ) { active, saved, fix, status, minimumAltitude ->
        SitesUiState(active, saved, fix, status, minimumAltitude)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SitesUiState())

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

    fun selectSite(siteId: String) {
        locationStatus.value = LocationStatus.Idle
        viewModelScope.launch { sites.selectSavedSite(siteId) }
    }

    fun deleteSite(siteId: String) {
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

    /** One step of the minimum-altitude stepper: [deltaDegrees] up or down, within the allowed range. */
    fun changeMinimumAltitude(deltaDegrees: Double) {
        viewModelScope.launch { preferences.setMinimumAltitude(uiState.value.minimumAltitudeDegrees + deltaDegrees) }
    }
}
