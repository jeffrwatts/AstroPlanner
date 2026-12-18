package com.jeffrwatts.astroplanner.settings

import com.jeffrwatts.astroplanner.astro.GeoLocation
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
import kotlin.test.assertNull
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val repository = FakeSiteRepository()
    private val maunaKea = NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")
    private val seattleFix = LocationFix(GeoLocation(47.61, -122.33, 50.0), "America/Los_Angeles", Instant.parse("2026-12-18T20:00:00Z"), 30.0)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newViewModel() = SettingsViewModel(repository, deviceTimeZoneId = { "America/Los_Angeles" }).also { vm ->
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
    fun formDefaultsToDeviceTimeZoneAndSaves() = runTest {
        val vm = newViewModel()

        vm.openSiteForm()
        val form = vm.uiState.value.siteForm!!
        assertEquals("America/Los_Angeles", form.timeZoneId)

        vm.updateSiteForm(form.copy(name = "Mauna Kea", latitude = "19.8207", longitude = "-155.4681", elevation = "4205", timeZoneId = "Pacific/Honolulu"))
        vm.saveSiteForm()

        assertNull(vm.uiState.value.siteForm)
        assertEquals(listOf(maunaKea.location), vm.uiState.value.savedSites.map { it.location })
        assertEquals("Pacific/Honolulu", vm.uiState.value.savedSites.single().timeZoneId)
    }

    @Test
    fun formReportsFirstInvalidFieldAndClearsItOnEdit() = runTest {
        val vm = newViewModel()
        vm.openSiteForm()
        val form = vm.uiState.value.siteForm!!.copy(name = "X", latitude = "95", longitude = "10")

        vm.updateSiteForm(form)
        vm.saveSiteForm()
        assertEquals(SiteFormError.LATITUDE_INVALID, vm.uiState.value.siteForm?.error)

        vm.updateSiteForm(form.copy(latitude = "19.5", timeZoneId = "Hawaii/Nowhere"))
        assertNull(vm.uiState.value.siteForm?.error)
        vm.saveSiteForm()
        assertEquals(SiteFormError.TIME_ZONE_UNKNOWN, vm.uiState.value.siteForm?.error)
        assertEquals(emptyList(), vm.uiState.value.savedSites)
    }

    @Test
    fun formFillsFromLastDeviceFixWhileSavedSiteIsActive() = runTest {
        repository.refreshResult = LocationRefreshResult.Updated(seattleFix)
        val vm = newViewModel()
        vm.selectSite(repository.addSite(maunaKea))
        assertEquals(seattleFix, vm.uiState.value.lastDeviceFix)
        vm.openSiteForm()

        vm.fillSiteFormFromDevice()

        val form = vm.uiState.value.siteForm!!
        assertEquals("47.61", form.latitude)
        assertEquals("-122.33", form.longitude)
        assertEquals("America/Los_Angeles", form.timeZoneId)
    }
}
