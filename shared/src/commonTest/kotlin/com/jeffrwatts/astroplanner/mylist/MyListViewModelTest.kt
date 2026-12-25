package com.jeffrwatts.astroplanner.mylist

import com.jeffrwatts.astroplanner.core.domain.ObserveObjectsUseCase
import com.jeffrwatts.astroplanner.photometry.data.FakePhotometryRepository
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.equipment.data.FakeEquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import com.jeffrwatts.astroplanner.image.data.FakeObjectImageRepository
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import com.jeffrwatts.astroplanner.mylist.data.FakeMyListRepository
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.hidden.data.FakeHiddenObjectRepository
import com.jeffrwatts.astroplanner.planning.data.InMemoryPlanningTimeRepository
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.NewSite
import com.jeffrwatts.astroplanner.skytonight.ComputeSkyTonightUseCase
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
import com.jeffrwatts.astroplanner.skytonight.SkyTonightViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class MyListViewModelTest {

    private val myList = FakeMyListRepository()
    private val equipment = FakeEquipmentRepository()
    private val images = FakeObjectImageRepository(mapOf("m42" to "https://example.test/m42.jpg"))
    private val catalog = object : DeepSkyObjectRepository {
        override fun observeDeepSkyObjects(): Flow<List<DeepSkyObject>> = MutableStateFlow(
            listOf(
                DeepSkyObject(
                    "m42", "Orion Nebula", 5.5881, -5.3911, ObjectType.NEBULA, "Emission Nebula", "Orion", "Ori",
                    designations = listOf("M 42", "NGC 1976"), frameArcmin = 123,
                ),
                DeepSkyObject("m3", "M 3", 13.7033, 28.3773, ObjectType.CLUSTER, "Globular Cluster", "Canes Venatici", "CVn"),
                DeepSkyObject("south", "Far south", 6.0, -80.0, ObjectType.OTHER, "", null),
            ),
        )
        override suspend fun refresh(): RefreshResult = RefreshResult.Success(1)
        override suspend fun saveCustomObject(found: FoundObject, name: String): String = error("not used")
        override suspend fun removeCustomObject(objectId: String) = error("not used")
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val sites = FakeSiteRepository()
    private val planning = InMemoryPlanningTimeRepository()
    private val ticks = MutableSharedFlow<Unit>()
    // 22:00 HST on Jan 1, during the Mauna Kea night.
    private val now = Instant.parse("2025-01-02T08:00:00Z")
    private val clock = object : Clock { override fun now() = now }

    private val photometry = FakePhotometryRepository()

    private fun TestScope.newViewModel() = MyListViewModel(
        myList, ObserveObjectsUseCase(catalog, photometry), images, equipment, sites, planning, ComputeSkyTonightUseCase(),
        clock = clock,
        ticks = ticks,
        computeDispatcher = UnconfinedTestDispatcher(testScheduler),
    ).also { vm ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
    }

    private suspend fun selectMaunaKea() =
        sites.selectSavedSite(sites.addSite(NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")))

    @Test
    fun rowsShowNewestFirstWithPictureDescriptionAndSetup() = runTest {
        val setup = equipment.addSetup(NewEquipmentSetup("Seestar", "S50", 250.0, 1.0, "IMX462", 2.9, 1920, 1080))
        myList.addObject("m42", "Orion Nebula", equipmentSetupId = setup)
        myList.addObject("jupiter", "Jupiter")
        myList.addObject("gone", "Removed from the catalog")

        val rows = newViewModel().uiState.value.rows!!

        assertEquals(listOf("Removed from the catalog", "Jupiter", "Orion Nebula"), rows.map { it.name })
        val orion = rows.last()
        assertEquals("M 42 · Emission Nebula", orion.description)
        assertEquals("https://example.test/m42.jpg?thumb", orion.thumbnailUrl)
        assertEquals("Seestar", orion.setupName)
        assertEquals(ObjectType.NEBULA, orion.deepSkyType)
        assertEquals(SkyObjectKind.PLANET, rows[1].kind)
        assertEquals("Planet", rows[1].description)
        assertNull(rows[0].description)
    }

    @Test
    fun undoPutsARemovedItemBackWhereItWas() = runTest {
        myList.addObject("m42", "Orion Nebula")
        myList.addObject("jupiter", "Jupiter")
        val vm = newViewModel()

        vm.remove(vm.uiState.value.rows!!.last().id)
        assertEquals(listOf("Jupiter"), vm.uiState.value.rows!!.map { it.name })
        assertEquals("Orion Nebula", vm.uiState.value.removedName)

        vm.undoRemove()
        assertEquals(listOf("Jupiter", "Orion Nebula"), vm.uiState.value.rows!!.map { it.name })
        assertNull(vm.uiState.value.removedName)
    }

    @Test
    fun withALocationObjectsUpComeFirstThenByWhenTheyRise() = runTest {
        selectMaunaKea()
        myList.addObject("m42", "Orion Nebula")
        myList.addObject("south", "Far south")
        myList.addObject("m3", "M 3")

        val state = newViewModel().uiState.value
        val rows = state.rows!!

        assertEquals(listOf("Orion Nebula", "M 3", "Far south"), rows.map { it.name })
        assertTrue(rows[0].isUp)
        assertNull(rows[0].rises, "an object that is up has no rise to show")
        assertFalse(rows[1].isUp)
        assertTrue(rows[1].rises!! > now, "M 3 rises later that night")
        assertNull(rows[2].rises, "it never rises from Mauna Kea")
        assertNotNull(rows[0].transit)
        val header = assertNotNull(state.nightView)
        assertEquals(now, header.time)
        assertTrue(header.isLive)
        assertEquals("Pacific/Honolulu", state.timeZoneId)
    }

    @Test
    fun theTimeIsSharedWithTonight() = runTest {
        selectMaunaKea()
        myList.addObject("m3", "M 3")
        val vm = newViewModel()
        val tonight = SkyTonightViewModel(
            catalog, images, FakePhotometryRepository(), sites, FakeHiddenObjectRepository(), planning, ComputeSkyTonightUseCase(),
            clock = clock, ticks = ticks, computeDispatcher = UnconfinedTestDispatcher(testScheduler),
        ).also { t -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { t.uiState.collect {} } }

        vm.scrubNight(1f)

        val dawn = vm.uiState.value.nightView!!.night!!.darkEnd
        assertEquals(dawn, vm.uiState.value.nightView!!.time)
        assertFalse(tonight.uiState.value.isLive)
        assertEquals(dawn, tonight.uiState.value.time)
        assertTrue(vm.uiState.value.rows!!.single().isUp, "M 3 is up by dawn")

        tonight.returnToNow()
        assertTrue(vm.uiState.value.nightView!!.isLive)
        assertEquals(now, vm.uiState.value.nightView!!.time)
    }
}
