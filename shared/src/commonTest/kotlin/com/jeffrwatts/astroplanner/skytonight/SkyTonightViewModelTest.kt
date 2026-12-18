package com.jeffrwatts.astroplanner.skytonight

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.NewSite
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SkyTonightViewModelTest {

    private val catalog = FakeDeepSkyObjectRepository()
    private val sites = FakeSiteRepository()
    private val ticks = MutableSharedFlow<Unit>()
    // 22:00 HST on Jan 1, during the Mauna Kea night.
    private var now = Instant.parse("2025-01-02T08:00:00Z")
    private val clock = object : Clock { override fun now() = now }
    private val maunaKea = NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")
    private val orion = DeepSkyObject("m42", "Orion Nebula", 5.5881, -5.3911, ObjectType.NEBULA, "Emission Nebula", "Orion", "Ori")
    private val farSouth = DeepSkyObject("south", "Far south", 6.0, -80.0, ObjectType.OTHER, "", null)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newViewModel() = SkyTonightViewModel(
        deepSkyObjects = catalog,
        sites = sites,
        computeSkyTonight = ComputeSkyTonightUseCase(),
        clock = clock,
        ticks = ticks,
        computeDispatcher = UnconfinedTestDispatcher(testScheduler),
    ).also { vm -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} } }

    private suspend fun selectMaunaKea() = sites.selectSavedSite(sites.addSite(maunaKea))

    @Test
    fun deviceLocationWithoutFixNeedsLocationAndAsksForOne() = runTest {
        val vm = newViewModel()

        assertTrue(vm.uiState.value.needsLocation)
        assertEquals(1, sites.refreshCount)
    }

    @Test
    fun savedSiteShowsItsZoneAndOnlyObjectsAboveHorizon() = runTest {
        selectMaunaKea()
        catalog.objects.value = listOf(orion, farSouth)

        val vm = newViewModel()

        val state = vm.uiState.value
        assertEquals(0, sites.refreshCount, "no device fix needed for a saved site")
        assertEquals("Mauna Kea", state.siteName)
        assertEquals("Pacific/Honolulu", state.timeZoneId)
        assertEquals(now, state.time)
        assertTrue(state.isLive)
        assertTrue(state.objects!!.all { it.position.altitudeDegrees > 0 })
        assertTrue(state.objects.any { it.id == "m42" })
        assertFalse(state.objects.any { it.id == "south" })

        vm.setShowBelowHorizon(true)
        assertTrue(vm.uiState.value.objects!!.any { it.id == "south" })
    }

    @Test
    fun liveTimeFollowsTheClockEachMinute() = runTest {
        selectMaunaKea()
        val vm = newViewModel()

        now += 1.minutes
        ticks.emit(Unit)

        assertEquals(now, vm.uiState.value.time)
    }

    @Test
    fun shiftingNightsPlansAheadAndNowReturns() = runTest {
        selectMaunaKea()
        val vm = newViewModel()
        val start = now

        vm.shiftNights(1)
        assertEquals(start + 1.days, vm.uiState.value.time)
        assertFalse(vm.uiState.value.isLive)

        now += 1.minutes
        ticks.emit(Unit)
        assertEquals(start + 1.days, vm.uiState.value.time, "planning time does not move with the clock")

        vm.returnToNow()
        assertEquals(now, vm.uiState.value.time)
        assertTrue(vm.uiState.value.isLive)
    }

    @Test
    fun timeOfNightUsesTheSiteZoneAndMorningMeansAfterMidnight() = runTest {
        selectMaunaKea()
        val vm = newViewModel()

        // Shown: Jan 1, 22:00 HST. 02:30 is the morning of Jan 2; 20:00 is the evening of Jan 1.
        vm.setTimeOfNight(2, 30)
        assertEquals(Instant.parse("2025-01-02T12:30:00Z"), vm.uiState.value.time)
        vm.setTimeOfNight(20, 0)
        assertEquals(Instant.parse("2025-01-02T06:00:00Z"), vm.uiState.value.time)
    }

    @Test
    fun timeOfNightFromMorningStaysInThatNight() = runTest {
        selectMaunaKea()
        now = Instant.parse("2025-01-02T13:00:00Z") // 03:00 HST Jan 2, still the night of Jan 1
        val vm = newViewModel()

        vm.setTimeOfNight(21, 0)

        assertEquals(Instant.parse("2025-01-02T07:00:00Z"), vm.uiState.value.time)
    }

    @Test
    fun refreshFailureIsReportedUntilShown() = runTest {
        selectMaunaKea()
        val vm = newViewModel()
        assertTrue(vm.uiState.value.isRefreshing)

        catalog.completeRefresh(RefreshResult.Failure(RefreshError.NETWORK))
        assertEquals(RefreshError.NETWORK, vm.uiState.value.refreshError)
        assertFalse(vm.uiState.value.isRefreshing)

        vm.refreshErrorShown()
        assertNull(vm.uiState.value.refreshError)
    }
}

private class FakeDeepSkyObjectRepository : DeepSkyObjectRepository {
    val objects = MutableStateFlow<List<DeepSkyObject>>(emptyList())
    private var pending = CompletableDeferred<RefreshResult>()

    fun completeRefresh(result: RefreshResult) {
        pending.complete(result)
    }

    override fun observeDeepSkyObjects(): Flow<List<DeepSkyObject>> = objects

    override suspend fun refresh(): RefreshResult {
        pending = CompletableDeferred()
        return pending.await()
    }
}
