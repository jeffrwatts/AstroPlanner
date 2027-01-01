package com.jeffrwatts.astroplanner.site.data

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.UnconfinedDispatchers
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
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
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class DefaultSiteRepositoryTest {

    private val dao = FakeSiteDao()
    private val device = FakeDeviceLocation()
    private var now = Instant.parse("2026-12-18T20:00:00Z")
    private val reported = mutableListOf<Throwable>()
    private val repository = DefaultSiteRepository(
        dao = dao,
        deviceLocation = device,
        dispatchers = UnconfinedDispatchers,
        clock = object : Clock { override fun now() = now },
        deviceTimeZoneId = { "America/Los_Angeles" },
        errors = { reported += it },
    )

    private val seattle = GeoLocation(47.61, -122.33, 50.0)
    private val maunaKea = NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")

    /** ADR 0041: the mapping behind each Flow runs off the collector's thread, which in the app is the main thread. */
    @Test
    fun flowsMapOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        val mainSafe = DefaultSiteRepository(dao = dao, deviceLocation = device, dispatchers = recordingDispatchers(recording))
        val before1 = recording.dispatches
        mainSafe.observeSavedSites().first()
        assertTrue(recording.dispatches > before1, "observeSavedSites mapped on the collector's thread")
        val before2 = recording.dispatches
        mainSafe.observeActiveSite().first()
        assertTrue(recording.dispatches > before2, "observeActiveSite mapped on the collector's thread")
        val before3 = recording.dispatches
        mainSafe.observeLastDeviceFix().first()
        assertTrue(recording.dispatches > before3, "observeLastDeviceFix mapped on the collector's thread")
    }

    @Test
    fun deviceLocationIsActiveWithNoFixAtFirst() = runTest {
        assertEquals(ActiveSite.DeviceLocation(lastFix = null), repository.observeActiveSite().first())
    }

    @Test
    fun refreshRecordsFixWithDeviceTimeZone() = runTest {
        device.result = DeviceLocationResult.Fix(seattle, accuracyMeters = 500.0)

        val result = repository.refreshDeviceLocation()

        val expected = LocationFix(seattle, "America/Los_Angeles", now, accuracyMeters = 500.0)
        assertEquals(LocationRefreshResult.Updated(expected), result)
        assertEquals(ActiveSite.DeviceLocation(expected), repository.observeActiveSite().first())
        assertEquals(expected, repository.observeLastDeviceFix().first())
    }

    @Test
    fun failedRefreshKeepsLastFix() = runTest {
        device.result = DeviceLocationResult.Fix(seattle, accuracyMeters = 500.0)
        repository.refreshDeviceLocation()
        device.result = DeviceLocationResult.PermissionDenied

        assertEquals(LocationRefreshResult.PermissionDenied, repository.refreshDeviceLocation())
        assertEquals(seattle, repository.observeActiveSite().first().location)
        // Declining is the person's choice, not a fault.
        assertTrue(reported.isEmpty())
    }

    @Test
    fun noPositionIsReportedWithThePlatformsReasonAndNoCoordinates() = runTest {
        device.result = DeviceLocationResult.Unavailable("play_services_8")

        assertEquals(LocationRefreshResult.Unavailable, repository.refreshDeviceLocation())
        val failure = assertIs<HandledFailure>(reported.single())
        assertEquals("site.location/play_services_8", failure.key)
        assertTrue(failure.details.isEmpty())
    }

    @Test
    fun noFixBeforeTheTimeoutIsExpectedAndNotReported() = runTest {
        device.result = DeviceLocationResult.Unavailable("timeout")

        assertEquals(LocationRefreshResult.Unavailable, repository.refreshDeviceLocation())
        // Indoors, airplane mode or location off: normal, not a fault.
        assertTrue(reported.isEmpty())
    }

    @Test
    fun imprecisePositionDoesNotReplaceRecentPreciseFix() = runTest {
        device.result = DeviceLocationResult.Fix(seattle, accuracyMeters = 500.0)
        val precise = (repository.refreshDeviceLocation() as LocationRefreshResult.Updated).fix
        now += 2.hours
        device.result = DeviceLocationResult.Fix(GeoLocation(47.0, -121.0), accuracyMeters = 50_000.0)

        val result = repository.refreshDeviceLocation()

        assertEquals(LocationRefreshResult.IgnoredImprecise(50_000.0, kept = precise), result)
        assertEquals(seattle, repository.observeActiveSite().first().location)
    }

    @Test
    fun imprecisePositionReplacesStaleFix() = runTest {
        device.result = DeviceLocationResult.Fix(seattle, accuracyMeters = 500.0)
        repository.refreshDeviceLocation()
        now += 30.hours
        val elsewhere = GeoLocation(19.7, -155.1)
        device.result = DeviceLocationResult.Fix(elsewhere, accuracyMeters = 50_000.0)

        assertEquals(elsewhere, (repository.refreshDeviceLocation() as LocationRefreshResult.Updated).fix.location)
        assertEquals(elsewhere, repository.observeActiveSite().first().location)
    }

    @Test
    fun positionWithoutAccuracyIsAccepted() = runTest {
        device.result = DeviceLocationResult.Fix(seattle, accuracyMeters = 500.0)
        repository.refreshDeviceLocation()
        val elsewhere = GeoLocation(47.0, -121.0)
        device.result = DeviceLocationResult.Fix(elsewhere, accuracyMeters = null)

        repository.refreshDeviceLocation()

        assertEquals(elsewhere, repository.observeActiveSite().first().location)
    }

    @Test
    fun selectedSavedSiteUsesItsOwnTimeZone() = runTest {
        device.result = DeviceLocationResult.Fix(seattle, accuracyMeters = 500.0)
        repository.refreshDeviceLocation()
        val id = repository.addSite(maunaKea)

        repository.selectSavedSite(id)

        val active = repository.observeActiveSite().first()
        assertEquals("Mauna Kea", (active as ActiveSite.Saved).site.name)
        assertEquals("Pacific/Honolulu", active.timeZoneId)
        assertEquals(seattle, repository.observeLastDeviceFix().first()?.location)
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
    var result: DeviceLocationResult = DeviceLocationResult.Unavailable("timeout")
    override suspend fun currentLocation() = result
}

/** In-memory SiteDao. The interface's @Transaction methods run as written, over these primitives. */
private class FakeSiteDao : SiteDao {
    private val sites = MutableStateFlow<List<ObservingSiteEntity>>(emptyList())
    private val settings = MutableStateFlow<SiteSettingsEntity?>(null)

    override fun observeSites(): Flow<List<ObservingSiteEntity>> = sites.map { list -> list.sortedBy { it.name.lowercase() } }

    override suspend fun insertSite(site: ObservingSiteEntity) {
        sites.value = sites.value + site
    }

    override fun observeSettings(): Flow<SiteSettingsEntity?> = settings

    override suspend fun ensureSettingsRow() {
        if (settings.value == null) settings.value = SiteSettingsEntity()
    }

    override suspend fun setSelectedSiteIdRow(siteId: String?, updatedAt: Long) {
        settings.value = settings.value?.copy(selectedSiteId = siteId, updatedAtEpochMillis = updatedAt)
    }

    override suspend fun setFixRow(
        latitude: Double,
        longitude: Double,
        elevation: Double,
        timeZoneId: String,
        epochMillis: Long,
        accuracy: Double?,
    ) {
        settings.value = settings.value?.copy(
            fixLatitudeDegrees = latitude,
            fixLongitudeDegrees = longitude,
            fixElevationMeters = elevation,
            fixTimeZoneId = timeZoneId,
            fixEpochMillis = epochMillis,
            fixAccuracyMeters = accuracy,
        )
    }

    override suspend fun deleteSiteRow(siteId: String) {
        sites.value = sites.value.filterNot { it.id == siteId }
    }

    override suspend fun clearSelectionIf(siteId: String, updatedAt: Long) {
        if (settings.value?.selectedSiteId == siteId) {
            settings.value = settings.value?.copy(selectedSiteId = null, updatedAtEpochMillis = updatedAt)
        }
    }
}
