package com.jeffrwatts.astroplanner.deepsky.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * An object the user looked up and saved. User data: a catalog refresh never touches this table.
 * [objectId] starts with `custom-`, so it can never equal a catalog id.
 */
@Entity(tableName = "custom_objects")
internal data class CustomObjectEntity(
    @PrimaryKey val objectId: String,
    val displayName: String,
    /** The lookup source's main identifier, e.g. "UGC 1810". */
    val designation: String,
    val raHours: Double,
    val decDegrees: Double,
    /** Same category strings as the catalog feed. */
    val type: String,
    val subType: String,
    val constellation: String?,
    /** Which source answered the lookup: "catalog", "openngc", "simbad" or "ned" ("sesame" on older answers). */
    val source: String,
    val addedAtEpochMillis: Long,
    /** The lookup's frame (backend ADR 0006); null for objects saved before lookups gave one. */
    val frameArcmin: Int? = null,
    /** Moves on every write, so a merge can keep the newer copy (ADR 0039). */
    val updatedAtEpochMillis: Long,
)
