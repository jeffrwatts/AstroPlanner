package com.jeffrwatts.astroplanner.jupiter

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.JupiterEventKind
import com.jeffrwatts.astroplanner.astro.JupiterMoon
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.jupiter.data.RedSpotRepository
import com.jeffrwatts.astroplanner.jupiter.model.RedSpot
import com.jeffrwatts.astroplanner.preferences.data.FakeObservingPreferencesRepository
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.NewSite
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
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The Jupiter screen's state at the times in the owner's screenshots (Mauna Kea, HST = UTC-10). */
@OptIn(ExperimentalCoroutinesApi::class)
class JupiterViewModelTest {

    private val sites = FakeSiteRepository()
    private val redSpot = FakeRedSpotRepository()
    private val preferences = FakeObservingPreferencesRepository()
    private val ticks = MutableSharedFlow<Unit>()
    private var now = Instant.parse("2026-12-22T13:57:40Z")
    private val clock = object : Clock { override fun now() = now }
    private val maunaKea = NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun selectMaunaKea() = sites.selectSavedSite(sites.addSite(maunaKea))

    private fun TestScope.newViewModel(at: String) = JupiterViewModel(
        initialTime = Instant.parse(at),
        sites = sites,
        redSpot = redSpot,
        preferences = preferences,
        computeNight = ComputeJupiterNightUseCase(),
        clock = clock,
        ticks = ticks,
        computeDispatcher = UnconfinedTestDispatcher(testScheduler),
    ).also { vm -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} } }

    @Test
    fun noLocationNeedsALocation() = runTest {
        val vm = newViewModel("2026-12-22T13:57:40Z")

        assertTrue(vm.uiState.value.needsLocation)
        assertNull(vm.uiState.value.view)
    }

    @Test
    fun nightShowsMoonsOnTheDiskAndNoDaylight() = runTest {
        selectMaunaKea()
        val vm = newViewModel("2026-12-22T13:57:40Z") // Tue Dec 22 03:57:40 HST

        val state = vm.uiState.value
        assertEquals("Pacific/Honolulu", state.timeZoneId)
        assertFalse(state.isDaytime)
        assertEquals(0f, state.daylight)
        assertFalse(state.isJupiterBelowHorizon)
        assertTrue(state.jupiterAltitudeDegrees!! > 0)
        val view = assertNotNull(state.view)
        assertTrue(view.moon(JupiterMoon.IO).isTransiting)
        assertTrue(view.moon(JupiterMoon.EUROPA).isTransiting)
        assertNotNull(state.nightProgress)
        assertFalse(state.isLive)
    }

    @Test
    fun redSpotIsNearTheCentralMeridianWithNoMoonOnTheDisk() = runTest {
        selectMaunaKea()
        val vm = newViewModel("2026-12-23T15:33:29Z") // Wed Dec 23 05:33:29 HST

        val state = vm.uiState.value
        assertTrue(abs(state.redSpotFromCentralMeridianDegrees!!) < 10.0, "offset ${state.redSpotFromCentralMeridianDegrees}")
        assertTrue(state.view!!.moons.none { it.isTransiting })
    }

    @Test
    fun daytimeShowsABlueSkyAndNoNightProgress() = runTest {
        selectMaunaKea()
        val vm = newViewModel("2026-12-23T17:51:08Z") // Wed Dec 23 07:51:08 HST

        val state = vm.uiState.value
        assertTrue(state.isDaytime)
        assertEquals(1f, state.daylight)
        assertNull(state.nightProgress)
        assertNotNull(state.night, "the slider shows the coming night")
        assertTrue(state.night!!.darkStart > state.time!!)
    }

    @Test
    fun twilightGivesAPartialDaylight() = runTest {
        selectMaunaKea()
        // About 06:00 HST: the Sun is a few degrees below the horizon, past astronomical dawn.
        val vm = newViewModel("2026-12-23T16:00:00Z")

        assertTrue(vm.uiState.value.daylight in 0.01f..0.99f, "daylight ${vm.uiState.value.daylight}")
    }

    @Test
    fun eventsCoverTheNightInOrder() = runTest {
        selectMaunaKea()
        val vm = newViewModel("2026-12-22T13:57:40Z")

        val state = vm.uiState.value
        val night = state.night!!
        assertTrue(state.events.isNotEmpty())
        assertTrue(state.events.all { it.event.time in night.darkStart..night.darkEnd })
        assertEquals(state.events.sortedBy { it.event.time }, state.events)
        assertTrue(state.events.any { it.event.kind == JupiterEventKind.MOON_TRANSIT_START || it.event.kind == JupiterEventKind.SHADOW_TRANSIT_START })
    }

    @Test
    fun eventsWhenJupiterIsLowAreMarked() = runTest {
        selectMaunaKea()
        val vm = newViewModel("2026-12-22T13:57:40Z")

        preferences.setMinimumAltitude(0.0)
        assertTrue(vm.uiState.value.events.none { it.isBelowMinimumAltitude })

        // Jupiter passes nearly overhead from Mauna Kea, so most of the night it is below 80°.
        preferences.setMinimumAltitude(80.0)
        assertTrue(vm.uiState.value.events.any { it.isBelowMinimumAltitude })
    }

    @Test
    fun scrubbingMovesWithinTheNight() = runTest {
        selectMaunaKea()
        val vm = newViewModel("2026-12-22T13:57:40Z")
        val night = vm.uiState.value.night!!

        vm.scrubNight(0f)
        assertEquals(night.darkStart, vm.uiState.value.time)
        vm.scrubNight(1f)
        assertEquals(night.darkEnd, vm.uiState.value.time)
    }

    @Test
    fun goToMovesToAnEvent() = runTest {
        selectMaunaKea()
        val vm = newViewModel("2026-12-22T13:57:40Z")
        val event = vm.uiState.value.events.first().event

        vm.goTo(event.time)

        assertEquals(event.time, vm.uiState.value.time)
    }

    @Test
    fun nightButtonsMoveToDuskOfTheNeighbouringNights() = runTest {
        selectMaunaKea()
        val vm = newViewModel("2026-12-22T13:57:40Z")
        val tonight = vm.uiState.value.night!!

        vm.shiftNights(1)
        val next = vm.uiState.value
        assertTrue(abs((next.night!!.darkStart - next.time!!).inWholeMilliseconds) < 1000)
        assertTrue(next.night!!.darkStart - tonight.darkStart in 23.hours..25.hours)

        vm.shiftNights(-1)
        vm.shiftNights(-1)
        val previous = vm.uiState.value
        assertTrue(abs((previous.night!!.darkStart - previous.time!!).inWholeMilliseconds) < 1000)
        assertTrue(tonight.darkStart - previous.night!!.darkStart in 23.hours..25.hours)
    }

    @Test
    fun returnToNowFollowsTheClock() = runTest {
        selectMaunaKea()
        val vm = newViewModel("2026-12-23T15:33:29Z")
        now = Instant.parse("2026-12-22T13:57:40Z")

        vm.returnToNow()

        assertTrue(vm.uiState.value.isLive)
        assertEquals(now, vm.uiState.value.time)
    }
}

private class FakeRedSpotRepository : RedSpotRepository {
    private val spot = MutableStateFlow(RedSpot.Default)
    override fun observeRedSpot(): Flow<RedSpot> = spot
    override suspend fun refresh(): RefreshResult = RefreshResult.Success(1)
}
