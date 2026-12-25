package com.jeffrwatts.astroplanner.photometry.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** A cached photometry target; the published file is the source, replaced whole on refresh. */
@Entity(tableName = "photometry_targets")
internal data class PhotometryTargetEntity(
    @androidx.room.PrimaryKey val targetId: String,
    val displayName: String,
    /** `variable` or `standard_field`. */
    val kind: String,
    val raHours: Double,
    val decDegrees: Double,
    val frameArcmin: Int,
    val auid: String?,
    val vsxOid: Long?,
    val variableType: String?,
    val magnitudeBright: Double?,
    val magnitudeFaint: Double?,
    val magnitudeBand: String?,
    val periodDays: Double?,
    val periodUncertaintyDays: Double?,
    val epochHjd: Double?,
    /** `max` or `min`. */
    val epochKind: String?,
    val chartId: String,
    /** The order of the published file. */
    val position: Int,
)

/** A star of a target's AAVSO chart. */
@Entity(tableName = "comparison_stars", primaryKeys = ["targetId", "auid"])
internal data class ComparisonStarEntity(
    val targetId: String,
    val auid: String,
    val raHours: Double,
    val decDegrees: Double,
    val label: String,
    /** The bands as published, a JSON array of `{band, mag, error}`. */
    val bandsJson: String,
    /** The order of the published file: brightest first by V. */
    val position: Int,
)

@Dao
internal interface PhotometryDao {
    @Query("SELECT * FROM photometry_targets ORDER BY position")
    fun observeTargets(): Flow<List<PhotometryTargetEntity>>

    @Query("SELECT * FROM comparison_stars WHERE targetId = :targetId ORDER BY position")
    fun observeComparisonStars(targetId: String): Flow<List<ComparisonStarEntity>>

    @Insert
    suspend fun insertTargets(targets: List<PhotometryTargetEntity>)

    @Insert
    suspend fun insertComparisonStars(stars: List<ComparisonStarEntity>)

    @Query("DELETE FROM photometry_targets")
    suspend fun deleteTargets()

    @Query("DELETE FROM comparison_stars")
    suspend fun deleteComparisonStars()

    /** Swaps everything atomically, so observers never see a partial set. */
    @Transaction
    suspend fun replaceAll(targets: List<PhotometryTargetEntity>, stars: List<ComparisonStarEntity>) {
        deleteComparisonStars()
        deleteTargets()
        insertTargets(targets)
        insertComparisonStars(stars)
    }
}
