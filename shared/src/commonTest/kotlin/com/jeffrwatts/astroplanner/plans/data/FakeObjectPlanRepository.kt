package com.jeffrwatts.astroplanner.plans.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

/** In-memory [ObjectPlanRepository] with the real one's rules; each bookmark is one second after the last. */
class FakeObjectPlanRepository : ObjectPlanRepository {
    private var tick = 0L
    val plans = MutableStateFlow<Map<String, ObjectPlan>>(emptyMap())

    override fun observePlans(): Flow<List<ObjectPlan>> = plans.map { it.values.toList() }

    override fun observeBookmarkedIds(): Flow<Set<String>> = plans.map { all -> all.values.filter { it.isBookmarked }.mapTo(HashSet()) { it.objectId } }

    override suspend fun bookmark(objectId: String, at: Instant?) =
        change(objectId) { it.copy(bookmarkedAt = at ?: Instant.fromEpochSeconds(1_700_000_000 + tick++)) }

    override suspend fun removeBookmark(objectId: String) = change(objectId) { it.copy(bookmarkedAt = null) }

    override suspend fun setEquipment(objectId: String, setupId: Long?) = change(objectId) { it.copy(equipmentSetupId = setupId) }

    override suspend fun saveFraming(objectId: String, framing: SavedFraming, setupId: Long?) =
        change(objectId) { it.copy(framing = framing, equipmentSetupId = setupId ?: it.equipmentSetupId) }

    override suspend fun clearFraming(objectId: String) = change(objectId) { it.copy(framing = null) }

    override suspend fun forget(objectId: String) {
        plans.value -= objectId
    }

    private fun change(objectId: String, edit: (ObjectPlan) -> ObjectPlan) {
        val changed = edit(plans.value[objectId] ?: ObjectPlan(objectId))
        val empty = !changed.isBookmarked && changed.equipmentSetupId == null && changed.framing == null
        plans.value = if (empty) plans.value - objectId else plans.value + (objectId to changed)
    }
}
