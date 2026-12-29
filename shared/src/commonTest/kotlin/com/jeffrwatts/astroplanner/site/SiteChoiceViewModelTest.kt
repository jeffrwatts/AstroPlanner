package com.jeffrwatts.astroplanner.site

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.NewSite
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
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class SiteChoiceViewModelTest {

    private val sites = FakeSiteRepository()
    private val maunaKea = NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newViewModel() = SiteChoiceViewModel(sites).also { vm ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
    }

    @Test
    fun theSiteCanBeSwitchedFromTheHeader() = runTest {
        val id = sites.addSite(maunaKea)
        val vm = newViewModel()
        assertEquals(listOf("Mauna Kea"), vm.uiState.value.savedSites.map { it.name })
        assertNull(vm.uiState.value.activeSiteId, "the device location is in use")
        assertNull(vm.uiState.value.siteName)

        vm.selectSite(id)
        assertEquals(id, vm.uiState.value.activeSiteId)
        assertEquals("Mauna Kea", vm.uiState.value.siteName)

        val before = sites.refreshCount
        vm.selectDeviceLocation()
        assertNull(vm.uiState.value.activeSiteId)
        assertNull(vm.uiState.value.siteName)
        assertEquals(before + 1, sites.refreshCount, "the device location asks for a fresh position")
    }
}
