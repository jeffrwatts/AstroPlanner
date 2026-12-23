package com.jeffrwatts.astroplanner.core.crashreporting

import io.sentry.kotlin.multiplatform.Sentry

/**
 * Starts crash reporting (Sentry). Called once at app launch, before anything else runs, by
 * each platform's entry point. The rest of the app never references Sentry directly.
 *
 * A blank [dsn] turns reporting off; debug builds pass a blank DSN so development crashes
 * stay local.
 *
 * [release] identifies the build (`appId@versionName+versionCode`). The KMP SDK does not set
 * it automatically, and without it Sentry cannot track sessions or tie a crash to a build.
 */
fun initCrashReporting(dsn: String, environment: String, release: String) {
    if (dsn.isBlank()) return
    Sentry.init { options ->
        options.dsn = dsn
        options.environment = environment
        options.release = release
        // No personal data: the app has no accounts, and device IPs are not needed for crash triage.
        options.sendDefaultPii = false
    }
}

/** Reports a failure the app handled, so its cause can be seen in crash reporting. */
fun interface ErrorReporter {
    fun report(error: Throwable)
}

/** Sends handled failures to Sentry; does nothing when reporting is off (debug builds). */
internal object SentryErrorReporter : ErrorReporter {
    override fun report(error: Throwable) {
        Sentry.captureException(error)
    }
}
