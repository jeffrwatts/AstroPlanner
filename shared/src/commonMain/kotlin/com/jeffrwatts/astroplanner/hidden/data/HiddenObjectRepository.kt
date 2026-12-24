package com.jeffrwatts.astroplanner.hidden.data

import com.jeffrwatts.astroplanner.hidden.data.local.HiddenObjectDao
import com.jeffrwatts.astroplanner.hidden.data.local.HiddenObjectEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.Instant

/** An object the user hid, and when. */
data class HiddenObject(val objectId: String, val hiddenAt: Instant)

/**
 * Objects the user decided are not worth keeping in their lists (ADR 0027). Everything shows
 * until hidden; hiding is undone one object at a time or all at once.
 */
interface HiddenObjectRepository {
    /** Hidden objects, most recently hidden first. */
    fun observeHidden(): Flow<List<HiddenObject>>

    /** The ids alone, for filtering a list. */
    fun observeHiddenIds(): Flow<Set<String>>

    /** Hides [objectId]; hiding it again keeps the first time. */
    suspend fun hide(objectId: String)

    suspend fun unhide(objectId: String)

    suspend fun unhideAll()
}

internal class DefaultHiddenObjectRepository(
    private val dao: HiddenObjectDao,
    private val clock: Clock = Clock.System,
) : HiddenObjectRepository {

    override fun observeHidden(): Flow<List<HiddenObject>> =
        dao.observeAll().map { rows -> rows.map { HiddenObject(it.objectId, Instant.fromEpochMilliseconds(it.hiddenAtEpochMillis)) } }

    override fun observeHiddenIds(): Flow<Set<String>> = dao.observeAll().map { rows -> rows.mapTo(HashSet()) { it.objectId } }

    override suspend fun hide(objectId: String) =
        dao.insert(HiddenObjectEntity(objectId, clock.now().toEpochMilliseconds()))

    override suspend fun unhide(objectId: String) = dao.delete(objectId)

    override suspend fun unhideAll() = dao.deleteAll()
}
