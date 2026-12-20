package com.jeffrwatts.astroplanner.jupiter.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Reads and writes the cached Great Red Spot position in the local database. */
@Dao
internal interface RedSpotDao {
    /** Emits the stored row, or null before the first successful fetch, and again when it changes. */
    @Query("SELECT * FROM red_spot WHERE id = 1")
    fun observe(): Flow<RedSpotEntity?>

    @Upsert
    suspend fun save(entity: RedSpotEntity)
}
