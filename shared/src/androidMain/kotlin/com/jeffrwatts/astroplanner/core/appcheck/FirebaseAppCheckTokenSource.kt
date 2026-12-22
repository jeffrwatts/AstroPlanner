package com.jeffrwatts.astroplanner.core.appcheck

import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Tokens from Firebase App Check, whose provider (Play Integrity, or debug tokens in debug builds)
 * the app installs at startup. Firebase caches a token until shortly before it expires, so most
 * calls return at once.
 */
internal class FirebaseAppCheckTokenSource : AppCheckTokenSource {
    override suspend fun token(): String? {
        return try {
            FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Includes Firebase not being initialised (no config, as in some host tests). The
            // request still goes out; the backend decides what to do without a token.
            null
        }
    }
}
