package com.jeffrwatts.astroplanner.plans.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSetupEntity
import kotlinx.coroutines.flow.Flow

/**
 * The user's plan for one object (ADR 0029): bookmarked on My list, an equipment setup, a framing,
 * each optional and independent of the others. A row exists while any of them is set.
 *
 * - [objectId]: the catalog or saved object ("ngc5367", "custom-…"). Not a foreign key: catalog
 *   rows are a cache that a refresh replaces, and a plan must outlive that.
 * - [bookmarkedAtEpochMillis]: set while the object is on My list.
 * - [equipmentSetupId]: set to null if the setup is deleted.
 * - [updatedAtEpochMillis]: moves on every write, so a merge can keep the newer copy (ADR 0039).
 */
@Entity(
    tableName = "object_plans",
    indices = [Index("equipmentSetupId")],
    foreignKeys = [
        ForeignKey(
            entity = EquipmentSetupEntity::class,
            parentColumns = ["id"],
            childColumns = ["equipmentSetupId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
)
internal data class ObjectPlanEntity(
    @PrimaryKey val objectId: String,
    val bookmarkedAtEpochMillis: Long?,
    val equipmentSetupId: String?,
    @Embedded(prefix = "framing_") val framing: FramingColumns?,
    val updatedAtEpochMillis: Long,
)

/**
 * Where the camera points: the frame's centre (J2000, degrees) and its position angle from north
 * through east. Stored as the sky position itself, so a catalog update cannot move it.
 */
internal data class FramingColumns(
    val centerRaDegrees: Double,
    val centerDecDegrees: Double,
    val cameraAngleDegrees: Double,
)

/** Each write is one statement, inserting the row when it is missing; [deleteIfEmpty] tidies after a clear. */
@Dao
internal interface ObjectPlanDao {
    @Query("SELECT * FROM object_plans")
    fun observeAll(): Flow<List<ObjectPlanEntity>>

    @Query(
        "INSERT INTO object_plans (objectId, bookmarkedAtEpochMillis, updatedAtEpochMillis) VALUES (:objectId, :at, :updatedAt) " +
            "ON CONFLICT(objectId) DO UPDATE SET bookmarkedAtEpochMillis = excluded.bookmarkedAtEpochMillis, " +
            "updatedAtEpochMillis = excluded.updatedAtEpochMillis",
    )
    suspend fun setBookmark(objectId: String, at: Long?, updatedAt: Long)

    @Query(
        "INSERT INTO object_plans (objectId, equipmentSetupId, updatedAtEpochMillis) VALUES (:objectId, :setupId, :updatedAt) " +
            "ON CONFLICT(objectId) DO UPDATE SET equipmentSetupId = excluded.equipmentSetupId, " +
            "updatedAtEpochMillis = excluded.updatedAtEpochMillis",
    )
    suspend fun setEquipment(objectId: String, setupId: String?, updatedAt: Long)

    @Query(
        "INSERT INTO object_plans (objectId, framing_centerRaDegrees, framing_centerDecDegrees, framing_cameraAngleDegrees, " +
            "updatedAtEpochMillis) VALUES (:objectId, :ra, :dec, :angle, :updatedAt) " +
            "ON CONFLICT(objectId) DO UPDATE SET framing_centerRaDegrees = excluded.framing_centerRaDegrees, " +
            "framing_centerDecDegrees = excluded.framing_centerDecDegrees, framing_cameraAngleDegrees = excluded.framing_cameraAngleDegrees, " +
            "updatedAtEpochMillis = excluded.updatedAtEpochMillis",
    )
    suspend fun setFraming(objectId: String, ra: Double?, dec: Double?, angle: Double?, updatedAt: Long)

    @Query(
        "DELETE FROM object_plans WHERE objectId = :objectId AND bookmarkedAtEpochMillis IS NULL " +
            "AND equipmentSetupId IS NULL AND framing_centerRaDegrees IS NULL",
    )
    suspend fun deleteIfEmpty(objectId: String)

    @Query("DELETE FROM object_plans WHERE objectId = :objectId")
    suspend fun delete(objectId: String)
}
