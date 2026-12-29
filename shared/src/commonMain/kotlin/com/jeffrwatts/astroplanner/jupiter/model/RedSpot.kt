package com.jeffrwatts.astroplanner.jupiter.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.time.Instant

/**
 * Where the Great Red Spot is: its System II longitude on [epoch], and how far that longitude
 * drifts each month. The spot is a storm whose drift no model predicts, so these are a straight-line
 * fit to recent measurements, re-synced by hand a few times a year ([Current]; ADR 0022).
 */
data class RedSpot(
    val systemIILongitudeDegrees: Double,
    val epoch: LocalDate,
    val driftDegreesPerMonth: Double,
) {
    /** System II longitude (0 to 360) at [at]; the drift runs in a mean month of 365.25 / 12 days. */
    fun longitudeAt(at: Instant): Double {
        val daysSinceEpoch = (at - epoch.atStartOfDayIn(TimeZone.UTC)).inWholeMilliseconds / MILLIS_PER_DAY
        val longitude = systemIILongitudeDegrees + driftDegreesPerMonth * daysSinceEpoch / DAYS_PER_MONTH
        return ((longitude % 360.0) + 360.0) % 360.0
    }

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000.0
        private const val DAYS_PER_MONTH = 365.25 / 12.0

        /**
         * The fit the app uses, from Sky & Telescope's Great Red Spot transit model (JUPOS trend).
         * Check it against JUPOS (jupos.org) or Sky & Telescope before each Jupiter season and
         * update all three values together; `.github/workflows/red-spot-check.yml` reads the epoch
         * below and opens an issue when it is more than six months old near an opposition.
         * See docs/astronomy.md, "The Great Red Spot".
         */
        val Current = RedSpot(
            systemIILongitudeDegrees = 91.0,
            epoch = LocalDate(2026, 6, 1),
            driftDegreesPerMonth = 1.75,
        )
    }
}
