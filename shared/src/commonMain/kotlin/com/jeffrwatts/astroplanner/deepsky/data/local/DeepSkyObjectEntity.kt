package com.jeffrwatts.astroplanner.deepsky.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One catalog object, cached from the published catalog (AstroPlannerBackend `specs/catalog-v2.md`).
 * Lists are stored one entry per line ([joinLines] / [splitLines]): they are read whole, never queried.
 */
@Entity(tableName = "deep_sky_objects")
internal data class DeepSkyObjectEntity(
    @PrimaryKey val objectId: String,
    val displayName: String,
    val raHours: Double,
    val decDegrees: Double,
    /** Feed category string; mapped to [com.jeffrwatts.astroplanner.deepsky.model.ObjectType] on read. */
    val type: String,
    val subType: String,
    val constellation: String?,
    /** Catalog designations, best first (`M 42`, `NGC 1976`), one per line. */
    @ColumnInfo(defaultValue = "") val designations: String = "",
    /** Other common names, one per line. */
    @ColumnInfo(defaultValue = "") val aliases: String = "",
    /** Catalogs it is listed in (`messier`, `caldwell`, …), one per line. */
    @ColumnInfo(defaultValue = "") val catalogs: String = "",
    val sizeMajorArcmin: Double? = null,
    val sizeMinorArcmin: Double? = null,
    /** The field of its thumbnail and hero image, in whole arcminutes; null until the catalog gives one. */
    val frameArcmin: Int? = null,
)

internal fun List<String>.joinLines(): String = joinToString("\n")

internal fun String.splitLines(): List<String> = if (isEmpty()) emptyList() else split('\n')
