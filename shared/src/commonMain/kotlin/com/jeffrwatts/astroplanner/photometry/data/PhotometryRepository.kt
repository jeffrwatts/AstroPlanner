package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import com.jeffrwatts.astroplanner.core.crashreporting.downloadFailureReason
import com.jeffrwatts.astroplanner.core.crashreporting.reportDownloadFailure
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.photometry.data.local.AddedTargetEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryDao
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryIndexInfoEntity
import com.jeffrwatts.astroplanner.photometry.data.network.PhotometryNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.data.network.PreparationAnswer
import com.jeffrwatts.astroplanner.photometry.data.network.PreparationNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.PendingState
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.photometry.model.TargetMatch
import com.jeffrwatts.astroplanner.photometry.model.typeLabel
import com.jeffrwatts.astroplanner.photometry.model.variableSearchKey
import com.jeffrwatts.astroplanner.photometry.model.variableSummary
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The Photometry tab (ADR 0032): the index of everything that can be added, the targets the user
 * added, and each added target's chart and comparison stars. Everything comes from public files in
 * the bucket; the local database is the source of truth.
 */
interface PhotometryRepository {
    /** The targets the user added, variables and standard fields, in the order added. */
    fun observeTargets(): Flow<List<PhotometryTarget>>

    /** One entry of the index by id, added or not (to preview it); null if none. */
    fun observeTarget(id: String): Flow<PhotometryTarget?>

    /** The stars of [targetId]'s AAVSO chart, brightest first by V; empty until its file is fetched. */
    fun observeComparisonStars(targetId: String): Flow<List<ComparisonStar>>

    /** The ids of the targets the user added. */
    fun observeAddedIds(): Flow<Set<String>>

    /** How many entries of the index are cached; 0 before the first download. */
    suspend fun cachedIndexCount(): Int

    /** Up to [limit] entries whose name matches [query], of [kind] when given; empty for a blank query. */
    suspend fun search(query: String, kind: PhotometryKind? = null, limit: Int = 50): List<TargetMatch>

    /** Every standard field in the index, for the fields browser. */
    suspend fun standardFields(): List<PhotometryTarget>

    /** Adds an entry of the index to the tab (nothing for one already added) and makes one attempt for its file, as [fetchPending]. */
    suspend fun add(id: String)

    /** Removes it from the tab, with its chart and comparison stars. */
    suspend fun remove(id: String)

    /**
     * Downloads the index when none is cached or the cached one is older than [maxIndexAge], then
     * fetches the file of each added target that has none yet or one older than [STAR_REFRESH_AGE].
     * Cached data is kept on failure.
     */
    suspend fun refresh(maxIndexAge: Duration = INDEX_MAX_AGE): RefreshResult

    /**
     * Where each added target still without its file stands (ADR 0033), by id. A target is listed
     * once an attempt for it has started, and leaves when its file arrives or it is removed.
     */
    fun observePending(): Flow<Map<String, PendingState>>

    /**
     * One attempt for each added target without its file, of [ids] only when given: fetch the file,
     * and on its first absence ask for the star to be prepared. True when none of them is left
     * waiting. Screens call it again with backoff while they show.
     */
    suspend fun fetchPending(ids: Set<String>? = null): Boolean
}

/** A star still being prepared after this long is shown as taking longer than usual (ADR 0033). */
val TAKING_LONGER_AFTER = 5.minutes

/** The index changes with a VSX release or a new field, so a week is fresh enough. */
val INDEX_MAX_AGE = 7.days

/** The backend refreshes a star's comparison stars after 60 days; a phone fetches the file again after as long. */
val STAR_REFRESH_AGE = 60.days

/**
 * Reads always come from the database; [refresh] and [add] write the bucket's files into it.
 * Expected failures are mapped to [RefreshError] here, at the data-layer boundary.
 */
internal class OfflineFirstPhotometryRepository(
    private val network: PhotometryNetworkDataSource,
    private val dao: PhotometryDao,
    private val preparation: PreparationNetworkDataSource,
    private val dispatchers: AppDispatchers,
    private val clock: Clock = Clock.System,
    private val errors: ErrorReporter = ErrorReporter { },
) : PhotometryRepository {

    private val pending = MutableStateFlow<Map<String, PendingState>>(emptyMap())

    /** When this launch asked for each star to be prepared; asked once a launch, as the service merges repeats anyway. */
    private val preparationAskedAt = mutableMapOf<String, Instant>()

    /** Stars refused for the daily quota this launch: not asked again until the next. */
    private val refusedToday = mutableSetOf<String>()

    /** One attempt pass at a time, from whichever screen. */
    private val attempts = Mutex()

    /** One index download at a time: a second caller waits, then finds the index fresh. */
    private val indexDownload = Mutex()

    override fun observeTargets(): Flow<List<PhotometryTarget>> = dao.observeAdded().map { rows -> rows.map { it.toDomain() } }.flowOn(dispatchers.default)

    override fun observeTarget(id: String): Flow<PhotometryTarget?> = dao.observeEntry(id).map { it?.toDomain() }.flowOn(dispatchers.default)

    override fun observeComparisonStars(targetId: String): Flow<List<ComparisonStar>> =
        dao.observeComparisonStars(targetId).map { rows -> rows.map { it.toDomain() } }.flowOn(dispatchers.default)

    override fun observeAddedIds(): Flow<Set<String>> = dao.observeAddedIds().map { it.toSet() }.flowOn(dispatchers.default)

    override suspend fun cachedIndexCount(): Int = dao.indexCount()

    override suspend fun search(query: String, kind: PhotometryKind?, limit: Int): List<TargetMatch> {
        val key = variableSearchKey(query)
        if (key.isEmpty()) return emptyList()
        val added = dao.observeAddedIds().first().toSet()
        return dao.search(key, kind?.code(), limit).map { entry ->
            val target = entry.toDomain()
            TargetMatch(
                id = target.id,
                name = target.name,
                kind = target.kind,
                typeLabel = target.typeLabel,
                summary = when (target.kind) {
                    PhotometryKind.VARIABLE -> variableSummary(target.magnitudeBright, target.magnitudeFaint, target.magnitudeBand, target.ephemeris?.periodDays)
                    PhotometryKind.STANDARD_FIELD -> fieldSummary(target)
                },
                inPhotometry = target.id in added,
            )
        }
    }

    override suspend fun standardFields(): List<PhotometryTarget> = dao.entriesOfKind(KIND_STANDARD_FIELD).map { it.toDomain() }

    override suspend fun add(id: String) {
        val entry = dao.observeEntry(id).first()?.entry ?: return
        val now = clock.now().toEpochMilliseconds()
        dao.insertAdded(AddedTargetEntity(id, addedAtEpochMillis = now, updatedAtEpochMillis = now))
        fetchPending(setOf(entry.targetId))
    }

    override fun observePending(): Flow<Map<String, PendingState>> = pending

    override suspend fun fetchPending(ids: Set<String>?): Boolean = attempts.withLock {
        val withoutFile = dao.addedFetchDates().filter { it.fetchedAt == null }
        // Forget targets that arrived through a refresh or were removed meanwhile.
        val stillPending = withoutFile.map { it.targetId }.toSet()
        pending.update { it.filterKeys { id -> id in stillPending } }
        val waiting = withoutFile.filter { ids == null || it.targetId in ids }
        var left = 0
        for (target in waiting) {
            val id = target.targetId
            pending.update { it + (id to (it[id] ?: PendingState.DOWNLOADING)) }
            val state = try {
                if (fetchFile(id, target.kind)) null else afterMissing(id, target.kind)
            } catch (e: Exception) {
                val error = failureOf(e)?.error ?: throw e
                downloadFailureReason(e)?.let { reason ->
                    // A refused preparation request (401 or 403) is App Check turning the phone away.
                    val refused = e is ResponseException && e.response.status.value in setOf(401, 403) &&
                        "/v1/prepare/" in e.response.call.request.url.encodedPath
                    val feature = if (refused) "appcheck.refused" else "photometry.download"
                    errors.report(HandledFailure(feature, reason, subject = id, cause = e))
                }
                when (error) {
                    // Offline or a timeout. A refusal or a bad answer from the service is no lack of
                    // a connection: it stays "being prepared", and an unsent request is sent again.
                    RefreshError.NETWORK -> if (e is IOException) PendingState.WAITING_FOR_CONNECTION else PendingState.PREPARING
                    else -> PendingState.PREPARING
                }
            }
            pending.update { if (state == null) it - id else it + (id to state) }
            if (state != null) left++
        }
        left == 0
    }

    /** The bucket has no file for [id] yet: ask once for a variable to be prepared, and say how long it has been. */
    private suspend fun afterMissing(id: String, kind: String): PendingState {
        // Standard fields are all built ahead of time; there is nothing to ask for, and a missing one is a fault.
        if (kind != KIND_VARIABLE) {
            errors.report(HandledFailure("photometry.field", "file_missing", subject = id))
            return PendingState.PREPARING
        }
        if (id in refusedToday) return PendingState.PREPARED_TOMORROW
        if (id !in preparationAskedAt) {
            when (preparation.requestPreparation(id)) {
                PreparationAnswer.ACCEPTED -> preparationAskedAt[id] = clock.now()
                PreparationAnswer.DAILY_LIMIT -> {
                    refusedToday += id
                    return PendingState.PREPARED_TOMORROW
                }
            }
        }
        val waited = clock.now() - preparationAskedAt.getValue(id)
        if (waited < TAKING_LONGER_AFTER) return PendingState.PREPARING
        // The backend usually prepares a star in a minute or two; this long suggests a step failed there.
        errors.report(HandledFailure("photometry.preparation", "slow", subject = id, details = mapOf("waited" to waited.toString())))
        return PendingState.TAKING_LONGER
    }

    override suspend fun remove(id: String) {
        dao.deleteAdded(id)
    }

    override suspend fun refresh(maxIndexAge: Duration): RefreshResult {
        val index = try {
            refreshIndex(maxIndexAge)
        } catch (e: Exception) {
            (failureOf(e) ?: throw e).also { errors.reportDownloadFailure("feed.photometry_index", e) }
        }
        val files = try {
            fetchDueFiles()
        } catch (e: Exception) {
            (failureOf(e) ?: throw e).also { errors.reportDownloadFailure("feed.photometry_star", e) }
        }
        return index as? RefreshResult.Failure ?: files
    }

    private suspend fun refreshIndex(maxAge: Duration): RefreshResult = indexDownload.withLock {
        val info = dao.indexInfo()
        val now = clock.now().toEpochMilliseconds()
        val count = dao.indexCount()
        if (info != null && now - info.downloadedAtEpochMillis < maxAge.inWholeMilliseconds && count > 0) return@withLock RefreshResult.Success(count)
        val file = network.fetchIndex()
        // About 16,000 entries: mapped off the main thread, like the decoding (ADR 0041).
        val entries = withContext(dispatchers.default) { file.targets.usable().map { it.toEntity() } }
        dao.replaceIndex(entries, PhotometryIndexInfoEntity(vsxVersion = file.vsxVersion, downloadedAtEpochMillis = now))
        return RefreshResult.Success(entries.size)
    }

    /** Fetches the files of added targets that have none, or one due a refresh. Returns how many were stored. */
    private suspend fun fetchDueFiles(): RefreshResult {
        val today = clock.now().toLocalDateTime(TimeZone.UTC).date
        val due = dao.addedFetchDates().filter { added ->
            val fetched = added.fetchedAt?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@filter true
            fetched.daysUntil(today) >= STAR_REFRESH_AGE.inWholeDays
        }
        return RefreshResult.Success(due.count { fetchFile(it.targetId, it.kind) })
    }

    /** True when the file was stored; false when there is none yet (a variable no one has prepared). */
    private suspend fun fetchFile(id: String, kind: String): Boolean {
        val file = network.fetchTargetFile(id, kind) ?: return false
        if (file.star.id != id) return false
        dao.replaceDetails(file.toDetails(), file.comparisonEntities())
        return true
    }

    /** The expected failures, as the error the UI shows; null for anything else, which is a bug and rethrown. */
    private fun failureOf(e: Exception): RefreshResult.Failure? = when (e) {
        is IOException, is ResponseException -> RefreshResult.Failure(RefreshError.NETWORK)
        is ContentConvertException, is SerializationException -> RefreshResult.Failure(RefreshError.INVALID_DATA)
        else -> null
    }
}

/** "60′ field": what a standard field's result row shows under the name. */
internal fun fieldSummary(target: PhotometryTarget): String = "${target.frameArcmin}′ field"
