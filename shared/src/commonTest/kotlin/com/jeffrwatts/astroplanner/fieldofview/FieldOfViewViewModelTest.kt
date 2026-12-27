package com.jeffrwatts.astroplanner.fieldofview

import com.jeffrwatts.astroplanner.core.domain.ObserveObjectsUseCase
import com.jeffrwatts.astroplanner.photometry.data.FakePhotometryRepository
import com.jeffrwatts.astroplanner.photometry.model.BandMagnitude
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.equipment.data.FakeEquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import com.jeffrwatts.astroplanner.mylist.data.FakeMyListRepository
import com.jeffrwatts.astroplanner.mylist.data.SavedFraming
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FieldOfViewViewModelTest {

    private val m51 = DeepSkyObject("m51", "Whirlpool Galaxy", 13.4979, 47.1952, ObjectType.GALAXY, "Spiral Galaxy", "Canes Venatici", "CVn")
    private val catalog = FakeCatalog(listOf(m51))
    private val photometry = FakePhotometryRepository()
    private val objects = ObserveObjectsUseCase(catalog, photometry)
    private val equipment = FakeEquipmentRepository()
    private val images = CountingImageSource()
    private val myList = FakeMyListRepository()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun addC8() = equipment.addSetup(NewEquipmentSetup("C8", "Celestron C8", 2032.0, 0.63, "ASI 294MC Pro", 4.63, 4144, 2822))
    private suspend fun addRedCat() = equipment.addSetup(NewEquipmentSetup("RedCat 61", "RedCat 61", 300.0, 1.0, "ASI 2600MC Duo", 3.76, 6248, 4176))

    @Test
    fun aVariableShowsItselfAndItsComparisonStarsLabeledAsOnTheChart() = runTest {
        photometry.targets.value = listOf(
            PhotometryTarget("mpuma", "MP UMa", PhotometryKind.VARIABLE, 11.3437978, 39.35017, 30, chartId = "X43505SJB"),
        )
        photometry.comparisonStars.value = mapOf(
            "mpuma" to listOf(
                ComparisonStar("000-a", 11.3500, 39.40, "112", listOf(BandMagnitude("V", 11.2))),
                ComparisonStar("000-b", 11.3300, 39.30, "98", listOf(BandMagnitude("V", 9.8))),
                // Ten degrees away: off the image, so not drawn.
                ComparisonStar("000-c", 12.0, 49.0, "100", listOf(BandMagnitude("V", 10.0))),
            ),
        )

        val state = FieldOfViewViewModel("mpuma", objects, equipment, images, myList, photometry).uiState.value

        assertEquals(listOf("112", "98", "MP UMa"), state.markers.map { it.label }, "faintest first, the variable on top")
        assertEquals(FieldMarkerKind.TARGET, state.markers.last().kind)
        val target = state.markers.last().offset
        assertTrue(kotlin.math.abs(target.eastDegrees) < 1e-6 && kotlin.math.abs(target.northDegrees) < 1e-6, "the image is centred on the variable")
        assertTrue(state.markers[0].offset.northDegrees > 0, "the 11.2 star is north of the variable")
        assertTrue(state.showMarkers)
    }

    @Test
    fun aStandardFieldMarksOnlyItsStandardsAndTheMarkersCanBeHidden() = runTest {
        photometry.targets.value = listOf(PhotometryTarget("sa98", "SA 98", PhotometryKind.STANDARD_FIELD, 6.8666667, -0.33, 30, chartId = "X43505SJE"))
        photometry.comparisonStars.value = mapOf("sa98" to listOf(ComparisonStar("000-s", 6.87, -0.30, "137", listOf(BandMagnitude("V", 13.7)))))
        val vm = FieldOfViewViewModel("sa98", objects, equipment, images, myList, photometry)

        assertEquals(listOf(FieldMarkerKind.COMPARISON), vm.uiState.value.markers.map { it.kind })
        vm.showMarkers(false)
        assertFalse(vm.uiState.value.showMarkers)
    }

    @Test
    fun aStarOutsideThePhotometryTabGetsItsPictureOnlyOnceAdded() = runTest {
        photometry.index.value = listOf(PhotometryTarget("vsx7", "DY Peg", PhotometryKind.VARIABLE, 23.1421, 17.2122, 30, chartId = ""))
        val vm = FieldOfViewViewModel("vsx7", objects, equipment, images, myList, photometry)
        assertTrue(vm.uiState.value.addToGetPicture, "not made until added: say so, don't retry")

        photometry.add("vsx7")

        assertFalse(vm.uiState.value.addToGetPicture, "added: a missing picture is on its way")
        assertFalse(FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry).uiState.value.addToGetPicture)
    }

    @Test
    fun anObjectSavedWithoutAFrameHasNoPictureComing() = runTest {
        catalog.objects.value = listOf(
            m51,
            DeepSkyObject("custom-ugc1810", "Rose Galaxy", 2.358, 39.38, ObjectType.GALAXY, "Interacting Galaxies", "Andromeda", "And", isCustom = true),
            DeepSkyObject("custom-arp274", "Arp 274", 14.594, 5.45, ObjectType.GALAXY, "Interacting Galaxies", "Virgo", "Vir", isCustom = true, frameArcmin = 30),
        )

        assertTrue(FieldOfViewViewModel("custom-ugc1810", objects, equipment, images, myList, photometry).uiState.value.lookUpAgainForPicture)
        assertFalse(FieldOfViewViewModel("custom-arp274", objects, equipment, images, myList, photometry).uiState.value.lookUpAgainForPicture, "saved with a frame: pictures were asked for")
        assertFalse(FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry).uiState.value.lookUpAgainForPicture)
    }

    @Test
    fun aCatalogObjectHasNoMarkers() = runTest {
        assertEquals(emptyList(), FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry).uiState.value.markers)
    }

    @Test
    fun opensOnTheObjectZoomedToTheActiveFrame() = runTest {
        addC8()
        val vm = FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry)

        val state = vm.uiState.value
        assertEquals("Whirlpool Galaxy", state.name)
        assertEquals(EquatorialPosition(13.4979, 47.1952), state.image?.center)
        assertEquals(EquatorialPosition(13.4979, 47.1952), state.frameCenter)
        assertEquals(0.859 * 1.4, assertNotNull(state.framing).viewWidthDegrees, 0.01)
    }

    @Test
    fun gesturesMoveTheFrameWithoutFetchingAgain() = runTest {
        addC8()
        val vm = FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry)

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
        val vm = FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry)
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
        val vm = FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry)

        assertEquals(5.0, assertNotNull(vm.uiState.value.image).sizeDegrees)
        assertEquals(1, images.requests)
    }

    @Test
    fun resetPutsTheFrameBackOnTheObjectAndKeepsFlips() = runTest {
        addC8()
        val vm = FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry)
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
        val vm = FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry)

        vm.setContrast(10f)
        assertEquals(FieldOfViewViewModel.MAX_CONTRAST, vm.uiState.value.contrast)
    }

    @Test
    fun objectsOutsideTheCatalogAreNotFound() = runTest {
        val vm = FieldOfViewViewModel("jupiter", objects, equipment, images, myList, photometry)

        assertTrue(vm.uiState.value.notFound)
        assertNull(vm.uiState.value.image)
        assertEquals(0, images.requests)
    }

    @Test
    fun aSavedFramingReopensWhereItWasLeftWithItsSetup() = runTest {
        val c8 = addC8()
        val redCat = addRedCat()
        val vm = FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry)
        vm.selectSetup(c8)
        vm.flipHorizontal()
        vm.onGesture(120f, -80f, 1f, 30f, 1000f)
        val before = vm.uiState.value

        vm.save()
        assertTrue(vm.uiState.value.justSaved)
        val item = myList.items.value.single()
        assertEquals("Whirlpool Galaxy", item.name, "an object not yet saved is saved under its name")
        assertEquals(c8, item.equipmentSetupId)
        assertEquals(assertNotNull(before.framing).cameraAngleDegrees, assertNotNull(item.framing).cameraAngleDegrees, 1e-9)

        equipment.selectSetup(redCat)
        val reopened = FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry).uiState.value

        assertEquals(c8, reopened.activeSetup?.id)
        val framing = assertNotNull(reopened.framing)
        assertEquals(assertNotNull(before.framing).rotationDegrees, framing.rotationDegrees, 1e-6)
        assertTrue(framing.flipHorizontal)
        assertEquals(before.frameCenter!!.rightAscensionHours, reopened.frameCenter!!.rightAscensionHours, 1e-7)
        assertEquals(before.frameCenter!!.declinationDegrees, reopened.frameCenter!!.declinationDegrees, 1e-6)
    }

    @Test
    fun restoringInvertsTheCameraAngleForEveryFlip() {
        val center = EquatorialPosition(13.4979, 47.1952)
        for (h in listOf(false, true)) for (v in listOf(false, true)) {
            val framing = Framing(5.0, 1.0, rotationDegrees = 37.0, flipHorizontal = h, flipVertical = v)
            val saved = SavedFraming(center.rightAscensionHours * 15, center.declinationDegrees, framing.cameraAngleDegrees, h, v)
            val restored = with(FieldOfViewViewModel) { Framing(5.0, 1.0).restoring(saved, center) }
            assertEquals(framing.cameraAngleDegrees, restored.cameraAngleDegrees, 1e-9, "flips $h $v")
        }
    }

    @Test
    fun saveWritesTheFramingToTheBookmarkedItem() = runTest {
        val c8 = addC8()
        myList.addObject("m51", "Whirlpool")
        val id = myList.items.value.single().id
        val vm = FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry)

        vm.onGesture(0f, 0f, 1f, 90f, 1000f)
        vm.save()
        vm.onGesture(0f, 0f, 1f, 10f, 1000f)
        vm.save()

        val item = myList.items.value.single()
        assertEquals(id, item.id)
        assertEquals("Whirlpool", item.name, "the bookmark keeps its name")
        assertEquals(c8, item.equipmentSetupId)
        assertEquals(100.0, assertNotNull(item.framing).cameraAngleDegrees, 1e-6)
    }

    @Test
    fun aTakenNameFallsBackToTheCatalogId() = runTest {
        addC8()
        myList.addObject("m42", "Whirlpool Galaxy")
        val vm = FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry)

        vm.save()

        assertEquals("m51", myList.items.value.first { it.objectId == "m51" }.name)
    }

    @Test
    fun withoutEquipmentTheWholeImageShows() = runTest {
        val vm = FieldOfViewViewModel("m51", objects, equipment, images, myList, photometry)

        assertNull(vm.uiState.value.activeSetup)
        assertEquals(5.0, assertNotNull(vm.uiState.value.framing).viewWidthDegrees)
    }
}

private class FakeCatalog(objects: List<DeepSkyObject>) : DeepSkyObjectRepository {
    val objects get() = flow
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
