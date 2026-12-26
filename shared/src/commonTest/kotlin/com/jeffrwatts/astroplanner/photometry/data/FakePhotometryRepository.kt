package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.PendingState
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.photometry.model.TargetMatch
import com.jeffrwatts.astroplanner.photometry.model.typeLabel
import com.jeffrwatts.astroplanner.photometry.model.variableSearchKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlin.time.Duration

/** The index and the added targets in memory. */
class FakePhotometryRepository(
    /** Targets already added, in order; they are in the index too. */
    targets: List<PhotometryTarget> = emptyList(),
    comparisonStars: Map<String, List<ComparisonStar>> = emptyMap(),
    /** The rest of the index: entries that can be added. */
    index: List<PhotometryTarget> = emptyList(),
) : PhotometryRepository {
    val targets = MutableStateFlow(targets)
    val index = MutableStateFlow(index)
    val comparisonStars = MutableStateFlow(comparisonStars)
    /** Ids added through [add], after [targets]. */
    val added = MutableStateFlow<List<String>>(emptyList())

    private fun all() = targets.value + index.value
    var refreshCount = 0
        private set

    /** What [refresh] answers. */
    var refreshResult: RefreshResult? = null

    override fun observeTargets(): Flow<List<PhotometryTarget>> =
        combine(targets, index, added) { t, i, ids -> t + ids.mapNotNull { id -> i.firstOrNull { it.id == id } } }

    override fun observeTarget(id: String): Flow<PhotometryTarget?> =
        combine(targets, index) { t, i -> (t + i).firstOrNull { it.id == id } }

    override fun observeComparisonStars(targetId: String): Flow<List<ComparisonStar>> = comparisonStars.map { it[targetId].orEmpty() }

    override fun observeAddedIds(): Flow<Set<String>> = combine(targets, added) { t, ids -> t.map { it.id }.toSet() + ids }

    override suspend fun cachedIndexCount(): Int = all().size

    override suspend fun search(query: String, kind: PhotometryKind?, limit: Int): List<TargetMatch> {
        val key = variableSearchKey(query)
        if (key.isEmpty()) return emptyList()
        val addedIds = targets.value.map { it.id } + added.value
        return all().filter { key in variableSearchKey(it.name) && (kind == null || it.kind == kind) }.take(limit).map {
            TargetMatch(it.id, it.name, it.kind, it.typeLabel, summary = "", inPhotometry = it.id in addedIds)
        }
    }

    override suspend fun standardFields(): List<PhotometryTarget> = all().filter { it.kind == PhotometryKind.STANDARD_FIELD }

    var addCount = 0
        private set

    override suspend fun add(id: String) {
        addCount++
        if (id !in added.value && targets.value.none { it.id == id } && index.value.any { it.id == id }) added.value += id
    }

    override suspend fun remove(id: String) {
        added.value -= id
        targets.value = targets.value.filter { it.id != id }
    }

    override suspend fun refresh(maxIndexAge: Duration): RefreshResult {
        refreshCount++
        return refreshResult ?: RefreshResult.Success(0)
    }

    val pending = MutableStateFlow<Map<String, PendingState>>(emptyMap())

    /** The ids each [fetchPending] call asked for (null for all). */
    val fetchPendingCalls = mutableListOf<Set<String>?>()

    /** What [fetchPending] answers: true when nothing is left waiting. */
    var fetchPendingResult = true

    override fun observePending(): Flow<Map<String, PendingState>> = pending

    override suspend fun fetchPending(ids: Set<String>?): Boolean {
        fetchPendingCalls += ids
        return fetchPendingResult
    }
}
