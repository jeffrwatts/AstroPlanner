package com.jeffrwatts.astroplanner.deepsky.data

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.network.DeepSkyObjectNetworkDataSource
import com.jeffrwatts.astroplanner.deepsky.data.network.NetworkDeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

/**
 * Reads always come from the database; [refresh] writes network data into it.
 *
 * Expected failures (no connectivity, error status, unreadable feed) are mapped to
 * [RefreshError] here, at the data-layer boundary. Anything else is a bug and is left to
 * propagate so crash reporting sees it.
 */
internal class OfflineFirstDeepSkyObjectRepository(
    private val network: DeepSkyObjectNetworkDataSource,
    private val dao: DeepSkyObjectDao,
) : DeepSkyObjectRepository {

    override fun observeDeepSkyObjects(): Flow<List<DeepSkyObject>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun refresh(): RefreshResult {
        val objects: List<NetworkDeepSkyObject> = try {
            network.fetchDeepSkyObjects()
        } catch (e: IOException) {
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ResponseException) {
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ContentConvertException) {
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        } catch (e: SerializationException) {
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        }
        dao.replaceAll(objects.map { it.toEntity() })
        return RefreshResult.Success(objects.size)
    }
}
