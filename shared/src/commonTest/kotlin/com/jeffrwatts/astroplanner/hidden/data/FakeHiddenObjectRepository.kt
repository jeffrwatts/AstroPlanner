package com.jeffrwatts.astroplanner.hidden.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

/** In-memory [HiddenObjectRepository]; each hide is one second after the last. */
class FakeHiddenObjectRepository(vararg hidden: String) : HiddenObjectRepository {
    private var tick = 0L
    private val rows = MutableStateFlow(hidden.map { HiddenObject(it, next()) }.reversed())

    private fun next() = Instant.fromEpochSeconds(1_700_000_000 + tick++)

    override fun observeHidden(): Flow<List<HiddenObject>> = rows

    override fun observeHiddenIds(): Flow<Set<String>> = rows.map { list -> list.mapTo(HashSet()) { it.objectId } }

    override suspend fun hide(objectId: String) {
        if (rows.value.none { it.objectId == objectId }) rows.value = listOf(HiddenObject(objectId, next())) + rows.value
    }

    override suspend fun unhide(objectId: String) {
        rows.value = rows.value.filterNot { it.objectId == objectId }
    }

    override suspend fun unhideAll() {
        rows.value = emptyList()
    }
}
