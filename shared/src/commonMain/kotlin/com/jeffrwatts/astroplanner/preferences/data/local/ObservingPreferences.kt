package com.jeffrwatts.astroplanner.preferences.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** The single row ([id] = 0) of observing preferences. Absent until the user changes one. */
@Entity(tableName = "observing_preferences")
internal data class ObservingPreferencesEntity(
    @PrimaryKey val id: Int = 0,
    val minimumAltitudeDegrees: Double,
    /** Moves on every write, so a merge can keep the newer copy (ADR 0039). */
    val updatedAtEpochMillis: Long,
)

@Dao
internal interface ObservingPreferencesDao {
    @Query("SELECT * FROM observing_preferences WHERE id = 0")
    fun observe(): Flow<ObservingPreferencesEntity?>

    @Upsert
    suspend fun upsert(preferences: ObservingPreferencesEntity)
}
