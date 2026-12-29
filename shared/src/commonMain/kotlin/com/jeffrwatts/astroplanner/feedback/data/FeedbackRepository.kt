package com.jeffrwatts.astroplanner.feedback.data

/**
 * Feedback typed by the person using the app, with facts about what they were looking at.
 * [about] is a short code (`general`, `photometry_star`); [subject] the object it is about, by id.
 * [context] holds what the app knew: never coordinates or other personal data.
 */
data class Feedback(
    val message: String,
    val about: String,
    val subject: String? = null,
    val context: Map<String, String> = emptyMap(),
)

enum class FeedbackResult {
    /** Handed to crash reporting, which sends it now or once the phone is back online. */
    SENT,

    /** Development builds report nothing, feedback included. */
    NOT_SENT_IN_DEVELOPMENT,
}

/** Sends feedback where crashes and failures go, so it reaches the same triage. */
interface FeedbackRepository {
    fun send(feedback: Feedback): FeedbackResult
}
