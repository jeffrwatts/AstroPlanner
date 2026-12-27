package com.jeffrwatts.astroplanner.plans.data

import com.jeffrwatts.astroplanner.plans.data.local.ObjectPlanDao
import com.jeffrwatts.astroplanner.plans.data.local.ObjectPlanEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The user's plan for one object: on My list since [bookmarkedAt], imaged with an equipment setup,
 * framed in the field of view. Each part is optional and independent of the others.
 */
data class ObjectPlan(
    val objectId: String,
    val bookmarkedAt: Instant? = null,
    val equipmentSetupId: Long? = null,
    val framing: SavedFraming? = null,
) {
    val isBookmarked: Boolean get() = bookmarkedAt != null
}

/**
 * Where the camera points, as the field of view screen leaves it: the frame's centre (J2000,
 * degrees) and the camera's position angle from north through east (the angle to set in capture
 * software). This fixes the frame on the sky; how the picture is mirrored on screen does not.
 */
data class SavedFraming(
    val centerRaDegrees: Double,
    val centerDecDegrees: Double,
    val cameraAngleDegrees: Double,
)

/** The user's plans for objects (ADR 0029): bookmarks, setups and framings, one plan per object. */
interface ObjectPlanRepository {
    /** Every object with a bookmark, a setup or a framing. */
    fun observePlans(): Flow<List<ObjectPlan>>

    /** The ids of bookmarked objects, for marking them in other lists. */
    fun observeBookmarkedIds(): Flow<Set<String>>

    /** Puts the object on My list, dated [at]; Undo passes the original date back. */
    suspend fun bookmark(objectId: String, at: Instant? = null)

    /** Takes the object off My list; its setup and framing stay. */
    suspend fun removeBookmark(objectId: String)

    /** Sets or clears ([setupId] null) the object's equipment setup. */
    suspend fun setEquipment(objectId: String, setupId: Long?)

    /** Gives the object this framing, and [setupId] as its setup unless that is null. */
    suspend fun saveFraming(objectId: String, framing: SavedFraming, setupId: Long?)

    /** Back to the default framing: centred on the object, camera angle 0. */
    suspend fun clearFraming(objectId: String)

    /** Forgets everything about the object, for one the user deleted. */
    suspend fun forget(objectId: String)
}

internal class DefaultObjectPlanRepository(
    private val dao: ObjectPlanDao,
    private val clock: Clock = Clock.System,
) : ObjectPlanRepository {

    override fun observePlans(): Flow<List<ObjectPlan>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeBookmarkedIds(): Flow<Set<String>> =
        dao.observeAll().map { rows -> rows.filter { it.bookmarkedAtEpochMillis != null }.mapTo(HashSet()) { it.objectId } }

    override suspend fun bookmark(objectId: String, at: Instant?) =
        dao.setBookmark(objectId, (at ?: clock.now()).toEpochMilliseconds())

    override suspend fun removeBookmark(objectId: String) {
        dao.setBookmark(objectId, null)
        dao.deleteIfEmpty(objectId)
    }

    override suspend fun setEquipment(objectId: String, setupId: Long?) {
        dao.setEquipment(objectId, setupId)
        dao.deleteIfEmpty(objectId)
    }

    override suspend fun saveFraming(objectId: String, framing: SavedFraming, setupId: Long?) {
        with(framing) { dao.setFraming(objectId, centerRaDegrees, centerDecDegrees, cameraAngleDegrees) }
        setupId?.let { dao.setEquipment(objectId, it) }
    }

    override suspend fun clearFraming(objectId: String) {
        dao.setFraming(objectId, null, null, null)
        dao.deleteIfEmpty(objectId)
    }

    override suspend fun forget(objectId: String) = dao.delete(objectId)
}

private fun ObjectPlanEntity.toDomain() = ObjectPlan(
    objectId = objectId,
    bookmarkedAt = bookmarkedAtEpochMillis?.let(Instant::fromEpochMilliseconds),
    equipmentSetupId = equipmentSetupId,
    framing = framing?.let { SavedFraming(it.centerRaDegrees, it.centerDecDegrees, it.cameraAngleDegrees) },
)
