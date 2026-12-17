package com.jeffrwatts.astroplanner.catalog.data

import com.jeffrwatts.astroplanner.catalog.model.DeepSkyObject
import kotlinx.coroutines.flow.Flow

/** Access to the deep-sky object catalog. The local database is the source of truth. */
interface CatalogRepository {
    /** Emits the cached catalog, sorted by name, and again whenever it changes. */
    fun observeCatalog(): Flow<List<DeepSkyObject>>

    /** Downloads the latest catalog and replaces the cached copy. Cached data is kept on failure. */
    suspend fun refresh(): RefreshResult
}

sealed interface RefreshResult {
    data class Success(val objectCount: Int) : RefreshResult
    data class Failure(val error: CatalogError) : RefreshResult
}

enum class CatalogError {
    /** The feed could not be reached or returned an error status. */
    NETWORK,

    /** The feed was reached but its contents could not be read. */
    INVALID_DATA,
}
