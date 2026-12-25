package com.jeffrwatts.astroplanner.skytonight

import com.jeffrwatts.astroplanner.astro.Night
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** What the date, time and Moon header shows; the same on Tonight and My list. */
data class NightView(
    /** The moment shown: now (updated every minute) or the planned time. */
    val time: Instant,
    val isLive: Boolean,
    /** The dark period containing [time], or the next one; null if the Sun never gets 18° down. */
    val night: Night?,
    val moon: MoonSummary,
) {
    /** Where [time] falls in the night, from 0 (dusk) to 1 (dawn), or null outside it. Drives the slider. */
    val nightProgress: Float? = night?.let { progressThrough(it, time) }

    /**
     * The date of the evening shown, in the site's [zone], for the date header and picker: the
     * night's dusk while [time] is inside the night (so 2 AM still reads as the evening before),
     * otherwise [time].
     */
    fun eveningDate(zone: TimeZone): LocalDate {
        val reference = if (night != null && nightProgress != null) night.darkStart else time
        return reference.toLocalDateTime(zone).date
    }

    internal companion object {
        fun progressThrough(night: Night, at: Instant): Float? =
            if (at < night.darkStart || at > night.darkEnd) null
            else ((at - night.darkStart) / (night.darkEnd - night.darkStart)).toFloat()
    }
}
