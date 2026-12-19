package com.jeffrwatts.astroplanner.alignment

import com.jeffrwatts.astroplanner.alignment.data.PointingRepository
import com.jeffrwatts.astroplanner.alignment.model.Pointing
import com.jeffrwatts.astroplanner.alignment.model.PointingAxis
import com.jeffrwatts.astroplanner.alignment.model.SensorReliability
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.NewSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PolarAlignmentViewModelTest {

    private val sites = FakeSiteRepository()
    private val pointing = FakePointingRepository()
    private val now = Instant.parse("2026-12-20T08:00:00Z")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun selectSite(latitude: Double) {
        sites.selectSavedSite(sites.addSite(NewSite("Site", GeoLocation(latitude, -155.46, 2800.0), "Pacific/Honolulu")))
    }

    private fun kotlinx.coroutines.test.TestScope.collect(vm: PolarAlignmentViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
    }

    private fun reading(altitude: Double, azimuth: Double) = Pointing(altitude, azimuth, 9.5, 5.0, SensorReliability.HIGH)

    @Test
    fun guidesTowardTheNorthCelestialPole() = runTest {
        selectSite(19.76)
        val vm = PolarAlignmentViewModel(sites, pointing) { now }
        collect(vm)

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
    fun withinADegreeIsOnTarget() = runTest {
        selectSite(19.76)
        val vm = PolarAlignmentViewModel(sites, pointing) { now }
        collect(vm)

        pointing.emit(reading(altitude = 20.3, azimuth = 359.4))

        assertTrue(vm.uiState.value.onTarget)
    }

    @Test
    fun polarisIsNearThePoleInTheNorth() = runTest {
        selectSite(19.76)
        val vm = PolarAlignmentViewModel(sites, pointing) { now }
        collect(vm)

        val polaris = assertNotNull(vm.uiState.value.polaris)
        // Within Polaris's 0.65° from the pole, plus refraction (about 0.05° at 20°).
        assertEquals(19.76, polaris.altitudeDegrees, 0.75)
        val azimuthFromNorth = if (polaris.azimuthDegrees > 180) polaris.azimuthDegrees - 360 else polaris.azimuthDegrees
        assertEquals(0.0, azimuthFromNorth, 0.75)
    }

    @Test
    fun southernSitesUseTheSouthPoleAndNoPolaris() = runTest {
        selectSite(-33.9)
        val vm = PolarAlignmentViewModel(sites, pointing) { now }
        collect(vm)

        assertEquals(HorizontalDirection(33.9, 180.0), vm.uiState.value.pole)
        assertNull(vm.uiState.value.polaris)
    }

    @Test
    fun theChosenAxisAndLocationReachTheRepository() = runTest {
        selectSite(19.76)
        val vm = PolarAlignmentViewModel(sites, pointing) { now }
        collect(vm)

        vm.selectAxis(PointingAxis.TOP_EDGE)

        assertEquals(PointingAxis.TOP_EDGE, vm.uiState.value.axis)
        assertEquals(PointingAxis.TOP_EDGE, pointing.lastAxis)
        assertEquals(19.76, pointing.lastLocation?.latitudeDegrees)
    }

    @Test
    fun withoutALocationItAsksForOne() = runTest {
        val vm = PolarAlignmentViewModel(sites, pointing) { now }
        collect(vm)

        pointing.emit(reading(altitude = 15.0, azimuth = 350.0))

        val state = vm.uiState.value
        assertTrue(state.needsLocation)
        assertNull(state.pole)
        assertNull(state.correction)
        assertNotNull(state.pointing, "the readings still show")
    }

    @Test
    fun aPhoneWithoutTheSensorSaysSo() = runTest {
        selectSite(19.76)
        pointing.available = false
        val vm = PolarAlignmentViewModel(sites, pointing) { now }
        collect(vm)

        assertTrue(vm.uiState.value.sensorUnavailable)
        assertNull(vm.uiState.value.pointing)
    }
}

private class FakePointingRepository : PointingRepository {
    var available = true
    var lastAxis: PointingAxis? = null
    var lastLocation: GeoLocation? = null
    private val readings = MutableStateFlow<Pointing?>(null)

    fun emit(pointing: Pointing) { readings.value = pointing }

    override val isSensorAvailable: Boolean get() = available

    override fun observePointing(axis: PointingAxis, location: GeoLocation?): Flow<Pointing> {
        lastAxis = axis
        lastLocation = location
        return readings.filterNotNull()
    }
}
