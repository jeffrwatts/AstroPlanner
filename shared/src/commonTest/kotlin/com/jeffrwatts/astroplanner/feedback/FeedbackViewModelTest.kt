package com.jeffrwatts.astroplanner.feedback

import com.jeffrwatts.astroplanner.astro.Ephemeris
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.coroutines.testDispatchers
import com.jeffrwatts.astroplanner.core.crashreporting.feedbackTitle
import com.jeffrwatts.astroplanner.equipment.data.FakeEquipmentRepository
import com.jeffrwatts.astroplanner.equipment.model.NewEquipmentSetup
import com.jeffrwatts.astroplanner.feedback.data.Feedback
import com.jeffrwatts.astroplanner.feedback.data.FeedbackRepository
import com.jeffrwatts.astroplanner.feedback.data.FeedbackResult
import com.jeffrwatts.astroplanner.objectdetails.ComputeObjectNightUseCase
import com.jeffrwatts.astroplanner.photometry.data.FakePhotometryRepository
import com.jeffrwatts.astroplanner.photometry.model.BandMagnitude
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.planning.data.InMemoryPlanningTimeRepository
import com.jeffrwatts.astroplanner.plans.data.FakeObjectPlanRepository
import com.jeffrwatts.astroplanner.site.data.FakeSiteRepository
import com.jeffrwatts.astroplanner.site.model.NewSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class FeedbackViewModelTest {

    private val sent = mutableListOf<Feedback>()
    private var result = FeedbackResult.SENT
    private val repository = object : FeedbackRepository {
        override fun send(feedback: Feedback): FeedbackResult {
            sent += feedback
            return result
        }
    }
    private val sites = FakeSiteRepository()
    private val equipment = FakeEquipmentRepository()
    private val plans = FakeObjectPlanRepository()
    private val photometry = FakePhotometryRepository(
        targets = listOf(
            PhotometryTarget(
                "mpuma", "MP UMa", PhotometryKind.VARIABLE, 11.3437978, 39.35017, 30,
                auid = "000-BJK-933", variableType = "DSCT", magnitudeBright = 10.3, magnitudeFaint = 10.6, magnitudeBand = "V",
                ephemeris = Ephemeris(2456824.769, 0.0712805, 5e-8), eventKind = EventKind.MAXIMUM, chartId = "X43505SJB",
            ),
        ),
        comparisonStars = mapOf("mpuma" to listOf(ComparisonStar("000-n", 11.34, 39.55, "105", listOf(BandMagnitude("B", 11.0), BandMagnitude("V", 10.5))))),
    )

    /** The night of 2025-01-01 at Mauna Kea, when MP UMa is up. */
    private val shown = Instant.parse("2025-01-02T08:00:00Z")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun newViewModel(topic: FeedbackTopic) = FeedbackViewModel(
        topic, repository, photometry, sites, equipment, plans, InMemoryPlanningTimeRepository(), ComputeObjectNightUseCase(),
        clock = object : kotlin.time.Clock { override fun now() = shown },
        dispatchers = testDispatchers(Dispatchers.Main),
    )

    private suspend fun selectMaunaKea() =
        sites.selectSavedSite(sites.addSite(NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")))

    @Test
    fun generalFeedbackSendsTheTextWithTheSitesTimeZoneButNotWhereItIs() = runTest {
        selectMaunaKea()
        val vm = newViewModel(FeedbackTopic())
        backgroundCollect(vm)
        assertFalse(vm.uiState.value.canSend)

        vm.edit("  The Sky list was empty after updating.  ")
        assertTrue(vm.uiState.value.canSend)
        vm.send()

        val feedback = sent.single()
        assertEquals("The Sky list was empty after updating.", feedback.message)
        assertEquals("general", feedback.about)
        assertNull(feedback.subject)
        assertEquals("Pacific/Honolulu", feedback.context["site.timeZone"])
        assertEquals("saved", feedback.context["site.kind"])
        assertEquals(shown.toString(), feedback.context["shownTime"])
        // Nothing that says where the site is.
        assertTrue(feedback.context.values.none { "Mauna Kea" in it || "19.8" in it || "155.4" in it })
        assertEquals(FeedbackStatus.SENT, vm.uiState.value.status)
        assertFalse(vm.uiState.value.canSend)
    }

    @Test
    fun aStarReportCarriesWhatItsDetailsShowed() = runTest {
        selectMaunaKea()
        val setup = equipment.addSetup(NewEquipmentSetup("C8", "Celestron C8", 2032.0, 0.63, "ASI 294MC Pro", 4.63, 4144, 2822))
        plans.setEquipment("mpuma", setup)
        val vm = newViewModel(FeedbackTopic("mpuma", shown.toEpochMilliseconds()))
        backgroundCollect(vm)

        assertEquals("MP UMa", vm.uiState.value.subjectName)
        assertEquals(AttachedInfo.entries, vm.uiState.value.attached)
        vm.edit("The maximum came about an hour after the predicted time.")
        vm.send()

        val context = sent.single().context
        assertEquals("photometry_star", sent.single().about)
        assertEquals("mpuma", sent.single().subject)
        assertEquals("000-BJK-933", context["star.auid"])
        assertEquals("X43505SJB", context["star.chart"])
        assertEquals("1 stars, bands B V", context["star.comparisons"])
        assertTrue(context.getValue("star.events").startsWith("maximum 2025-01-02T"), context["star.events"])
        assertTrue("local)" in context.getValue("star.events"))
        assertTrue(context.getValue("setup.fieldOfView").endsWith("″/px"), context["setup.fieldOfView"])
    }

    @Test
    fun developmentBuildsSayNothingWasSent() = runTest {
        result = FeedbackResult.NOT_SENT_IN_DEVELOPMENT
        val vm = newViewModel(FeedbackTopic())
        backgroundCollect(vm)
        vm.edit("Hello")
        vm.send()
        assertEquals(FeedbackStatus.NOT_SENT_IN_DEVELOPMENT, vm.uiState.value.status)
    }

    @Test
    fun anIssueTitleIsTheFirstLineShortened() {
        assertEquals("Feedback (mpuma): Too early", feedbackTitle(Feedback("Too early\nby an hour", "photometry_star", "mpuma")))
        val long = "a".repeat(100)
        assertEquals("Feedback: " + "a".repeat(80) + "…", feedbackTitle(Feedback(long, "general")))
    }

    private fun kotlinx.coroutines.test.TestScope.backgroundCollect(vm: FeedbackViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
    }
}
