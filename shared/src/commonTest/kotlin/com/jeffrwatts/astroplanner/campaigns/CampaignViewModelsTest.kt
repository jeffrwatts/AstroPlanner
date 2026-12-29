package com.jeffrwatts.astroplanner.campaigns

import com.jeffrwatts.astroplanner.astro.Ephemeris
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.campaigns.data.CampaignRepository
import com.jeffrwatts.astroplanner.campaigns.model.Campaign
import com.jeffrwatts.astroplanner.campaigns.model.CampaignSummary
import com.jeffrwatts.astroplanner.campaigns.model.CampaignTarget
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.FakePhotometryRepository
import com.jeffrwatts.astroplanner.planning.data.InMemoryPlanningTimeRepository
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.NewSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class CampaignViewModelsTest {
    private val mp = PhotometryTarget(
        "vsx136545", "MP UMa", PhotometryKind.VARIABLE, 11.3437978, 39.35017, 30, variableType = "HADS",
        magnitudeBright = 11.74, magnitudeFaint = 11.85, magnitudeBand = "V",
        ephemeris = Ephemeris(2456824.769, 0.0712805, 5e-8), eventKind = EventKind.MAXIMUM, chartId = "X1",
    )
    private val v380 = PhotometryTarget(
        "vsx20866", "V0380 Oph", PhotometryKind.VARIABLE, 17.8371173, 6.09147, 30, variableType = "NL/VY",
        magnitudeBright = 14.3, magnitudeFaint = 19.0, magnitudeBand = "V", chartId = "",
    )
    private val c926 = Campaign(
        926, "Monitoring Cataclysmic Variables", "  Time series wanted.\n", LocalDate(2026, 5, 13), null, "Photometry",
        "https://forums.aavso.org/t/926", listOf(CampaignTarget("V380 Oph", v380), CampaignTarget("Unknown 1", null)),
    )
    private val c938 = Campaign(
        938, "Phase-step δ Scuti", "", LocalDate(2026, 7, 14), LocalDate(2027, 4, 30), "Photometry, Spectroscopy", null,
        listOf(CampaignTarget("MP UMa", mp)),
    )

    private class FakeCampaigns(var result: RefreshResult = RefreshResult.Success(2)) : CampaignRepository {
        val campaigns = MutableStateFlow<List<Campaign>>(emptyList())
        var stored: List<Campaign> = emptyList()
        override fun observeCampaigns(): Flow<List<CampaignSummary>> = campaigns.map { list ->
            list.map { CampaignSummary(it.id, it.title, it.startDate, it.endDate, it.requestedDataTypes, it.targets.size) }
        }
        override fun observeCampaign(id: Int): Flow<Campaign?> = campaigns.map { list -> list.firstOrNull { it.id == id } }
        override fun observeCampaignsByTarget(): Flow<Map<String, List<Int>>> = MutableStateFlow(emptyMap())
        override fun observeCampaignTargets(): Flow<Map<Int, List<CampaignTarget>>> =
            campaigns.map { list -> list.associate { it.id to it.targets } }
        override suspend fun refresh(maxAge: Duration): RefreshResult {
            if (result is RefreshResult.Success) campaigns.value = stored
            return result
        }
    }

    private val repository = FakeCampaigns().apply { stored = listOf(c938, c926) }
    private val photometry = FakePhotometryRepository(listOf(mp))
    private val sites = FakeSiteRepository()
    private val planning = InMemoryPlanningTimeRepository()
    // 20:00 HST on 2027-01-10.
    private val clock = object : Clock { override fun now() = Instant.parse("2027-01-11T06:00:00Z") }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.listViewModel() = CampaignsViewModel(
        repository, sites, planning, clock = clock, ticks = MutableSharedFlow(), computeDispatcher = UnconfinedTestDispatcher(testScheduler),
    )
        .also { vm -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} } }

    private fun TestScope.pageViewModel(id: Int) = CampaignViewModel(
        id, repository, photometry, sites, planning, clock = clock, ticks = MutableSharedFlow(), computeDispatcher = UnconfinedTestDispatcher(testScheduler),
    ).also { vm -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} } }

    @Test
    fun theListShowsEachCampaignsDatesAndTargets() = runTest {
        val state = listViewModel().uiState.value

        assertEquals(CampaignsStatus.READY, state.status)
        val (first, second) = state.campaigns!!
        assertEquals(938, first.id)
        assertEquals("14 Jul 2026 – 30 Apr 2027", first.dates)
        assertEquals("1 target · Photometry, Spectroscopy", first.summary)
        assertEquals("Since 13 May 2026", second.dates)
        assertEquals("2 targets · Photometry", second.summary)
    }

    @Test
    fun campaignsWithAStarUpComeFirstThenThoseWithOneRisingTonight() = runTest {
        sites.selectSavedSite(sites.addSite(NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")))
        val vm = listViewModel()

        // 20:00 HST: MP UMa (RA 11h) is still below the horizon and rises before dawn.
        val evening = vm.uiState.value.campaigns!!.first { it.id == 938 }
        assertEquals(0, evening.upCount)
        assertNotNull(evening.nextRise)
        assertEquals("Pacific/Honolulu", vm.uiState.value.timeZoneId)

        // 03:00 HST, planned from the date header: MP UMa is up, so its campaign comes first.
        planning.plan(Instant.parse("2027-01-11T13:00:00Z"))
        val late = vm.uiState.value.campaigns!!
        assertEquals(938, late.first().id)
        assertEquals(1, late.first().upCount)
        assertNull(late.first().nextRise)
    }

    @Test
    fun theListFiltersByCampaignTitleOrStarName() = runTest {
        val vm = listViewModel()

        vm.filter("mp uma")
        assertEquals(listOf(938), vm.uiState.value.campaigns!!.map { it.id })
        vm.filter("V380")
        assertEquals(listOf(926), vm.uiState.value.campaigns!!.map { it.id }, "by the name the campaign writes")
        vm.filter("cataclysmic")
        assertEquals(listOf(926), vm.uiState.value.campaigns!!.map { it.id })
        vm.filter(" ")
        assertEquals(2, vm.uiState.value.campaigns!!.size)
    }

    @Test
    fun aFailedFirstDownloadIsUnavailableButACachedListStillShows() = runTest {
        repository.result = RefreshResult.Failure(RefreshError.NETWORK)
        val vm = listViewModel()
        assertEquals(CampaignsStatus.UNAVAILABLE, vm.uiState.value.status)
        assertEquals(emptyList(), vm.uiState.value.campaigns)

        repository.campaigns.value = listOf(c926)
        assertEquals(CampaignsStatus.READY, vm.uiState.value.status)
    }

    @Test
    fun aCampaignsPageListsEveryTargetWithWhereTheStarIs() = runTest {
        sites.selectSavedSite(sites.addSite(NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")))
        repository.campaigns.value = repository.stored

        val campaign = assertNotNull(pageViewModel(926).uiState.value.campaign)
        assertEquals("Time series wanted.", campaign.abstract)
        assertEquals("https://forums.aavso.org/t/926", campaign.forumUrl)
        val (star, unknown) = campaign.targets
        assertEquals("V380 Oph", star.name)
        assertEquals("vsx20866", star.row?.id)
        assertNotNull(star.row?.position)
        assertEquals("14.30–19.00 V", star.range)
        assertFalse(star.inPhotometry)
        assertNull(unknown.row, "an unmatched name has nothing to open")
    }

    @Test
    fun aStarAlreadyAddedIsMarked() = runTest {
        repository.campaigns.value = repository.stored

        assertTrue(pageViewModel(938).uiState.value.campaign!!.targets.single().inPhotometry)
    }

    @Test
    fun aCampaignNoLongerListedIsMissing() = runTest {
        repository.campaigns.value = repository.stored

        assertTrue(pageViewModel(1).uiState.value.isMissing)
    }
}
