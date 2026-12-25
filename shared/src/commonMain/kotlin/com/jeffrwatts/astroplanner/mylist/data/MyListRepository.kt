package com.jeffrwatts.astroplanner.mylist.data

import com.jeffrwatts.astroplanner.mylist.data.local.FramingColumns
import com.jeffrwatts.astroplanner.mylist.data.local.MyListDao
import com.jeffrwatts.astroplanner.mylist.data.local.MyListItemEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.Instant

/** One item on My list: a saved object, with an optional equipment setup and framing. */
data class MyListItem(
    val id: Long,
    val name: String,
    val objectId: String,
    val equipmentSetupId: Long?,
    val framing: SavedFraming?,
    val addedAt: Instant,
)

/**
 * A framing as the field of view screen leaves it: the frame's centre (J2000, degrees), the
 * camera's position angle from north through east (the angle to set in capture software), and
 * the image flips.
 */
data class SavedFraming(
    val centerRaDegrees: Double,
    val centerDecDegrees: Double,
    val cameraAngleDegrees: Double,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
)

/** What saving or renaming did. */
sealed interface MyListSave {
    data class Saved(val id: Long) : MyListSave

    /** Another item already has this name (case ignored). */
    data object NameTaken : MyListSave

    /** The name is empty once trimmed. */
    data object NameEmpty : MyListSave
}

/**
 * The user's saved objects and framings (ADR 0029). Each item has a unique name; an object can
 * appear once as a saved object and any number of times as framings.
 */
interface MyListRepository {
    /** Items, most recently added first. */
    fun observeItems(): Flow<List<MyListItem>>

    /** The ids of objects with at least one item, for marking them in other lists. */
    fun observeObjectIds(): Flow<Set<String>>

    /**
     * Saves [objectId] as a plain item named [name]. If it is already saved without a framing,
     * nothing changes and the result is that item.
     */
    suspend fun addObject(objectId: String, name: String, equipmentSetupId: Long? = null): MyListSave

    /** Saves a framing of [objectId]. */
    suspend fun addFraming(objectId: String, name: String, framing: SavedFraming, equipmentSetupId: Long? = null): MyListSave

    suspend fun rename(id: Long, name: String): MyListSave

    /** Replaces a framing item's framing and setup. A plain saved object is left alone. */
    suspend fun updateFraming(id: Long, framing: SavedFraming, equipmentSetupId: Long?)

    /** Sets or clears ([setupId] null) the item's equipment setup. */
    suspend fun setEquipment(id: Long, setupId: Long?)

    suspend fun remove(id: Long)

    /**
     * Puts back an item that [remove] took away, as it was (name, setup, framing and when it was
     * added), for Undo. Fails with [MyListSave.NameTaken] if the name was reused meanwhile.
     */
    suspend fun restore(item: MyListItem): MyListSave
}

internal class DefaultMyListRepository(
    private val dao: MyListDao,
    private val clock: Clock = Clock.System,
) : MyListRepository {

    override fun observeItems(): Flow<List<MyListItem>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeObjectIds(): Flow<Set<String>> = dao.observeAll().map { rows -> rows.mapTo(HashSet()) { it.objectId } }

    override suspend fun addObject(objectId: String, name: String, equipmentSetupId: Long?): MyListSave {
        dao.plainItemId(objectId)?.let { return MyListSave.Saved(it) }
        return insert(objectId, name, null, equipmentSetupId)
    }

    override suspend fun addFraming(objectId: String, name: String, framing: SavedFraming, equipmentSetupId: Long?): MyListSave =
        insert(objectId, name, framing.toColumns(), equipmentSetupId)

    override suspend fun rename(id: Long, name: String): MyListSave {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return MyListSave.NameEmpty
        if (dao.nameTaken(trimmed, exceptId = id)) return MyListSave.NameTaken
        dao.rename(id, trimmed)
        return MyListSave.Saved(id)
    }

    override suspend fun updateFraming(id: Long, framing: SavedFraming, equipmentSetupId: Long?) = with(framing) {
        dao.updateFraming(id, centerRaDegrees, centerDecDegrees, cameraAngleDegrees, flipHorizontal, flipVertical, equipmentSetupId)
    }

    override suspend fun setEquipment(id: Long, setupId: Long?) = dao.setEquipment(id, setupId)

    override suspend fun remove(id: Long) = dao.delete(id)

    override suspend fun restore(item: MyListItem): MyListSave =
        insert(item.objectId, item.name, item.framing?.toColumns(), item.equipmentSetupId, item.addedAt)

    private suspend fun insert(
        objectId: String,
        name: String,
        framing: FramingColumns?,
        equipmentSetupId: Long?,
        addedAt: Instant = clock.now(),
    ): MyListSave {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return MyListSave.NameEmpty
        if (dao.nameTaken(trimmed)) return MyListSave.NameTaken
        val id = dao.insert(
            MyListItemEntity(
                name = trimmed,
                objectId = objectId,
                equipmentSetupId = equipmentSetupId,
                framing = framing,
                addedAtEpochMillis = addedAt.toEpochMilliseconds(),
            ),
        )
        return MyListSave.Saved(id)
    }
}

private fun MyListItemEntity.toDomain() = MyListItem(
    id = id,
    name = name,
    objectId = objectId,
    equipmentSetupId = equipmentSetupId,
    framing = framing?.let {
        SavedFraming(it.centerRaDegrees, it.centerDecDegrees, it.cameraAngleDegrees, it.flipHorizontal, it.flipVertical)
    },
    addedAt = Instant.fromEpochMilliseconds(addedAtEpochMillis),
)

private fun SavedFraming.toColumns() = FramingColumns(centerRaDegrees, centerDecDegrees, cameraAngleDegrees, flipHorizontal, flipVertical)
