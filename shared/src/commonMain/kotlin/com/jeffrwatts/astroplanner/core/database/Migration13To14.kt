package com.jeffrwatts.astroplanner.core.database

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Photometry read from the bucket (ADR 0032). Seven tables become five; a manual migration, since
 * rows move between tables and `comparison_stars` gains a foreign key.
 *
 * - **Kept:** the variables the user added become added targets, and the cached variable list
 *   becomes the index (its variables; the fields come with the next download), so the tab works
 *   offline straight after the upgrade.
 * - **Kept for installs that showed them:** the four phase-zero targets are added, under their index
 *   ids, and My list items of the two variables point at those ids.
 * - **Refetched:** charts and comparison stars come again from the bucket on the next refresh.
 */
internal val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(connection: SQLiteConnection) {
        CREATE_14.forEach { connection.execSQL(it) }
        connection.execSQL(
            """INSERT INTO photometry_index (targetId, kind, displayName, searchKey, raHours, decDegrees, frameArcmin,
                 vsxOid, variableType, magnitudeBright, magnitudeFaint, magnitudeBand, periodDays, periodUncertaintyDays, epochHjd, epochKind)
               SELECT starId, 'variable', displayName, searchKey, raHours, decDegrees, 30,
                 vsxOid, variableType, magnitudeBright, magnitudeFaint, magnitudeBand, periodDays, periodUncertaintyDays, epochHjd, epochKind
               FROM variable_stars""",
        )
        connection.execSQL("INSERT INTO added_targets (targetId, addedAtEpochMillis) SELECT starId, addedAtEpochMillis FROM added_variables")
        // Phase-zero targets, for installs that listed them: first in the tab, as they were.
        for ((old, new) in PHASE_ZERO_IDS) {
            connection.execSQL("INSERT OR IGNORE INTO added_targets (targetId, addedAtEpochMillis) SELECT '$new', position FROM photometry_targets WHERE targetId = '$old'")
            if (old != new) connection.execSQL("UPDATE my_list_items SET objectId = '$new' WHERE objectId = '$old'")
        }
        listOf("comparison_stars", "photometry_targets", "variable_stars", "added_variables", "variable_list_info", "prepared_comparison_stars", "prepared_stars")
            .forEach { connection.execSQL("DROP TABLE IF EXISTS `$it`") }
        CREATE_COMPARISON_STARS.forEach { connection.execSQL(it) }
    }
}

/** The phase-zero targets' ids (ADR 0031) and their ids in the index. */
private val PHASE_ZERO_IDS = listOf("atoj1030204082002" to "vsx3230545", "mpuma" to "vsx136545", "sa95" to "sa95", "sa98" to "sa98")

/** The new tables except `comparison_stars`, as Room creates them (`shared/schemas/…/14.json`). */
private val CREATE_14 = listOf(
    "CREATE TABLE IF NOT EXISTS `photometry_index` (`targetId` TEXT NOT NULL, `kind` TEXT NOT NULL, `displayName` TEXT NOT NULL, `searchKey` TEXT NOT NULL, `raHours` REAL NOT NULL, `decDegrees` REAL NOT NULL, `frameArcmin` INTEGER NOT NULL, `vsxOid` INTEGER, `variableType` TEXT, `magnitudeBright` REAL, `magnitudeFaint` REAL, `magnitudeBand` TEXT, `periodDays` REAL, `periodUncertaintyDays` REAL, `epochHjd` REAL, `epochKind` TEXT, PRIMARY KEY(`targetId`))",
    "CREATE INDEX IF NOT EXISTS `index_photometry_index_searchKey` ON `photometry_index` (`searchKey`)",
    "CREATE INDEX IF NOT EXISTS `index_photometry_index_kind` ON `photometry_index` (`kind`)",
    "CREATE TABLE IF NOT EXISTS `photometry_index_info` (`id` INTEGER NOT NULL, `vsxVersion` TEXT NOT NULL, `downloadedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `added_targets` (`targetId` TEXT NOT NULL, `addedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`targetId`))",
    "CREATE TABLE IF NOT EXISTS `target_details` (`targetId` TEXT NOT NULL, `chartId` TEXT NOT NULL, `auid` TEXT, `fetchedAt` TEXT NOT NULL, PRIMARY KEY(`targetId`), FOREIGN KEY(`targetId`) REFERENCES `added_targets`(`targetId`) ON UPDATE NO ACTION ON DELETE CASCADE )",
)

/** Created after the old table of the same name is dropped. */
private val CREATE_COMPARISON_STARS = listOf(
    "CREATE TABLE IF NOT EXISTS `comparison_stars` (`targetId` TEXT NOT NULL, `auid` TEXT NOT NULL, `raHours` REAL NOT NULL, `decDegrees` REAL NOT NULL, `label` TEXT NOT NULL, `bandsJson` TEXT NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`targetId`, `auid`), FOREIGN KEY(`targetId`) REFERENCES `target_details`(`targetId`) ON UPDATE NO ACTION ON DELETE CASCADE )",
)
