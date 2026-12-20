package com.jeffrwatts.astroplanner.objectdetails

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

// What the night altitude chart marks, worked out once for both platforms. The screens choose
// the words, the clock format and how many hour labels fit.

/** A whole hour on the chart's time axis; [hour] is 0–23 in the site's zone. */
data class HourTick(val time: Instant, val hour: Int)

/** Whole hours in the site's [zone] inside the chart, leaving out those within 30 minutes of either end. */
fun ObjectNight.hourTicks(zone: TimeZone): List<HourTick> {
    // Truncate to the hour on the site's clock (zones such as India's are half an hour off UTC).
    val offset = zone.offsetAt(chartStart).totalSeconds
    val local = chartStart.epochSeconds + offset
    var t = Instant.fromEpochSeconds(local - local.mod(3600L) - offset) + 1.hours
    return buildList {
        while (t <= chartEnd) {
            if (t - chartStart >= 30.minutes && chartEnd - t >= 30.minutes) {
                add(HourTick(t, t.toLocalDateTime(zone).hour))
            }
            t += 1.hours
        }
    }
}

enum class ChartEventKind { MERIDIAN, RISES_ABOVE_MINIMUM, SETS_BELOW_MINIMUM }

/** A marked moment on the chart, at the object's altitude then. */
data class ChartEvent(val time: Instant, val altitudeDegrees: Double, val kind: ChartEventKind)

/** The meridian crossing, if in the chart, and each minimum-altitude crossing, in time order. */
fun ObjectNight.chartEvents(): List<ChartEvent> = buildList {
    transitInChart?.let { add(ChartEvent(it, transitAltitudeDegrees, ChartEventKind.MERIDIAN)) }
    minimumAltitudeCrossings.forEach {
        val kind = if (it.isRising) ChartEventKind.RISES_ABOVE_MINIMUM else ChartEventKind.SETS_BELOW_MINIMUM
        add(ChartEvent(it.time, minimumAltitudeDegrees, kind))
    }
}.sortedBy { it.time }
