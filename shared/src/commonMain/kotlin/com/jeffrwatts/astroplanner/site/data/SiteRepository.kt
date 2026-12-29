package com.jeffrwatts.astroplanner.site.data

import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.LocationFix
import com.jeffrwatts.astroplanner.site.model.LocationRefreshResult
import com.jeffrwatts.astroplanner.site.model.NewSite
import com.jeffrwatts.astroplanner.site.model.ObservingSite
import kotlinx.coroutines.flow.Flow

/** Observing sites: saved sites, which one is active, and the device's position. */
interface SiteRepository {
    /** Saved sites, sorted by name, and again whenever they change. */
    fun observeSavedSites(): Flow<List<ObservingSite>>

    /** The site calculations use. Defaults to the device location until a saved site is chosen. */
    fun observeActiveSite(): Flow<ActiveSite>

    /** The most recent device fix, whichever site is active; null before the first fix. */
    fun observeLastDeviceFix(): Flow<LocationFix?>

    suspend fun selectSavedSite(siteId: String)

    suspend fun selectDeviceLocation()

    /** Saves [site] and returns its id. */
    suspend fun addSite(site: NewSite): String

    /** Deletes a saved site; if it was active, the device location becomes active. */
    suspend fun deleteSite(siteId: String)

    /** Asks the device for its position and records it as the last fix on success. */
    suspend fun refreshDeviceLocation(): LocationRefreshResult
}
