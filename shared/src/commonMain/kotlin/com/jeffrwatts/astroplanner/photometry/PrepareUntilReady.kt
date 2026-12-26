package com.jeffrwatts.astroplanner.photometry

import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * A star alone in the backend's queue is ready in about ten seconds; with others ahead of it, 20
 * seconds more for each. So ask soon, then every minute, for about a quarter of an hour.
 */
val PREPARE_RETRY_DELAYS: List<Duration> = listOf(10.seconds, 20.seconds, 30.seconds) + List(12) { 60.seconds }

/** Asks for the added stars' comparison stars until none is still being prepared, or the delays run out. */
suspend fun PhotometryRepository.prepareUntilReady(delays: List<Duration> = PREPARE_RETRY_DELAYS) {
    if (prepareAddedStars() == 0) return
    for (wait in delays) {
        delay(wait)
        if (prepareAddedStars() == 0) return
    }
}
