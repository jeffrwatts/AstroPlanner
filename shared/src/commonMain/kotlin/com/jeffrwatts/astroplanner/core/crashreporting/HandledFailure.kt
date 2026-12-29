package com.jeffrwatts.astroplanner.core.crashreporting

import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

/**
 * A failure the app recovered from, but that means something is wrong for the person using it:
 * a published file it can't read, a service that refuses it, a site left without a time zone.
 * Reported so it can be found and fixed although nothing crashed.
 *
 * [feature] and [reason] are short, stable codes (`feed.catalog`, `http_404`) that reports are
 * grouped and searched by. [subject] names the thing affected when there can be several, such
 * as a star's id; each [key] is reported once a launch. [details] are extra facts for whoever
 * looks into it. None of these may carry personal data: no positions, site names or file contents.
 */
class HandledFailure(
    val feature: String,
    val reason: String,
    val subject: String? = null,
    val details: Map<String, String> = emptyMap(),
    cause: Throwable? = null,
) : Exception(listOfNotNull("$feature: $reason", subject).joinToString(" "), cause) {
    val key: String get() = listOfNotNull(feature, reason, subject).joinToString("/")
}

/**
 * Reports a failed download of a published file, unless the phone was simply offline: an error
 * status or a file that can't be read means the file or the app needs fixing.
 */
internal fun ErrorReporter.reportDownloadFailure(feature: String, error: Throwable) {
    val reason = downloadFailureReason(error) ?: return
    report(HandledFailure(feature, reason, cause = error))
}

/** `http_404`, `unreadable` or `unexpected`; null for a failed connection, which is no fault of ours. */
internal fun downloadFailureReason(error: Throwable): String? = when (error) {
    is ResponseException -> "http_${error.response.status.value}"
    is ContentConvertException, is SerializationException, is IllegalArgumentException -> "unreadable"
    // Includes timeouts, which Ktor reports as IOExceptions.
    is IOException -> null
    else -> "unexpected"
}
