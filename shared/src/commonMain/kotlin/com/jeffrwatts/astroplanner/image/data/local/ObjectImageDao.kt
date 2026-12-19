package com.jeffrwatts.astroplanner.image.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Reads and writes the cached photo list in the local database. */
@Dao
internal interface ObjectImageDao {
    @Query("SELECT * FROM object_images WHERE objectId = :objectId")
    fun observe(objectId: String): Flow<ObjectImageEntity?>

    @Query("SELECT * FROM object_images")
    fun observeAll(): Flow<List<ObjectImageEntity>>

    @Insert
    suspend fun insertAll(entities: List<ObjectImageEntity>)

    @Query("DELETE FROM object_images")
    suspend fun deleteAll()

    /** Swaps the whole set atomically, so observers never see a partial or empty list. */
    @Transaction
    suspend fun replaceAll(entities: List<ObjectImageEntity>) {
        deleteAll()
        insertAll(entities)
    }
}
