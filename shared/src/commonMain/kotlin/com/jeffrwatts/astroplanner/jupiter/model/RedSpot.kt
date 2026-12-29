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
         * The fit the app uses. Source, read 2026-12-28: ALPO-Japan's System III measurements
         * (S. Mizumoto, September to December 2026) as fitted on X. Meex's prediction page
         * (planetary-events.github.io, version of 2026-12-28): L3 = 83.8° on 2026-12-26, drifting
         * 0.348°/day. Converted to System II with the BAA's L3 − L2 = −118° on 2025-12-10, changing
         * by +8.0° per 30 days: L3 − L2 = −16.4°, so L2 = 100.2°, drifting 0.081°/day (2.5°/month).
         * Check it against JUPOS (jupos.org) or Sky & Telescope before each Jupiter season and
         * update all three values together; `.github/workflows/red-spot-check.yml` reads the epoch
         * below and opens an issue when it is more than six months old near an opposition.
         * See docs/astronomy.md, "The Great Red Spot".
         */
        val Current = RedSpot(
            systemIILongitudeDegrees = 100.2,
            epoch = LocalDate(2026, 12, 26),
            driftDegreesPerMonth = 2.5,
        )
    }
}
