package com.jeffrwatts.astroplanner.backup.data

import kotlinx.serialization.Serializable

/**
 * The backup file, format version 1 (`docs/backup-format.md`). Field names are part of the format:
 * change them only with a new [version]. Times are epoch milliseconds; ids are those of the
 * database (ADR 0039), so a merge matches records by id and keeps the newer `updatedAtEpochMillis`.
 */
@Serializable
internal data class BackupFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAtEpochMillis: Long,
    val sites: List<BackupSite> = emptyList(),
    val selectedSite: BackupSelection? = null,
    val equipmentSetups: List<BackupSetup> = emptyList(),
    val selectedSetup: BackupSelection? = null,
    val preferences: BackupPreferences? = null,
    val plans: List<BackupPlan> = emptyList(),
    val savedObjects: List<BackupSavedObject> = emptyList(),
    val photometryTargets: List<BackupPhotometryTarget> = emptyList(),
) {
    companion object {
        const val FORMAT = "astroplanner-backup"
        const val VERSION = 1
    }
}

@Serializable
internal data class BackupSite(
    val id: String,
    val name: String,
    val latitudeDegrees: Double,
    val longitudeDegrees: Double,
    val elevationMeters: Double,
    val timeZoneId: String,
    val updatedAtEpochMillis: Long,
)

/** Which site or setup is chosen; a null [id] means the device location (sites) or the first setup. */
@Serializable
internal data class BackupSelection(
    val id: String?,
    val updatedAtEpochMillis: Long,
)

@Serializable
internal data class BackupSetup(
    val id: String,
    val name: String,
    val telescope: String,
    val focalLengthMillimeters: Double,
    val reducerFactor: Double,
    val camera: String,
    val pixelSizeMicrometers: Double,
    val widthPixels: Int,
    val heightPixels: Int,
    val updatedAtEpochMillis: Long,
)

@Serializable
internal data class BackupPreferences(
    val minimumAltitudeDegrees: Double,
    val updatedAtEpochMillis: Long,
)

@Serializable
internal data class BackupPlan(
    val objectId: String,
    val bookmarkedAtEpochMillis: Long? = null,
    val equipmentSetupId: String? = null,
    val framing: BackupFraming? = null,
    val updatedAtEpochMillis: Long,
)

@Serializable
internal data class BackupFraming(
    val centerRaDegrees: Double,
    val centerDecDegrees: Double,
    val cameraAngleDegrees: Double,
)

@Serializable
internal data class BackupSavedObject(
    val objectId: String,
    val displayName: String,
    val designation: String,
    val raHours: Double,
    val decDegrees: Double,
    val type: String,
    val subType: String,
    val constellation: String? = null,
    val source: String,
    val addedAtEpochMillis: Long,
    val frameArcmin: Int? = null,
    val updatedAtEpochMillis: Long,
)

@Serializable
internal data class BackupPhotometryTarget(
    val targetId: String,
    val addedAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)
