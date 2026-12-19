package com.jeffrwatts.astroplanner.alignment

import kotlin.math.floor

/**
 * Where Polaris sits around the north celestial pole, for placing it in a polar scope or a
 * finder's reticle.
 *
 * [hourAngleHours] is Polaris's local hour angle, 0–24 h: 0 when it is directly above the pole
 * (upper culmination). [distanceFromPoleDegrees] is its apparent distance from the pole of date,
 * about 0.64° in the 2020s and shrinking until about 2100.
 */
data class PolarisPosition(val hourAngleHours: Double, val distanceFromPoleDegrees: Double)

/** A position on a 12-hour clock face: [hours] from 0 up to 12, measured clockwise from 12 o'clock. */
data class ClockPosition(val hours: Double) {
    /** "4:37": the hour hand's reading, with 12 for the top. */
    val label: String
        get() {
            val totalMinutes = (hours * 60).let { kotlin.math.round(it).toInt() }.mod(12 * 60)
            val hour = (totalMinutes / 60).let { if (it == 0) 12 else it }
            return "$hour:${(totalMinutes % 60).toString().padStart(2, '0')}"
        }
}

object PolarisClockMath {
    /**
     * Polaris's clock position around the pole as seen with [flipHorizontal] and [flipVertical]
     * optics. Unflipped is the naked-eye view facing north: at hour angle 0 Polaris is above the
     * pole (12 o'clock) and it circles counterclockwise, a full turn per sidereal day, so the
     * clock reads 12 − hour angle / 2. A straight-through finder or polar scope turns the view
     * upside down (both flips); a star diagonal mirrors it (one flip).
     */
    fun clockPosition(hourAngleHours: Double, flipHorizontal: Boolean = false, flipVertical: Boolean = false): ClockPosition {
        var hours = (12.0 - hourAngleHours / 2.0).mod(12.0)
        if (flipHorizontal) hours = (12.0 - hours).mod(12.0)
        if (flipVertical) hours = (6.0 - hours).mod(12.0)
        return ClockPosition(hours - floor(hours / 12.0) * 12.0)
    }
}
