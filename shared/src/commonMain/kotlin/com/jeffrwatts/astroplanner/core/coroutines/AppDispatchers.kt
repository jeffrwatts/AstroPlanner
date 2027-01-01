package com.jeffrwatts.astroplanner.core.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * The dispatchers the data and domain layers move their work to, so that every function below the
 * ViewModel is safe to call from the main thread (ADR 0041). Bound once in DI; tests pass their own.
 *
 * - [io]: blocking I/O that no library already moves off the main thread.
 * - [default]: CPU work: decoding, mapping, sorting, parsing, astronomy loops.
 */
class AppDispatchers(
    val io: CoroutineDispatcher,
    val default: CoroutineDispatcher,
) {
    companion object {
        /** The platform's own dispatchers, as the app uses them. */
        val Platform = AppDispatchers(io = Dispatchers.IO, default = Dispatchers.Default)
    }
}
