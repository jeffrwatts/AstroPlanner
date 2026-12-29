package com.jeffrwatts.astroplanner.site

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.ObservingSite
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The site line of the date header and the sheet it opens. */
data class SiteChoiceUiState(
    /** The saved site in use; null for the device location. */
    val siteName: String? = null,
    /** Offered after the device location, in the order saved. */
    val savedSites: List<ObservingSite> = emptyList(),
    /** The saved site in use, or null for the device location. */
    val activeSiteId: String? = null,
)

/**
 * State holder for the observing site in the date header (ADR 0028), shown the same on Sky,
 * Photometry and Plan. The site is app-wide, like the time shown, so switching it on one tab
 * switches it on all. Adding and editing sites stay in Tools › Sites.
 */
class SiteChoiceViewModel(private val sites: SiteRepository) : ViewModel() {

    val uiState: StateFlow<SiteChoiceUiState> = combine(sites.observeActiveSite(), sites.observeSavedSites()) { active, saved ->
        val site = (active as? ActiveSite.Saved)?.site
        SiteChoiceUiState(siteName = site?.name, savedSites = saved, activeSiteId = site?.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SiteChoiceUiState())

    /** Switches to a saved site; every screen showing the sky recomputes for it. */
    fun selectSite(siteId: String) {
        viewModelScope.launch { sites.selectSavedSite(siteId) }
    }

    /**
     * Switches to the device location and asks for a fresh position. Without the permission or a
     * fix, the screens say a location is needed and lead to Tools › Sites.
     */
    fun selectDeviceLocation() {
        viewModelScope.launch {
            sites.selectDeviceLocation()
            sites.refreshDeviceLocation()
        }
    }
}
