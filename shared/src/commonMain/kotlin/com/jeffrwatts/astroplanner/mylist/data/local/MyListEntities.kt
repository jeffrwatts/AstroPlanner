package com.jeffrwatts.astroplanner.mylist.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSetupEntity
import kotlinx.coroutines.flow.Flow

/**
 * One item on My list (ADR 0029): an object the user saved, optionally with an equipment setup and
 * a framing.
 *
 * - [objectId]: the catalog or saved object it belongs to ("ngc5367", "custom-…"). Not a foreign
 *   key: catalog rows are a cache that a refresh replaces, and an item must outlive that.
 * - [name]: unique without regard to case.
 * - [equipmentSetupId]: set to null if the setup is deleted, so the item keeps its framing.
 * - [framing]: null for a saved object; present for a framing made in the field of view.
 */
@Entity(
    tableName = "my_list_items",
    indices = [Index("name", unique = true), Index("objectId"), Index("equipmentSetupId")],
    foreignKeys = [
        ForeignKey(
            entity = EquipmentSetupEntity::class,
            parentColumns = ["id"],
            childColumns = ["equipmentSetupId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
)
internal data class MyListItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val objectId: String,
    val equipmentSetupId: Long?,
    @Embedded(prefix = "framing_") val framing: FramingColumns?,
    val addedAtEpochMillis: Long,
)

/**
 * Where a framing points and how the camera is turned: the frame's centre (J2000, degrees), the
 * camera's position angle from north through east, and the image flips, as the field of view
 * screen shows them. Stored as the sky position itself, so a catalog update cannot move it.
 */
internal data class FramingColumns(
    val centerRaDegrees: Double,
    val centerDecDegrees: Double,
    val cameraAngleDegrees: Double,
    val flipHorizontal: Boolean,
    val flipVertical: Boolean,
)

@Dao
internal interface MyListDao {
    @Query("SELECT * FROM my_list_items ORDER BY addedAtEpochMillis DESC, id DESC")
    fun observeAll(): Flow<List<MyListItemEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM my_list_items WHERE name = :name AND id != :exceptId)")
    suspend fun nameTaken(name: String, exceptId: Long = 0): Boolean

    /** The item saving [objectId] without a framing, if there is one. */
    @Query("SELECT id FROM my_list_items WHERE objectId = :objectId AND framing_centerRaDegrees IS NULL LIMIT 1")
    suspend fun plainItemId(objectId: String): Long?

    @Insert
    suspend fun insert(item: MyListItemEntity): Long

    @Query("UPDATE my_list_items SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE my_list_items SET equipmentSetupId = :setupId WHERE id = :id")
    suspend fun setEquipment(id: Long, setupId: Long?)

    @Query(
        "UPDATE my_list_items SET framing_centerRaDegrees = :ra, framing_centerDecDegrees = :dec, " +
            "framing_cameraAngleDegrees = :angle, framing_flipHorizontal = :flipHorizontal, " +
            "framing_flipVertical = :flipVertical, equipmentSetupId = :setupId " +
            "WHERE id = :id AND framing_centerRaDegrees IS NOT NULL",
    )
    suspend fun updateFraming(id: Long, ra: Double, dec: Double, angle: Double, flipHorizontal: Boolean, flipVertical: Boolean, setupId: Long?)

    @Query("DELETE FROM my_list_items WHERE id = :id")
    suspend fun delete(id: Long)
}
