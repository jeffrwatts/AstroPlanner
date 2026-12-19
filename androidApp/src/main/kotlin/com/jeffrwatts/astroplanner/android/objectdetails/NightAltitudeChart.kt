package com.jeffrwatts.astroplanner.android.objectdetails

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeffrwatts.astroplanner.android.theme.SkyColors
import com.jeffrwatts.astroplanner.android.ui.CLOCK
import com.jeffrwatts.astroplanner.android.ui.at
import com.jeffrwatts.astroplanner.objectdetails.ObjectNight
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private const val MIN_ALTITUDE = -90.0
private const val MAX_ALTITUDE = 90.0
private val ALTITUDE_GRID = listOf(-90.0, -60.0, -30.0, 0.0, 30.0, 60.0, 90.0)

/**
 * Altitude across the night: the object in orange, the Moon in blue, time from dusk to dawn
 * on the x axis (labeled in the site's zone), the full altitude range −90° to 90° on the y axis with the
 * horizon drawn heavier and the area below it shaded. A dashed line marks [shownTime]. Modeled on
 * the earlier app's night arc chart.
 */
@Composable
fun NightAltitudeChart(
    night: ObjectNight,
    zone: ZoneId,
    shownTime: Instant?,
    description: String,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = TextStyle(fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
    val hourTicks = remember(night, zone) { hourTicks(night, zone) }
    // Margins fit the labels, which grow with the phone's font-size setting.
    val gap = with(density) { 6.dp.toPx() }
    val leftPad = ALTITUDE_GRID.maxOf { textMeasurer.measure("${it.toInt()}°", labelStyle).size.width } + gap
    val bottomPad = textMeasurer.measure("00:00", labelStyle).size.height + gap
    val thin = with(density) { 1.dp.toPx() }
    val objectWidth = with(density) { 3.dp.toPx() }
    val moonWidth = with(density) { 2.dp.toPx() }

    Canvas(modifier.semantics { contentDescription = description }) {
        val left = leftPad
        val top = with(density) { 8.dp.toPx() }
        val bottom = size.height - bottomPad
        val width = size.width - left
        val height = bottom - top
        val span = (night.chartEnd - night.chartStart).inWholeMilliseconds.toFloat()
        fun x(t: Instant) = left + width * ((t - night.chartStart).inWholeMilliseconds / span)
        fun y(alt: Double) = top + height * ((MAX_ALTITUDE - alt.coerceIn(MIN_ALTITUDE, MAX_ALTITUDE)) / (MAX_ALTITUDE - MIN_ALTITUDE)).toFloat()

        // Below the horizon, shaded.
        drawRect(Color.White.copy(alpha = 0.06f), topLeft = Offset(left, y(0.0)), size = Size(width, bottom - y(0.0)))

        ALTITUDE_GRID.forEach { alt ->
            val yy = y(alt)
            drawLine(Color.White.copy(alpha = if (alt == 0.0) 0.6f else 0.2f), Offset(left, yy), Offset(left + width, yy), strokeWidth = if (alt == 0.0) thin * 1.5f else thin)
            val label = textMeasurer.measure("${alt.toInt()}°", labelStyle)
            drawText(label, topLeft = Offset(0f, (yy - label.size.height / 2f).coerceIn(0f, size.height - label.size.height)))
        }
        // Every hour if the labels fit, else every 2, 3, 4 or 6 hours.
        val hourWidth = width / ((night.chartEnd - night.chartStart).inWholeMinutes / 60f)
        val labelWidth = textMeasurer.measure("00:00", labelStyle).size.width + gap * 2
        val step = listOf(1, 2, 3, 4, 6).firstOrNull { it * hourWidth >= labelWidth } ?: 6
        hourTicks.filter { it.hour % step == 0 }.forEach { (time, _, text) ->
            val xx = x(time)
            drawLine(Color.White.copy(alpha = 0.12f), Offset(xx, top), Offset(xx, bottom), strokeWidth = thin)
            val label = textMeasurer.measure(text, labelStyle)
            drawText(label, topLeft = Offset((xx - label.size.width / 2f).coerceIn(left, size.width - label.size.width), bottom + (bottomPad - label.size.height) / 2f))
        }

        clipRect(left, top, left + width, bottom) {
            track(night.samples.map { Offset(x(it.time), y(it.moonAltitudeDegrees)) }, SkyColors.MoonTrack, moonWidth)
            track(night.samples.map { Offset(x(it.time), y(it.objectAltitudeDegrees)) }, SkyColors.ObjectTrack, objectWidth)
            if (shownTime != null && shownTime in night.chartStart..night.chartEnd) {
                val xx = x(shownTime)
                drawLine(
                    Color.White.copy(alpha = 0.7f), Offset(xx, top), Offset(xx, bottom), strokeWidth = thin * 1.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
                )
            }
        }
    }
}

private fun DrawScope.track(points: List<Offset>, color: Color, width: Float) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    drawPath(path, color, style = Stroke(width = width))
}

private data class HourTick(val time: Instant, val hour: Int, val label: String)

/** Whole hours inside the chart, leaving out those too close to the ends for a label. */
private fun hourTicks(night: ObjectNight, zone: ZoneId): List<HourTick> {
    var t = night.chartStart.at(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1)
    val end = night.chartEnd.at(zone)
    return buildList {
        while (!t.isAfter(end)) {
            val instant = Instant.fromEpochMilliseconds(t.toInstant().toEpochMilli())
            if (instant - night.chartStart >= 30.minutes && night.chartEnd - instant >= 30.minutes) {
                add(HourTick(instant, t.hour, instant.at(zone).format(CLOCK)))
            }
            t = t.plusHours(1)
        }
    }
}
