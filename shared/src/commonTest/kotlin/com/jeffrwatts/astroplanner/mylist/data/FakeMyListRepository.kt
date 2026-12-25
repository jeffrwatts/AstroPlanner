package com.jeffrwatts.astroplanner.mylist.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

/** In-memory [MyListRepository] with the real one's naming rules; each add is one second after the last. */
class FakeMyListRepository : MyListRepository {
    private var tick = 0L
    private var nextId = 1L
    val items = MutableStateFlow<List<MyListItem>>(emptyList())

    override fun observeItems(): Flow<List<MyListItem>> = items.map { list -> list.sortedWith(compareByDescending<MyListItem> { it.addedAt }.thenByDescending { it.id }) }

    override fun observeObjectIds(): Flow<Set<String>> = items.map { list -> list.mapTo(HashSet()) { it.objectId } }

    override suspend fun addObject(objectId: String, name: String, equipmentSetupId: Long?): MyListSave {
        itemOf(objectId)?.let { return MyListSave.Saved(it.id) }
        return insert(objectId, name, null, equipmentSetupId, null)
    }

    override suspend fun saveFraming(objectId: String, name: String, framing: SavedFraming, equipmentSetupId: Long?): MyListSave {
        val item = itemOf(objectId) ?: return insert(objectId, name, framing, equipmentSetupId, null)
        items.value = items.value.map { if (it.id == item.id) it.copy(framing = framing, equipmentSetupId = equipmentSetupId) else it }
        return MyListSave.Saved(item.id)
    }

    override suspend fun rename(id: Long, name: String): MyListSave {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return MyListSave.NameEmpty
        if (taken(trimmed, id)) return MyListSave.NameTaken
        items.value = items.value.map { if (it.id == id) it.copy(name = trimmed) else it }
        return MyListSave.Saved(id)
    }

    override suspend fun setEquipment(id: Long, setupId: Long?) {
        items.value = items.value.map { if (it.id == id) it.copy(equipmentSetupId = setupId) else it }
    }

    override suspend fun remove(id: Long) {
        items.value = items.value.filterNot { it.id == id }
    }

    override suspend fun restore(item: MyListItem): MyListSave =
        insert(item.objectId, item.name, item.framing, item.equipmentSetupId, item.addedAt)

    private fun itemOf(objectId: String) = items.value.filter { it.objectId == objectId }.minByOrNull { it.id }

    private fun taken(name: String, exceptId: Long = 0) = items.value.any { it.id != exceptId && it.name.equals(name, ignoreCase = true) }

    private fun insert(objectId: String, name: String, framing: SavedFraming?, setupId: Long?, addedAt: Instant?): MyListSave {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return MyListSave.NameEmpty
        if (taken(trimmed)) return MyListSave.NameTaken
        val id = nextId++
        items.value += MyListItem(id, trimmed, objectId, setupId, framing, addedAt ?: Instant.fromEpochSeconds(1_700_000_000 + tick++))
        return MyListSave.Saved(id)
    }
}
