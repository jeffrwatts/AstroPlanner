package com.jeffrwatts.astroplanner.core.appcheck

import android.content.Context
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.appcheck.FirebaseAppCheck
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Tokens from Firebase App Check, whose provider (Play Integrity, or debug tokens in debug builds)
 * the app installs at startup. Firebase caches a token until shortly before it expires, so most
 * calls return at once.
 *
 * A failed attestation is reported with the version and state of Google Play services, which
 * many Play Integrity failures come down to.
 */
internal class FirebaseAppCheckTokenSource(
    private val context: Context,
    private val errors: ErrorReporter = ErrorReporter { },
    private val isConfigured: () -> Boolean = { FirebaseApp.getApps(context).isNotEmpty() },
    private val fetchToken: suspend () -> String? = {
        FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
    },
) : AppCheckTokenSource {
    override suspend fun token(): String? {
        // No Firebase config (local builds, some host tests): requests go out without a token.
        if (!isConfigured()) return null
        return try {
            fetchToken()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The request still goes out; the backend decides what to do without a token.
            errors.report(HandledFailure("appcheck.token", failureReason(rootCause(e)), details = deviceDetails(), cause = e))
            null
        }
    }

    private fun deviceDetails(): Map<String, String> = mapOf(
        "provider" to "play_integrity",
        "playServicesVersion" to GoogleApiAvailability.getInstance().getApkVersion(context).toString(),
        "playServicesStatus" to GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context).toString(),
    )

    /**
     * A stable code: R8 renames exception classes, so their names can't group reports. A Firebase
     * error carries the backend's status in its message ("code: 403"); anything else is `unknown`.
     */
    private fun failureReason(root: Throwable): String {
        if (root !is FirebaseException) return "unknown"
        val status = STATUS.find(root.message.orEmpty())?.groupValues?.get(1)
        return if (status != null) "http_$status" else "firebase"
    }

    private fun rootCause(e: Throwable): Throwable = generateSequence(e) { it.cause }.last()

    private companion object {
        val STATUS = Regex("code: (\\d{3})")
    }
}
