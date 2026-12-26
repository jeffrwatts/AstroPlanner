package com.jeffrwatts.astroplanner.photometry.model

/** Why a target's chart and comparison stars aren't on the phone yet (ADR 0033). */
enum class PendingState {
    /** Not in the Photometry tab: adding it fetches its file, and asks for it to be prepared if need be. */
    NOT_ADDED,

    /** Its file is being fetched. */
    DOWNLOADING,

    /** The last attempt failed for want of a network; it is tried again. */
    WAITING_FOR_CONNECTION,

    /** Not in the bucket yet; preparation has been asked for. Comparison stars usually arrive within a minute. */
    PREPARING,

    /** Still being prepared after [TAKING_LONGER_AFTER]. */
    TAKING_LONGER,

    /** The backend's daily quota of new stars is used up; it is prepared tomorrow. */
    PREPARED_TOMORROW,
}
