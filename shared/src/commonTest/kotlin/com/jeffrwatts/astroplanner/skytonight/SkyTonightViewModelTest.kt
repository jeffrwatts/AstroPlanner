package com.jeffrwatts.astroplanner.skytonight

import com.jeffrwatts.astroplanner.core.coroutines.testDispatchers
import com.jeffrwatts.astroplanner.photometry.data.FakePhotometryRepository
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.image.data.FakeObjectImageRepository
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.LocationFix
import com.jeffrwatts.astroplanner.site.model.LocationRefreshResult
import com.jeffrwatts.astroplanner.site.model.NewSite
import com.jeffrwatts.astroplanner.tools.LocationStatus
import com.jeffrwatts.astroplanner.planning.data.InMemoryPlanningTimeRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SkyTonightViewModelTest {

    private val catalog = FakeDeepSkyObjectRepository()
    private val sites = FakeSiteRepository()
    private val images = FakeObjectImageRepository()
    private val ticks = MutableSharedFlow<Unit>()
    // 22:00 HST on Jan 1, during the Mauna Kea night.
    private var now = Instant.parse("2025-01-02T08:00:00Z")
    private val clock = object : Clock { override fun now() = now }
    private val maunaKea = NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")
    private val orion = DeepSkyObject("m42", "Orion Nebula", 5.5881, -5.3911, ObjectType.NEBULA, "Emission Nebula", "Orion", "Ori")
    private val farSouth = DeepSkyObject("south", "Far south", 6.0, -80.0, ObjectType.OTHER, "", null)

    private val planning = InMemoryPlanningTimeRepository()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val photometry = FakePhotometryRepository()

    private fun TestScope.newViewModel() = SkyTonightViewModel(
        deepSkyObjects = catalog,
        images = images,
        photometry = photometry,
        sites = sites,
        planning = planning,
        computeSkyTonight = ComputeSkyTonightUseCase(),
        clock = clock,
        ticks = ticks,
        dispatchers = testDispatchers(UnconfinedTestDispatcher(testScheduler)),
    ).also { vm -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} } }

    private suspend fun selectMaunaKea() = sites.selectSavedSite(sites.addSite(maunaKea))

    /** ADR 0041: the sky and the thumbnails share one collection of the catalog. */
    @Test
    fun theCatalogIsCollectedOnce() = runTest {
        selectMaunaKea()
        catalog.objects.value = listOf(orion, farSouth)
        newViewModel()

        assertEquals(1, catalog.collectors)
    }

    @Test
    fun deviceLocationWithoutFixNeedsLocationAndAsksForOne() = runTest {
        val vm = newViewModel()

        assertTrue(vm.uiState.value.needsLocation)
        assertEquals(1, sites.refreshCount)
    }

    @Test
    fun aDeniedPermissionIsReportedAndUseMyLocationTriesAgain() = runTest {
        sites.refreshResult = LocationRefreshResult.PermissionDenied
        val vm = newViewModel()
        assertEquals(LocationStatus.PermissionNeeded, vm.uiState.value.locationStatus)

        // Granted from the screen's button: the position arrives and the objects can show.
        sites.refreshResult = LocationRefreshResult.Updated(
            LocationFix(GeoLocation(47.6, -122.3, 50.0), accuracyMeters = 20.0, recordedAt = Instant.parse("2026-12-30T05:00:00Z"), timeZoneId = "America/Los_Angeles"),
        )
        vm.useDeviceLocation()

        assertFalse(vm.uiState.value.needsLocation)
        assertEquals(LocationStatus.Idle, vm.uiState.value.locationStatus)
        assertEquals(2, sites.refreshCount)
    }

    @Test
    fun decliningThePromptAsksForThePermission() = runTest {
        val vm = newViewModel()

        vm.locationPermissionDenied()

        assertEquals(LocationStatus.PermissionNeeded, vm.uiState.value.locationStatus)
    }

    @Test
    fun savedSiteShowsItsZoneAndOnlyObjectsAboveHorizon() = runTest {
        selectMaunaKea()
        catalog.objects.value = listOf(orion, farSouth)

        val vm = newViewModel()

        val state = vm.uiState.value
        assertEquals(0, sites.refreshCount, "no device fix needed for a saved site")
        assertEquals("Pacific/Honolulu", state.timeZoneId)
        assertEquals(now, state.time)
        assertTrue(state.isLive)
        assertTrue(state.objects!!.all { it.position.altitudeDegrees > 0 })
        assertTrue(state.objects.any { it.id == "m42" })
        assertFalse(state.objects.any { it.id == "south" })

    }

    @Test
    fun searchMatchesNameOrIdIgnoringCaseAndIncludesObjectsBelowHorizon() = runTest {
        selectMaunaKea()
        catalog.objects.value = listOf(orion, farSouth)
        val vm = newViewModel()

        vm.setSearchQuery("ORION")
        assertEquals(listOf("m42"), vm.uiState.value.objects!!.map { it.id })
        vm.setSearchQuery("sou")
        assertEquals(listOf("south"), vm.uiState.value.objects!!.map { it.id }, "found though below the horizon")
        vm.setSearchQuery("jup")
        assertEquals(listOf("jupiter"), vm.uiState.value.objects!!.map { it.id })

        vm.setSearchQuery(" ")
        assertFalse(vm.uiState.value.objects!!.any { it.id == "south" })
    }

    @Test
    fun liveTimeFollowsTheClockEachMinute() = runTest {
        selectMaunaKea()
        val vm = newViewModel()

        now += 1.minutes
        ticks.emit(Unit)

        assertEquals(now, vm.uiState.value.time)
    }

    private fun assertNear(expected: Instant, actual: Instant) {
        assertTrue((expected - actual).absoluteValue <= 2.seconds, "expected $expected, got $actual")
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

    // Horizons: the Mauna Kea night of Jan 1-2, 2025 runs 05:13:02 to 15:38:52 UT.
    private val darkStart = Instant.parse("2025-01-02T05:13:02Z")
    private val darkEnd = Instant.parse("2025-01-02T15:38:52Z")

    @Test
    fun liveAtNightShowsWhereNowFallsInTheNight() = runTest {
        selectMaunaKea()
        val vm = newViewModel()

        val expected = ((now - darkStart) / (darkEnd - darkStart)).toFloat()
        assertEquals(expected, vm.uiState.value.nightProgress!!, 0.001f)
    }

    @Test
    fun scrubbingMovesWithinTheNightAndUpdatesTheList() = runTest {
        selectMaunaKea()
        catalog.objects.value = listOf(orion)
        val vm = newViewModel()
        val m42Before = vm.uiState.value.sky!!.objects.single { it.id == "m42" }.position

        vm.scrubNight(0.9f)

        val state = vm.uiState.value
        assertFalse(state.isLive)
        assertEquals(0.9f, state.nightProgress!!, 0.001f)
        assertNear(darkStart + (darkEnd - darkStart) * 0.9, state.time!!)
        assertTrue(state.sky!!.objects.single { it.id == "m42" }.position != m42Before)

        vm.scrubNight(1f)
        assertEquals(1f, vm.uiState.value.nightProgress!!, 0.001f, "dawn stays in the same night")
    }

    @Test
    fun duringTheDayTonightJumpsToDusk() = runTest {
        selectMaunaKea()
        now = Instant.parse("2025-01-01T22:00:00Z") // noon HST
        val vm = newViewModel()
        assertNull(vm.uiState.value.nightProgress)

        vm.showTonight()

        assertNear(darkStart, vm.uiState.value.time!!)
        assertEquals(0f, vm.uiState.value.nightProgress!!, 0.001f)
    }

    @Test
    fun steppingADayKeepsTheTimeAtNightAndSnapsFromDaylight() = runTest {
        selectMaunaKea()
        val vm = newViewModel()

        vm.shiftNights(1)
        assertEquals(now + 1.days, vm.uiState.value.time, "22:00 HST is still night a day later")

        now = Instant.parse("2025-01-01T22:00:00Z") // noon HST
        vm.returnToNow()
        vm.shiftNights(1)
        val time = vm.uiState.value.time!!
        assertTrue(time > now + 1.days, "noon the next day snaps forward to that evening's dusk")
        assertEquals(0f, vm.uiState.value.nightProgress!!, 0.001f)
    }

    @Test
    fun pickingADateShowsThatEveningsDuskInTheSiteZone() = runTest {
        selectMaunaKea()
        now = Instant.parse("2025-03-10T08:00:00Z")
        val vm = newViewModel()

        vm.selectNight(LocalDate(2025, 1, 1))

        assertNear(darkStart, vm.uiState.value.time!!)
    }

    @Test
    fun objectsWithoutAPhotoGetTheirSurveyThumbnail() = runTest {
        selectMaunaKea()
        catalog.objects.value = listOf(orion.copy(frameArcmin = 123), farSouth)
        val vm = newViewModel()

        val m42 = vm.uiState.value.thumbnails.getValue("m42")
        assertTrue(m42.endsWith("/dss2color/thumb/123arcmin/83.8215_-5.3911.jpg"), m42)
        assertFalse("south" in vm.uiState.value.thumbnails, "no frame, no survey thumbnail")

        images.urls.value = mapOf("m42" to "https://example.test/m42.jpg")
        assertEquals("https://example.test/m42.jpg?thumb", vm.uiState.value.thumbnails["m42"], "the photo wins")
    }

    @Test
    fun thumbnailsComeFromThePhotoListAndUpdate() = runTest {
        selectMaunaKea()
        val vm = newViewModel()
        assertEquals(emptyMap(), vm.uiState.value.thumbnails)

        images.urls.value = mapOf("m42" to "https://example.test/m42.jpg")

        assertEquals(mapOf("m42" to "https://example.test/m42.jpg?thumb"), vm.uiState.value.thumbnails)
    }

    @Test
    fun refreshAlsoRefreshesThePhotoList() = runTest {
        selectMaunaKea()
        val vm = newViewModel()
        val before = images.refreshCount
        catalog.completeRefresh(RefreshResult.Success(0))

        vm.refresh()

        assertEquals(before + 1, images.refreshCount)
    }

    @Test
    fun refreshAlsoRefreshesThePhotometryTargets() = runTest {
        selectMaunaKea()
        val vm = newViewModel()
        val before = photometry.refreshCount
        catalog.completeRefresh(RefreshResult.Success(0))

        vm.refresh()

        assertEquals(before + 1, photometry.refreshCount)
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

    /** How many collectors the catalog has right now. */
    var collectors = 0
        private set

    override fun observeDeepSkyObjects(): Flow<List<DeepSkyObject>> =
        objects.onStart { collectors++ }.onCompletion { collectors-- }
    override suspend fun saveCustomObject(found: FoundObject, name: String): String = error("not used")
    override suspend fun removeCustomObject(objectId: String) {
        objects.value = objects.value.filterNot { it.id == objectId }
    }

    override suspend fun refresh(): RefreshResult {
        pending = CompletableDeferred()
        return pending.await()
    }
}
