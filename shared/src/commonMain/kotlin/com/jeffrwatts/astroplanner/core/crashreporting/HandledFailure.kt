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
 *
 * The [cause] is kept only as [ReportedCause]s, whose messages have personal data taken out: an
 * error's own message can hold a request URL with a position in it, or the text of a file.
 */
class HandledFailure(
    val feature: String,
    val reason: String,
    val subject: String? = null,
    val details: Map<String, String> = emptyMap(),
    cause: Throwable? = null,
) : Exception(listOfNotNull("$feature: $reason", subject).joinToString(" "), cause?.let(::reportedCause)) {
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

/**
 * `http_404`, `unreadable` or `unexpected`; null for a failed connection or a transient gateway
 * error (502, 503, 504), which are no fault of ours and clear up on the next refresh.
 */
internal fun downloadFailureReason(error: Throwable): String? = when (error) {
    is ResponseException -> error.response.status.value.takeUnless { it in TRANSIENT_GATEWAY_STATUSES }?.let { "http_$it" }
    is ContentConvertException, is SerializationException, is IllegalArgumentException -> "unreadable"
    // Includes timeouts, which Ktor reports as IOExceptions.
    is IOException -> null
    else -> "unexpected"
}

/**
 * A cause as it is reported: the original error's type and its message with personal data taken
 * out (see [withoutPersonalData]), and its own cause reported the same way.
 */
class ReportedCause internal constructor(val type: String, message: String?, cause: ReportedCause?) :
    Exception(listOfNotNull(type, message).joinToString(": "), cause)

internal fun reportedCause(error: Throwable, depth: Int = 0): ReportedCause =
    error as? ReportedCause ?: ReportedCause(
        type = error::class.simpleName ?: "Throwable",
        message = error.message?.withoutPersonalData(),
        cause = error.cause?.takeIf { depth < MAX_CAUSE_DEPTH && it !== error }?.let { reportedCause(it, depth + 1) },
    )

/**
 * An error message with what could identify a person or place taken out: only its first line
 * (kotlinx.serialization appends the input it failed on), nothing from Ktor's response `Text:`
 * on, no query strings in URLs (positions and search text travel there), and no decimal numbers
 * precise enough to be a coordinate. Short enough to read at a glance.
 */
internal fun String.withoutPersonalData(): String = lineSequence().first()
    .substringBefore(" Text:")
    .replace(URL_QUERY, "$1")
    .replace(PRECISE_NUMBER, "#")
    .trim()
    .take(MAX_MESSAGE_LENGTH)

private val URL_QUERY = Regex("""(\b[a-z]+://[^\s?#)"']*)[?#][^\s)"']*""", RegexOption.IGNORE_CASE)
private val PRECISE_NUMBER = Regex("""-?\d+\.\d{3,}""")
private val TRANSIENT_GATEWAY_STATUSES = setOf(502, 503, 504)
private const val MAX_MESSAGE_LENGTH = 200
private const val MAX_CAUSE_DEPTH = 5
