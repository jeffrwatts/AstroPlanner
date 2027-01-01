package com.jeffrwatts.astroplanner.photometry

import com.jeffrwatts.astroplanner.astro.Ephemeris
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.coroutines.testDispatchers
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.FakePhotometryRepository
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.planning.data.InMemoryPlanningTimeRepository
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AddPhotometryTargetsViewModelTest {
    private val sa98 = PhotometryTarget("sa98", "SA 98", PhotometryKind.STANDARD_FIELD, 6.8666667, -0.33, 30, chartId = "X43505SJE")
    private val sa110 = PhotometryTarget("sa110", "SA 110", PhotometryKind.STANDARD_FIELD, 18.711, 0.18, 90, chartId = "")
    private val dyPeg = PhotometryTarget(
        "vsx7", "DY Peg", PhotometryKind.VARIABLE, 23.1421, 17.2122, 30,
        variableType = "SXPHE", magnitudeBright = 9.95, magnitudeFaint = 10.62, magnitudeBand = "V",
        ephemeris = Ephemeris(2447681.7623, 0.072926, 5e-7), eventKind = EventKind.MAXIMUM, chartId = "",
    )

    private val photometry = FakePhotometryRepository(targets = listOf(sa98), index = listOf(sa110, dyPeg))
    private val sites = FakeSiteRepository()
    private val planning = InMemoryPlanningTimeRepository()
    // 20:00 HST on 2027-01-10: SA 98 is up, SA 110 has set.
    private val now = Instant.parse("2027-01-11T06:00:00Z")
    private val clock = object : Clock { override fun now() = now }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newViewModel(kind: PhotometryKind) = AddPhotometryTargetsViewModel(
        kind, photometry, sites, planning, clock = clock, dispatchers = testDispatchers(UnconfinedTestDispatcher(testScheduler)),
    ).also { vm -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} } }

    private suspend fun selectMaunaKea() =
        sites.selectSavedSite(sites.addSite(NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")))

    @Test
    fun fieldsListEveryFieldUpFirstWithoutTyping() = runTest {
        selectMaunaKea()
        val vm = newViewModel(PhotometryKind.STANDARD_FIELD)

        val matches = vm.uiState.value.matches
        assertEquals(listOf("sa98", "sa110"), matches.map { it.id }, "SA 98 is up at 20:00 HST, SA 110 has set")
        assertTrue(matches[0].inPhotometry)
        assertTrue(matches[0].summary.startsWith("30′ field · up "))
        assertEquals("90′ field · below the horizon", matches[1].summary)
    }

    @Test
    fun fieldsAreWhereTheyAreAtTheTimeShown() = runTest {
        selectMaunaKea()
        val vm = newViewModel(PhotometryKind.STANDARD_FIELD)

        // 11:00 HST, planned from the date header: SA 110 is up, SA 98 has set.
        planning.plan(Instant.parse("2027-01-11T21:00:00Z"))

        assertEquals(listOf("sa110", "sa98"), vm.uiState.value.matches.map { it.id })
    }

    @Test
    fun addingAFieldInPlaceTicksIt() = runTest {
        val vm = newViewModel(PhotometryKind.STANDARD_FIELD)

        vm.add("sa110")

        assertTrue(vm.uiState.value.matches.single { it.id == "sa110" }.inPhotometry)
    }

    @Test
    fun variablesAreSearchedByNameAndAddedInPlace() = runTest {
        val vm = newViewModel(PhotometryKind.VARIABLE)
        assertEquals(VariableListStatus.READY, vm.uiState.value.listStatus)
        assertTrue(vm.uiState.value.matches.isEmpty(), "nothing typed, nothing listed")

        vm.search("dy peg")
        val match = vm.uiState.value.matches.single()
        assertEquals("DY Peg", match.name)
        assertFalse(match.inPhotometry)

        vm.add("vsx7")
        assertTrue(vm.uiState.value.matches.single().inPhotometry, "the result shows it was added")
        vm.search("sa")
        assertTrue(vm.uiState.value.matches.isEmpty(), "the variable search finds no fields")
    }

    @Test
    fun aCachedIndexIsReadyWithoutDownloadingAgain() = runTest {
        newViewModel(PhotometryKind.VARIABLE)

        assertEquals(0, photometry.refreshCount, "the tab downloads it; this screen only uses it")
    }

    @Test
    fun withoutAConnectionOrACachedListSearchIsUnavailable() = runTest {
        photometry.targets.value = emptyList()
        photometry.index.value = emptyList()
        photometry.refreshResult = RefreshResult.Failure(RefreshError.NETWORK)
        val vm = newViewModel(PhotometryKind.VARIABLE)

        assertEquals(VariableListStatus.UNAVAILABLE, vm.uiState.value.listStatus)
        assertEquals(1, photometry.refreshCount)
    }
}
