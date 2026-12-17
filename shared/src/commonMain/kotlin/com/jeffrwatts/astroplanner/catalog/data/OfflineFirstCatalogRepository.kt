package com.jeffrwatts.astroplanner.catalog.data

import com.jeffrwatts.astroplanner.catalog.data.local.DeepSkyObjectDao
import com.jeffrwatts.astroplanner.catalog.data.network.CatalogNetworkDataSource
import com.jeffrwatts.astroplanner.catalog.data.network.NetworkDeepSkyObject
import com.jeffrwatts.astroplanner.catalog.model.DeepSkyObject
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
 * [CatalogError] here, at the data-layer boundary. Anything else is a bug and is left to
 * propagate so crash reporting sees it.
 */
internal class OfflineFirstCatalogRepository(
    private val network: CatalogNetworkDataSource,
    private val dao: DeepSkyObjectDao,
) : CatalogRepository {

    override fun observeCatalog(): Flow<List<DeepSkyObject>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun refresh(): RefreshResult {
        val objects: List<NetworkDeepSkyObject> = try {
            network.fetchDeepSkyObjects()
        } catch (e: IOException) {
            return RefreshResult.Failure(CatalogError.NETWORK)
        } catch (e: ResponseException) {
            return RefreshResult.Failure(CatalogError.NETWORK)
        } catch (e: ContentConvertException) {
            return RefreshResult.Failure(CatalogError.INVALID_DATA)
        } catch (e: SerializationException) {
            return RefreshResult.Failure(CatalogError.INVALID_DATA)
        }
        dao.replaceAll(objects.map { it.toEntity() })
        return RefreshResult.Success(objects.size)
    }
}
