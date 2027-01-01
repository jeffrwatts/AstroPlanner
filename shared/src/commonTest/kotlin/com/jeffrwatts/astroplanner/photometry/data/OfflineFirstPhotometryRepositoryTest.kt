package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.UnconfinedDispatchers
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.local.AddedFetchDate
import com.jeffrwatts.astroplanner.photometry.data.local.AddedTargetEntity
import com.jeffrwatts.astroplanner.photometry.data.local.ComparisonStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.IndexEntryWithDetails
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryDao
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryIndexEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryIndexInfoEntity
import com.jeffrwatts.astroplanner.photometry.data.local.TargetDetailsEntity
import com.jeffrwatts.astroplanner.photometry.data.network.KtorPhotometryNetworkDataSourceTest
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkIndexEntry
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkIndexFile
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkTargetFile
import com.jeffrwatts.astroplanner.photometry.data.network.PhotometryNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import com.jeffrwatts.astroplanner.photometry.data.network.PreparationAnswer
import com.jeffrwatts.astroplanner.photometry.data.network.PreparationNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.model.PendingState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.minutes
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class OfflineFirstPhotometryRepositoryTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val index = json.decodeFromString(NetworkIndexFile.serializer(), KtorPhotometryNetworkDataSourceTest.INDEX)
    private val starFile = json.decodeFromString(NetworkTargetFile.serializer(), KtorPhotometryNetworkDataSourceTest.STAR_FILE)
    private val fieldFile = json.decodeFromString(NetworkTargetFile.serializer(), KtorPhotometryNetworkDataSourceTest.FIELD_FILE)

    /** The bucket: the index, and [files] by id (a missing id is a 404). [fail] makes every request fail. */
    private class FakeNetwork(var index: NetworkIndexFile, val files: MutableMap<String, NetworkTargetFile> = mutableMapOf()) : PhotometryNetworkDataSource {
        var fail = false
        var indexDownloads = 0
        val fileRequests = mutableListOf<Pair<String, String>>()
        override suspend fun fetchIndex(): NetworkIndexFile {
            if (fail) throw IOException("offline")
            indexDownloads++
            return index
        }
        override suspend fun fetchTargetFile(id: String, kind: String): NetworkTargetFile? {
            if (fail) throw IOException("offline")
            fileRequests += id to kind
            return files[id]
        }
    }

    /** The lookup service's prepare route: [answer] each time, or an [IOException] when [fail]. */
    private class FakePreparation : PreparationNetworkDataSource {
        var answer = PreparationAnswer.ACCEPTED
        var fail = false
        val requests = mutableListOf<String>()
        override suspend fun requestPreparation(id: String): PreparationAnswer {
            if (fail) throw IOException("offline")
            requests += id
            return answer
        }
    }

    /** The DAO's queries, done in memory as SQLite would, foreign keys included. */
    private class InMemoryDao : PhotometryDao {
        val index = MutableStateFlow<List<PhotometryIndexEntity>>(emptyList())
        var info: PhotometryIndexInfoEntity? = null
        val added = MutableStateFlow<List<AddedTargetEntity>>(emptyList())
        val details = MutableStateFlow<List<TargetDetailsEntity>>(emptyList())
        val stars = MutableStateFlow<List<ComparisonStarEntity>>(emptyList())

        private fun withDetails(e: PhotometryIndexEntity, d: List<TargetDetailsEntity>) =
            d.firstOrNull { it.targetId == e.targetId }.let { IndexEntryWithDetails(e, it?.chartId, it?.auid, it?.fetchedAt) }

        override fun observeAdded() = combine(index, added, details) { i, a, d ->
            a.sortedBy { it.addedAtEpochMillis }.mapNotNull { x -> i.firstOrNull { it.targetId == x.targetId } }.map { withDetails(it, d) }
        }
        override fun observeEntry(targetId: String) = combine(index, details) { i, d -> i.firstOrNull { it.targetId == targetId }?.let { withDetails(it, d) } }
        override fun observeComparisonStars(targetId: String) = stars.map { s -> s.filter { it.targetId == targetId }.sortedBy { it.position } }
        override fun observeAddedIds() = added.map { a -> a.map { it.targetId } }
        override suspend fun search(key: String, kind: String?, limit: Int) = index.value.filter { key in it.searchKey && (kind == null || it.kind == kind) }
            .sortedWith(compareBy({ if (it.searchKey.startsWith(key)) 0 else 1 }, { it.searchKey.length }, { it.searchKey })).take(limit)
        override suspend fun entriesOfKind(kind: String) = index.value.filter { it.kind == kind }
        override suspend fun addedFetchDates() = added.value.mapNotNull { a ->
            index.value.firstOrNull { it.targetId == a.targetId }?.let { e -> AddedFetchDate(a.targetId, e.kind, details.value.firstOrNull { it.targetId == a.targetId }?.fetchedAt) }
        }
        override suspend fun insertAdded(added: AddedTargetEntity) { if (this.added.value.none { it.targetId == added.targetId }) this.added.value += added }
        override suspend fun isAdded(targetId: String) = added.value.any { it.targetId == targetId }
        override suspend fun deleteAdded(targetId: String) {
            added.value = added.value.filter { it.targetId != targetId }
            details.value = details.value.filter { it.targetId != targetId }
            stars.value = stars.value.filter { it.targetId != targetId }
        }
        override suspend fun indexInfo() = info
        override suspend fun indexCount() = index.value.size
        override suspend fun insertIndex(entries: List<PhotometryIndexEntity>) { index.value += entries }
        override suspend fun deleteIndex() { index.value = emptyList() }
        override suspend fun upsertIndexInfo(info: PhotometryIndexInfoEntity) { this.info = info }
        override suspend fun upsertDetails(details: TargetDetailsEntity) { this.details.value = this.details.value.filter { it.targetId != details.targetId } + details }
        override suspend fun deleteComparisonStars(targetId: String) { stars.value = stars.value.filter { it.targetId != targetId } }
        override suspend fun insertComparisonStars(stars: List<ComparisonStarEntity>) { this.stars.value += stars }
    }

    private class FixedClock(var now: Instant) : Clock {
        override fun now() = now
    }

    private val network = FakeNetwork(index, mutableMapOf("vsx136545" to starFile, "sa95" to fieldFile))
    private val dao = InMemoryDao()
    private val clock = FixedClock(Instant.parse("2027-01-20T08:00:00Z"))
    private val preparation = FakePreparation()
    private val reported = mutableListOf<String>()
    private val repository = OfflineFirstPhotometryRepository(network, dao, preparation, UnconfinedDispatchers, clock, errors = { reported += (it as HandledFailure).key })

    /** ADR 0041: the mapping behind each Flow runs off the collector's thread, which in the app is the main thread. */
    @Test
    fun flowsMapOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        val mainSafe = OfflineFirstPhotometryRepository(network, dao, preparation, recordingDispatchers(recording), clock)
        val before1 = recording.dispatches
        mainSafe.observeTargets().first()
        assertTrue(recording.dispatches > before1, "observeTargets mapped on the collector's thread")
        val before2 = recording.dispatches
        mainSafe.observeTarget("vsx136545").first()
        assertTrue(recording.dispatches > before2, "observeTarget mapped on the collector's thread")
        val before3 = recording.dispatches
        mainSafe.observeComparisonStars("vsx136545").first()
        assertTrue(recording.dispatches > before3, "observeComparisonStars mapped on the collector's thread")
        val before4 = recording.dispatches
        mainSafe.observeAddedIds().first()
        assertTrue(recording.dispatches > before4, "observeAddedIds mapped on the collector's thread")
    }

    @Test
    fun theTabStartsEmptyAndTheIndexHoldsBothKinds() = runTest {
        assertEquals(RefreshResult.Success(0), repository.refresh())

        assertEquals(emptyList(), repository.observeTargets().first())
        assertEquals(2, repository.cachedIndexCount())
        val mp = repository.observeTarget("vsx136545").first()!!
        assertEquals(EventKind.MAXIMUM, mp.eventKind)
        assertEquals(0.0712805, mp.ephemeris?.periodDays)
        assertEquals(30, mp.frameArcmin)
        assertEquals("", mp.chartId, "no chart until its file is fetched")
        assertEquals(PhotometryKind.STANDARD_FIELD, repository.observeTarget("sa95").first()!!.kind)
    }

    @Test
    fun addingFetchesTheFileFromTheKindsFolder() = runTest {
        repository.refresh()

        repository.add("vsx136545")
        repository.add("sa95")

        assertEquals(listOf("vsx136545" to "variable", "sa95" to "standard_field"), network.fileRequests)
        val targets = repository.observeTargets().first()
        assertEquals(listOf("vsx136545", "sa95"), targets.map { it.id })
        assertEquals("X43505SJB", targets[0].chartId)
        assertEquals("000-BFQ-621", targets[0].auid)
        assertEquals(listOf("109"), repository.observeComparisonStars("vsx136545").first().map { it.label })
        assertEquals(setOf("vsx136545", "sa95"), repository.observeAddedIds().first())
    }

    @Test
    fun aTargetAddedOfflineGetsItsFileOnTheNextRefresh() = runTest {
        repository.refresh()
        network.fail = true
        repository.add("vsx136545")
        assertEquals("", repository.observeTargets().first().single().chartId)

        network.fail = false
        repository.refresh()

        assertEquals("X43505SJB", repository.observeTargets().first().single().chartId)
    }

    @Test
    fun aVariableNotPreparedIsAskedForOnceThenArrives() = runTest {
        val file = network.files.remove("vsx136545")!!
        repository.refresh()

        repository.add("vsx136545")

        assertEquals("", repository.observeTargets().first().single().chartId)
        assertEquals(listOf("vsx136545"), preparation.requests)
        assertEquals(mapOf("vsx136545" to PendingState.PREPARING), repository.observePending().first())

        assertFalse(repository.fetchPending())
        assertEquals(listOf("vsx136545"), preparation.requests, "asked once a launch")

        network.files["vsx136545"] = file
        assertTrue(repository.fetchPending())
        assertEquals("X43505SJB", repository.observeTargets().first().single().chartId)
        assertEquals(emptyMap(), repository.observePending().first())
    }

    @Test
    fun aStarStillPreparedAfterFiveMinutesIsTakingLonger() = runTest {
        network.files.remove("vsx136545")
        repository.refresh()
        repository.add("vsx136545")

        repository.fetchPending()
        assertEquals(emptyList(), reported, "a minute or two is normal")

        clock.now += 5.minutes
        repository.fetchPending()

        assertEquals(PendingState.TAKING_LONGER, repository.observePending().first()["vsx136545"])
        // Reported so a failed step on the backend is noticed; the star's id says which.
        assertEquals(listOf("photometry.preparation/slow/vsx136545"), reported)
    }

    @Test
    fun theDailyQuotaIsShownAndNotAskedAgainThisLaunch() = runTest {
        network.files.remove("vsx136545")
        preparation.answer = PreparationAnswer.DAILY_LIMIT
        repository.refresh()
        repository.add("vsx136545")
        repository.fetchPending()

        assertEquals(PendingState.PREPARED_TOMORROW, repository.observePending().first()["vsx136545"])
        assertEquals(listOf("vsx136545"), preparation.requests)
    }

    @Test
    fun offlineIsWaitingAndAFailedRequestIsSentAgain() = runTest {
        network.files.remove("vsx136545")
        repository.refresh()
        preparation.fail = true
        repository.add("vsx136545")
        assertEquals(PendingState.WAITING_FOR_CONNECTION, repository.observePending().first()["vsx136545"])

        preparation.fail = false
        repository.fetchPending()
        assertEquals(listOf("vsx136545"), preparation.requests)
        assertEquals(PendingState.PREPARING, repository.observePending().first()["vsx136545"])
    }

    @Test
    fun onlyTheIdsAskedForAreTriedAndRemovedOnesAreForgotten() = runTest {
        network.files.clear()
        repository.refresh()
        repository.add("vsx136545")
        repository.add("sa95")
        network.fileRequests.clear()

        repository.remove("sa95")
        repository.fetchPending(setOf("vsx136545"))

        assertEquals(listOf("vsx136545" to "variable"), network.fileRequests)
        assertEquals(setOf("vsx136545"), repository.observePending().first().keys)
        assertEquals(listOf("vsx136545"), preparation.requests, "a standard field is never asked for: all are built ahead")
    }

    @Test
    fun removingTakesTheChartAndStarsWithIt() = runTest {
        repository.refresh()
        repository.add("vsx136545")

        repository.remove("vsx136545")

        assertEquals(emptyList(), repository.observeTargets().first())
        assertEquals(emptyList(), repository.observeComparisonStars("vsx136545").first())
        assertEquals("", repository.observeTarget("vsx136545").first()!!.chartId)
    }

    @Test
    fun theIndexIsDownloadedOnceAndAgainWhenAWeekOld() = runTest {
        repository.refresh()
        repository.refresh()
        assertEquals(1, network.indexDownloads)

        clock.now += 8.days
        repository.refresh()

        assertEquals(2, network.indexDownloads)
    }

    @Test
    fun aNewIndexKeepsWhatTheUserAdded() = runTest {
        repository.refresh()
        repository.add("vsx136545")

        network.index = index.copy(vsxVersion = "2027-04-01")
        clock.now += 8.days
        repository.refresh()

        assertEquals(listOf("vsx136545"), repository.observeTargets().first().map { it.id })
        assertEquals("X43505SJB", repository.observeTargets().first().single().chartId)
    }

    @Test
    fun aFileIsFetchedAgainAfterSixtyDays() = runTest {
        repository.refresh()
        repository.add("vsx136545")
        network.fileRequests.clear()

        repository.refresh()
        assertEquals(emptyList(), network.fileRequests, "fetched 2027-01-15, five days ago")

        clock.now += 60.days
        repository.refresh()
        assertEquals(listOf("vsx136545" to "variable"), network.fileRequests)
    }

    @Test
    fun aFailedRefreshKeepsWhatWasCached() = runTest {
        repository.refresh()
        repository.add("vsx136545")
        network.fail = true
        clock.now += 8.days

        assertEquals(RefreshResult.Failure(RefreshError.NETWORK), repository.refresh())

        assertEquals(2, repository.cachedIndexCount())
        assertEquals("X43505SJB", repository.observeTargets().first().single().chartId)
    }

    @Test
    fun kindsAndVariablesThisAppCannotUseAreSkipped() = runTest {
        network.index = index.copy(
            targets = index.targets + NetworkIndexEntry(id = "x1", kind = "campaign", name = "Later kind", raHours = 1.0, decDegrees = 2.0, frameArcmin = 30) +
                index.targets[0].copy(id = "vsx2", name = "No period", periodDays = null),
        )

        repository.refresh()

        assertEquals(2, repository.cachedIndexCount())
        assertNull(repository.observeTarget("x1").first())
    }

    @Test
    fun searchFindsEitherKindHoweverNamesAreTypedAndMarksAdded() = runTest {
        repository.refresh()
        repository.add("vsx136545")

        val mp = repository.search("mp uma").single()
        assertEquals("vsx136545", mp.id)
        assertTrue(mp.inPhotometry)
        assertEquals("11.74–11.85 V · 1 h 42.6 min", mp.summary)
        assertEquals("60′ field", repository.search("SA95").single().summary)
        assertEquals(emptyList(), repository.search("sa 95", PhotometryKind.VARIABLE))
        assertEquals(emptyList(), repository.search("  "))
        assertEquals(listOf("sa95"), repository.standardFields().map { it.id })
    }

    @Test
    fun addingSomethingNotInTheIndexDoesNothing() = runTest {
        repository.refresh()

        repository.add("vsx999")

        assertEquals(emptySet(), repository.observeAddedIds().first())
    }
}
