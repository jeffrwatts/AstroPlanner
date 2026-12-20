package com.jeffrwatts.astroplanner.alignment

import com.jeffrwatts.astroplanner.alignment.data.PointingRepository
import com.jeffrwatts.astroplanner.alignment.model.Pointing
import com.jeffrwatts.astroplanner.alignment.model.SensorReliability
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.NewSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PolarAlignmentViewModelTest {

    private val sites = FakeSiteRepository()
    private val pointing = FakePointingRepository()
    private val now = Instant.parse("2026-12-20T08:00:00Z")
    private val ticks = MutableStateFlow(now)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun selectSite(latitude: Double) {
        sites.selectSavedSite(sites.addSite(NewSite("Site", GeoLocation(latitude, -155.46, 2800.0), "Pacific/Honolulu")))
    }

    private fun TestScope.started(): PolarAlignmentViewModel {
        val vm = PolarAlignmentViewModel(sites, pointing, ticks)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private fun reading(altitude: Double, azimuth: Double) = Pointing(altitude, azimuth, 9.5, 5.0, SensorReliability.HIGH)

    @Test
    fun guidesTowardTheNorthCelestialPole() = runTest {
        selectSite(19.76)
        val vm = started()

        pointing.emit(reading(altitude = 15.0, azimuth = 350.0))

        val state = vm.uiState.value
        assertEquals(HorizontalDirection(19.76, 0.0), state.pole)
        val correction = assertNotNull(state.correction)
        assertEquals(10.0, correction.turnDegrees, 1e-9)
        assertEquals(4.76, correction.raiseDegrees, 1e-9)
        assertFalse(state.onTarget)
        assertEquals("Site", state.siteName)
    }

    @Test
    fun aNonFiniteReadingGivesNoCorrectionAndLaterReadingsRecover() = runTest {
        selectSite(19.76)
        val vm = started()

        pointing.emit(reading(altitude = 15.0, azimuth = 350.0))
        pointing.emit(reading(altitude = Double.NaN, azimuth = Double.NaN))

        assertNull(vm.uiState.value.correction)
        assertFalse(vm.uiState.value.onTarget)

        pointing.emit(reading(altitude = 15.0, azimuth = 350.0))

        assertNotNull(vm.uiState.value.correction)
    }

    @Test
    fun withinADegreeIsOnTarget() = runTest {
        selectSite(19.76)
        val vm = started()

        pointing.emit(reading(altitude = 20.3, azimuth = 359.4))

        assertTrue(vm.uiState.value.onTarget)
    }

    @Test
    fun polarisIsNearThePoleInTheNorth() = runTest {
        selectSite(19.76)
        val vm = started()

        val polaris = assertNotNull(vm.uiState.value.polaris)
        // Within Polaris's 0.64° from the pole, plus refraction (about 0.05° at 20°).
        assertEquals(19.76, polaris.altitudeDegrees, 0.75)
        val azimuthFromNorth = if (polaris.azimuthDegrees > 180) polaris.azimuthDegrees - 360 else polaris.azimuthDegrees
        assertEquals(0.0, azimuthFromNorth, 0.75)
    }

    @Test
    fun theClockShowsPolarisFromItsHourAngleOfDate() = runTest {
        selectSite(19.76)
        val vm = started()

        val state = vm.uiState.value
        val position = assertNotNull(state.polarisPosition)
        val expected = Sky.hourAngle(PolarAlignmentViewModel.POLARIS, now, GeoLocation(19.76, -155.46, 2800.0))
        assertEquals(expected, position.hourAngleHours, 1e-9)
        assertEquals(0.63, position.distanceFromPoleDegrees, 0.02)
        assertEquals(PolarisClockMath.clockPosition(expected), state.clock)
    }

    @Test
    fun theClockFollowsTimeAndFlips() = runTest {
        selectSite(19.76)
        val vm = started()
        val before = assertNotNull(vm.uiState.value.clock).hours

        // Two sidereal hours later Polaris has turned one hour counterclockwise.
        ticks.value = Instant.parse("2026-12-20T09:59:40Z")
        val later = assertNotNull(vm.uiState.value.clock).hours
        assertEquals(1.0, (before - later).mod(12.0), 0.01)

        vm.flipHorizontal()
        vm.flipVertical()
        assertTrue(vm.uiState.value.flipHorizontal && vm.uiState.value.flipVertical)
        assertEquals((later + 6.0).mod(12.0), assertNotNull(vm.uiState.value.clock).hours, 1e-9)
    }

    @Test
    fun theSensorRunsOnlyOnThePointTabAndTicksDoNotRestartIt() = runTest {
        selectSite(19.76)
        val vm = started()
        assertEquals(1, pointing.activeCollectors)

        ticks.value = Instant.parse("2026-12-20T08:00:10Z")
        assertEquals(1, pointing.subscriptions, "a tick does not re-subscribe")

        vm.selectTab(AlignmentTab.POLARIS_CLOCK)
        assertEquals(0, pointing.activeCollectors)
        assertNull(vm.uiState.value.pointing)

        vm.selectTab(AlignmentTab.POINT)
        assertEquals(1, pointing.activeCollectors)
    }

    @Test
    fun southernSitesUseTheSouthPoleAndHaveNoPolaris() = runTest {
        selectSite(-33.9)
        val vm = started()

        val state = vm.uiState.value
        assertEquals(HorizontalDirection(33.9, 180.0), state.pole)
        assertTrue(state.isSouthern)
        assertNull(state.polaris)
        assertNull(state.clock)
    }

    @Test
    fun withoutALocationItAsksForOne() = runTest {
        val vm = started()

        pointing.emit(reading(altitude = 15.0, azimuth = 350.0))

        val state = vm.uiState.value
        assertTrue(state.needsLocation)
        assertNull(state.pole)
        assertNull(state.correction)
        assertNull(state.clock)
        assertNotNull(state.pointing, "the readings still show")
    }

    @Test
    fun aPhoneWithoutTheSensorSaysSo() = runTest {
        selectSite(19.76)
        pointing.available = false
        val vm = started()

        assertTrue(vm.uiState.value.sensorUnavailable)
        assertNull(vm.uiState.value.pointing)
        assertNotNull(vm.uiState.value.clock, "the clock needs no sensor")
    }
}

private class FakePointingRepository : PointingRepository {
    var available = true
    var subscriptions = 0
    var activeCollectors = 0
    private val readings = MutableStateFlow<Pointing?>(null)

    fun emit(pointing: Pointing) { readings.value = pointing }

    override val isSensorAvailable: Boolean get() = available

    override fun observePointing(location: GeoLocation?): Flow<Pointing> = readings.filterNotNull()
        .onStart { subscriptions++; activeCollectors++ }
        .onCompletion { activeCollectors-- }
}
