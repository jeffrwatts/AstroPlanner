package com.jeffrwatts.astroplanner.mylist

import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.equipment.data.FakeEquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import com.jeffrwatts.astroplanner.image.data.FakeObjectImageRepository
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import com.jeffrwatts.astroplanner.mylist.data.FakeMyListRepository
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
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

    private fun TestScope.newViewModel() = MyListViewModel(myList, catalog, images, equipment).also { vm ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
    }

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
}
