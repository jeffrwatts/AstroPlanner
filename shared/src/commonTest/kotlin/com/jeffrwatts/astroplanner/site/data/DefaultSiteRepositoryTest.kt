package com.jeffrwatts.astroplanner.site.data

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.data.device.DeviceLocationDataSource
import com.jeffrwatts.astroplanner.site.data.device.DeviceLocationResult
import com.jeffrwatts.astroplanner.site.data.local.ObservingSiteEntity
import com.jeffrwatts.astroplanner.site.data.local.SiteDao
import com.jeffrwatts.astroplanner.site.data.local.SiteSettingsEntity
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.LocationFix
import com.jeffrwatts.astroplanner.site.model.LocationRefreshResult
import com.jeffrwatts.astroplanner.site.model.NewSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

class DefaultSiteRepositoryTest {

    private val dao = FakeSiteDao()
    private val device = FakeDeviceLocation()
    private val now = Instant.parse("2026-12-18T20:00:00Z")
    private val repository = DefaultSiteRepository(
        dao = dao,
        deviceLocation = device,
        clock = object : Clock { override fun now() = now },
        deviceTimeZoneId = { "America/Los_Angeles" },
    )

    private val seattle = GeoLocation(47.61, -122.33, 50.0)
    private val maunaKea = NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")

    @Test
    fun deviceLocationIsActiveWithNoFixAtFirst() = runTest {
        assertEquals(ActiveSite.DeviceLocation(lastFix = null), repository.observeActiveSite().first())
    }

    @Test
    fun refreshRecordsFixWithDeviceTimeZone() = runTest {
        device.result = DeviceLocationResult.Fix(seattle)

        val result = repository.refreshDeviceLocation()

        val expected = LocationFix(seattle, "America/Los_Angeles", now)
        assertEquals(LocationRefreshResult.Updated(expected), result)
        assertEquals(ActiveSite.DeviceLocation(expected), repository.observeActiveSite().first())
    }

    @Test
    fun failedRefreshKeepsLastFix() = runTest {
        device.result = DeviceLocationResult.Fix(seattle)
        repository.refreshDeviceLocation()
        device.result = DeviceLocationResult.PermissionDenied

        assertEquals(LocationRefreshResult.PermissionDenied, repository.refreshDeviceLocation())
        assertEquals(seattle, repository.observeActiveSite().first().location)
    }

    @Test
    fun selectedSavedSiteUsesItsOwnTimeZone() = runTest {
        device.result = DeviceLocationResult.Fix(seattle)
        repository.refreshDeviceLocation()
        val id = repository.addSite(maunaKea)

        repository.selectSavedSite(id)

        val active = repository.observeActiveSite().first()
        assertEquals("Mauna Kea", (active as ActiveSite.Saved).site.name)
        assertEquals("Pacific/Honolulu", active.timeZoneId)
    }

    @Test
    fun deletingActiveSiteFallsBackToDeviceLocation() = runTest {
        val id = repository.addSite(maunaKea)
        repository.selectSavedSite(id)

        repository.deleteSite(id)

        assertEquals(ActiveSite.DeviceLocation(lastFix = null), repository.observeActiveSite().first())
        assertEquals(emptyList(), repository.observeSavedSites().first())
    }

    @Test
    fun selectingDeviceLocationKeepsSavedSites() = runTest {
        val id = repository.addSite(maunaKea)
        repository.selectSavedSite(id)

        repository.selectDeviceLocation()

        assertEquals(ActiveSite.DeviceLocation(lastFix = null), repository.observeActiveSite().first())
        assertEquals(listOf("Mauna Kea"), repository.observeSavedSites().first().map { it.name })
    }
}

private class FakeDeviceLocation : DeviceLocationDataSource {
    var result: DeviceLocationResult = DeviceLocationResult.Unavailable
    override suspend fun currentLocation() = result
}

/** In-memory SiteDao. The interface's @Transaction methods run as written, over these primitives. */
private class FakeSiteDao : SiteDao {
    private val sites = MutableStateFlow<List<ObservingSiteEntity>>(emptyList())
    private val settings = MutableStateFlow<SiteSettingsEntity?>(null)
    private var nextId = 1L

    override fun observeSites(): Flow<List<ObservingSiteEntity>> = sites.map { list -> list.sortedBy { it.name.lowercase() } }

    override suspend fun insertSite(site: ObservingSiteEntity): Long {
        val id = nextId++
        sites.value = sites.value + site.copy(id = id)
        return id
    }

    override fun observeSettings(): Flow<SiteSettingsEntity?> = settings

    override suspend fun ensureSettingsRow() {
        if (settings.value == null) settings.value = SiteSettingsEntity()
    }

    override suspend fun setSelectedSiteIdRow(siteId: Long?) {
        settings.value = settings.value?.copy(selectedSiteId = siteId)
    }

    override suspend fun setFixRow(latitude: Double, longitude: Double, elevation: Double, timeZoneId: String, epochMillis: Long) {
        settings.value = settings.value?.copy(
            fixLatitudeDegrees = latitude,
            fixLongitudeDegrees = longitude,
            fixElevationMeters = elevation,
            fixTimeZoneId = timeZoneId,
            fixEpochMillis = epochMillis,
        )
    }

    override suspend fun deleteSiteRow(siteId: Long) {
        sites.value = sites.value.filterNot { it.id == siteId }
    }

    override suspend fun clearSelectionIf(siteId: Long) {
        if (settings.value?.selectedSiteId == siteId) settings.value = settings.value?.copy(selectedSiteId = null)
    }
}
