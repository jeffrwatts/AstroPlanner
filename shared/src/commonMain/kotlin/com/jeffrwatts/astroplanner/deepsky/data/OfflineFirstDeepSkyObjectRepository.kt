package com.jeffrwatts.astroplanner.deepsky.data

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.reportDownloadFailure
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectEntity
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.network.DeepSkyObjectNetworkDataSource
import com.jeffrwatts.astroplanner.deepsky.data.network.NetworkDeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.flow.Flow
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.time.Clock

/**
 * Reads always come from the database; [refresh] writes network data into it.
 *
 * Expected failures (no connectivity, error status, unreadable feed) are mapped to
 * [RefreshError] here, at the data-layer boundary. Anything else is a bug and is left to
 * propagate so crash reporting sees it.
 */
internal class OfflineFirstDeepSkyObjectRepository(
    private val network: DeepSkyObjectNetworkDataSource,
    private val dao: DeepSkyObjectDao,
    private val customDao: CustomObjectDao,
    private val dispatchers: AppDispatchers,
    private val clock: Clock = Clock.System,
    private val errors: ErrorReporter = ErrorReporter { },
) : DeepSkyObjectRepository {

    override fun observeDeepSkyObjects(): Flow<List<DeepSkyObject>> =
        combine(dao.observeAll(), customDao.observeAll()) { catalog, custom ->
            (catalog.map { it.toDomain() } + custom.map { it.toDomain() }).sortedBy { it.name.lowercase() }
        }.flowOn(dispatchers.default)

    override suspend fun saveCustomObject(found: FoundObject, name: String): String {
        val id = customObjectId(found.designation)
        val now = clock.now().toEpochMilliseconds()
        customDao.upsert(
            CustomObjectEntity(
                objectId = id,
                displayName = name.trim().ifEmpty { found.designation },
                designation = found.designation,
                raHours = found.rightAscensionHours,
                decDegrees = found.declinationDegrees,
                type = found.type.name.lowercase(),
                subType = found.subType,
                constellation = found.constellation,
                source = found.source,
                addedAtEpochMillis = now,
                frameArcmin = found.frameArcmin,
                updatedAtEpochMillis = now,
            ),
        )
        return id
    }

    override suspend fun removeCustomObject(objectId: String) {
        if (objectId.startsWith(CUSTOM_ID_PREFIX)) customDao.delete(objectId)
    }

    override suspend fun refresh(): RefreshResult {
        val objects: List<NetworkDeepSkyObject> = try {
            network.fetchDeepSkyObjects()
        } catch (e: IOException) {
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ResponseException) {
            errors.reportDownloadFailure("feed.catalog", e)
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ContentConvertException) {
            errors.reportDownloadFailure("feed.catalog", e)
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        } catch (e: SerializationException) {
            errors.reportDownloadFailure("feed.catalog", e)
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        }
        dao.replaceAll(withContext(dispatchers.default) { objects.map { it.toEntity() } })
        return RefreshResult.Success(objects.size)
    }
}

internal const val CUSTOM_ID_PREFIX = "custom-"

/** `custom-` and the designation in lowercase letters and digits: "UGC 1810" → `custom-ugc1810`. */
internal fun customObjectId(designation: String): String =
    CUSTOM_ID_PREFIX + designation.lowercase().filter { it.isLetterOrDigit() || it == '+' || it == '-' }
