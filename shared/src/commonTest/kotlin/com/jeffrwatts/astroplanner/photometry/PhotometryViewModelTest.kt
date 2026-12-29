package com.jeffrwatts.astroplanner.photometry

import com.jeffrwatts.astroplanner.astro.Ephemeris
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.campaigns.data.FakeCampaignRepository
import com.jeffrwatts.astroplanner.campaigns.model.Campaign
import com.jeffrwatts.astroplanner.campaigns.model.CampaignTarget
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
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertFalse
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
    private val campaigns = FakeCampaignRepository()
    private val ticks = MutableSharedFlow<Unit>()
    // 20:00 HST on 2027-01-10: ATO J103 is up in the east, MP UMa not yet risen.
    private val now = Instant.parse("2027-01-11T06:00:00Z")
    private val clock = object : Clock { override fun now() = now }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newViewModel() = PhotometryViewModel(
        photometry, campaigns, sites, planning, ComputeSkyTonightUseCase(), clock = clock, ticks = ticks,
        computeDispatcher = UnconfinedTestDispatcher(testScheduler),
    ).also { vm -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} } }

    private suspend fun selectMaunaKea() =
        sites.selectSavedSite(sites.addSite(NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")))

    @Test
    fun theTabListsWhatWasAddedVariablesAndFieldsAlike() = runTest {
        selectMaunaKea()
        val vm = newViewModel()

        assertEquals(setOf("atoj1030204082002", "mpuma", "sa98"), vm.uiState.value.rows!!.map { it.id }.toSet())
        assertFalse(vm.uiState.value.isEmpty)
    }

    @Test
    fun aStarACampaignAsksForIsTagged() = runTest {
        campaigns.campaigns.value = listOf(
            Campaign(938, "Phase-step δ Scuti", "", LocalDate(2026, 7, 14), null, "Photometry", null, listOf(CampaignTarget("MP UMa", mp))),
        )
        val vm = newViewModel()

        val tagged = vm.uiState.value.rows!!.filter { it.inCampaign }.map { it.id }
        assertEquals(listOf("mpuma"), tagged)
    }

    @Test
    fun campaignsAreTheThirdWayToFindAStar() = runTest {
        val vm = newViewModel()
        assertFalse(vm.uiState.value.showsCampaigns)

        vm.showCampaigns()
        assertTrue(vm.uiState.value.showsCampaigns)

        vm.searchKind(PhotometryKind.STANDARD_FIELD)
        assertFalse(vm.uiState.value.showsCampaigns, "choosing fields leaves the campaigns")
        assertEquals(PhotometryKind.STANDARD_FIELD, vm.uiState.value.searchKind)
    }

    @Test
    fun nothingAddedIsAnEmptyTab() = runTest {
        photometry.targets.value = emptyList()
        val vm = newViewModel()

        assertTrue(vm.uiState.value.isEmpty)
    }

    @Test
    fun browsingFieldsListsEveryFieldUpFirstWithBlankSearch() = runTest {
        selectMaunaKea()
        val sa110 = PhotometryTarget("sa110", "SA 110", PhotometryKind.STANDARD_FIELD, 18.711, 0.18, 90, chartId = "")
        photometry.index.value = listOf(sa110)
        val vm = newViewModel()

        vm.searchKind(PhotometryKind.STANDARD_FIELD)

        val matches = vm.uiState.value.matches
        assertEquals(listOf("sa98", "sa110"), matches.map { it.id }, "SA 98 is up at 20:00 HST, SA 110 has set")
        assertTrue(matches[0].inPhotometry)
        assertTrue(matches[0].summary.startsWith("30′ field · up "))
        assertEquals("90′ field · below the horizon", matches[1].summary)
        vm.search("110")
        assertEquals(listOf("sa110"), vm.uiState.value.matches.map { it.id })
    }

    @Test
    fun rowsAreUpFirstThenByRiseWithTheSameDataAsMyList() = runTest {
        selectMaunaKea()
        val vm = newViewModel()

        val rows = vm.uiState.value.rows!!
        assertEquals(listOf("sa98", "atoj1030204082002", "mpuma"), rows.map { it.id }, "SA 98 is highest at 20:00 HST")
        val (first, second) = rows.drop(1)
        assertEquals("atoj1030204082002", first.id)
        assertTrue(first.isUp)
        assertNull(first.rises)
        assertNotNull(first.transit)
        assertEquals("δ Scuti variable", first.description)
        assertEquals(PhotometryKind.VARIABLE, first.kind)
        assertEquals("mpuma", second.id)
        assertTrue(!second.isUp && second.rises != null)
        assertNotNull(vm.uiState.value.nightView)
        assertEquals("Pacific/Honolulu", vm.uiState.value.timeZoneId)
    }

    @Test
    fun withoutALocationTheListKeepsTheOrderAdded() = runTest {
        val vm = newViewModel()

        assertEquals(listOf("atoj1030204082002", "mpuma", "sa98"), vm.uiState.value.rows!!.map { it.id })
        assertNull(vm.uiState.value.nightView)
    }

    @Test
    fun openingTheTabRefreshesTheIndexAndFiles() = runTest {
        newViewModel()
        assertEquals(1, photometry.refreshCount)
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
        "vsx7", "DY Peg", PhotometryKind.VARIABLE, 23.1421, 17.2122, 30,
        variableType = "SXPHE", magnitudeBright = 9.95, magnitudeFaint = 10.62, magnitudeBand = "V",
        ephemeris = Ephemeris(2447681.7623, 0.072926, 5e-7), eventKind = EventKind.MAXIMUM, chartId = "",
    )

    @Test
    fun searchingFindsVariablesAndAddingOnePutsItWithTheTargets() = runTest {
        photometry.index.value = listOf(dyPeg)
        val vm = newViewModel()
        assertEquals(VariableListStatus.READY, vm.uiState.value.listStatus)

        vm.search("dy peg")
        val match = vm.uiState.value.matches.single()
        assertEquals("DY Peg", match.name)
        assertEquals(false, match.inPhotometry)

        photometry.add("vsx7")
        assertTrue(vm.uiState.value.matches.single().inPhotometry, "the result shows it was added")
        vm.search("")
        assertTrue(vm.uiState.value.matches.isEmpty())
        assertTrue(vm.uiState.value.rows!!.any { it.name == "DY Peg" }, "an added star is a row like the others")
    }

    @Test
    fun withoutAConnectionOrACachedListSearchIsUnavailable() = runTest {
        photometry.targets.value = emptyList()
        photometry.refreshResult = RefreshResult.Failure(RefreshError.NETWORK)
        val vm = newViewModel()

        assertEquals(VariableListStatus.UNAVAILABLE, vm.uiState.value.listStatus)
    }

    @Test
    fun aListCachedEarlierStillSearchesOffline() = runTest {
        photometry.index.value = listOf(dyPeg)
        photometry.refreshResult = RefreshResult.Failure(RefreshError.NETWORK)
        val vm = newViewModel()

        assertEquals(VariableListStatus.READY, vm.uiState.value.listStatus)
    }
}
