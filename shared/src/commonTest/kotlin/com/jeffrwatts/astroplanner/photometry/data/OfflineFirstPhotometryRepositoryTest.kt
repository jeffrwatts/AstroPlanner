package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.local.ComparisonStarEntity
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

    private class FakeNetwork(var result: () -> List<NetworkPhotometryTarget>) : PhotometryNetworkDataSource {
        override suspend fun fetchTargets() = result()
    }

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
        val repository = OfflineFirstPhotometryRepository(FakeNetwork { sample }, InMemoryDao())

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
        val network = FakeNetwork { sample }
        val repository = OfflineFirstPhotometryRepository(network, InMemoryDao())
        repository.refresh()
        network.result = { throw IOException("offline") }

        assertEquals(RefreshResult.Failure(RefreshError.NETWORK), repository.refresh())
        assertEquals(2, repository.observeTargets().first().size)
    }

    @Test
    fun kindsThisAppDoesNotKnowAreSkipped() = runTest {
        val repository = OfflineFirstPhotometryRepository(FakeNetwork { sample + sample[0].copy(id = "future", kind = "exoplanet") }, InMemoryDao())

        repository.refresh()

        assertEquals(listOf("mpuma", "sa98"), repository.observeTargets().first().map { it.id })
    }
}
