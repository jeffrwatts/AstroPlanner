package com.jeffrwatts.astroplanner.jupiter.data

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.jupiter.data.local.RedSpotDao
import com.jeffrwatts.astroplanner.jupiter.data.local.RedSpotEntity
import com.jeffrwatts.astroplanner.jupiter.data.network.JupiterFeedNetworkDataSource
import com.jeffrwatts.astroplanner.jupiter.data.network.NetworkJupiterFeed
import com.jeffrwatts.astroplanner.jupiter.data.network.NetworkRedSpot
import com.jeffrwatts.astroplanner.jupiter.model.RedSpot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class OfflineFirstRedSpotRepositoryTest {

    private val network = FakeJupiterFeedNetworkDataSource()
    private val dao = FakeRedSpotDao()
    private val repository = OfflineFirstRedSpotRepository(network, dao)

    @Test
    fun usesTheBuiltInPositionUntilTheFirstFetch() = runTest {
        assertEquals(RedSpot.Default, repository.observeRedSpot().first())
    }

    @Test
    fun refreshStoresThePosition() = runTest {
        network.result = { NetworkJupiterFeed(NetworkRedSpot(120.5, "2026-09-15", -0.5)) }

        val result = repository.refresh()

        assertEquals(RefreshResult.Success(itemCount = 1), result)
        assertEquals(RedSpot(120.5, LocalDate(2026, 9, 15), -0.5), repository.observeRedSpot().first())
    }

    @Test
    fun networkFailureKeepsTheStoredPosition() = runTest {
        network.result = { NetworkJupiterFeed(NetworkRedSpot(120.5, "2026-09-15", -0.5)) }
        repository.refresh()
        network.result = { throw IOException("offline") }

        assertEquals(RefreshResult.Failure(RefreshError.NETWORK), repository.refresh())
        assertEquals(120.5, repository.observeRedSpot().first().systemIILongitudeDegrees)
    }

    @Test
    fun unreadableFeedIsInvalidDataAndKeepsTheBuiltInPosition() = runTest {
        network.result = { throw SerializationException("bad json") }

        assertEquals(RefreshResult.Failure(RefreshError.INVALID_DATA), repository.refresh())
        assertEquals(RedSpot.Default, repository.observeRedSpot().first())
    }

    @Test
    fun unreadableDateIsInvalidDataAndKeepsTheStoredPosition() = runTest {
        network.result = { NetworkJupiterFeed(NetworkRedSpot(120.5, "last June", -0.5)) }

        assertEquals(RefreshResult.Failure(RefreshError.INVALID_DATA), repository.refresh())
        assertEquals(RedSpot.Default, repository.observeRedSpot().first())
    }

    @Test
    fun longitudeDriftsFromTheEpochAndWrapsAround() {
        val spot = RedSpot.Default

        // The owner's check: the feed's starting values put the spot at about 102.8° on Dec 23 2026.
        assertEquals(102.8, spot.longitudeAt(Instant.parse("2026-12-23T15:33:29Z")), 0.1)
        assertEquals(91.0, spot.longitudeAt(Instant.parse("2026-06-01T00:00:00Z")), 1e-9)
        assertEquals(359.0, RedSpot(359.0, LocalDate(2026, 6, 1), 1.0).longitudeAt(Instant.parse("2026-06-01T00:00:00Z")), 1e-9)
        assertEquals(1.0, RedSpot(359.0, LocalDate(2026, 6, 1), 2.0).longitudeAt(Instant.parse("2026-07-01T10:30:00Z")), 0.1)
    }
}

private class FakeJupiterFeedNetworkDataSource : JupiterFeedNetworkDataSource {
    var result: () -> NetworkJupiterFeed = { error("no feed") }
    override suspend fun fetchFeed() = result()
}

private class FakeRedSpotDao : RedSpotDao {
    private val row = MutableStateFlow<RedSpotEntity?>(null)
    override fun observe(): Flow<RedSpotEntity?> = row
    override suspend fun save(entity: RedSpotEntity) {
        row.value = entity
    }
}
