package com.jeffrwatts.astroplanner.objectdetails

import com.jeffrwatts.astroplanner.photometry.model.BandMagnitude
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.fieldofview.FieldMarkerKind
import com.jeffrwatts.astroplanner.core.domain.ObserveObjectsUseCase
import com.jeffrwatts.astroplanner.campaigns.data.FakeCampaignRepository
import com.jeffrwatts.astroplanner.campaigns.model.Campaign
import com.jeffrwatts.astroplanner.campaigns.model.CampaignTarget
import com.jeffrwatts.astroplanner.photometry.data.FakePhotometryRepository
import com.jeffrwatts.astroplanner.astro.Ephemeris
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.preferences.data.FakeObservingPreferencesRepository
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.AngularSize
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.equipment.data.FakeEquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import com.jeffrwatts.astroplanner.hidden.data.FakeHiddenObjectRepository
import com.jeffrwatts.astroplanner.plans.data.FakeObjectPlanRepository
import com.jeffrwatts.astroplanner.plans.data.SavedFraming
import com.jeffrwatts.astroplanner.image.data.FakeObjectImageRepository
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.NewSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlinx.datetime.LocalDate
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import com.jeffrwatts.astroplanner.photometry.model.PendingState
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ObjectDetailsViewModelTest {

    private val sites = FakeSiteRepository()
    private val preferences = FakeObservingPreferencesRepository()
    private val images = FakeObjectImageRepository(mapOf("m42" to "https://example.test/m42.jpg"))
    private val catalog = object : DeepSkyObjectRepository {
        val objects = MutableStateFlow(
            listOf(
                DeepSkyObject("m42", "Orion Nebula", 5.5881, -5.3911, ObjectType.NEBULA, "Emission Nebula", "Orion", "Ori", frameArcmin = 123),
                DeepSkyObject("m51", "Whirlpool Galaxy", 13.497975, 47.1951667, ObjectType.GALAXY, "Spiral Galaxy", "Canes Venatici", "CVn", frameArcmin = 24),
                DeepSkyObject(
                    "ngc2237", "Rosette Nebula", 6.5111, 5.0131, ObjectType.NEBULA, "Emission Nebula", "Monoceros", "Mon",
                    designations = listOf("NGC 2237", "C 49", "Sh2-275"), aliases = listOf("Rosette Nebula", "Skull Nebula"),
                    size = AngularSize(80.0, 60.0), frameArcmin = 120,
                ),
            ),
        )
        override fun observeDeepSkyObjects(): Flow<List<DeepSkyObject>> = objects
        override suspend fun refresh(): RefreshResult = RefreshResult.Success(1)
    override suspend fun saveCustomObject(found: FoundObject, name: String): String = error("not used")
    override suspend fun removeCustomObject(objectId: String) {
        objects.value = objects.value.filterNot { it.id == objectId }
    }
    }
    private val hidden = FakeHiddenObjectRepository()
    private val plans = FakeObjectPlanRepository()
    private val equipment = FakeEquipmentRepository()
    private val at = Instant.parse("2025-01-02T08:00:00Z")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val photometry = FakePhotometryRepository()
    private val campaigns = FakeCampaignRepository()

    private fun TestScope.newViewModel(id: String) =
        ObjectDetailsViewModel(id, at, catalog, ObserveObjectsUseCase(catalog, photometry), images, sites, preferences, hidden, plans, equipment, ComputeObjectNightUseCase(), photometry, campaigns, UnconfinedTestDispatcher(testScheduler)).also { vm ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        }

    private suspend fun selectMaunaKea() =
        sites.selectSavedSite(sites.addSite(NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")))

    @Test
    fun bookmarkingUnhidesTheObject() = runTest {
        hidden.hide("m42")
        val vm = newViewModel("m42")

        vm.saveToMyList()

        val state = vm.uiState.value
        assertTrue(state.isOnMyList)
        assertFalse(state.isHidden)
        assertTrue(plans.plans.value.getValue("m42").isBookmarked)
    }

    @Test
    fun aBookmarkedObjectIsNotHiddenButCanBeRemovedFromTheList() = runTest {
        val vm = newViewModel("m42")
        vm.saveToMyList()

        vm.hide()
        assertFalse(vm.uiState.value.isHidden)

        vm.removeFromMyList()
        assertFalse(vm.uiState.value.isOnMyList)
        assertTrue(plans.plans.value.isEmpty())
    }

    @Test
    fun removingTheBookmarkKeepsTheFramingAndUndoRestoresTheDate() = runTest {
        plans.saveFraming("m42", SavedFraming(83.8, -5.4, 30.0), null)
        val vm = newViewModel("m42")
        vm.saveToMyList()
        val bookmarkedAt = plans.plans.value.getValue("m42").bookmarkedAt

        vm.removeFromMyList()
        assertTrue(vm.uiState.value.removedFromMyList)
        assertFalse(vm.uiState.value.isOnMyList)
        assertEquals(30.0, plans.plans.value.getValue("m42").framing?.cameraAngleDegrees, "the framing does not depend on the bookmark")

        vm.undoRemoveFromMyList()
        assertFalse(vm.uiState.value.removedFromMyList)
        assertTrue(vm.uiState.value.isOnMyList)
        assertEquals(bookmarkedAt, plans.plans.value.getValue("m42").bookmarkedAt)
    }

    @Test
    fun aSetupCanBeChosenAndClearedWithoutABookmark() = runTest {
        val seestar = equipment.addSetup(NewEquipmentSetup("Seestar", "S50", 250.0, 1.0, "IMX462", 2.9, 1920, 1080))
        val vm = newViewModel("m42")
        assertEquals(listOf(SetupOption(seestar, "Seestar")), vm.uiState.value.equipmentSetups)

        vm.setEquipment(seestar)
        assertEquals(seestar, vm.uiState.value.equipmentSetupId)
        assertFalse(vm.uiState.value.isOnMyList)

        vm.setEquipment(null)
        assertNull(vm.uiState.value.equipmentSetupId)
        assertTrue(plans.plans.value.isEmpty(), "a plan with nothing in it is not kept")
    }

    @Test
    fun deletingASavedObjectForgetsItsPlan() = runTest {
        val id = "custom-arp-274"
        catalog.objects.value += DeepSkyObject(id, "Arp 274", 14.659, 5.36, ObjectType.GALAXY, "Interacting galaxies", "Virgo", "Vir", isCustom = true)
        plans.bookmark(id)
        val vm = newViewModel(id)

        vm.remove()

        assertTrue(plans.plans.value.isEmpty())
    }

    @Test
    fun hidingAndUnhidingShowsOnTheScreen() = runTest {
        val vm = newViewModel("m42")
        assertFalse(vm.uiState.value.isHidden)

        vm.hide()
        assertTrue(vm.uiState.value.isHidden)
        assertEquals(setOf("m42"), hidden.observeHiddenIds().first())

        vm.unhide()
        assertFalse(vm.uiState.value.isHidden)
    }

    @Test
    fun aPhotometryTargetCannotBeHiddenFromTonight() = runTest {
        photometry.targets.value = listOf(
            PhotometryTarget("sa98", "SA 98", PhotometryKind.STANDARD_FIELD, 6.8666667, -0.33, 30, chartId = "X43505SJE"),
        )

        val target = newViewModel("sa98").uiState.value
        assertEquals(ObjectType.STANDARD_FIELD, target.deepSkyType)
        assertFalse(target.canHide)
        assertTrue(newViewModel("m42").uiState.value.canHide)
    }

    @Test
    fun aVariableShowsItsPredictedMaximaForTheNight() = runTest {
        selectMaunaKea()
        photometry.targets.value = listOf(
            PhotometryTarget(
                "mpuma", "MP UMa", PhotometryKind.VARIABLE, 11.3437978, 39.35017, 30,
                ephemeris = Ephemeris(2456824.769, 0.0712805, 5e-8),
                eventKind = EventKind.MAXIMUM, chartId = "X43505SJB",
            ),
        )

        val state = newViewModel("mpuma").uiState.value
        val details = assertNotNull(state.photometry)
        val night = assertNotNull(state.night)
        assertTrue(details.events.isNotEmpty())
        assertTrue(details.events.all { it.time in night.chartStart..night.chartEnd })
        assertNull(newViewModel("m42").uiState.value.photometry)
        assertNull(state.astroBinUrl)
    }

    @Test
    fun aVariablesSurveyPictureMarksTheStarsInsideIts16By9Frame() = runTest {
        photometry.targets.value = listOf(PhotometryTarget("mpuma", "MP UMa", PhotometryKind.VARIABLE, 11.3437978, 39.35017, 30, chartId = "X43505SJB"))
        photometry.comparisonStars.value = mapOf(
            "mpuma" to listOf(
                // 0.2° north: inside the 0.25° half height.
                ComparisonStar("000-n", 11.3437978, 39.55, "105", listOf(BandMagnitude("V", 10.5))),
                // 0.4° east: beyond the half height, but inside the 0.44° half width.
                ComparisonStar("000-e", 11.3783, 39.35017, "98", listOf(BandMagnitude("V", 9.8))),
                // 0.35° north: above the picture.
                ComparisonStar("000-o", 11.3437978, 39.70, "120", listOf(BandMagnitude("V", 12.0))),
            ),
        )

        val state = newViewModel("mpuma").uiState.value

        assertEquals(0.5, state.heroHeightDegrees)
        assertEquals(listOf("105", "98", "MP UMa"), state.heroMarkers.map { it.label })
        assertEquals(FieldMarkerKind.TARGET, state.heroMarkers.last().kind)
        assertTrue(newViewModel("m42").uiState.value.heroMarkers.isEmpty())
    }

    @Test
    fun aCampaignStarLinksToItsCampaigns() = runTest {
        val mp = PhotometryTarget("mpuma", "MP UMa", PhotometryKind.VARIABLE, 11.3437978, 39.35017, 30, chartId = "X43505SJB")
        photometry.targets.value = listOf(mp)
        campaigns.campaigns.value = listOf(
            Campaign(938, "Phase-step δ Scuti", "", LocalDate(2026, 7, 14), null, "Photometry", null, listOf(CampaignTarget("MP UMa", mp))),
            Campaign(926, "Monitoring Cataclysmic Variables", "", LocalDate(2026, 5, 13), null, "Photometry", null, listOf(CampaignTarget("V380 Oph", null))),
        )

        val vm = newViewModel("mpuma")

        assertEquals(listOf(CampaignLink(938, "Phase-step δ Scuti")), vm.uiState.value.campaigns)
        assertEquals(1, campaigns.refreshes)
        assertTrue(newViewModel("m42").uiState.value.campaigns.isEmpty())
        assertEquals(1, campaigns.refreshes, "only a photometry target refreshes the campaigns")
    }

    @Test
    fun anEntryOfTheIndexOpensBeforeItIsAddedAndCanBeAdded() = runTest {
        selectMaunaKea()
        photometry.index.value = listOf(
            PhotometryTarget(
                "vsx7", "DY Peg", PhotometryKind.VARIABLE, 23.1421, 17.2122, 30, vsxOid = 7, variableType = "SXPHE",
                ephemeris = Ephemeris(2447681.7623, 0.072926, 5e-7), eventKind = EventKind.MAXIMUM, chartId = "",
            ),
        )
        val vm = newViewModel("vsx7")

        val state = vm.uiState.value
        assertEquals("DY Peg", state.name)
        assertTrue(state.isPhotometryTarget)
        assertFalse(state.isInPhotometry)
        val details = assertNotNull(state.photometry)
        assertEquals(PendingState.NOT_ADDED, details.pending, "comparison stars come with its file, once added")
        assertFalse(state.retryPicture, "its picture is made only once it is added")
        assertNull(details.chartId)
        assertNotNull(state.imageUrl, "the bucket's picture, found by the naming rule")
        assertFalse(state.canSaveToMyList, "My list keeps only objects the app keeps")

        vm.addToPhotometry()
        assertTrue(vm.uiState.value.isInPhotometry)
        assertEquals(1, photometry.addCount)
        assertTrue(vm.uiState.value.canSaveToMyList)
        vm.removeFromPhotometry()
        assertFalse(vm.uiState.value.isInPhotometry)
    }

    @Test
    fun anAddedStarShowsWhereItsFileStandsAndIsTriedWhileTheScreenShows() = runTest {
        photometry.index.value = listOf(
            PhotometryTarget("vsx7", "DY Peg", PhotometryKind.VARIABLE, 23.1421, 17.2122, 30, vsxOid = 7, variableType = "SXPHE", chartId = ""),
        )
        val vm = newViewModel("vsx7")
        vm.addToPhotometry()
        assertEquals(PendingState.DOWNLOADING, vm.uiState.value.photometry?.pending)
        assertTrue(vm.uiState.value.retryPicture, "added: a missing picture is tried again")

        photometry.pending.value = mapOf("vsx7" to PendingState.PREPARING)
        assertEquals(PendingState.PREPARING, vm.uiState.value.photometry?.pending)

        photometry.fetchPendingResult = false
        vm.startFetchingPending()
        testScheduler.runCurrent()
        assertEquals(listOf<Set<String>?>(setOf("vsx7")), photometry.fetchPendingCalls, "at once")
        testScheduler.advanceTimeBy(20_001)
        assertEquals(3, photometry.fetchPendingCalls.size, "then after 5 and 15 more seconds")

        vm.stopFetchingPending()
        testScheduler.advanceTimeBy(600_000)
        assertEquals(3, photometry.fetchPendingCalls.size, "nothing once the screen stops showing")
    }

    @Test
    fun aStarNotAddedIsNeverTriedFor() = runTest {
        photometry.index.value = listOf(
            PhotometryTarget("vsx7", "DY Peg", PhotometryKind.VARIABLE, 23.1421, 17.2122, 30, vsxOid = 7, variableType = "SXPHE", chartId = ""),
        )
        val vm = newViewModel("vsx7")
        vm.startFetchingPending()
        testScheduler.advanceTimeBy(600_000)
        assertEquals(emptyList<Set<String>?>(), photometry.fetchPendingCalls, "viewing never asks for preparation")
    }

    @Test
    fun catalogNamesAndSizeAreShown() = runTest {
        val state = newViewModel("ngc2237").uiState.value

        assertEquals("NGC 2237", state.designation)
        assertEquals(listOf("Skull Nebula", "C 49", "Sh2-275"), state.otherNames)
        assertEquals("1.33° × 1.00°", state.sizeText)
        assertEquals("https://www.astrobin.com/search/?q=NGC+2237&d=i&t=all", state.astroBinUrl)
    }

    @Test
    fun anObjectWithoutDesignationsShowsItsId() = runTest {
        val state = newViewModel("m51").uiState.value

        assertEquals("m51", state.designation)
        assertEquals(emptyList(), state.otherNames)
        assertNull(state.sizeText)
    }

    @Test
    fun deepSkyObjectShowsCatalogJ2000AndTheNight() = runTest {
        selectMaunaKea()
        val state = newViewModel("m42").uiState.value

        assertEquals("Orion Nebula", state.name)
        assertEquals("m42", state.catalogId)
        assertEquals("https://example.test/m42.jpg", state.imageUrl)
        assertEquals("Emission Nebula · Orion (Ori)", state.description)
        assertEquals(Coordinates(5.5881, -5.3911, isJ2000 = true), state.coordinates)
        assertEquals("Pacific/Honolulu", state.timeZoneId)
        assertEquals(at, state.time)
        assertNotNull(state.night)
    }

    @Test
    fun withoutAPhotoTheSurveyHeroIsShownAndCredited() = runTest {
        selectMaunaKea()
        val m51 = newViewModel("m51").uiState.value
        assertEquals("https://storage.googleapis.com/astroplanner-sky-images/dss2color/hero/24arcmin/202.4696_47.1952.jpg", m51.imageUrl)
        assertTrue(m51.imageIsSurvey)

        val m42 = newViewModel("m42").uiState.value
        assertEquals("https://example.test/m42.jpg", m42.imageUrl, "the photo wins")
        assertFalse(m42.imageIsSurvey)
    }

    @Test
    fun planetShowsApparentCoordinatesOfDate() = runTest {
        selectMaunaKea()
        val state = newViewModel("jupiter").uiState.value

        assertEquals("Jupiter", state.name)
        assertNull(state.catalogId)
        assertNull(state.imageUrl)
        assertEquals("Planet", state.description)
        assertFalse(state.coordinates!!.isJ2000)
        assertEquals(state.night!!.apparentEquatorial.rightAscensionHours, state.coordinates!!.rightAscensionHours)
    }

    @Test
    fun onlyJupiterOffersTheMoonsAndRedSpotPlanner() = runTest {
        selectMaunaKea()

        assertTrue(newViewModel("jupiter").uiState.value.isJupiter)
        assertFalse(newViewModel("saturn").uiState.value.isJupiter)
        assertFalse(newViewModel("m42").uiState.value.isJupiter)
    }

    @Test
    fun theNightMarksTheChosenMinimumAltitude() = runTest {
        selectMaunaKea()
        val vm = newViewModel("m42")
        assertEquals(30.0, vm.uiState.value.night?.minimumAltitudeDegrees)

        preferences.setMinimumAltitude(40.0)

        val night = vm.uiState.value.night
        assertEquals(40.0, night?.minimumAltitudeDegrees)
        assertTrue(night!!.minimumAltitudeCrossings.isNotEmpty())
    }

    @Test
    fun withoutLocationTheNightIsNotComputed() = runTest {
        val state = newViewModel("m42").uiState.value
        assertTrue(state.needsLocation)
        assertNull(state.night)
        assertEquals("Orion Nebula", state.name)
    }

    @Test
    fun objectRemovedFromCatalogIsNotFound() = runTest {
        selectMaunaKea()
        val vm = newViewModel("m42")
        catalog.objects.value = emptyList()
        assertTrue(vm.uiState.value.notFound)
    }
}
