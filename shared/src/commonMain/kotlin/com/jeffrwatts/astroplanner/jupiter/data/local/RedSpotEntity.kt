package com.jeffrwatts.astroplanner.jupiter.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The Great Red Spot's last fetched position. At most one row, with [id] always 1. */
@Entity(tableName = "red_spot")
internal data class RedSpotEntity(
    @PrimaryKey val id: Int = SINGLE_ROW_ID,
    val systemIILongitudeDegrees: Double,
    /** ISO date, "2026-06-01". */
    val epoch: String,
    val driftDegreesPerMonth: Double,
) {
    companion object {
        const val SINGLE_ROW_ID = 1
    }
}
