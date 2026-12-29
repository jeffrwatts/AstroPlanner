package com.jeffrwatts.astroplanner.tools

import com.jeffrwatts.astroplanner.preferences.data.FakeObservingPreferencesRepository
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.equipment.data.ASI2600MC
import com.jeffrwatts.astroplanner.equipment.data.C8
import com.jeffrwatts.astroplanner.equipment.data.POWERMATE_2X
import com.jeffrwatts.astroplanner.equipment.data.SCT_REDUCER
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
class EquipmentViewModelTest {

    private val equipment = FakeEquipmentRepository()
    private val catalog = FakeEquipmentCatalogRepository()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newViewModel() = EquipmentViewModel(equipment, catalog).also { vm ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
    }

    @Test
    fun equipmentSetupsAndTheActiveOneAreShownAndSelectable() = runTest {
        val c8 = equipment.addSetup(NewEquipmentSetup("C8", "Celestron C8", 2032.0, 0.63, "ASI 294MC Pro", 4.63, 4144, 2822))
        val redCat = equipment.addSetup(NewEquipmentSetup("RedCat 61", "RedCat 61", 300.0, 1.0, "ASI 2600MC Duo", 3.76, 6248, 4176))
        val vm = newViewModel()

        assertEquals(listOf("C8", "RedCat 61"), vm.uiState.value.setups.map { it.name })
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

        assertNull(vm.uiState.value.form?.fieldOfView, "no field until every number is valid")
        vm.saveEquipmentForm()
        assertEquals(EquipmentFormError.RESOLUTION_INVALID, vm.uiState.value.form?.error)

        vm.updateEquipmentForm(form.copy(heightPixels = "2822"))
        assertNull(vm.uiState.value.form?.error, "editing clears the error")
        assertEquals(0.541, assertNotNull(vm.uiState.value.form?.fieldOfView).widthDegrees, 0.001)

        vm.updateEquipmentForm(form.copy(heightPixels = "2822", reducerFactor = "0"))
        vm.saveEquipmentForm()
        assertEquals(EquipmentFormError.REDUCER_INVALID, vm.uiState.value.form?.error)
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

        assertNull(vm.uiState.value.form)
        val saved = vm.uiState.value.setups.last()
        assertEquals("Dwarf 3", saved.name)
        assertEquals(1.0, saved.reducerFactor)
        assertEquals(saved.id, vm.uiState.value.activeSetupId)
    }

    @Test
    fun thePickerListsTheKindAndFiltersAsTheUserTypes() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()

        vm.openEquipmentPicker(EquipmentKind.TELESCOPE)
        assertEquals(3, vm.uiState.value.picker?.results?.size)
        assertEquals(1, catalog.refreshCount)

        vm.updateEquipmentPickerQuery("nexstar")
        assertEquals(listOf(C8), vm.uiState.value.picker?.results)

        vm.dismissEquipmentPicker()
        assertNull(vm.uiState.value.picker)
        assertNotNull(vm.uiState.value.form)
    }

    @Test
    fun choosingATelescopeAndCameraFillsTheFormAndSuggestsAName() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()

        vm.openEquipmentPicker(EquipmentKind.TELESCOPE)
        vm.chooseEquipment(C8)
        vm.openEquipmentPicker(EquipmentKind.CAMERA)
        vm.chooseEquipment(ASI2600MC)

        val form = assertNotNull(vm.uiState.value.form)
        assertNull(vm.uiState.value.picker)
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
    fun choosingAReducerFillsItsFactorAndNamesItInTheSuggestedName() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()

        vm.chooseEquipment(C8)
        vm.suggestEquipment(EquipmentKind.REDUCER, "re")
        assertEquals(SCT_REDUCER, vm.uiState.value.suggestions?.results?.first())
        vm.chooseEquipment(SCT_REDUCER)
        vm.chooseEquipment(ASI2600MC)

        val form = assertNotNull(vm.uiState.value.form)
        assertEquals("Celestron Reducer/Corrector f/6.3", form.reducer)
        assertEquals("0.63", form.reducerFactor)
        assertEquals("Celestron C8 + 0.63× + ZWO ASI2600MC", form.name)
        assertNull(vm.uiState.value.suggestions)
    }

    @Test
    fun aSmartTelescopeClearsAReducer() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()

        vm.chooseEquipment(POWERMATE_2X)
        vm.chooseEquipment(SEESTAR_S50)

        val form = assertNotNull(vm.uiState.value.form)
        assertEquals("", form.reducer)
        assertEquals("1.0", form.reducerFactor)
    }

    @Test
    fun aSmartTelescopeFillsEverything() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()
        vm.updateEquipmentForm(vm.uiState.value.form!!.copy(reducerFactor = "0.63"))

        vm.openEquipmentPicker(EquipmentKind.TELESCOPE)
        vm.chooseEquipment(SEESTAR_S50)

        val form = assertNotNull(vm.uiState.value.form)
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
        vm.updateEquipmentForm(vm.uiState.value.form!!.copy(name = "Backyard C8"))

        vm.openEquipmentPicker(EquipmentKind.TELESCOPE)
        vm.chooseEquipment(C8)

        assertEquals("Backyard C8", vm.uiState.value.form?.name)
    }

    @Test
    fun closingTheFormClosesThePicker() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()
        vm.openEquipmentPicker(EquipmentKind.CAMERA)

        vm.dismissEquipmentForm()

        assertNull(vm.uiState.value.picker)
    }

    @Test
    fun typingInAFieldSuggestsMatchesFromTheSecondCharacter() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()
        assertEquals(1, catalog.refreshCount)

        vm.suggestEquipment(EquipmentKind.TELESCOPE, "c")
        assertNull(vm.uiState.value.suggestions)

        vm.suggestEquipment(EquipmentKind.TELESCOPE, "nexstar 8")
        assertEquals(EquipmentSuggestions(EquipmentKind.TELESCOPE, listOf(C8)), vm.uiState.value.suggestions)

        vm.suggestEquipment(EquipmentKind.CAMERA, "my own camera")
        assertEquals(EquipmentSuggestions(EquipmentKind.CAMERA, emptyList()), vm.uiState.value.suggestions)

        vm.dismissEquipmentSuggestions()
        assertNull(vm.uiState.value.suggestions)
    }

    @Test
    fun choosingASuggestionFillsTheFormAndClearsTheSuggestions() = runTest {
        val vm = newViewModel()
        vm.openEquipmentForm()
        vm.suggestEquipment(EquipmentKind.CAMERA, "2600")

        vm.chooseEquipment(ASI2600MC)

        assertNull(vm.uiState.value.suggestions)
        assertEquals("3.76", vm.uiState.value.form?.pixelSize)
    }
}
