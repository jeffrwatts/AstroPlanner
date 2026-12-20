package com.jeffrwatts.astroplanner.jupiter.data

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.jupiter.data.local.RedSpotDao
import com.jeffrwatts.astroplanner.jupiter.data.local.RedSpotEntity
import com.jeffrwatts.astroplanner.jupiter.data.network.JupiterFeedNetworkDataSource
import com.jeffrwatts.astroplanner.jupiter.model.RedSpot
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

/** Where the Great Red Spot is. The local database holds the last fetched value. */
interface RedSpotRepository {
    /** Emits the stored position, or [RedSpot.Default] before the first successful fetch. */
    fun observeRedSpot(): Flow<RedSpot>

    /** Downloads the latest position and stores it. The stored value is kept on failure. */
    suspend fun refresh(): RefreshResult
}

internal class OfflineFirstRedSpotRepository(
    private val network: JupiterFeedNetworkDataSource,
    private val dao: RedSpotDao,
) : RedSpotRepository {

    override fun observeRedSpot(): Flow<RedSpot> = dao.observe().map { row ->
        row?.let { RedSpot(it.systemIILongitudeDegrees, LocalDate.parse(it.epoch), it.driftDegreesPerMonth) }
            ?: RedSpot.Default
    }

    override suspend fun refresh(): RefreshResult {
        val spot = try {
            network.fetchFeed().greatRedSpot
        } catch (e: IOException) {
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ResponseException) {
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ContentConvertException) {
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        } catch (e: SerializationException) {
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        }
        // A date the app cannot read is bad data, not a reason to lose the stored position.
        val epoch = try {
            LocalDate.parse(spot.epoch)
        } catch (e: IllegalArgumentException) {
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        }
        dao.save(RedSpotEntity(systemIILongitudeDegrees = spot.systemIILongitudeDegrees, epoch = epoch.toString(), driftDegreesPerMonth = spot.driftDegreesPerMonth))
        return RefreshResult.Success(itemCount = 1)
    }
}
