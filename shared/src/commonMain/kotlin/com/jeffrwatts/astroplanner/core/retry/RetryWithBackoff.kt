package com.jeffrwatts.astroplanner.core.retry

import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** How long to wait between attempts for data that arrives later (ADR 0033): then every minute. */
val PENDING_BACKOFF: List<Duration> = listOf(5.seconds, 15.seconds, 30.seconds, 1.minutes)

/** How long to wait before retry number [retry] (0 for the first), on the [PENDING_BACKOFF] schedule: for screens that retry a picture themselves. */
fun pendingRetryDelayMillis(retry: Int): Long = PENDING_BACKOFF[retry.coerceIn(0, PENDING_BACKOFF.lastIndex)].inWholeMilliseconds

/**
 * Runs [attempt] until it returns true: at once, then after each of [delays] in turn, then after the
 * last one again and again. Runs only as long as its caller, so a screen that stops collecting
 * stops the retries.
 */
suspend fun retryWithBackoff(delays: List<Duration> = PENDING_BACKOFF, attempt: suspend () -> Boolean) {
    require(delays.isNotEmpty())
    var next = 0
    while (!attempt()) {
        delay(delays[next])
        if (next < delays.lastIndex) next++
    }
}
