package com.jeffrwatts.astroplanner.fieldofview

import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.equipment.data.FakeEquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import com.jeffrwatts.astroplanner.skyimage.data.SkyImage
import com.jeffrwatts.astroplanner.skyimage.data.SkyImageSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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

@OptIn(ExperimentalCoroutinesApi::class)
class FieldOfViewViewModelTest {

    private val m51 = DeepSkyObject("m51", "Whirlpool Galaxy", 13.4979, 47.1952, ObjectType.GALAXY, "Spiral Galaxy", "Canes Venatici", "CVn")
    private val catalog = FakeCatalog(listOf(m51))
    private val equipment = FakeEquipmentRepository()
    private val images = CountingImageSource()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun addC8() = equipment.addSetup(NewEquipmentSetup("C8", "Celestron C8", 2032.0, 0.63, "ASI 294MC Pro", 4.63, 4144, 2822))
    private suspend fun addRedCat() = equipment.addSetup(NewEquipmentSetup("RedCat 61", "RedCat 61", 300.0, 1.0, "ASI 2600MC Duo", 3.76, 6248, 4176))

    @Test
    fun opensOnTheObjectZoomedToTheActiveFrame() = runTest {
        addC8()
        val vm = FieldOfViewViewModel("m51", catalog, equipment, images)

        val state = vm.uiState.value
        assertEquals("Whirlpool Galaxy", state.name)
        assertEquals(EquatorialPosition(13.4979, 47.1952), state.image?.center)
        assertEquals(EquatorialPosition(13.4979, 47.1952), state.frameCenter)
        assertEquals(0.859 * 1.4, assertNotNull(state.framing).viewWidthDegrees, 0.01)
    }

    @Test
    fun gesturesMoveTheFrameWithoutFetchingAgain() = runTest {
        addC8()
        val vm = FieldOfViewViewModel("m51", catalog, equipment, images)

        vm.onGesture(panX = 0f, panY = 500f, zoom = 2f, rotationDegrees = 15f, viewWidthPixels = 1000f)

        val state = vm.uiState.value
        val framing = assertNotNull(state.framing)
        assertTrue(assertNotNull(state.frameCenter).declinationDegrees > 47.1952, "dragging the image down moves the frame north")
        assertEquals(0.859 * 1.4 / 2, framing.viewWidthDegrees, 0.01)
        assertEquals(15.0, framing.cameraAngleDegrees, 1e-4)
        assertEquals(1, images.requests, "one image per object")
    }

    @Test
    fun switchingSetupRefitsTheZoomButKeepsThePointing() = runTest {
        addC8()
        val redCat = addRedCat()
        val vm = FieldOfViewViewModel("m51", catalog, equipment, images)
        vm.onGesture(300f, 0f, 1f, 30f, 1000f)
        val pointing = vm.uiState.value.frameCenter

        vm.selectSetup(redCat)

        val state = vm.uiState.value
        assertEquals("RedCat 61", state.activeSetup?.name)
        assertEquals(10.0, assertNotNull(state.image).sizeDegrees, "a 5.4° diagonal cannot turn in 5°")
        assertEquals(4.48 * 1.4, assertNotNull(state.framing).viewWidthDegrees, 0.01, "opens zoomed to the frame")
        assertEquals(10.0, state.framing?.imageSizeDegrees)
        assertEquals(pointing!!.rightAscensionHours, state.frameCenter!!.rightAscensionHours, 1e-9)
        assertEquals(pointing.declinationDegrees, state.frameCenter!!.declinationDegrees, 1e-9)
        assertEquals(30.0, state.framing?.rotationDegrees ?: 0.0, 1e-4)
        assertEquals(2, images.requests, "one image per field size")
    }

    @Test
    fun aLongFocalLengthUsesTheSharperFiveDegreeImage() = runTest {
        addC8()
        val vm = FieldOfViewViewModel("m51", catalog, equipment, images)

        assertEquals(5.0, assertNotNull(vm.uiState.value.image).sizeDegrees)
        assertEquals(1, images.requests)
    }

    @Test
    fun resetPutsTheFrameBackOnTheObjectAndKeepsFlips() = runTest {
        addC8()
        val vm = FieldOfViewViewModel("m51", catalog, equipment, images)
        vm.flipHorizontal()
        vm.onGesture(200f, 100f, 3f, 45f, 1000f)

        vm.resetView()

        val framing = assertNotNull(vm.uiState.value.framing)
        assertEquals(EquatorialPosition(13.4979, 47.1952), vm.uiState.value.frameCenter)
        assertEquals(0.0, framing.rotationDegrees)
        assertTrue(framing.flipHorizontal)
    }

    @Test
    fun contrastIsKeptInRange() = runTest {
        val vm = FieldOfViewViewModel("m51", catalog, equipment, images)

        vm.setContrast(10f)
        assertEquals(FieldOfViewViewModel.MAX_CONTRAST, vm.uiState.value.contrast)
    }

    @Test
    fun objectsOutsideTheCatalogAreNotFound() = runTest {
        val vm = FieldOfViewViewModel("jupiter", catalog, equipment, images)

        assertTrue(vm.uiState.value.notFound)
        assertNull(vm.uiState.value.image)
        assertEquals(0, images.requests)
    }

    @Test
    fun withoutEquipmentTheWholeImageShows() = runTest {
        val vm = FieldOfViewViewModel("m51", catalog, equipment, images)

        assertNull(vm.uiState.value.activeSetup)
        assertEquals(5.0, assertNotNull(vm.uiState.value.framing).viewWidthDegrees)
    }
}

private class FakeCatalog(objects: List<DeepSkyObject>) : DeepSkyObjectRepository {
    private val flow = MutableStateFlow(objects)
    override fun observeDeepSkyObjects(): Flow<List<DeepSkyObject>> = flow
    override suspend fun refresh(): RefreshResult = RefreshResult.Success(flow.value.size)
    override suspend fun saveCustomObject(found: FoundObject, name: String): String = error("not used")
    override suspend fun removeCustomObject(objectId: String) {
        flow.value = flow.value.filterNot { it.id == objectId }
    }
}

private class CountingImageSource : SkyImageSource {
    var requests = 0
    override fun imageAround(center: EquatorialPosition, fieldDegrees: Int): SkyImage {
        requests++
        return SkyImage("https://example.test/$fieldDegrees/${center.rightAscensionHours},${center.declinationDegrees}.jpg", center, fieldDegrees.toDouble(), 3000)
    }
}
