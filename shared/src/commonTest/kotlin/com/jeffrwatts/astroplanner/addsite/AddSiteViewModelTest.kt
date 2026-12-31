package com.jeffrwatts.astroplanner.addsite

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.data.FakePlaceLookupRepository
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import kotlinx.coroutines.flow.first
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.LocationFix
import com.jeffrwatts.astroplanner.site.model.LocationRefreshResult
import com.jeffrwatts.astroplanner.site.model.PlaceSuggestion
import com.jeffrwatts.astroplanner.site.model.PointDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AddSiteViewModelTest {

    private val sites = FakeSiteRepository()
    private val places = FakePlaceLookupRepository()
    private val home = GeoLocation(19.64, -155.99)
    private val maunaKea = GeoLocation(19.8207, -155.4681)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newViewModel(): AddSiteViewModel {
        val vm = AddSiteViewModel(sites, places, deviceTimeZoneId = { "America/Los_Angeles" })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private fun fixAt(location: GeoLocation) =
        LocationRefreshResult.Updated(LocationFix(location, "Pacific/Honolulu", Instant.fromEpochSeconds(0), 10.0))

    @Test
    fun theMapStartsOnAFreshDeviceFix() = runTest {
        sites.refreshResult = fixAt(home)
        val vm = newViewModel()

        assertEquals(home, vm.uiState.value.cameraTarget?.location)
        assertEquals(AddSiteLocationStatus.IDLE, vm.uiState.value.locationStatus)
    }

    @Test
    fun withoutAnyPositionTheMapStartsOnASavedSite() = runTest {
        sites.addSite(com.jeffrwatts.astroplanner.site.model.NewSite("Summit", maunaKea, "Pacific/Honolulu"))
        val vm = newViewModel()

        assertEquals(maunaKea, vm.uiState.value.cameraTarget?.location)
    }

    @Test
    fun aRestingPinFillsCoordinatesAtOnceThenNameElevationAndTimeZone() = runTest {
        places.details = { PointDetails("Mauna Kea", 4196.4, "Pacific/Honolulu") }
        val vm = newViewModel()

        vm.onMapSettled(maunaKea, byUser = true)
        assertEquals("19.8207", vm.uiState.value.form.latitude)
        assertEquals("-155.4681", vm.uiState.value.form.longitude)
        assertEquals("", vm.uiState.value.form.name)

        advanceUntilIdle()
        val form = vm.uiState.value.form
        assertEquals("Mauna Kea", form.name)
        assertEquals("4196", form.elevation)
        assertEquals("Pacific/Honolulu", form.timeZoneId)
    }

    @Test
    fun onlyThePlaceWhereTheMapStopsIsLookedUp() = runTest {
        val vm = newViewModel()

        vm.onMapSettled(home, byUser = true)
        vm.onMapSettled(maunaKea, byUser = true)
        advanceUntilIdle()

        assertEquals(listOf(maunaKea), places.described)
    }

    @Test
    fun aTypedNameIsKeptWhenThePinMoves() = runTest {
        places.details = { PointDetails("Waimea", null, null) }
        val vm = newViewModel()
        vm.onMapSettled(home, byUser = true)
        advanceUntilIdle()
        assertEquals("Waimea", vm.uiState.value.form.name)

        vm.updateForm(vm.uiState.value.form.copy(name = "Backyard"))
        vm.onMapSettled(maunaKea, byUser = true)
        advanceUntilIdle()

        assertEquals("Backyard", vm.uiState.value.form.name)
    }

    @Test
    fun aFailedLookupLeavesTheFieldsAsTheyWere() = runTest {
        val vm = newViewModel()
        vm.onMapSettled(maunaKea, byUser = true)
        advanceUntilIdle()

        val form = vm.uiState.value.form
        assertEquals("0", form.elevation)
        assertEquals("America/Los_Angeles", form.timeZoneId)
        assertEquals(false, vm.uiState.value.lookingUp)
    }

    @Test
    fun choosingASearchResultMovesTheMapAndNamesTheSite() = runTest {
        val summit = PlaceSuggestion("Mauna Kea", "Hawaii, United States", maunaKea)
        places.places = listOf(summit)
        places.details = { PointDetails("Hamakua", 4196.0, "Pacific/Honolulu") }
        val vm = newViewModel()

        vm.updateQuery("ma")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.suggestions.isEmpty())

        vm.updateQuery("mauna")
        advanceUntilIdle()
        assertEquals(listOf(summit), vm.uiState.value.suggestions)

        vm.chooseSuggestion(summit)
        assertEquals(maunaKea, vm.uiState.value.cameraTarget?.location)
        assertTrue(vm.uiState.value.suggestions.isEmpty())

        vm.onMapSettled(maunaKea, byUser = false)
        advanceUntilIdle()
        assertEquals("Mauna Kea", vm.uiState.value.form.name)
        assertEquals("4196", vm.uiState.value.form.elevation)
    }

    @Test
    fun typedCoordinatesMoveTheMap() = runTest {
        val vm = newViewModel()
        vm.onMapSettled(home, byUser = true)

        vm.updateForm(vm.uiState.value.form.copy(latitude = "19.8207", longitude = "-155.4681"))

        assertEquals(maunaKea, vm.uiState.value.cameraTarget?.location)
    }

    @Test
    fun aLateFixDoesNotMoveAMapTheUserAlreadyMoved() = runTest {
        val pending = kotlinx.coroutines.CompletableDeferred<LocationRefreshResult>()
        sites.pendingRefresh = pending
        val vm = newViewModel()

        vm.onMapSettled(maunaKea, byUser = true)
        pending.complete(fixAt(home))
        advanceUntilIdle()

        assertTrue(vm.uiState.value.cameraTarget?.location != home)
    }

    @Test
    fun savingChecksTheFieldsThenSavesAndCloses() = runTest {
        places.details = { PointDetails(null, 4196.0, "Pacific/Honolulu") }
        val vm = newViewModel()
        vm.onMapSettled(maunaKea, byUser = true)
        advanceUntilIdle()

        vm.save()
        assertEquals(SiteFormError.NAME_BLANK, vm.uiState.value.form.error)

        vm.updateForm(vm.uiState.value.form.copy(name = "Summit"))
        vm.save()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.saved)
        val saved = vm.uiState.value.savedSites.single()
        assertEquals("Summit", saved.name)
        assertEquals(GeoLocation(19.8207, -155.4681, 4196.0), saved.location)
        assertEquals("Pacific/Honolulu", saved.timeZoneId)
        // The new place becomes the active site, so the Objects tab can show it straight away.
        assertEquals(ActiveSite.Saved(saved), sites.observeActiveSite().first())
    }

    @Test
    fun aDeniedPermissionIsReported() = runTest {
        sites.refreshResult = LocationRefreshResult.PermissionDenied
        val vm = newViewModel()

        assertEquals(AddSiteLocationStatus.PERMISSION_NEEDED, vm.uiState.value.locationStatus)
    }
}
