package com.jeffrwatts.astroplanner.deepsky.data

import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import kotlinx.coroutines.flow.Flow

/** Access to deep-sky objects. The local database is the source of truth. */
interface DeepSkyObjectRepository {
    /** Emits the cached deep-sky objects, sorted by name, and again whenever they change. */
    fun observeDeepSkyObjects(): Flow<List<DeepSkyObject>>

    /** Downloads the latest deep-sky objects and replaces the cached copy. Cached data is kept on failure. */
    suspend fun refresh(): RefreshResult
}
