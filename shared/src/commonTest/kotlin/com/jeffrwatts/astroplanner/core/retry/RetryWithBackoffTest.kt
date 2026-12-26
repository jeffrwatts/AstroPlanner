package com.jeffrwatts.astroplanner.core.retry

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RetryWithBackoffTest {
    @Test
    fun triesAtOnceThenBacksOffToEveryMinuteUntilDone() = runTest {
        val at = mutableListOf<Long>()
        retryWithBackoff { at += currentTime; at.size == 7 }
        assertEquals(listOf(0L, 5_000, 20_000, 50_000, 110_000, 170_000, 230_000), at)
    }

    @Test
    fun screensThatRetryThemselvesUseTheSameSchedule() {
        assertEquals(listOf(5_000L, 15_000, 30_000, 60_000, 60_000), (0..4).map { pendingRetryDelayMillis(it) })
    }

    @Test
    fun stopsWhenItsCallerIsCancelled() = runTest {
        var attempts = 0
        val job = launch { retryWithBackoff { attempts++; false } }
        runCurrent()
        advanceTimeBy(21_000)
        job.cancel()
        advanceTimeBy(600_000)
        assertEquals(3, attempts, "at 0, 5 and 20 seconds, then nothing")
    }
}
