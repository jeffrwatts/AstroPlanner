package com.jeffrwatts.astroplanner.site.data

import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.LocationFix
import com.jeffrwatts.astroplanner.site.model.LocationRefreshResult
import com.jeffrwatts.astroplanner.site.model.NewSite
import com.jeffrwatts.astroplanner.site.model.ObservingSite
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/** In-memory [SiteRepository] following the real one's rules. */
internal class FakeSiteRepository : SiteRepository {
    private val sites = MutableStateFlow<List<ObservingSite>>(emptyList())
    private val selectedId = MutableStateFlow<String?>(null)
    private val lastFix = MutableStateFlow<LocationFix?>(null)
    private var nextId = 1L

    var refreshResult: LocationRefreshResult = LocationRefreshResult.Unavailable
    var pendingRefresh: CompletableDeferred<LocationRefreshResult>? = null
    var refreshCount = 0

    override fun observeSavedSites(): Flow<List<ObservingSite>> = sites

    override fun observeLastDeviceFix(): Flow<LocationFix?> = lastFix

    override fun observeActiveSite(): Flow<ActiveSite> = combine(sites, selectedId, lastFix) { list, id, fix ->
        list.firstOrNull { it.id == id }?.let { ActiveSite.Saved(it) } ?: ActiveSite.DeviceLocation(fix)
    }

    override suspend fun selectSavedSite(siteId: String) { selectedId.value = siteId }

    override suspend fun selectDeviceLocation() { selectedId.value = null }

    override suspend fun addSite(site: NewSite): String {
        val id = (nextId++).toString()
        sites.value = sites.value + ObservingSite(id, site.name, site.location, site.timeZoneId)
        return id
    }

    override suspend fun deleteSite(siteId: String) {
        sites.value = sites.value.filterNot { it.id == siteId }
    }

    override suspend fun refreshDeviceLocation(): LocationRefreshResult {
        refreshCount++
        val result = pendingRefresh?.await() ?: refreshResult
        if (result is LocationRefreshResult.Updated) lastFix.value = result.fix
        return result
    }
}
