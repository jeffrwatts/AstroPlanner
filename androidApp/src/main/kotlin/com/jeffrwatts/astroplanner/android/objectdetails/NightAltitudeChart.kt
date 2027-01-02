package com.jeffrwatts.astroplanner.android.objectdetails

import com.jeffrwatts.astroplanner.photometry.NightEvent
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
import com.jeffrwatts.astroplanner.android.ui.HOUR
import com.jeffrwatts.astroplanner.android.ui.at
import com.jeffrwatts.astroplanner.objectdetails.ChartEventKind
import com.jeffrwatts.astroplanner.objectdetails.ObjectNight
import com.jeffrwatts.astroplanner.objectdetails.chartEvents
import com.jeffrwatts.astroplanner.objectdetails.hourTicks
import kotlinx.datetime.toKotlinTimeZone
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.time.Instant

private const val MIN_ALTITUDE = -90.0
private const val MAX_ALTITUDE = 90.0
private val ALTITUDE_GRID = listOf(-90.0, -60.0, -30.0, 0.0, 30.0, 60.0, 90.0)

/**
 * Altitude across the night: the object in orange, the Moon in blue, time from dusk to dawn
 * on the x axis (labeled in the site's zone), the full altitude range −90° to 90° on the y axis with the
 * horizon drawn heavier and the area below it shaded. A dashed line marks [shownTime]. Modeled on
 * the earlier app's night arc chart.
 *
 * With [showEvents] (the full-screen view), the user's minimum altitude is drawn as a dashed
 * line, and the meridian crossing and minimum-altitude crossings get light dotted lines down to
 * the time axis, labeled with their times.
 */
@Composable
fun NightAltitudeChart(
    night: ObjectNight,
    zone: ZoneId,
    shownTime: Instant?,
    description: String,
    modifier: Modifier = Modifier,
    showEvents: Boolean = false,
    eventLabels: EventLabels? = null,
    predicted: List<NightEvent> = emptyList(),
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = TextStyle(fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
    val hourTicks = remember(night, zone) { night.hourTicks(zone.toKotlinTimeZone()) }
    // Margins fit the labels, which grow with the phone's font-size setting.
    val gap = with(density) { 6.dp.toPx() }
    val leftPad = ALTITUDE_GRID.maxOf { textMeasurer.measure("${it.toInt()}°", labelStyle).size.width } + gap
    val bottomPad = textMeasurer.measure("12 AM", labelStyle).size.height + gap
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

        // Outside astronomical night (all of it if there is none), lightly shaded.
        val dark = night.darkSpan
        if (dark == null) {
            drawRect(SkyColors.Twilight, topLeft = Offset(left, top), size = Size(width, height))
        } else {
            if (dark.start > night.chartStart) drawRect(SkyColors.Twilight, topLeft = Offset(left, top), size = Size(x(dark.start) - left, height))
            if (dark.end < night.chartEnd) drawRect(SkyColors.Twilight, topLeft = Offset(x(dark.end), top), size = Size(left + width - x(dark.end), height))
        }

        // Below the horizon, shaded.
        drawRect(Color.White.copy(alpha = 0.06f), topLeft = Offset(left, y(0.0)), size = Size(width, bottom - y(0.0)))

        ALTITUDE_GRID.forEach { alt ->
            val yy = y(alt)
            drawLine(Color.White.copy(alpha = if (alt == 0.0) 0.6f else 0.2f), Offset(left, yy), Offset(left + width, yy), strokeWidth = if (alt == 0.0) thin * 1.5f else thin)
            val label = textMeasurer.measure("${alt.toInt()}°", labelStyle)
            drawText(label, topLeft = Offset(0f, clampLabel(yy - label.size.height / 2f, 0f, size.height - label.size.height)))
        }
        // Every hour if the labels fit, else every 2, 3, 4 or 6 hours.
        val hourWidth = width / ((night.chartEnd - night.chartStart).inWholeMinutes / 60f)
        val labelWidth = textMeasurer.measure("12 AM", labelStyle).size.width + gap * 2
        val step = listOf(1, 2, 3, 4, 6).firstOrNull { it * hourWidth >= labelWidth } ?: 6
        hourTicks.filter { it.hour % step == 0 }.forEach { tick ->
            val xx = x(tick.time)
            drawLine(Color.White.copy(alpha = 0.12f), Offset(xx, top), Offset(xx, bottom), strokeWidth = thin)
            val label = textMeasurer.measure(tick.time.at(zone).format(HOUR), labelStyle)
            drawText(label, topLeft = Offset(clampLabel(xx - label.size.width / 2f, left, size.width - label.size.width), bottom + (bottomPad - label.size.height) / 2f))
        }

        clipRect(left, top, left + width, bottom) {
            track(night.samples.map { Offset(x(it.time), y(it.moonAltitudeDegrees)) }, SkyColors.MoonTrack, moonWidth)
            track(night.samples.map { Offset(x(it.time), y(it.objectAltitudeDegrees)) }, SkyColors.ObjectTrack, objectWidth)
            if (showEvents && eventLabels != null) {
                drawEvents(night, zone, eventLabels, ::x, ::y, top, bottom, left, width, textMeasurer, thin)
            }
            drawPredicted(predicted, zone, eventLabels?.predicted.takeIf { showEvents }, ::x, ::y, bottom, left, width, textMeasurer, thin)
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

/**
 * Keeps a label's position within [min]..[max]. When the canvas is smaller than the label the range
 * is empty ([max] < [min]); `coerceIn` throws then, so the label is pinned to [min] instead.
 */
internal fun clampLabel(value: Float, min: Float, max: Float): Float = value.coerceIn(min, max.coerceAtLeast(min))

/** Words for the event labels, from string resources; [predicted] names a variable's events ("Max"). */
class EventLabels(val meridian: String, val rising: String, val setting: String, val minimum: String, val predicted: String? = null)

/**
 * A variable star's predicted maxima or minima: a blue dot on the object's track. With [label]
 * (the full-screen view), a blue dotted line to the time axis and the time, just above the axis,
 * clear of the labels over the track; a label that would overlap the previous one is lifted a line.
 */
private fun DrawScope.drawPredicted(
    events: List<NightEvent>,
    zone: ZoneId,
    label: String?,
    x: (Instant) -> Float,
    y: (Double) -> Float,
    bottom: Float,
    left: Float,
    width: Float,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    thin: Float,
) {
    val style = TextStyle(fontSize = 13.sp, color = SkyColors.PredictedEvent)
    var previousRight = Float.NEGATIVE_INFINITY
    var lifted = false
    events.forEach { event ->
        val xx = x(event.time)
        val yy = y(event.altitudeDegrees)
        if (label != null) {
            val text = textMeasurer.measure("$label ${event.time.at(zone).format(CLOCK)}", style)
            val labelLeft = clampLabel(xx - text.size.width / 2f, left, left + width - text.size.width)
            lifted = labelLeft < previousRight && !lifted
            val labelTop = bottom - text.size.height * (if (lifted) 2 else 1) - 6f
            // The line stops above its label rather than running through the text.
            if (labelTop - 4f > yy) {
                drawLine(SkyColors.PredictedEvent.copy(alpha = 0.6f), Offset(xx, yy), Offset(xx, labelTop - 4f), strokeWidth = thin * 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f)))
            }
            drawText(text, topLeft = Offset(labelLeft, labelTop))
            previousRight = labelLeft + text.size.width + 12f
        }
        drawCircle(Color.Black, radius = thin * 5.5f, center = Offset(xx, yy))
        drawCircle(SkyColors.PredictedEvent, radius = thin * 4, center = Offset(xx, yy))
    }
}

/**
 * The minimum-altitude line, then each event: a dotted line from the object's track down to the
 * time axis, and its name and time above the track. Labels that would overlap a
 * neighbour's are lifted a line.
 */
private fun DrawScope.drawEvents(
    night: ObjectNight,
    zone: ZoneId,
    labels: EventLabels,
    x: (Instant) -> Float,
    y: (Double) -> Float,
    top: Float,
    bottom: Float,
    left: Float,
    width: Float,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    thin: Float,
) {
    val minimum = night.minimumAltitudeDegrees
    val faint = Color.White.copy(alpha = 0.45f)
    val minimumY = y(minimum)
    drawLine(faint, Offset(left, minimumY), Offset(left + width, minimumY), strokeWidth = thin, pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f)))
    val labelStyle = TextStyle(fontSize = 13.sp, color = Color.White)
    val minimumLabel = textMeasurer.measure(labels.minimum.format(minimum.roundToInt()), labelStyle.copy(color = faint))
    drawText(minimumLabel, topLeft = Offset(left + width - minimumLabel.size.width - 4f, minimumY - minimumLabel.size.height - 2f))

    val dotted = PathEffect.dashPathEffect(floatArrayOf(4f, 8f))
    var previousRight = Float.NEGATIVE_INFINITY
    var lifted = false
    night.chartEvents().forEach { event ->
        val xx = x(event.time)
        val yy = y(event.altitudeDegrees)
        drawLine(Color.White.copy(alpha = 0.55f), Offset(xx, yy), Offset(xx, bottom), strokeWidth = thin * 1.5f, pathEffect = dotted)
        drawCircle(SkyColors.ObjectTrack, radius = thin * 4, center = Offset(xx, yy))
        val name = when (event.kind) {
            ChartEventKind.MERIDIAN -> labels.meridian
            ChartEventKind.RISES_ABOVE_MINIMUM -> labels.rising.format(minimum.roundToInt())
            ChartEventKind.SETS_BELOW_MINIMUM -> labels.setting.format(minimum.roundToInt())
        }
        val text = textMeasurer.measure("$name\n${event.time.at(zone).format(CLOCK)}", labelStyle)
        val labelLeft = clampLabel(xx - text.size.width / 2f, left, left + width - text.size.width)
        lifted = labelLeft < previousRight && !lifted
        val lift = if (lifted) text.size.height + 6f else 0f
        val labelTop = (yy - text.size.height - 10f - lift).coerceAtLeast(top)
        drawText(text, topLeft = Offset(labelLeft, labelTop))
        previousRight = labelLeft + text.size.width + 12f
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
