package com.jeffrwatts.astroplanner.core.crashreporting

import io.sentry.kotlin.multiplatform.Sentry
import io.sentry.kotlin.multiplatform.protocol.Breadcrumb
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Starts crash reporting (Sentry). Called once at app launch, before anything else runs, by
 * each platform's entry point. The rest of the app reaches Sentry only through this package.
 *
 * A blank [dsn] turns reporting off; debug builds pass a blank DSN so development crashes
 * stay local.
 *
 * [release] identifies the build (`appId@versionName+versionCode`). The KMP SDK does not set
 * it automatically, and without it Sentry cannot track sessions or tie a crash to a build.
 *
 * [onTestDevice] is true on the devices Google Play's pre-launch report runs each uploaded build on,
 * and on emulators, which Play's app review uses; App Check failures, which emulators cause every
 * time, are not reported from them (see [isReportedFrom]). Everything else they send is tagged
 * `test_device: true`.
 */
fun initCrashReporting(dsn: String, environment: String, release: String, onTestDevice: Boolean = false) {
    if (dsn.isBlank()) return
    isTestDevice = onTestDevice
    Sentry.init { options ->
        options.dsn = dsn
        options.environment = environment
        options.release = release
        // No personal data: the app has no accounts, and device IPs are not needed for crash triage.
        options.sendDefaultPii = false
        // The app reports its own failures, without personal data (HandledFailure). On Apple, Sentry
        // would also report failed requests and keep a breadcrumb of each, with the full URL, and a
        // site's position or a search travels in a URL.
        options.enableCaptureFailedRequests = false
        options.beforeBreadcrumb = { breadcrumb -> breadcrumb.takeUnless { it.type == "http" || it.category == "http" } }
        // Handled failures group by what failed, not by the call stack that reported them.
        options.beforeSend = { event ->
            val feature = event.getTag(TAG_FEATURE)
            val reason = event.getTag(TAG_REASON)
            if (feature != null && reason != null) event.fingerprint = mutableListOf("handled-failure", feature, reason)
            // Every piece of feedback is an issue of its own, however alike two messages are.
            if (event.getTag(TAG_FEEDBACK) != null) event.fingerprint = mutableListOf("feedback", event.eventId.toString())
            // Lets Sentry's alert rules leave out what Google's test devices and emulators send
            // (Play's pre-launch report and app review try every button, Send feedback included).
            if (onTestDevice) event.setTag(TAG_TEST_DEVICE, "true")
            event
        }
    }
}

/**
 * Notes that a screen was shown, so a report sent later lists the screens that led up to it.
 * Called by each platform's navigation with a stable screen name such as `Photometry`.
 */
fun recordScreen(name: String) {
    val from = lastScreen
    if (name == from) return
    lastScreen = name
    Sentry.addBreadcrumb(Breadcrumb.navigation(from = from ?: "launch", to = name))
}

private var lastScreen: String? = null

private var isTestDevice = false

internal const val TAG_TEST_DEVICE = "test_device"

/**
 * False for a failure not worth reporting.
 *
 * - Open-Meteo's daily limit, from any phone: it counts requests per network address, and shared
 *   addresses (Google's review devices, carriers' shared addresses) reach it through other apps'
 *   use (#177). Nothing in the app can change that, and adding a site recovers by leaving
 *   elevation and time zone to fill in.
 * - App Check, from a test device (Google Play's pre-launch devices, or an emulator such as Play's
 *   app review uses), which emulators can never pass (#184, #185, #196).
 *
 * Everything else, crashes included, is reported, from test devices as from any phone.
 */
internal fun isReportedFrom(failure: HandledFailure, onTestDevice: Boolean): Boolean =
    !failure.isOpenMeteoLimit && !(onTestDevice && failure.feature in APP_CHECK_FEATURES)

private val HandledFailure.isOpenMeteoLimit: Boolean
    get() = feature == "site.point_details" && reason == "http_429"

private val APP_CHECK_FEATURES = setOf("appcheck.token", "appcheck.refused")

/** Reports a failure the app handled, so its cause can be seen in crash reporting. */
fun interface ErrorReporter {
    fun report(error: Throwable)
}

/**
 * Sends handled failures to Sentry; does nothing when reporting is off (debug builds). A
 * [HandledFailure] goes out once per launch for each [HandledFailure.key] and is tagged with its
 * feature and reason; a repeat only leaves a breadcrumb, which later reports show.
 */
internal object SentryErrorReporter : ErrorReporter by OncePerLaunch(
    send = send@{ error ->
        if (error is HandledFailure && !isReportedFrom(error, isTestDevice)) return@send
        if (error is HandledFailure) {
            Sentry.captureException(error) { scope ->
                scope.setTag(TAG_FEATURE, error.feature)
                scope.setTag(TAG_REASON, error.reason)
                error.subject?.let { scope.setTag(TAG_SUBJECT, it) }
                error.details.forEach { (key, value) -> scope.setExtra(key, value) }
            }
        } else {
            Sentry.captureException(reportedCause(error))
        }
    },
    repeated = { failure ->
        Sentry.addBreadcrumb(Breadcrumb.error("${failure.key} again"))
    },
)

/** Passes every error to [send], except a [HandledFailure] already sent this launch, which goes to [repeated]. */
internal class OncePerLaunch(
    private val send: (Throwable) -> Unit,
    private val repeated: (HandledFailure) -> Unit = {},
) : ErrorReporter {
    /** Keys sent this launch; a state flow for its atomic compare-and-set, as reports come from any thread. */
    private val sent = MutableStateFlow(emptySet<String>())

    override fun report(error: Throwable) {
        if (error is HandledFailure && !firstTime(error.key)) {
            repeated(error)
            return
        }
        send(error)
    }

    private fun firstTime(key: String): Boolean {
        while (true) {
            val current = sent.value
            if (key in current) return false
            if (sent.compareAndSet(current, current + key)) return true
        }
    }
}

internal const val TAG_FEATURE = "failure.feature"
internal const val TAG_REASON = "failure.reason"
internal const val TAG_SUBJECT = "failure.subject"
