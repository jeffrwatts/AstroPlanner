package com.jeffrwatts.astroplanner.deepsky.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Reads and writes the user's saved objects. */
@Dao
internal interface CustomObjectDao {
    @Query("SELECT * FROM custom_objects ORDER BY displayName COLLATE NOCASE")
    fun observeAll(): Flow<List<CustomObjectEntity>>

    /** Saving the same object again replaces it (a new name, for instance). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomObjectEntity)

    @Query("DELETE FROM custom_objects WHERE objectId = :objectId")
    suspend fun delete(objectId: String)
}
