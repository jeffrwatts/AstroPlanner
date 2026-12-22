package com.jeffrwatts.astroplanner.deepsky.data

import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import kotlinx.coroutines.flow.Flow

/** Access to deep-sky objects. The local database is the source of truth. */
interface DeepSkyObjectRepository {
    /**
     * Emits the catalog objects and the user's saved objects together, sorted by name, and again
     * whenever either changes.
     */
    fun observeDeepSkyObjects(): Flow<List<DeepSkyObject>>

    /** Downloads the latest deep-sky objects and replaces the cached copy. Cached data is kept on failure. */
    suspend fun refresh(): RefreshResult

    /** Saves a looked-up object under [name]; returns its id. Saving the same object again renames it. */
    suspend fun saveCustomObject(found: FoundObject, name: String): String

    /** Removes a saved object. Catalog objects can't be removed; ids that aren't saved are ignored. */
    suspend fun removeCustomObject(objectId: String)
}
