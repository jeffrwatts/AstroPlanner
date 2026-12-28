package com.jeffrwatts.astroplanner.tools

import com.jeffrwatts.astroplanner.preferences.data.FakeObservingPreferencesRepository
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.equipment.data.ASI2600MC
import com.jeffrwatts.astroplanner.equipment.data.C8
import com.jeffrwatts.astroplanner.equipment.data.FakeEquipmentCatalogRepository
import com.jeffrwatts.astroplanner.equipment.data.FakeEquipmentRepository
import com.jeffrwatts.astroplanner.equipment.data.SEESTAR_S50
import com.jeffrwatts.astroplanner.equipment.model.EquipmentKind
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.LocationFix
import com.jeffrwatts.astroplanner.site.model.LocationRefreshResult
import com.jeffrwatts.astroplanner.site.model.NewSite
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SitesViewModelTest {

    private val repository = FakeSiteRepository()
    private val preferences = FakeObservingPreferencesRepository()
    private val maunaKea = NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")
    private val seattleFix = LocationFix(GeoLocation(47.61, -122.33, 50.0), "America/Los_Angeles", Instant.parse("2026-12-18T20:00:00Z"), 30.0)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newViewModel() = SitesViewModel(repository, preferences).also { vm ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
    }

    @Test
    fun opensWithFreshPositionWhenDeviceLocationIsActive() = runTest {
        repository.refreshResult = LocationRefreshResult.Updated(seattleFix)

        val vm = newViewModel()

        assertEquals(1, repository.refreshCount)
        assertEquals(LocationStatus.Idle, vm.uiState.value.locationStatus)
        assertEquals(ActiveSite.DeviceLocation(seattleFix), vm.uiState.value.activeSite)
    }

    @Test
    fun doesNotLocateWhenSavedSiteIsActive() = runTest {
        repository.selectSavedSite(repository.addSite(maunaKea))

        newViewModel()

        assertEquals(0, repository.refreshCount)
    }

    @Test
    fun deniedPermissionAsksForIt() = runTest {
        repository.refreshResult = LocationRefreshResult.PermissionDenied

        val vm = newViewModel()

        assertEquals(LocationStatus.PermissionNeeded, vm.uiState.value.locationStatus)
    }

    @Test
    fun showsLocatingUntilTheFixArrives() = runTest {
        val pending = CompletableDeferred<LocationRefreshResult>()
        repository.pendingRefresh = pending
        val vm = newViewModel()

        assertEquals(LocationStatus.Locating, vm.uiState.value.locationStatus)
        vm.refreshLocation()
        assertEquals(1, repository.refreshCount, "a second request is not started while one runs")

        pending.complete(LocationRefreshResult.IgnoredImprecise(50_000.0, seattleFix))
        assertEquals(LocationStatus.TooImprecise(50_000.0), vm.uiState.value.locationStatus)
    }

    @Test
    fun selectingSavedSiteAndBack() = runTest {
        val vm = newViewModel()
        val id = repository.addSite(maunaKea)

        vm.selectSite(id)
        assertEquals("Mauna Kea", assertIs<ActiveSite.Saved>(vm.uiState.value.activeSite).site.name)

        repository.refreshResult = LocationRefreshResult.Unavailable
        vm.selectDeviceLocation()
        assertIs<ActiveSite.DeviceLocation>(vm.uiState.value.activeSite)
        assertEquals(LocationStatus.Unavailable, vm.uiState.value.locationStatus)
    }

    @Test
    fun minimumAltitudeStepsWithinItsRange() = runTest {
        val vm = newViewModel()
        assertEquals(30.0, vm.uiState.value.minimumAltitudeDegrees)

        vm.changeMinimumAltitude(5.0)
        assertEquals(35.0, vm.uiState.value.minimumAltitudeDegrees)

        repeat(20) { vm.changeMinimumAltitude(-5.0) }
        assertEquals(0.0, vm.uiState.value.minimumAltitudeDegrees)
    }
}
