package com.jeffrwatts.astroplanner.photometry.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * What the backend prepared for a star of the variable list (backend `specs/photometry-stars-v1.md`):
 * its AAVSO chart. Kept apart from the published targets, whose refresh replaces their tables whole.
 */
@Entity(tableName = "prepared_stars")
internal data class PreparedStarEntity(
    @PrimaryKey val starId: String,
    val chartId: String,
    val auid: String?,
    /** The day (ISO, UTC) the backend last fetched the comparison stars from VSP. */
    val fetchedAt: String,
)

/** A comparison star of a prepared star's chart. */
@Entity(tableName = "prepared_comparison_stars", primaryKeys = ["starId", "auid"])
internal data class PreparedComparisonStarEntity(
    val starId: String,
    val auid: String,
    val raHours: Double,
    val decDegrees: Double,
    val label: String,
    /** A JSON array of `{band, mag, error}`, as for the published targets. */
    val bandsJson: String,
    /** Brightest first by V. */
    val position: Int,
)

@Dao
internal interface PreparedStarDao {
    @Query("SELECT * FROM prepared_stars WHERE starId = :starId")
    fun observeStar(starId: String): Flow<PreparedStarEntity?>

    @Query("SELECT * FROM prepared_stars")
    fun observeStars(): Flow<List<PreparedStarEntity>>

    @Query("SELECT * FROM prepared_stars")
    suspend fun stars(): List<PreparedStarEntity>

    @Query("SELECT * FROM prepared_comparison_stars WHERE starId = :starId ORDER BY position")
    fun observeComparisonStars(starId: String): Flow<List<PreparedComparisonStarEntity>>

    @Upsert
    suspend fun upsertStar(star: PreparedStarEntity)

    @Query("DELETE FROM prepared_comparison_stars WHERE starId = :starId")
    suspend fun deleteComparisonStars(starId: String)

    @Insert
    suspend fun insertComparisonStars(stars: List<PreparedComparisonStarEntity>)

    /** Replaces one star's chart atomically. */
    @Transaction
    suspend fun replace(star: PreparedStarEntity, comparisons: List<PreparedComparisonStarEntity>) {
        deleteComparisonStars(star.starId)
        upsertStar(star)
        insertComparisonStars(comparisons)
    }
}
