package com.jeffrwatts.astroplanner.image.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The photo to show for one catalog object. */
@Entity(tableName = "object_images")
internal data class ObjectImageEntity(
    @PrimaryKey val objectId: String,
    val imageUrl: String,
)
