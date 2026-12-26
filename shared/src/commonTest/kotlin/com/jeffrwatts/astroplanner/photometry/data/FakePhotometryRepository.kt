package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.photometry.model.VariableMatch
import com.jeffrwatts.astroplanner.photometry.model.typeLabel
import com.jeffrwatts.astroplanner.photometry.model.variableSearchKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlin.time.Duration
import kotlinx.coroutines.flow.map

class FakePhotometryRepository(
    targets: List<PhotometryTarget> = emptyList(),
    comparisonStars: Map<String, List<ComparisonStar>> = emptyMap(),
    /** The searchable variable list, as targets (ids `vsx<oid>`). */
    variableList: List<PhotometryTarget> = emptyList(),
) : PhotometryRepository {
    val targets = MutableStateFlow(targets)
    val comparisonStars = MutableStateFlow(comparisonStars)
    val variableList = MutableStateFlow(variableList)
    val added = MutableStateFlow<List<String>>(emptyList())
    var refreshCount = 0
        private set

    /** What [refreshVariableList] answers. */
    var variableListResult: RefreshResult? = null

    override fun observeTargets(): Flow<List<PhotometryTarget>> =
        combine(targets, variableList, added) { published, list, ids -> published + ids.mapNotNull { id -> list.firstOrNull { it.id == id } } }

    override fun observeTarget(id: String): Flow<PhotometryTarget?> =
        combine(targets, variableList) { published, list -> published.firstOrNull { it.id == id } ?: list.firstOrNull { it.id == id } }

    override fun observeComparisonStars(targetId: String): Flow<List<ComparisonStar>> = comparisonStars.map { it[targetId].orEmpty() }

    override fun observeAddedIds(): Flow<Set<String>> = added.map { it.toSet() }

    override suspend fun cachedVariableCount(): Int = variableList.value.size

    override suspend fun searchVariables(query: String, limit: Int): List<VariableMatch> {
        val key = variableSearchKey(query)
        if (key.isEmpty()) return emptyList()
        return variableList.value.filter { key in variableSearchKey(it.name) }.take(limit).map {
            VariableMatch(it.id, it.name, it.typeLabel, it.magnitudeBright ?: 0.0, it.magnitudeFaint, it.magnitudeBand, it.ephemeris?.periodDays ?: 0.0, it.id in added.value)
        }
    }

    /** What [prepareAddedStars] answers: how many are still being prepared. */
    var pendingStars = 0
    var prepareCount = 0
        private set

    override suspend fun addVariable(id: String) {
        if (id !in added.value) added.value += id
    }

    override suspend fun prepareAddedStars(): Int {
        prepareCount++
        return pendingStars
    }

    override suspend fun removeVariable(id: String) {
        added.value -= id
    }

    override suspend fun refresh(): RefreshResult {
        refreshCount++
        return RefreshResult.Success(targets.value.size)
    }

    override suspend fun refreshVariableList(maxAge: Duration): RefreshResult = variableListResult ?: RefreshResult.Success(variableList.value.size)
}
