package com.jeffrwatts.astroplanner.skytonight

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The date of the evening the screen shows, in the site's [zone], for the date header and picker:
 * the night's dusk while the time shown is inside the night (so 2 AM still reads as the evening
 * before), otherwise the time shown.
 */
fun SkyTonightUiState.eveningDate(zone: TimeZone, now: Instant = Clock.System.now()): LocalDate {
    val night = sky?.night
    val reference = if (night != null && nightProgress != null) night.darkStart else time ?: night?.darkStart
    return (reference ?: now).toLocalDateTime(zone).date
}
