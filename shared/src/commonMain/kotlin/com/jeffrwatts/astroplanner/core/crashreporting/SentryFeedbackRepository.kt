package com.jeffrwatts.astroplanner.core.crashreporting

import com.jeffrwatts.astroplanner.feedback.data.Feedback
import com.jeffrwatts.astroplanner.feedback.data.FeedbackRepository
import com.jeffrwatts.astroplanner.feedback.data.FeedbackResult
import io.sentry.kotlin.multiplatform.Sentry

/**
 * Feedback as a Sentry event of its own, tagged `feedback.about` and `feedback.subject`, with the
 * text and context as extras. Each one is its own issue (see [initCrashReporting]), so each opens
 * one GitHub issue. Sentry keeps an event made offline and sends it later.
 *
 * Not also sent as Sentry user feedback: Sentry files that as a second issue, with the event's
 * tags, so one message would open two GitHub issues.
 */
internal object SentryFeedbackRepository : FeedbackRepository {
    override fun send(feedback: Feedback): FeedbackResult {
        if (!Sentry.isEnabled()) return FeedbackResult.NOT_SENT_IN_DEVELOPMENT
        Sentry.captureMessage(feedbackTitle(feedback)) { scope ->
            scope.setTag(TAG_FEEDBACK, feedback.about)
            feedback.subject?.let { scope.setTag(TAG_FEEDBACK_SUBJECT, it) }
            scope.setExtra("message", feedback.message)
            feedback.context.forEach { (key, value) -> scope.setExtra(key, value) }
        }
        return FeedbackResult.SENT
    }
}

/** "Feedback (MP UMa): The maximum came an hour early…", short enough for an issue title. */
internal fun feedbackTitle(feedback: Feedback): String {
    val about = feedback.subject?.let { " ($it)" }.orEmpty()
    val firstLine = feedback.message.trim().lineSequence().first()
    val shortened = if (firstLine.length > TITLE_TEXT_LENGTH) firstLine.take(TITLE_TEXT_LENGTH).trimEnd() + "…" else firstLine
    return "Feedback$about: $shortened"
}

private const val TITLE_TEXT_LENGTH = 80

internal const val TAG_FEEDBACK = "feedback.about"
internal const val TAG_FEEDBACK_SUBJECT = "feedback.subject"
