package com.jeffrwatts.astroplanner.addsite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.data.PlaceLookupRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.LocationRefreshResult
import com.jeffrwatts.astroplanner.site.model.ObservingSite
import com.jeffrwatts.astroplanner.site.model.PlaceSuggestion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.math.round
import kotlin.math.roundToLong

/** A move the map should make. [id] changes with every request, so the same place can be asked twice. */
data class CameraTarget(val location: GeoLocation, val id: Int)

enum class AddSiteLocationStatus { IDLE, LOCATING, PERMISSION_NEEDED, UNAVAILABLE }

data class AddSiteUiState(
    /** The card's fields, as text the user can edit. */
    val form: SiteForm,
    /** Bumps whenever the ViewModel fills the form, so a field holding its own text takes the new value. */
    val fillCount: Int = 0,
    /** Where the map's center pin points; null until the map has reported its first resting position. */
    val pin: GeoLocation? = null,
    val cameraTarget: CameraTarget? = null,
    /** The name, elevation and time zone for the pin are being looked up. */
    val lookingUp: Boolean = false,
    val query: String = "",
    val suggestions: List<PlaceSuggestion> = emptyList(),
    val savedSites: List<ObservingSite> = emptyList(),
    val locationStatus: AddSiteLocationStatus = AddSiteLocationStatus.IDLE,
    /** The site was saved; the screen should close. */
    val saved: Boolean = false,
)

/**
 * State holder for adding a site from a map. The map is platform UI: it reports where its center
 * pin comes to rest ([onMapSettled]) and follows [AddSiteUiState.cameraTarget]. For each resting
 * point the card is filled with coordinates, then a name, elevation and time zone as their lookups
 * return. Every field stays editable; a name the user typed is never replaced.
 */
class AddSiteViewModel(
    private val sites: SiteRepository,
    private val places: PlaceLookupRepository,
    private val deviceTimeZoneId: () -> String = { TimeZone.currentSystemDefault().id },
) : ViewModel() {

    private val state = MutableStateFlow(AddSiteUiState(form = SiteForm(timeZoneId = deviceTimeZoneId())))
    private var cameraRequests = 0
    private var lookupJob: Job? = null
    private var searchJob: Job? = null

    /** The last name filled in for the user; the name is only replaced while it is still this, or blank. */
    private var autoName: String? = null
    /** A place picked from search names the next resting point itself. */
    private var keepNameOnce = false
    /** The user moved the map or searched; a late device fix no longer moves it. */
    private var userChoseSpot = false

    val uiState: StateFlow<AddSiteUiState> = combine(state, sites.observeSavedSites()) { s, saved -> s.copy(savedSites = saved) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), state.value)

    init {
        viewModelScope.launch {
            // Start where calculations already are (or the first saved site before any device fix),
            // then move to a fresh fix if one comes.
            val start = sites.observeActiveSite().first().location ?: sites.observeSavedSites().first().firstOrNull()?.location
            start?.let { moveCamera(it) }
            locate()
        }
    }

    /** The map came to rest with its center pin over [location]. */
    fun onMapSettled(location: GeoLocation, byUser: Boolean) {
        if (byUser) userChoseSpot = true
        state.update {
            it.copy(
                pin = location,
                form = it.form.copy(latitude = location.latitudeDegrees.coordinateText(), longitude = location.longitudeDegrees.coordinateText(), error = null),
                fillCount = it.fillCount + 1,
            )
        }
        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            delay(LOOKUP_DELAY_MILLIS)
            state.update { it.copy(lookingUp = true) }
            val details = places.describe(location)
            val keepName = keepNameOnce.also { keepNameOnce = false }
            state.update { current ->
                val form = current.form
                val name = details.name?.takeIf { !keepName && (form.name.isBlank() || form.name == autoName) }
                name?.let { autoName = it }
                current.copy(
                    form = form.copy(
                        name = name ?: form.name,
                        elevation = details.elevationMeters?.roundToLong()?.toString() ?: form.elevation,
                        timeZoneId = details.timeZoneId ?: form.timeZoneId,
                    ),
                    fillCount = current.fillCount + 1,
                    lookingUp = false,
                )
            }
        }
    }

    /** The user edited the card. Typed coordinates move the map there. */
    fun updateForm(form: SiteForm) {
        state.update { it.copy(form = form.copy(error = null)) }
        val typed = form.typedLocation() ?: return
        val pin = state.value.pin
        if (pin == null || !pin.sameSpot(typed)) {
            userChoseSpot = true
            moveCamera(typed)
        }
    }

    fun updateQuery(query: String) {
        state.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.trim().length < MIN_QUERY_LENGTH) {
            state.update { it.copy(suggestions = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DELAY_MILLIS)
            val results = places.search(query, near = state.value.pin)
            state.update { it.copy(suggestions = results) }
        }
    }

    /** Moves the map to a search result and names the site after it, unless the user typed a name. */
    fun chooseSuggestion(place: PlaceSuggestion) {
        searchJob?.cancel()
        userChoseSpot = true
        state.update { current ->
            val form = current.form
            val rename = form.name.isBlank() || form.name == autoName
            if (rename) {
                autoName = place.title
                keepNameOnce = true
            }
            current.copy(
                query = "",
                suggestions = emptyList(),
                form = if (rename) form.copy(name = place.title) else form,
                fillCount = current.fillCount + 1,
            )
        }
        moveCamera(place.location)
    }

    /** Moves the map to the device's position, asking for it afresh. */
    fun useDeviceLocation() {
        userChoseSpot = false
        viewModelScope.launch { locate() }
    }

    /** The user declined the permission prompt. */
    fun locationPermissionDenied() {
        state.update { it.copy(locationStatus = AddSiteLocationStatus.PERMISSION_NEEDED) }
    }

    fun save() {
        val form = state.value.form
        when (val checked = form.check()) {
            is SiteFormCheck.Invalid -> state.update { it.copy(form = form.copy(error = checked.error)) }
            is SiteFormCheck.Valid -> viewModelScope.launch {
                // A place just added is where the user means to observe: it becomes the active site.
                sites.selectSavedSite(sites.addSite(checked.site))
                state.update { it.copy(saved = true) }
            }
        }
    }

    private suspend fun locate() {
        state.update { it.copy(locationStatus = AddSiteLocationStatus.LOCATING) }
        val status = when (val result = sites.refreshDeviceLocation()) {
            is LocationRefreshResult.Updated -> {
                if (!userChoseSpot) moveCamera(result.fix.location)
                AddSiteLocationStatus.IDLE
            }
            is LocationRefreshResult.IgnoredImprecise -> {
                if (!userChoseSpot) moveCamera(result.kept.location)
                AddSiteLocationStatus.IDLE
            }
            LocationRefreshResult.PermissionDenied -> AddSiteLocationStatus.PERMISSION_NEEDED
            LocationRefreshResult.Unavailable -> AddSiteLocationStatus.UNAVAILABLE
        }
        state.update { it.copy(locationStatus = status) }
    }

    private fun moveCamera(location: GeoLocation) {
        cameraRequests++
        state.update { it.copy(cameraTarget = CameraTarget(location, cameraRequests)) }
    }

    private fun SiteForm.typedLocation(): GeoLocation? {
        val latitude = latitude.trim().toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
        val longitude = longitude.trim().toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
        return GeoLocation(latitude, longitude)
    }

    private fun GeoLocation.sameSpot(other: GeoLocation) =
        latitudeDegrees.coordinateText() == other.latitudeDegrees.coordinateText() &&
            longitudeDegrees.coordinateText() == other.longitudeDegrees.coordinateText()

    private companion object {
        const val LOOKUP_DELAY_MILLIS = 500L
        const val SEARCH_DELAY_MILLIS = 300L
        const val MIN_QUERY_LENGTH = 3
    }
}

/** Five decimal places, about a metre: finer than any observing site needs. */
private fun Double.coordinateText(): String {
    val rounded = round(this * 100_000) / 100_000
    return if (rounded == 0.0) "0.0" else rounded.toString()
}
