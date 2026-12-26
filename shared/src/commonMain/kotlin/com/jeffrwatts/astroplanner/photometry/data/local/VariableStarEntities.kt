package com.jeffrwatts.astroplanner.photometry.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * A star of the published variable list (AstroPlannerBackend `specs/variables-v1.md`), kept so it
 * can be searched offline. A cache: replaced whole when a new list is downloaded.
 */
@Entity(tableName = "variable_stars")
internal data class VariableStarEntity(
    /** `vsx<oid>`. */
    @PrimaryKey val starId: String,
    val vsxOid: Long,
    val displayName: String,
    /** [displayName] normalised for matching (see `variableSearchKey`). */
    val searchKey: String,
    val raHours: Double,
    val decDegrees: Double,
    val variableType: String,
    val magnitudeBright: Double,
    val magnitudeFaint: Double?,
    val magnitudeBand: String?,
    val periodDays: Double,
    val periodUncertaintyDays: Double,
    val epochHjd: Double,
    /** `max` or `min`. */
    val epochKind: String,
)

/** A variable from the list that the user added to their Photometry tab. User data, never replaced by a download. */
@Entity(tableName = "added_variables")
internal data class AddedVariableEntity(
    @PrimaryKey val starId: String,
    val addedAtEpochMillis: Long,
)

/** Which list release is cached and when it was downloaded; one row. */
@Entity(tableName = "variable_list_info")
internal data class VariableListInfoEntity(
    @PrimaryKey val id: Int = 0,
    val vsxVersion: String,
    val downloadedAtEpochMillis: Long,
)

@Dao
internal interface VariableStarDao {
    /**
     * Stars whose [VariableStarEntity.searchKey] contains [key]: those starting with it first, then
     * shorter names, so "mpuma" puts MP UMa above longer matches.
     */
    @Query(
        """SELECT * FROM variable_stars WHERE searchKey LIKE '%' || :key || '%'
           ORDER BY CASE WHEN searchKey LIKE :key || '%' THEN 0 ELSE 1 END, length(searchKey), searchKey
           LIMIT :limit""",
    )
    suspend fun search(key: String, limit: Int): List<VariableStarEntity>

    @Query("SELECT * FROM variable_stars WHERE starId = :starId")
    fun observeStar(starId: String): Flow<VariableStarEntity?>

    /** The added stars that are in the list, in the order they were added. */
    @Query("SELECT v.* FROM variable_stars v JOIN added_variables a ON a.starId = v.starId ORDER BY a.addedAtEpochMillis")
    fun observeAddedStars(): Flow<List<VariableStarEntity>>

    @Query("SELECT starId FROM added_variables")
    fun observeAddedIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAdded(added: AddedVariableEntity)

    @Query("DELETE FROM added_variables WHERE starId = :starId")
    suspend fun deleteAdded(starId: String)

    @Query("SELECT * FROM variable_list_info WHERE id = 0")
    suspend fun info(): VariableListInfoEntity?

    @Query("SELECT COUNT(*) FROM variable_stars")
    suspend fun count(): Int

    @Insert
    suspend fun insertStars(stars: List<VariableStarEntity>)

    @Query("DELETE FROM variable_stars")
    suspend fun deleteStars()

    @Upsert
    suspend fun upsertInfo(info: VariableListInfoEntity)

    /** Swaps the list atomically, so a search never sees a partial one. Added stars are kept. */
    @Transaction
    suspend fun replaceList(stars: List<VariableStarEntity>, info: VariableListInfoEntity) {
        deleteStars()
        insertStars(stars)
        upsertInfo(info)
    }
}
