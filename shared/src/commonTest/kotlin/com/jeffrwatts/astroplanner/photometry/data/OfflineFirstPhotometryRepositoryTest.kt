package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.local.ComparisonStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PreparedComparisonStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PreparedStarDao
import com.jeffrwatts.astroplanner.photometry.data.local.PreparedStarEntity
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkStarFile
import com.jeffrwatts.astroplanner.photometry.data.network.PreparedStarNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.data.network.PreparedStarReply
import com.jeffrwatts.astroplanner.photometry.data.local.AddedVariableEntity
import com.jeffrwatts.astroplanner.photometry.data.local.VariableListInfoEntity
import com.jeffrwatts.astroplanner.photometry.data.local.VariableStarDao
import com.jeffrwatts.astroplanner.photometry.data.local.VariableStarEntity
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkVariable
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkVariableFile
import com.jeffrwatts.astroplanner.photometry.model.variableSearchKey
import kotlinx.coroutines.flow.combine
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryDao
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryTargetEntity
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkPhotometryFile
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkPhotometryTarget
import com.jeffrwatts.astroplanner.photometry.data.network.KtorPhotometryNetworkDataSourceTest
import com.jeffrwatts.astroplanner.photometry.data.network.PhotometryNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OfflineFirstPhotometryRepositoryTest {
    private val sample = Json { ignoreUnknownKeys = true }
        .decodeFromString(NetworkPhotometryFile.serializer(), KtorPhotometryNetworkDataSourceTest.SAMPLE).objects

    private class FakeNetwork(
        var result: () -> List<NetworkPhotometryTarget>,
        var list: () -> NetworkVariableFile = { NetworkVariableFile(1, "2026-10-18", emptyList()) },
    ) : PhotometryNetworkDataSource {
        var listDownloads = 0
        override suspend fun fetchTargets() = result()
        override suspend fun fetchVariableList(): NetworkVariableFile {
            listDownloads++
            return list()
        }
    }

    /** The list DAO's queries, done in memory as SQLite would. */
    private class InMemoryVariableDao : VariableStarDao {
        val stars = MutableStateFlow<List<VariableStarEntity>>(emptyList())
        val added = MutableStateFlow<List<AddedVariableEntity>>(emptyList())
        var info: VariableListInfoEntity? = null
        override suspend fun search(key: String, limit: Int) = stars.value.filter { key in it.searchKey }
            .sortedWith(compareBy({ if (it.searchKey.startsWith(key)) 0 else 1 }, { it.searchKey.length }, { it.searchKey })).take(limit)
        override fun observeStar(starId: String) = stars.map { s -> s.firstOrNull { it.starId == starId } }
        override fun observeAddedStars() = combine(stars, added) { s, a -> a.sortedBy { it.addedAtEpochMillis }.mapNotNull { x -> s.firstOrNull { it.starId == x.starId } } }
        override fun observeAddedIds() = added.map { a -> a.map { it.starId } }
        override suspend fun insertAdded(added: AddedVariableEntity) { if (this.added.value.none { it.starId == added.starId }) this.added.value += added }
        override suspend fun deleteAdded(starId: String) { added.value = added.value.filter { it.starId != starId } }
        override suspend fun info() = info
        override suspend fun count() = stars.value.size
        override suspend fun insertStars(stars: List<VariableStarEntity>) { this.stars.value += stars }
        override suspend fun deleteStars() { stars.value = emptyList() }
        override suspend fun upsertInfo(info: VariableListInfoEntity) { this.info = info }
    }

    private class InMemoryPreparedDao : PreparedStarDao {
        val stars = MutableStateFlow<List<PreparedStarEntity>>(emptyList())
        val comparisons = MutableStateFlow<List<PreparedComparisonStarEntity>>(emptyList())
        override fun observeStar(starId: String) = stars.map { s -> s.firstOrNull { it.starId == starId } }
        override fun observeStars() = stars
        override suspend fun stars() = stars.value
        override fun observeComparisonStars(starId: String) = comparisons.map { c -> c.filter { it.starId == starId }.sortedBy { it.position } }
        override suspend fun upsertStar(star: PreparedStarEntity) { stars.value = stars.value.filter { it.starId != star.starId } + star }
        override suspend fun deleteComparisonStars(starId: String) { comparisons.value = comparisons.value.filter { it.starId != starId } }
        override suspend fun insertComparisonStars(stars: List<PreparedComparisonStarEntity>) { comparisons.value += stars }
    }

    /** The lookup service: [replies] by star id, a 202 for anything else. */
    private class FakeStars(val replies: MutableMap<String, () -> PreparedStarReply> = mutableMapOf()) : PreparedStarNetworkDataSource {
        val requests = mutableListOf<String>()
        override suspend fun requestStar(id: String): PreparedStarReply {
            requests += id
            return replies[id]?.invoke() ?: PreparedStarReply.Preparing(60)
        }
    }

    private fun starFile(id: String, fetchedAt: String = "2027-01-01", chartId: String = "X55555AB") = NetworkStarFile(
        version = 1, fetchedAt = fetchedAt,
        star = sample[0].copy(id = id, name = "DY Peg", chartId = chartId),
    )

    private class FixedClock(var now: Instant) : Clock {
        override fun now() = now
    }

    private fun variable(oid: Long, name: String, kind: String = "max") = NetworkVariable(
        id = "vsx$oid", vsxOid = oid, name = name, raHours = 11.34, decDegrees = 39.35, variableType = if (kind == "max") "HADS" else "EA",
        magnitudeBright = 10.6, magnitudeFaint = 10.9, magnitudeBand = "V", periodDays = 0.0712805, periodUncertaintyDays = 5e-8,
        epochHjd = 2456824.769, epochKind = kind,
    )

    private class InMemoryDao : PhotometryDao {
        val targets = MutableStateFlow<List<PhotometryTargetEntity>>(emptyList())
        val stars = MutableStateFlow<List<ComparisonStarEntity>>(emptyList())
        override fun observeTargets(): Flow<List<PhotometryTargetEntity>> = targets.map { t -> t.sortedBy { it.position } }
        override fun observeComparisonStars(targetId: String) = stars.map { s -> s.filter { it.targetId == targetId }.sortedBy { it.position } }
        override suspend fun insertTargets(targets: List<PhotometryTargetEntity>) { this.targets.value += targets }
        override suspend fun insertComparisonStars(stars: List<ComparisonStarEntity>) { this.stars.value += stars }
        override suspend fun deleteTargets() { targets.value = emptyList() }
        override suspend fun deleteComparisonStars() { stars.value = emptyList() }
    }

    @Test
    fun refreshStoresTargetsWithTheirEphemerisAndStars() = runTest {
        val repository = OfflineFirstPhotometryRepository(FakeNetwork({ sample }), InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), FakeStars())

        assertEquals(RefreshResult.Success(2), repository.refresh())

        val (mp, sa98) = repository.observeTargets().first()
        assertEquals(PhotometryKind.VARIABLE, mp.kind)
        assertEquals(EventKind.MAXIMUM, mp.eventKind)
        assertEquals(2456824.769, mp.ephemeris?.epochHjd)
        assertEquals(5e-8, mp.ephemeris?.periodUncertaintyDays)
        assertEquals(PhotometryKind.STANDARD_FIELD, sa98.kind)
        assertNull(sa98.ephemeris)
        val star = repository.observeComparisonStars("mpuma").first().single()
        assertEquals("109", star.label)
        assertEquals(10.927, star.v)
        assertEquals(emptyList(), repository.observeComparisonStars("sa98").first())
    }

    @Test
    fun aFailedRefreshKeepsWhatWasCached() = runTest {
        val network = FakeNetwork({ sample })
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), FakeStars())
        repository.refresh()
        network.result = { throw IOException("offline") }

        assertEquals(RefreshResult.Failure(RefreshError.NETWORK), repository.refresh())
        assertEquals(2, repository.observeTargets().first().size)
    }

    @Test
    fun kindsThisAppDoesNotKnowAreSkipped() = runTest {
        val repository = OfflineFirstPhotometryRepository(FakeNetwork({ sample + sample[0].copy(id = "future", kind = "exoplanet") }), InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), FakeStars())

        repository.refresh()

        assertEquals(listOf("mpuma", "sa98"), repository.observeTargets().first().map { it.id })
    }

    @Test
    fun theVariableListIsDownloadedOnceAndAgainWhenAMonthOld() = runTest {
        val network = FakeNetwork({ sample }, { NetworkVariableFile(1, "2026-10-18", listOf(variable(1, "V0703 Sco"), variable(2, "DY Peg"))) })
        val clock = FixedClock(Instant.parse("2027-01-01T00:00:00Z"))
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), FakeStars(), clock)

        assertEquals(RefreshResult.Success(2), repository.refreshVariableList())
        assertEquals(RefreshResult.Success(2), repository.refreshVariableList())
        assertEquals(1, network.listDownloads, "a fresh list is not downloaded again")

        clock.now += 31.days
        repository.refreshVariableList()
        assertEquals(2, network.listDownloads)
    }

    @Test
    fun searchMatchesNamesHoweverTheyAreTyped() = runTest {
        val network = FakeNetwork({ sample }, { NetworkVariableFile(1, "2026-10-18", listOf(variable(1, "V0703 Sco"), variable(2, "V0703 Oph"), variable(3, "DY Peg"))) })
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), FakeStars())
        repository.refreshVariableList()

        assertEquals(listOf("V0703 Sco"), repository.searchVariables("v703 sco").map { it.name })
        assertEquals(listOf("V0703 Oph", "V0703 Sco"), repository.searchVariables("V703").map { it.name }.sorted())
        assertEquals("High-amplitude δ Scuti variable", repository.searchVariables("dy peg").single().typeLabel)
        assertEquals(emptyList(), repository.searchVariables("  "))
    }

    @Test
    fun anAddedVariableJoinsTheTargetsAndSurvivesANewList() = runTest {
        val network = FakeNetwork({ sample }, { NetworkVariableFile(1, "2026-10-18", listOf(variable(7, "DY Peg"))) })
        val clock = FixedClock(Instant.parse("2027-01-01T00:00:00Z"))
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), FakeStars(), clock)
        repository.refresh()
        repository.refreshVariableList()

        repository.addVariable("vsx7")
        val dy = repository.observeTargets().first().last()
        assertEquals("DY Peg", dy.name)
        assertEquals(EventKind.MAXIMUM, dy.eventKind)
        assertEquals("", dy.chartId, "no AAVSO chart until the backend prepares it")
        assertEquals(0, dy.frameArcmin, "no survey pictures yet")
        assertTrue(repository.searchVariables("dy peg").single().inPhotometry)

        clock.now += 31.days
        repository.refreshVariableList()
        assertEquals("DY Peg", repository.observeTargets().first().last().name)

        repository.removeVariable("vsx7")
        assertEquals(listOf("mpuma", "sa98"), repository.observeTargets().first().map { it.id })
    }

    @Test
    fun aPublishedTargetFoundInTheListOpensAsItselfAndIsNotListedTwice() = runTest {
        // MP UMa is a phase-zero target (vsxOid 136545) and also in the list.
        val network = FakeNetwork({ sample }, { NetworkVariableFile(1, "2026-10-18", listOf(variable(136545, "MP UMa"))) })
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), FakeStars())
        repository.refresh()
        repository.refreshVariableList()

        val match = repository.searchVariables("mp uma").single()
        assertEquals("mpuma", match.id)
        assertTrue(match.inPhotometry)
        repository.addVariable("vsx136545")
        assertEquals(listOf("mpuma", "sa98"), repository.observeTargets().first().map { it.id })
    }

    @Test
    fun aListStarCanBePreviewedBeforeItIsAdded() = runTest {
        val network = FakeNetwork({ sample }, { NetworkVariableFile(1, "2026-10-18", listOf(variable(7, "DY Peg"))) })
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), FakeStars())
        repository.refreshVariableList()

        assertEquals("DY Peg", repository.observeTarget("vsx7").first()?.name)
        assertEquals(emptyList(), repository.observeTargets().first())
        assertNull(repository.observeTarget("vsx8").first())
    }

    @Test
    fun aFailedListDownloadKeepsTheAddedStarsAndReportsTheNetwork() = runTest {
        val network = FakeNetwork({ sample }, { throw IOException("offline") })
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), FakeStars())

        assertEquals(RefreshResult.Failure(RefreshError.NETWORK), repository.refreshVariableList())
        assertEquals(0, repository.cachedVariableCount())
    }

    @Test
    fun namesAreMatchedWithoutSpacesCaseOrPadding() {
        assertEquals("v703sco", variableSearchKey("V0703 Sco"))
        assertEquals("v703sco", variableSearchKey("v703sco"))
        assertEquals("gsc0338800261", variableSearchKey("GSC 03388-00261"))
        assertEquals("v10sco", variableSearchKey("V0010 Sco"))
        assertEquals("ypsc", variableSearchKey("Y Psc"))
    }

    @Test
    fun addingAStarAsksForItsComparisonStarsAndStoresThemWhenReady() = runTest {
        val stars = FakeStars()
        val network = FakeNetwork({ sample }, { NetworkVariableFile(1, "2026-10-18", listOf(variable(7, "DY Peg"))) })
        val clock = FixedClock(Instant.parse("2027-01-15T00:00:00Z"))
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), stars, clock)
        repository.refreshVariableList()

        repository.addVariable("vsx7")
        assertEquals(listOf("vsx7"), stars.requests, "asked as soon as it is added")
        assertEquals("", repository.observeTarget("vsx7").first()?.chartId)
        assertEquals(1, repository.prepareAddedStars(), "still being prepared")

        stars.replies["vsx7"] = { PreparedStarReply.Ready(starFile("vsx7")) }
        assertEquals(0, repository.prepareAddedStars())
        assertEquals("X55555AB", repository.observeTarget("vsx7").first()?.chartId)
        assertEquals("000-BFQ-621", repository.observeTarget("vsx7").first()?.auid)
        assertEquals(listOf("109"), repository.observeComparisonStars("vsx7").first().map { it.label })
        assertEquals("X55555AB", repository.observeTargets().first().single().chartId)

        stars.requests.clear()
        assertEquals(0, repository.prepareAddedStars())
        assertEquals(emptyList(), stars.requests, "a prepared star is not asked for again")
    }

    @Test
    fun aPreparedStarIsAskedForAgainAfter60DaysAndKeptMeanwhile() = runTest {
        val stars = FakeStars(mutableMapOf("vsx7" to { PreparedStarReply.Ready(starFile("vsx7")) }))
        val network = FakeNetwork({ sample }, { NetworkVariableFile(1, "2026-10-18", listOf(variable(7, "DY Peg"))) })
        val clock = FixedClock(Instant.parse("2027-01-15T00:00:00Z"))
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), stars, clock)
        repository.refreshVariableList()
        repository.addVariable("vsx7")

        clock.now += 60.days
        stars.replies["vsx7"] = { throw IOException("offline") }
        assertEquals(0, repository.prepareAddedStars(), "a refresh that fails is not pending")
        assertEquals("X55555AB", repository.observeTarget("vsx7").first()?.chartId)

        stars.replies["vsx7"] = { PreparedStarReply.Ready(starFile("vsx7", fetchedAt = "2027-03-16", chartId = "X66666CD")) }
        repository.prepareAddedStars()
        assertEquals("X66666CD", repository.observeTarget("vsx7").first()?.chartId)
        assertEquals(1, repository.observeComparisonStars("vsx7").first().size, "replaced, not added to")
    }

    @Test
    fun preparedComparisonStarsSurviveARefreshOfThePublishedTargets() = runTest {
        val stars = FakeStars(mutableMapOf("vsx7" to { PreparedStarReply.Ready(starFile("vsx7")) }))
        val network = FakeNetwork({ sample }, { NetworkVariableFile(1, "2026-10-18", listOf(variable(7, "DY Peg"))) })
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), stars)
        repository.refreshVariableList()
        repository.addVariable("vsx7")

        repository.refresh()
        assertEquals(1, repository.observeComparisonStars("vsx7").first().size)
        assertEquals("109", repository.observeComparisonStars("mpuma").first().single().label)
    }

    @Test
    fun offlineOrUnknownStarsAreHandled() = runTest {
        val stars = FakeStars(mutableMapOf("vsx7" to { throw IOException("offline") }))
        val network = FakeNetwork({ sample }, { NetworkVariableFile(1, "2026-10-18", listOf(variable(7, "DY Peg"))) })
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao(), InMemoryVariableDao(), InMemoryPreparedDao(), stars)
        repository.refreshVariableList()

        repository.addVariable("vsx7")
        assertEquals(listOf("vsx7"), repository.observeAddedIds().first().toList(), "added even offline")
        assertEquals(1, repository.prepareAddedStars(), "tried again later")
    }
}
