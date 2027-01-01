package com.jeffrwatts.astroplanner.core.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlin.coroutines.CoroutineContext

/**
 * Passes work on to [delegate] and counts how often work was moved onto it. A main-safety test
 * (ADR 0041) gives it to a class as `AppDispatchers.default` and checks the count: nothing moved
 * there means the work ran on the caller's thread, which in the app is the main thread.
 */
class RecordingDispatcher(private val delegate: CoroutineDispatcher = Dispatchers.Default) : CoroutineDispatcher() {
    var dispatches = 0
        private set

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        dispatches++
        delegate.dispatch(context, block)
    }
}

/** [AppDispatchers] whose `default` is [recording], for main-safety tests. */
fun recordingDispatchers(recording: RecordingDispatcher) = AppDispatchers(io = Dispatchers.Default, default = recording)

/**
 * Runs everything where it is called, as the tests did before ADR 0041 moved work onto
 * [AppDispatchers], so timing in tests that don't check threads is unchanged.
 */
val UnconfinedDispatchers = AppDispatchers(io = Dispatchers.Unconfined, default = Dispatchers.Unconfined)

/** One dispatcher for both roles, for tests that drive time through a test scheduler. */
fun testDispatchers(dispatcher: CoroutineDispatcher) = AppDispatchers(io = dispatcher, default = dispatcher)
