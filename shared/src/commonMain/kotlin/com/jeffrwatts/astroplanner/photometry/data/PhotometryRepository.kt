package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryDao
import com.jeffrwatts.astroplanner.photometry.data.network.PhotometryNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

/** The Photometry tab's targets and their comparison stars. The local database is the source of truth. */
interface PhotometryRepository {
    /** Every target, in the published order, and again whenever a refresh changes them. */
    fun observeTargets(): Flow<List<PhotometryTarget>>

    /** The stars of [targetId]'s AAVSO chart, brightest first by V; empty for an unknown id. */
    fun observeComparisonStars(targetId: String): Flow<List<ComparisonStar>>

    /** Downloads the targets and replaces the cached copy. Cached data is kept on failure. */
    suspend fun refresh(): RefreshResult
}

/**
 * Reads always come from the database; [refresh] writes network data into it. Expected failures
 * are mapped to [RefreshError] here, at the data-layer boundary.
 */
internal class OfflineFirstPhotometryRepository(
    private val network: PhotometryNetworkDataSource,
    private val dao: PhotometryDao,
) : PhotometryRepository {

    override fun observeTargets(): Flow<List<PhotometryTarget>> = dao.observeTargets().map { rows -> rows.map { it.toDomain() } }

    override fun observeComparisonStars(targetId: String): Flow<List<ComparisonStar>> =
        dao.observeComparisonStars(targetId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun refresh(): RefreshResult {
        val targets = try {
            network.fetchTargets().known()
        } catch (e: IOException) {
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ResponseException) {
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ContentConvertException) {
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        } catch (e: SerializationException) {
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        }
        dao.replaceAll(targets.mapIndexed { i, t -> t.toEntity(i) }, targets.flatMap { it.comparisonStarEntities() })
        return RefreshResult.Success(targets.size)
    }
}
