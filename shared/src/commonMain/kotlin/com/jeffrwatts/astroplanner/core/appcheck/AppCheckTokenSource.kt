package com.jeffrwatts.astroplanner.core.appcheck

/**
 * Proves to AstroPlanner's own backend that a request comes from a genuine copy of the app
 * (ADR 0025). The backend checks the token; nothing here decides whether a call may go ahead.
 */
internal interface AppCheckTokenSource {
    /** A current token, or null when none can be had: no provider, offline, or attestation failed. */
    suspend fun token(): String?
}

/** For platforms without an attestation provider yet (iOS until App Attest is wired in). */
internal object NoAppCheckTokenSource : AppCheckTokenSource {
    override suspend fun token(): String? = null
}
