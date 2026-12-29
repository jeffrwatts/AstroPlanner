package com.jeffrwatts.astroplanner.photometry.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Everything the user can add to the Photometry tab (ADR 0032; backend `specs/photometry-index-v1.md`):
 * the variable list and the standard fields. A cache, replaced whole when a new index is downloaded.
 */
@Entity(tableName = "photometry_index", indices = [Index("searchKey"), Index("kind")])
internal data class PhotometryIndexEntity(
    /** `vsx<oid>` for a variable, the field's id (`sa95`) for a standard field. */
    @PrimaryKey val targetId: String,
    /** `variable` or `standard_field`. */
    val kind: String,
    val displayName: String,
    /** [displayName] normalised for matching (see `variableSearchKey`). */
    val searchKey: String,
    val raHours: Double,
    val decDegrees: Double,
    /** The field of its hero and thumbnail pictures, in arcminutes. */
    val frameArcmin: Int,
    // Variables only.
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
)

/** Which index is cached and when it was downloaded; one row. */
@Entity(tableName = "photometry_index_info")
internal data class PhotometryIndexInfoEntity(
    @PrimaryKey val id: Int = 0,
    /** The VSX release its variables come from. */
    val vsxVersion: String,
    val downloadedAtEpochMillis: Long,
)

/**
 * A target the user added to the Photometry tab: a variable or a standard field. User data, never
 * replaced by a download. Not a foreign key to [PhotometryIndexEntity]: the index is replaced whole,
 * and that must never take the user's choices with it.
 */
@Entity(tableName = "added_targets")
internal data class AddedTargetEntity(
    @PrimaryKey val targetId: String,
    /** The tab lists targets in the order they were added. */
    val addedAtEpochMillis: Long,
    /** Moves on every write, so a merge can keep the newer copy (ADR 0039). */
    val updatedAtEpochMillis: Long,
)

/**
 * What an added target's own file adds to the index (backend `specs/photometry-stars-v1.md`): its
 * AAVSO chart. A cache, removed with the target.
 */
@Entity(
    tableName = "target_details",
    foreignKeys = [ForeignKey(AddedTargetEntity::class, ["targetId"], ["targetId"], onDelete = ForeignKey.CASCADE)],
)
internal data class TargetDetailsEntity(
    @PrimaryKey val targetId: String,
    /** The AAVSO chart the comparison stars come from, reported with each measurement. */
    val chartId: String,
    /** AAVSO Unique Identifier; null for standard fields. */
    val auid: String?,
    /** The day (ISO, UTC) the comparison stars came from VSP; the file is fetched again after [STAR_REFRESH_AGE]. */
    val fetchedAt: String,
)

/** A star of an added target's chart: a comparison star, or a field's standard. Removed with its details. */
@Entity(
    tableName = "comparison_stars",
    primaryKeys = ["targetId", "auid"],
    foreignKeys = [ForeignKey(TargetDetailsEntity::class, ["targetId"], ["targetId"], onDelete = ForeignKey.CASCADE)],
)
internal data class ComparisonStarEntity(
    val targetId: String,
    val auid: String,
    val raHours: Double,
    val decDegrees: Double,
    /** The chart label, V × 10 rounded. */
    val label: String,
    /** The bands as published, a JSON array of `{band, mag, error}`. */
    val bandsJson: String,
    /** Brightest first by V. */
    val position: Int,
)

/** An index entry with the details of its file, when it has been fetched. */
internal data class IndexEntryWithDetails(
    @androidx.room.Embedded val entry: PhotometryIndexEntity,
    val chartId: String?,
    val auid: String?,
    val fetchedAt: String?,
)

@Dao
internal interface PhotometryDao {
    /**
     * The added targets that are in the index or a campaign (`photometry_entries`), in the order added,
     * with their details when fetched.
     */
    @Query(
        """SELECT i.*, d.chartId, d.auid, d.fetchedAt FROM added_targets a
           JOIN photometry_entries i ON i.targetId = a.targetId
           LEFT JOIN target_details d ON d.targetId = a.targetId
           ORDER BY a.addedAtEpochMillis""",
    )
    fun observeAdded(): Flow<List<IndexEntryWithDetails>>

    /** One entry of the index or a campaign, added or not, with its details when fetched. */
    @Query(
        """SELECT i.*, d.chartId, d.auid, d.fetchedAt FROM photometry_entries i
           LEFT JOIN target_details d ON d.targetId = i.targetId
           WHERE i.targetId = :targetId""",
    )
    fun observeEntry(targetId: String): Flow<IndexEntryWithDetails?>

    @Query("SELECT * FROM comparison_stars WHERE targetId = :targetId ORDER BY position")
    fun observeComparisonStars(targetId: String): Flow<List<ComparisonStarEntity>>

    @Query("SELECT targetId FROM added_targets")
    fun observeAddedIds(): Flow<List<String>>

    /**
     * Entries of the index or a campaign whose [PhotometryIndexEntity.searchKey] contains [key], of [kind] when given: those
     * starting with it first, then shorter names, so "mpuma" puts MP UMa above longer matches.
     */
    @Query(
        """SELECT * FROM photometry_entries WHERE searchKey LIKE '%' || :key || '%' AND (:kind IS NULL OR kind = :kind)
           ORDER BY CASE WHEN searchKey LIKE :key || '%' THEN 0 ELSE 1 END, length(searchKey), searchKey
           LIMIT :limit""",
    )
    suspend fun search(key: String, kind: String?, limit: Int): List<PhotometryIndexEntity>

    @Query("SELECT * FROM photometry_index WHERE kind = :kind")
    suspend fun entriesOfKind(kind: String): List<PhotometryIndexEntity>

    /** Added targets and the day their file was fetched; null for one never fetched. */
    @Query("SELECT a.targetId AS targetId, i.kind AS kind, d.fetchedAt AS fetchedAt FROM added_targets a JOIN photometry_entries i ON i.targetId = a.targetId LEFT JOIN target_details d ON d.targetId = a.targetId")
    suspend fun addedFetchDates(): List<AddedFetchDate>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAdded(added: AddedTargetEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM added_targets WHERE targetId = :targetId)")
    suspend fun isAdded(targetId: String): Boolean

    /** Its details and comparison stars go with it (foreign keys). */
    @Query("DELETE FROM added_targets WHERE targetId = :targetId")
    suspend fun deleteAdded(targetId: String)

    @Query("SELECT * FROM photometry_index_info WHERE id = 0")
    suspend fun indexInfo(): PhotometryIndexInfoEntity?

    @Query("SELECT COUNT(*) FROM photometry_index")
    suspend fun indexCount(): Int

    @Insert
    suspend fun insertIndex(entries: List<PhotometryIndexEntity>)

    @Query("DELETE FROM photometry_index")
    suspend fun deleteIndex()

    @Upsert
    suspend fun upsertIndexInfo(info: PhotometryIndexInfoEntity)

    /** Swaps the index atomically, so a search never sees a partial one. Added targets are kept. */
    @Transaction
    suspend fun replaceIndex(entries: List<PhotometryIndexEntity>, info: PhotometryIndexInfoEntity) {
        deleteIndex()
        insertIndex(entries)
        upsertIndexInfo(info)
    }

    @Upsert
    suspend fun upsertDetails(details: TargetDetailsEntity)

    @Query("DELETE FROM comparison_stars WHERE targetId = :targetId")
    suspend fun deleteComparisonStars(targetId: String)

    @Insert
    suspend fun insertComparisonStars(stars: List<ComparisonStarEntity>)

    /** Replaces one added target's details and stars atomically; nothing if it was removed meanwhile. */
    @Transaction
    suspend fun replaceDetails(details: TargetDetailsEntity, stars: List<ComparisonStarEntity>) {
        if (!isAdded(details.targetId)) return
        deleteComparisonStars(details.targetId)
        upsertDetails(details)
        insertComparisonStars(stars)
    }
}

internal data class AddedFetchDate(val targetId: String, val kind: String, val fetchedAt: String?)
