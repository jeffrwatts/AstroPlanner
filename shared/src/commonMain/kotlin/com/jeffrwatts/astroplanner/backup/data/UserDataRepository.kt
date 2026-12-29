package com.jeffrwatts.astroplanner.backup.data

import com.jeffrwatts.astroplanner.backup.data.local.SelectionRow
import com.jeffrwatts.astroplanner.backup.data.local.UserDataDao
import com.jeffrwatts.astroplanner.backup.data.local.UserDataRows
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectEntity
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSetupEntity
import com.jeffrwatts.astroplanner.photometry.data.local.AddedTargetEntity
import com.jeffrwatts.astroplanner.plans.data.local.FramingColumns
import com.jeffrwatts.astroplanner.plans.data.local.ObjectPlanEntity
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesEntity
import com.jeffrwatts.astroplanner.site.data.local.ObservingSiteEntity
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * How many of each kind of record a backup holds, or an import wrote. [settings] counts the chosen
 * site, the chosen setup and the preferences.
 */
data class BackupCounts(
    val sites: Int,
    val equipmentSetups: Int,
    val plans: Int,
    val savedObjects: Int,
    val photometryTargets: Int,
    val settings: Int = 0,
) {
    val total: Int get() = sites + equipmentSetups + plans + savedObjects + photometryTargets + settings
}

/** A backup ready to save: the suggested file name and its text. */
data class BackupExport(val fileName: String, val text: String, val counts: BackupCounts)

/** A backup file that was read and can be restored. */
class ReadBackup internal constructor(internal val file: BackupFile) {
    val exportedAt: Instant get() = Instant.fromEpochMilliseconds(file.exportedAtEpochMillis)
    val counts: BackupCounts get() = file.counts()
}

sealed interface BackupReadResult {
    data class Valid(val backup: ReadBackup) : BackupReadResult

    /** Not JSON, or not an AstroPlanner backup. */
    data object NotABackup : BackupReadResult

    /** Made by a later version of the app, in a format this one does not know. */
    data object TooNew : BackupReadResult
}

enum class RestoreMode {
    /** This device's data becomes exactly the backup's. */
    REPLACE,

    /** Adds what the backup has, keeping the newer copy where both have the same record. Deletes nothing. */
    MERGE,
}

/** The user's own data as one file, for Export / Import (#163, `docs/backup-format.md`). */
interface UserDataRepository {
    suspend fun export(): BackupExport

    fun read(text: String): BackupReadResult

    /** Writes [backup] in one transaction; returns how many records were written. */
    suspend fun restore(backup: ReadBackup, mode: RestoreMode): BackupCounts
}

internal class DefaultUserDataRepository(
    private val dao: UserDataDao,
    private val clock: Clock = Clock.System,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val errors: ErrorReporter = ErrorReporter { },
) : UserDataRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = false
    }

    override suspend fun export(): BackupExport {
        val now = clock.now()
        val file = dao.readAll().toFile(now.toEpochMilliseconds())
        val date = now.toLocalDateTime(timeZone()).date
        return BackupExport(fileName = "AstroPlanner backup $date.json", text = json.encodeToString(BackupFile.serializer(), file), counts = file.counts())
    }

    override fun read(text: String): BackupReadResult {
        // Picking some other file is no fault; one that says it is a backup and can't be read is.
        val claimsToBeBackup = BackupFile.FORMAT in text
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: SerializationException) {
            if (claimsToBeBackup) errors.report(HandledFailure("backup.read", "unreadable", cause = e))
            return BackupReadResult.NotABackup
        } catch (e: IllegalArgumentException) {
            if (claimsToBeBackup) errors.report(HandledFailure("backup.read", "unreadable", cause = e))
            return BackupReadResult.NotABackup
        }
        return when {
            file.format != BackupFile.FORMAT -> BackupReadResult.NotABackup
            file.version > BackupFile.VERSION -> {
                errors.report(HandledFailure("backup.read", "too_new", details = mapOf("version" to file.version.toString())))
                BackupReadResult.TooNew
            }
            !file.isWellFormed() -> {
                errors.report(HandledFailure("backup.read", "malformed"))
                BackupReadResult.NotABackup
            }
            else -> BackupReadResult.Valid(ReadBackup(file))
        }
    }

    override suspend fun restore(backup: ReadBackup, mode: RestoreMode): BackupCounts {
        val rows = backup.file.toRows()
        return when (mode) {
            RestoreMode.REPLACE -> {
                dao.replaceAll(rows)
                backup.counts
            }
            RestoreMode.MERGE -> dao.merge(rows).counts()
        }
    }
}

/** Ids present and unique, so the import cannot fail half-way on a key. */
private fun BackupFile.isWellFormed(): Boolean {
    fun List<String>.ok() = none { it.isBlank() } && size == toSet().size
    return sites.map { it.id }.ok() && equipmentSetups.map { it.id }.ok() && plans.map { it.objectId }.ok() &&
        savedObjects.map { it.objectId }.ok() && photometryTargets.map { it.targetId }.ok()
}

private fun BackupFile.counts() = BackupCounts(
    sites.size, equipmentSetups.size, plans.size, savedObjects.size, photometryTargets.size,
    settings = listOfNotNull(selectedSite, selectedSetup, preferences).size,
)

private fun UserDataRows.counts() = BackupCounts(
    sites.size, setups.size, plans.size, savedObjects.size, photometryTargets.size,
    settings = listOfNotNull(selectedSite, selectedSetup, preferences).size,
)

private fun UserDataRows.toFile(exportedAt: Long) = BackupFile(
    exportedAtEpochMillis = exportedAt,
    sites = sites.map { BackupSite(it.id, it.name, it.latitudeDegrees, it.longitudeDegrees, it.elevationMeters, it.timeZoneId, it.updatedAtEpochMillis) },
    selectedSite = selectedSite?.let { BackupSelection(it.id, it.updatedAtEpochMillis) },
    equipmentSetups = setups.map {
        BackupSetup(
            it.id, it.name, it.telescope, it.focalLengthMillimeters, it.reducerFactor, it.camera, it.pixelSizeMicrometers,
            it.widthPixels, it.heightPixels, it.updatedAtEpochMillis,
        )
    },
    selectedSetup = selectedSetup?.let { BackupSelection(it.id, it.updatedAtEpochMillis) },
    preferences = preferences?.let { BackupPreferences(it.minimumAltitudeDegrees, it.updatedAtEpochMillis) },
    plans = plans.map { plan ->
        BackupPlan(
            plan.objectId, plan.bookmarkedAtEpochMillis, plan.equipmentSetupId,
            plan.framing?.let { BackupFraming(it.centerRaDegrees, it.centerDecDegrees, it.cameraAngleDegrees) },
            plan.updatedAtEpochMillis,
        )
    },
    savedObjects = savedObjects.map {
        BackupSavedObject(
            it.objectId, it.displayName, it.designation, it.raHours, it.decDegrees, it.type, it.subType, it.constellation,
            it.source, it.addedAtEpochMillis, it.frameArcmin, it.updatedAtEpochMillis,
        )
    },
    photometryTargets = photometryTargets.map { BackupPhotometryTarget(it.targetId, it.addedAtEpochMillis, it.updatedAtEpochMillis) },
)

private fun BackupFile.toRows() = UserDataRows(
    sites = sites.map { ObservingSiteEntity(it.id, it.name, it.latitudeDegrees, it.longitudeDegrees, it.elevationMeters, it.timeZoneId, it.updatedAtEpochMillis) },
    selectedSite = selectedSite?.let { SelectionRow(it.id, it.updatedAtEpochMillis) },
    setups = equipmentSetups.map {
        EquipmentSetupEntity(
            it.id, it.name, it.telescope, it.focalLengthMillimeters, it.reducerFactor, it.camera, it.pixelSizeMicrometers,
            it.widthPixels, it.heightPixels, it.updatedAtEpochMillis,
        )
    },
    selectedSetup = selectedSetup?.let { SelectionRow(it.id, it.updatedAtEpochMillis) },
    preferences = preferences?.let { ObservingPreferencesEntity(minimumAltitudeDegrees = it.minimumAltitudeDegrees, updatedAtEpochMillis = it.updatedAtEpochMillis) },
    plans = plans.map { plan ->
        ObjectPlanEntity(
            plan.objectId, plan.bookmarkedAtEpochMillis, plan.equipmentSetupId,
            plan.framing?.let { FramingColumns(it.centerRaDegrees, it.centerDecDegrees, it.cameraAngleDegrees) },
            plan.updatedAtEpochMillis,
        )
    },
    savedObjects = savedObjects.map {
        CustomObjectEntity(
            it.objectId, it.displayName, it.designation, it.raHours, it.decDegrees, it.type, it.subType, it.constellation,
            it.source, it.addedAtEpochMillis, it.frameArcmin, it.updatedAtEpochMillis,
        )
    },
    photometryTargets = photometryTargets.map { AddedTargetEntity(it.targetId, it.addedAtEpochMillis, it.updatedAtEpochMillis) },
)
