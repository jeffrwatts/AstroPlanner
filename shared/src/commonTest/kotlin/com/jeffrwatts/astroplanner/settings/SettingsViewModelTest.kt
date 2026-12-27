package com.jeffrwatts.astroplanner.settings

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
class SettingsViewModelTest {

    private val repository = FakeSiteRepository()
    private val equipment = FakeEquipmentRepository()
    private val preferences = FakeObservingPreferencesRepository()
    private val catalog = FakeEquipmentCatalogRepository()
    private val maunaKea = NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")
    private val seattleFix = LocationFix(GeoLocation(47.61, -122.33, 50.0), "America/Los_Angeles", Instant.parse("2026-12-18T20:00:00Z"), 30.0)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newViewModel() = SettingsViewModel(repository, equipment, preferences, catalog, deviceTimeZoneId = { "America/Los_Angeles" }).also { vm ->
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

    @Test
    fun equipmentSetupsAndTheActiveOneAreShownAndSelectable() = runTest {
        val c8 = equipment.addSetup(NewEquipmentSetup("C8", "Celestron C8", 2032.0, 0.63, "ASI 294MC Pro", 4.63, 4144, 2822))
        val redCat = equipment.addSetup(NewEquipmentSetup("RedCat 61", "RedCat 61", 300.0, 1.0, "ASI 2600MC Duo", 3.76, 6248, 4176))
        val vm = newViewModel()

        assertEquals(listOf("C8", "RedCat 61"), vm.uiState.value.equipmentSetups.map { it.name })
        assertEquals(c8, vm.uiState.value.activeSetupId)

        vm.selectSetup(redCat)
        assertEquals(redCat, vm.uiState.value.activeSetupId)

        vm.deleteSetup(redCat)
        assertEquals(c8, vm.uiState.value.activeSetupId)
    }

    @Test
    fun equipmentFormShowsTheFieldWhileTypingAndReportsTheFirstProblem() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()
        val form = EquipmentForm(name = "C8 bare", focalLength = "2032", pixelSize = "4.63", widthPixels = "4144", heightPixels = "")
        vm.updateEquipmentForm(form)

        assertNull(vm.uiState.value.equipmentForm?.fieldOfView, "no field until every number is valid")
        vm.saveEquipmentForm()
        assertEquals(EquipmentFormError.RESOLUTION_INVALID, vm.uiState.value.equipmentForm?.error)

        vm.updateEquipmentForm(form.copy(heightPixels = "2822"))
        assertNull(vm.uiState.value.equipmentForm?.error, "editing clears the error")
        assertEquals(0.541, assertNotNull(vm.uiState.value.equipmentForm?.fieldOfView).widthDegrees, 0.001)

        vm.updateEquipmentForm(form.copy(heightPixels = "2822", reducerFactor = "0"))
        vm.saveEquipmentForm()
        assertEquals(EquipmentFormError.REDUCER_INVALID, vm.uiState.value.equipmentForm?.error)
    }

    @Test
    fun savingTheEquipmentFormAddsAndSelectsTheSetup() = runTest {
        equipment.addSetup(NewEquipmentSetup("C8", "Celestron C8", 2032.0, 0.63, "ASI 294MC Pro", 4.63, 4144, 2822))
        val vm = newViewModel()
        vm.openEquipmentForm()
        vm.updateEquipmentForm(
            EquipmentForm(name = "Dwarf 3", telescope = "Dwarf 3", focalLength = "150", camera = "IMX678", pixelSize = "2.0", widthPixels = "3840", heightPixels = "2160"),
        )

        vm.saveEquipmentForm()

        assertNull(vm.uiState.value.equipmentForm)
        val saved = vm.uiState.value.equipmentSetups.last()
        assertEquals("Dwarf 3", saved.name)
        assertEquals(1.0, saved.reducerFactor)
        assertEquals(saved.id, vm.uiState.value.activeSetupId)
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

    @Test
    fun thePickerListsTheKindAndFiltersAsTheUserTypes() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()

        vm.openEquipmentPicker(EquipmentKind.TELESCOPE)
        assertEquals(3, vm.uiState.value.equipmentPicker?.results?.size)
        assertEquals(1, catalog.refreshCount)

        vm.updateEquipmentPickerQuery("nexstar")
        assertEquals(listOf(C8), vm.uiState.value.equipmentPicker?.results)

        vm.dismissEquipmentPicker()
        assertNull(vm.uiState.value.equipmentPicker)
        assertNotNull(vm.uiState.value.equipmentForm)
    }

    @Test
    fun choosingATelescopeAndCameraFillsTheFormAndSuggestsAName() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()

        vm.openEquipmentPicker(EquipmentKind.TELESCOPE)
        vm.chooseEquipment(C8)
        vm.openEquipmentPicker(EquipmentKind.CAMERA)
        vm.chooseEquipment(ASI2600MC)

        val form = assertNotNull(vm.uiState.value.equipmentForm)
        assertNull(vm.uiState.value.equipmentPicker)
        assertEquals("Celestron C8", form.telescope)
        assertEquals("2032", form.focalLength)
        assertEquals("ZWO ASI2600MC", form.camera)
        assertEquals("3.76", form.pixelSize)
        assertEquals("6248", form.widthPixels)
        assertEquals("4176", form.heightPixels)
        assertEquals("Celestron C8 + ZWO ASI2600MC", form.name)
        assertEquals(2, form.fillCount)
        assertNotNull(form.fieldOfView)
    }

    @Test
    fun aSmartTelescopeFillsEverything() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()
        vm.updateEquipmentForm(vm.uiState.value.equipmentForm!!.copy(reducerFactor = "0.63"))

        vm.openEquipmentPicker(EquipmentKind.TELESCOPE)
        vm.chooseEquipment(SEESTAR_S50)

        val form = assertNotNull(vm.uiState.value.equipmentForm)
        assertEquals("ZWO Seestar S50", form.name)
        assertEquals("ZWO Seestar S50", form.telescope)
        assertEquals("250", form.focalLength)
        assertEquals("1.0", form.reducerFactor)
        assertEquals("IMX462 (built in)", form.camera)
        assertEquals("2.9", form.pixelSize)
    }

    @Test
    fun aNameTheUserTypedIsKept() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()
        vm.updateEquipmentForm(vm.uiState.value.equipmentForm!!.copy(name = "Backyard C8"))

        vm.openEquipmentPicker(EquipmentKind.TELESCOPE)
        vm.chooseEquipment(C8)

        assertEquals("Backyard C8", vm.uiState.value.equipmentForm?.name)
    }

    @Test
    fun closingTheFormClosesThePicker() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()
        vm.openEquipmentPicker(EquipmentKind.CAMERA)

        vm.dismissEquipmentForm()

        assertNull(vm.uiState.value.equipmentPicker)
    }

    @Test
    fun typingInAFieldSuggestsMatchesFromTheSecondCharacter() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()
        assertEquals(1, catalog.refreshCount)

        vm.suggestEquipment(EquipmentKind.TELESCOPE, "c")
        assertNull(vm.uiState.value.equipmentSuggestions)

        vm.suggestEquipment(EquipmentKind.TELESCOPE, "nexstar 8")
        assertEquals(EquipmentSuggestions(EquipmentKind.TELESCOPE, listOf(C8)), vm.uiState.value.equipmentSuggestions)

        vm.suggestEquipment(EquipmentKind.CAMERA, "my own camera")
        assertEquals(EquipmentSuggestions(EquipmentKind.CAMERA, emptyList()), vm.uiState.value.equipmentSuggestions)

        vm.dismissEquipmentSuggestions()
        assertNull(vm.uiState.value.equipmentSuggestions)
    }

    @Test
    fun choosingASuggestionFillsTheFormAndClearsTheSuggestions() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()
        vm.suggestEquipment(EquipmentKind.CAMERA, "2600")

        vm.chooseEquipment(ASI2600MC)

        assertNull(vm.uiState.value.equipmentSuggestions)
        assertEquals("3.76", vm.uiState.value.equipmentForm?.pixelSize)
    }
}
