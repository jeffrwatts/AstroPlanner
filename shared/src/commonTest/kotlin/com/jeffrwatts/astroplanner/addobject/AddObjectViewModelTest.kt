package com.jeffrwatts.astroplanner.addobject

import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.data.customObjectId
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.lookup.data.ObjectLookupRepository
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import com.jeffrwatts.astroplanner.lookup.model.LookupResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AddObjectViewModelTest {
    private val arp273 = FoundObject("UGC 1810", listOf("Arp 273"), 2.358, 39.38, ObjectType.GALAXY, "Interacting Galaxies", "Andromeda", "sesame", null)
    private val wizard = arp273.copy(designation = "ngc7380", source = "catalog", catalogId = "ngc7380")
    private val lookup = FakeLookup()
    private val objects = FakeObjects()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScopeHolder.vm(query: String = "Arp 273") = AddObjectViewModel(query, lookup, objects)

    private object TestScopeHolder

    @Test
    fun startsWithTheSearchTextAndLooksUpOnlyWhenAsked() = runTest {
        val vm = TestScopeHolder.vm()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        assertEquals("Arp 273", vm.uiState.value.query)
        assertEquals(0, lookup.calls)

        lookup.result = LookupResult.Found(arp273)
        vm.lookUp()

        assertEquals(1, lookup.calls)
        assertEquals(LookupResult.Found(arp273), vm.uiState.value.result)
        assertEquals("Arp 273", vm.uiState.value.name)
    }

    @Test
    fun savesUnderTheChosenNameAndReportsTheId() = runTest {
        val vm = TestScopeHolder.vm()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        lookup.result = LookupResult.Found(arp273)
        vm.lookUp()
        vm.setName("Rose Galaxy")

        vm.save()

        assertEquals("custom-ugc1810", vm.uiState.value.savedId)
        assertEquals("Rose Galaxy", objects.savedNames.single())
        vm.savedHandled()
        assertNull(vm.uiState.value.savedId)
        // The object just saved is now in the list, but the closing screen doesn't call it "already saved".
        assertTrue(objects.flow.value.any { it.id == "custom-ugc1810" })
        assertNull(vm.uiState.value.existingId)
    }

    @Test
    fun objectsAlreadyInTheListAreOfferedInsteadOfSavedAgain() = runTest {
        objects.flow.value = listOf(
            DeepSkyObject("ngc7380", "Wizard Nebula", 22.79, 58.13, ObjectType.NEBULA, "Emission Nebula", "Cepheus"),
            DeepSkyObject(customObjectId("UGC 1810"), "Rose Galaxy", 2.358, 39.38, ObjectType.GALAXY, "Interacting Galaxies", "Andromeda", isCustom = true),
        )
        val vm = TestScopeHolder.vm("Wizard Nebula")
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        lookup.result = LookupResult.Found(wizard)
        vm.lookUp()
        assertEquals("ngc7380", vm.uiState.value.existingId)
        assertTrue(vm.uiState.value.existingIsCatalog)

        vm.setQuery("Arp 273")
        lookup.result = LookupResult.Found(arp273)
        vm.lookUp()
        assertEquals("custom-ugc1810", vm.uiState.value.existingId)
        assertFalse(vm.uiState.value.existingIsCatalog)
    }

    @Test
    fun editingTheQueryClearsTheLastResult() = runTest {
        val vm = TestScopeHolder.vm()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        lookup.result = LookupResult.NotFound
        vm.lookUp()
        vm.setQuery("Arp 274")
        assertNull(vm.uiState.value.result)
        assertEquals("Arp 274", vm.uiState.value.name)
    }
}

private class FakeLookup : ObjectLookupRepository {
    var result: LookupResult = LookupResult.NotFound
    var calls = 0
    override suspend fun lookUp(name: String): LookupResult { calls++; return result }
}

private class FakeObjects : DeepSkyObjectRepository {
    val flow = MutableStateFlow<List<DeepSkyObject>>(emptyList())
    val savedNames = mutableListOf<String>()
    override fun observeDeepSkyObjects(): Flow<List<DeepSkyObject>> = flow
    override suspend fun refresh(): RefreshResult = RefreshResult.Success(0)
    override suspend fun saveCustomObject(found: FoundObject, name: String): String {
        savedNames += name
        val id = customObjectId(found.designation)
        flow.value += DeepSkyObject(id, name, found.rightAscensionHours, found.declinationDegrees, found.type, found.subType, found.constellation.orEmpty(), isCustom = true)
        return id
    }
    override suspend fun removeCustomObject(objectId: String) = Unit
}
