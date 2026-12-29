package com.jeffrwatts.astroplanner.core.appcheck

import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * App Check tokens from the iOS app. Firebase App Check (with Apple's App Attest) is a Swift
 * package that Kotlin can't call, so the app implements this over it and passes it to
 * `startAstroPlanner` (ADR 0025).
 */
interface IosAppCheckTokens {
    /**
     * Calls [onResult] once, on any thread, with a current token, or with null and the error when
     * none can be had. [errorCode] is the error's domain and code, such as
     * `com.firebase.appCheck 1`; [errorMessage] its description.
     */
    fun fetchToken(onResult: (token: String?, errorCode: String?, errorMessage: String?) -> Unit)
}

/** [AppCheckTokenSource] over the app's [IosAppCheckTokens]; a failed attestation is reported. */
internal class IosAppCheckTokenSource(
    private val tokens: IosAppCheckTokens,
    private val errors: ErrorReporter = ErrorReporter { },
) : AppCheckTokenSource {
    override suspend fun token(): String? {
        val (token, code, message) = suspendCancellableCoroutine { continuation ->
            tokens.fetchToken { token, code, message ->
                if (continuation.isActive) continuation.resume(Triple(token, code, message))
            }
        }
        if (token == null) {
            val details = buildMap {
                put("provider", "app_attest")
                message?.let { put("message", it) }
            }
            errors.report(HandledFailure("appcheck.token", code?.replace(' ', '_') ?: "unknown", details = details))
        }
        return token
    }
}
