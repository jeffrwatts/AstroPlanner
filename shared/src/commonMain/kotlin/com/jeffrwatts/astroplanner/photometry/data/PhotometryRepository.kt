package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.local.AddedVariableEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryDao
import com.jeffrwatts.astroplanner.photometry.data.local.VariableListInfoEntity
import com.jeffrwatts.astroplanner.photometry.data.local.VariableStarDao
import com.jeffrwatts.astroplanner.photometry.data.network.PhotometryNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.data.network.PreparedStarNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.data.network.PreparedStarReply
import com.jeffrwatts.astroplanner.photometry.data.local.PreparedStarDao
import io.ktor.http.HttpStatusCode
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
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

    /**
     * Adds a star of the variable list to the Photometry tab (nothing for an id already added) and
     * asks the backend for its comparison stars; [prepareAddedStars] picks up what isn't ready yet.
     */
    suspend fun addVariable(id: String)

    /**
     * Asks the backend for each added star that has no comparison stars yet, or whose copy is older
     * than [STAR_REFRESH_AGE], and stores what is ready. Returns how many are still being prepared.
     */
    suspend fun prepareAddedStars(): Int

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

/** The backend refreshes a star's comparison stars after 60 days; a phone asks again after as long. */
val STAR_REFRESH_AGE = 60.days

/**
 * Reads always come from the database; the refreshes write network data into it. Expected
 * failures are mapped to [RefreshError] here, at the data-layer boundary.
 */
internal class OfflineFirstPhotometryRepository(
    private val network: PhotometryNetworkDataSource,
    private val dao: PhotometryDao,
    private val variables: VariableStarDao,
    private val prepared: PreparedStarDao,
    private val stars: PreparedStarNetworkDataSource,
    private val clock: Clock = Clock.System,
) : PhotometryRepository {

    override fun observeTargets(): Flow<List<PhotometryTarget>> =
        combine(dao.observeTargets(), variables.observeAddedStars(), prepared.observeStars()) { published, added, charts ->
            val publishedOids = published.mapNotNull { it.vsxOid }.toSet()
            val chartOf = charts.associateBy { it.starId }
            published.map { it.toDomain() } + added.filter { it.vsxOid !in publishedOids }.map { it.toDomain(chartOf[it.starId]) }
        }

    override fun observeTarget(id: String): Flow<PhotometryTarget?> =
        combine(dao.observeTargets(), variables.observeStar(id), prepared.observeStar(id)) { published, star, chart ->
            published.firstOrNull { it.targetId == id }?.toDomain() ?: star?.toDomain(chart)
        }

    /** Ids never overlap: published targets have their own, list stars are `vsx<oid>`. */
    override fun observeComparisonStars(targetId: String): Flow<List<ComparisonStar>> =
        combine(dao.observeComparisonStars(targetId), prepared.observeComparisonStars(targetId)) { published, list ->
            published.map { it.toDomain() } + list.map { it.toDomain() }
        }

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
        prepare(id)
    }

    override suspend fun prepareAddedStars(): Int {
        val charts = prepared.stars().associateBy { it.starId }
        val today = clock.now().toLocalDateTime(TimeZone.UTC).date
        val due = variables.observeAddedIds().first().filter { id ->
            val chart = charts[id] ?: return@filter true
            val fetched = runCatching { LocalDate.parse(chart.fetchedAt) }.getOrNull() ?: return@filter true
            fetched.daysUntil(today) >= STAR_REFRESH_AGE.inWholeDays
        }
        // Only stars never prepared count as pending; a refresh shows the copy it has meanwhile.
        return due.count { id -> !prepare(id) && id !in charts }
    }

    /**
     * True when the star's chart is stored; false while the backend prepares it, or when it can't be
     * reached (tried again on the next pass). A star the backend doesn't know is not retried.
     */
    private suspend fun prepare(id: String): Boolean {
        val reply = try {
            stars.requestStar(id)
        } catch (e: ResponseException) {
            return e.response.status == HttpStatusCode.NotFound
        } catch (e: Exception) {
            if (failureOf(e) == null) throw e
            return false
        }
        return when (reply) {
            is PreparedStarReply.Preparing -> false
            is PreparedStarReply.Ready -> {
                val file = reply.file
                if (file.star.id == id) prepared.replace(file.toEntity(), file.comparisonEntities())
                true
            }
        }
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
