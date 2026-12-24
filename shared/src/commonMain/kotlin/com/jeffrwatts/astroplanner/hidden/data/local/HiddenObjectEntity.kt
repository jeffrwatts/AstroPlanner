package com.jeffrwatts.astroplanner.hidden.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * An object the user hid from their lists: a catalog id ("m40"), a saved object's id
 * ("custom-ugc1810") or a solar-system body ("jupiter"). User data, kept apart from the catalog
 * so a refresh never brings hidden objects back.
 */
@Entity(tableName = "hidden_objects")
internal data class HiddenObjectEntity(
    @PrimaryKey val objectId: String,
    /** When it was hidden, in epoch milliseconds; the Settings list shows the latest first. */
    val hiddenAtEpochMillis: Long,
)

@Dao
internal interface HiddenObjectDao {
    @Query("SELECT * FROM hidden_objects ORDER BY hiddenAtEpochMillis DESC")
    fun observeAll(): Flow<List<HiddenObjectEntity>>

    /** Hiding an object already hidden keeps its first time. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(hidden: HiddenObjectEntity)

    @Query("DELETE FROM hidden_objects WHERE objectId = :objectId")
    suspend fun delete(objectId: String)

    @Query("DELETE FROM hidden_objects")
    suspend fun deleteAll()
}
