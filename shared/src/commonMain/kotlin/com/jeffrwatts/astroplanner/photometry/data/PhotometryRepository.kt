package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.local.AddedVariableEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryDao
import com.jeffrwatts.astroplanner.photometry.data.local.VariableListInfoEntity
import com.jeffrwatts.astroplanner.photometry.data.local.VariableStarDao
import com.jeffrwatts.astroplanner.photometry.data.network.PhotometryNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.photometry.model.VariableMatch
import com.jeffrwatts.astroplanner.photometry.model.typeLabel
import com.jeffrwatts.astroplanner.photometry.model.variableSearchKey
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/**
 * The Photometry tab's targets and their comparison stars, and the variable list the user searches
 * to add more (backend ADR 0008). The local database is the source of truth.
 */
interface PhotometryRepository {
    /** The published targets in their order, then the variables the user added, in the order added. */
    fun observeTargets(): Flow<List<PhotometryTarget>>

    /** One target by id: a published or added one, or any star of the variable list (to preview it); null if none. */
    fun observeTarget(id: String): Flow<PhotometryTarget?>

    /** The stars of [targetId]'s AAVSO chart, brightest first by V; empty for an unknown id or a star not yet prepared. */
    fun observeComparisonStars(targetId: String): Flow<List<ComparisonStar>>

    /** The ids of the variables the user added. */
    fun observeAddedIds(): Flow<Set<String>>

    /** How many stars of the variable list are cached; 0 before the first download. */
    suspend fun cachedVariableCount(): Int

    /** Up to [limit] stars of the variable list whose name matches [query]; empty for a blank query. */
    suspend fun searchVariables(query: String, limit: Int = 50): List<VariableMatch>

    /** Adds a star of the variable list to the Photometry tab; nothing for an id already added. */
    suspend fun addVariable(id: String)

    suspend fun removeVariable(id: String)

    /** Downloads the targets and replaces the cached copy. Cached data is kept on failure. */
    suspend fun refresh(): RefreshResult

    /**
     * Downloads the variable list when none is cached or the cached one is older than [maxAge];
     * otherwise does nothing and succeeds. Added variables are kept either way.
     */
    suspend fun refreshVariableList(maxAge: Duration = VARIABLE_LIST_MAX_AGE): RefreshResult
}

/** The list changes only with a VSX release or a change to its rules, so a month is fresh enough. */
val VARIABLE_LIST_MAX_AGE = 30.days

/**
 * Reads always come from the database; the refreshes write network data into it. Expected
 * failures are mapped to [RefreshError] here, at the data-layer boundary.
 */
internal class OfflineFirstPhotometryRepository(
    private val network: PhotometryNetworkDataSource,
    private val dao: PhotometryDao,
    private val variables: VariableStarDao,
    private val clock: Clock = Clock.System,
) : PhotometryRepository {

    override fun observeTargets(): Flow<List<PhotometryTarget>> =
        combine(dao.observeTargets(), variables.observeAddedStars()) { published, added ->
            val publishedOids = published.mapNotNull { it.vsxOid }.toSet()
            published.map { it.toDomain() } + added.filter { it.vsxOid !in publishedOids }.map { it.toDomain() }
        }

    override fun observeTarget(id: String): Flow<PhotometryTarget?> =
        combine(dao.observeTargets(), variables.observeStar(id)) { published, star ->
            published.firstOrNull { it.targetId == id }?.toDomain() ?: star?.toDomain()
        }

    override fun observeComparisonStars(targetId: String): Flow<List<ComparisonStar>> =
        dao.observeComparisonStars(targetId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAddedIds(): Flow<Set<String>> = variables.observeAddedIds().map { it.toSet() }

    override suspend fun cachedVariableCount(): Int = variables.count()

    override suspend fun searchVariables(query: String, limit: Int): List<VariableMatch> {
        val key = variableSearchKey(query)
        if (key.isEmpty()) return emptyList()
        val publishedByOid = dao.observeTargets().first().filter { it.vsxOid != null }.associateBy { it.vsxOid }
        val added = variables.observeAddedIds().first().toSet()
        return variables.search(key, limit).map { star ->
            val published = publishedByOid[star.vsxOid]
            val target = star.toDomain()
            VariableMatch(
                id = published?.targetId ?: star.starId,
                name = star.displayName,
                typeLabel = target.typeLabel,
                magnitudeBright = star.magnitudeBright,
                magnitudeFaint = star.magnitudeFaint,
                magnitudeBand = star.magnitudeBand,
                periodDays = star.periodDays,
                inPhotometry = published != null || star.starId in added,
            )
        }
    }

    override suspend fun addVariable(id: String) {
        variables.insertAdded(AddedVariableEntity(id, clock.now().toEpochMilliseconds()))
    }

    override suspend fun removeVariable(id: String) {
        variables.deleteAdded(id)
    }

    override suspend fun refresh(): RefreshResult {
        val targets = try {
            network.fetchTargets().known()
        } catch (e: Exception) {
            return failureOf(e) ?: throw e
        }
        dao.replaceAll(targets.mapIndexed { i, t -> t.toEntity(i) }, targets.flatMap { it.comparisonStarEntities() })
        return RefreshResult.Success(targets.size)
    }

    override suspend fun refreshVariableList(maxAge: Duration): RefreshResult {
        val info = variables.info()
        val now = clock.now().toEpochMilliseconds()
        if (info != null && now - info.downloadedAtEpochMillis < maxAge.inWholeMilliseconds && variables.count() > 0) {
            return RefreshResult.Success(variables.count())
        }
        val file = try {
            network.fetchVariableList()
        } catch (e: Exception) {
            return failureOf(e) ?: throw e
        }
        val stars = file.variables.predictable().map { it.toEntity() }
        variables.replaceList(stars, VariableListInfoEntity(vsxVersion = file.vsxVersion, downloadedAtEpochMillis = now))
        return RefreshResult.Success(stars.size)
    }

    /** The expected failures, as the error the UI shows; null for anything else, which is a bug and rethrown. */
    private fun failureOf(e: Exception): RefreshResult.Failure? = when (e) {
        is IOException, is ResponseException -> RefreshResult.Failure(RefreshError.NETWORK)
        is ContentConvertException, is SerializationException -> RefreshResult.Failure(RefreshError.INVALID_DATA)
        else -> null
    }
}
