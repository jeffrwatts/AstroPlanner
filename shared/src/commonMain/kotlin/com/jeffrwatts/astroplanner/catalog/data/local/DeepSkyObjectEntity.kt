package com.jeffrwatts.astroplanner.catalog.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "deep_sky_objects")
internal data class DeepSkyObjectEntity(
    @PrimaryKey val objectId: String,
    val displayName: String,
    val raHours: Double,
    val decDegrees: Double,
    /** Feed category string; mapped to [com.jeffrwatts.astroplanner.catalog.model.ObjectType] on read. */
    val type: String,
    val subType: String,
    val constellation: String?,
)
