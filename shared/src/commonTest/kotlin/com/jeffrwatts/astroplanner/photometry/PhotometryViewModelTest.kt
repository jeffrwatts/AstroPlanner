package com.jeffrwatts.astroplanner.photometry

import com.jeffrwatts.astroplanner.astro.Ephemeris
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.FakePhotometryRepository
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.planning.data.InMemoryPlanningTimeRepository
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.NewSite
import com.jeffrwatts.astroplanner.skytonight.ComputeSkyTonightUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PhotometryViewModelTest {
    private val ato = PhotometryTarget(
        "atoj1030204082002", "ATO J103.0204-08.2002", PhotometryKind.VARIABLE, 6.8680280, -8.20028, 30,
        variableType = "DSCT", ephemeris = Ephemeris(2458047.734, 0.1413004, 5e-8), eventKind = EventKind.MAXIMUM, chartId = "X43505SJA",
    )
    private val mp = PhotometryTarget(
        "mpuma", "MP UMa", PhotometryKind.VARIABLE, 11.3437978, 39.35017, 30,
        variableType = "DSCT", ephemeris = Ephemeris(2456824.769, 0.0712805, 5e-8), eventKind = EventKind.MAXIMUM, chartId = "X43505SJB",
    )
    private val sa98 = PhotometryTarget("sa98", "SA 98", PhotometryKind.STANDARD_FIELD, 6.8666667, -0.33, 30, chartId = "X43505SJE")

    private val photometry = FakePhotometryRepository(listOf(ato, mp, sa98))
    private val sites = FakeSiteRepository()
    private val planning = InMemoryPlanningTimeRepository()
    private val ticks = MutableSharedFlow<Unit>()
    // 20:00 HST on 2027-01-10: ATO J103 is up in the east, MP UMa not yet risen.
    private val now = Instant.parse("2027-01-11T06:00:00Z")
    private val clock = object : Clock { override fun now() = now }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newViewModel() = PhotometryViewModel(
        photometry, sites, planning, ComputeSkyTonightUseCase(), clock = clock, ticks = ticks,
        computeDispatcher = UnconfinedTestDispatcher(testScheduler),
    ).also { vm -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} } }

    private suspend fun selectMaunaKea() =
        sites.selectSavedSite(sites.addSite(NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")))

    @Test
    fun variablesOnlyUntilFieldsAreAskedFor() = runTest {
        selectMaunaKea()
        val vm = newViewModel()

        assertEquals(setOf("atoj1030204082002", "mpuma"), vm.uiState.value.rows!!.map { it.id }.toSet())

        vm.showFields(true)

        assertTrue(vm.uiState.value.showFields)
        assertEquals(setOf("atoj1030204082002", "mpuma", "sa98"), vm.uiState.value.rows!!.map { it.id }.toSet())
    }

    @Test
    fun rowsAreUpFirstThenByRiseWithTheSameDataAsMyList() = runTest {
        selectMaunaKea()
        val vm = newViewModel()

        val (first, second) = vm.uiState.value.rows!!
        assertEquals("atoj1030204082002", first.id)
        assertTrue(first.isUp)
        assertNull(first.rises)
        assertNotNull(first.transit)
        assertEquals("δ Scuti variable · Monoceros (Mon)", first.description)
        assertEquals(PhotometryKind.VARIABLE, first.kind)
        assertEquals("mpuma", second.id)
        assertTrue(!second.isUp && second.rises != null)
        assertNotNull(vm.uiState.value.nightView)
        assertEquals("Pacific/Honolulu", vm.uiState.value.timeZoneId)
    }

    @Test
    fun withoutALocationTheListKeepsThePublishedOrder() = runTest {
        val vm = newViewModel()

        assertEquals(listOf("atoj1030204082002", "mpuma"), vm.uiState.value.rows!!.map { it.id })
        assertNull(vm.uiState.value.nightView)
    }

    @Test
    fun openingTheTabRefreshesTheTargets() = runTest {
        newViewModel()
        assertEquals(1, photometry.refreshCount)
        assertEquals(1, photometry.prepareCount, "added stars' comparison stars are asked for too")
    }

    @Test
    fun theTimeIsSharedWithTheOtherTabs() = runTest {
        selectMaunaKea()
        val vm = newViewModel()
        val later = Instant.parse("2027-01-11T14:00:00Z")

        planning.plan(later)

        assertEquals(later, vm.uiState.value.nightView?.time)
    }

    private val dyPeg = PhotometryTarget(
        "vsx7", "DY Peg", PhotometryKind.VARIABLE, 23.1421, 17.2122, 0,
        variableType = "SXPHE", magnitudeBright = 9.95, magnitudeFaint = 10.62, magnitudeBand = "V",
        ephemeris = Ephemeris(2447681.7623, 0.072926, 5e-7), eventKind = EventKind.MAXIMUM, chartId = "",
    )

    @Test
    fun searchingFindsListStarsAndAddingOnePutsItWithTheTargets() = runTest {
        photometry.variableList.value = listOf(dyPeg)
        val vm = newViewModel()
        assertEquals(VariableListStatus.READY, vm.uiState.value.listStatus)

        vm.search("dy peg")
        val match = vm.uiState.value.matches.single()
        assertEquals("DY Peg", match.name)
        assertEquals(false, match.inPhotometry)
        assertEquals("9.95–10.62 V · 1 h 45.0 min", match.summary)

        photometry.addVariable("vsx7")
        assertTrue(vm.uiState.value.matches.single().inPhotometry, "the result shows it was added")
        vm.search("")
        assertTrue(vm.uiState.value.matches.isEmpty())
        assertTrue(vm.uiState.value.rows!!.any { it.name == "DY Peg" }, "an added star is a row like the others")
    }

    @Test
    fun withoutAConnectionOrACachedListSearchIsUnavailable() = runTest {
        photometry.variableListResult = RefreshResult.Failure(RefreshError.NETWORK)
        val vm = newViewModel()

        assertEquals(VariableListStatus.UNAVAILABLE, vm.uiState.value.listStatus)
    }

    @Test
    fun aListCachedEarlierStillSearchesOffline() = runTest {
        photometry.variableList.value = listOf(dyPeg)
        photometry.variableListResult = RefreshResult.Failure(RefreshError.NETWORK)
        val vm = newViewModel()

        assertEquals(VariableListStatus.READY, vm.uiState.value.listStatus)
    }
}
