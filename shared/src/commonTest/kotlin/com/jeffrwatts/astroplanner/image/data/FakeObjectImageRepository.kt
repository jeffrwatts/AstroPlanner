package com.jeffrwatts.astroplanner.image.data

import com.jeffrwatts.astroplanner.core.data.RefreshResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory photos for ViewModel tests. */
internal class FakeObjectImageRepository(urls: Map<String, String> = emptyMap()) : ObjectImageRepository {
    val urls = MutableStateFlow(urls)
    var refreshCount = 0
        private set

    override fun observeImageUrl(objectId: String): Flow<String?> = urls.map { it[objectId] }

    override fun observeThumbnailUrls(): Flow<Map<String, String>> = urls.map { all -> all.mapValues { (_, url) -> "$url?thumb" } }

    override suspend fun refresh(): RefreshResult {
        refreshCount++
        return RefreshResult.Success(urls.value.size)
    }
}
