package com.jeffrwatts.astroplanner.core.data

/** Outcome of syncing one kind of data from the network into the local database. */
sealed interface RefreshResult {
    data class Success(val itemCount: Int) : RefreshResult
    data class Failure(val error: RefreshError) : RefreshResult
}

enum class RefreshError {
    /** The source could not be reached or returned an error status. */
    NETWORK,

    /** The source was reached but its contents could not be read. */
    INVALID_DATA,
}
