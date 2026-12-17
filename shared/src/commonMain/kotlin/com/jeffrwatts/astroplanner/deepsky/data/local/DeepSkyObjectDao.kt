package com.jeffrwatts.astroplanner.deepsky.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Reads and writes the cached deep-sky objects in the local database. */
@Dao
internal interface DeepSkyObjectDao {
    @Query("SELECT * FROM deep_sky_objects ORDER BY displayName COLLATE NOCASE")
    fun observeAll(): Flow<List<DeepSkyObjectEntity>>

    @Insert
    suspend fun insertAll(entities: List<DeepSkyObjectEntity>)

    @Query("DELETE FROM deep_sky_objects")
    suspend fun deleteAll()

    /** Swaps the whole set atomically, so observers never see a partial or empty list. */
    @Transaction
    suspend fun replaceAll(entities: List<DeepSkyObjectEntity>) {
        deleteAll()
        insertAll(entities)
    }
}
