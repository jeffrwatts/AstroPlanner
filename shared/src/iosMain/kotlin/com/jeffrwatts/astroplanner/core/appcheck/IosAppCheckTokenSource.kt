package com.jeffrwatts.astroplanner.core.appcheck

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * App Check tokens from the iOS app. Firebase App Check (with Apple's App Attest) is a Swift
 * package that Kotlin can't call, so the app implements this over it and passes it to
 * `startAstroPlanner` (ADR 0025).
 */
interface IosAppCheckTokens {
    /** Calls [onResult] once, on any thread, with a current token or null when none can be had. */
    fun fetchToken(onResult: (String?) -> Unit)
}

/** [AppCheckTokenSource] over the app's [IosAppCheckTokens]. */
internal class IosAppCheckTokenSource(private val tokens: IosAppCheckTokens) : AppCheckTokenSource {
    override suspend fun token(): String? = suspendCancellableCoroutine { continuation ->
        tokens.fetchToken { token -> if (continuation.isActive) continuation.resume(token) }
    }
}
