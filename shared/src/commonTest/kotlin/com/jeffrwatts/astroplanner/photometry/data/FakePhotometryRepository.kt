package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakePhotometryRepository(
    targets: List<PhotometryTarget> = emptyList(),
    comparisonStars: Map<String, List<ComparisonStar>> = emptyMap(),
) : PhotometryRepository {
    val targets = MutableStateFlow(targets)
    val comparisonStars = MutableStateFlow(comparisonStars)
    var refreshCount = 0
        private set

    override fun observeTargets(): Flow<List<PhotometryTarget>> = targets

    override fun observeComparisonStars(targetId: String): Flow<List<ComparisonStar>> = comparisonStars.map { it[targetId].orEmpty() }

    override suspend fun refresh(): RefreshResult {
        refreshCount++
        return RefreshResult.Success(targets.value.size)
    }
}
