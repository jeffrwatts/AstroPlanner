package com.jeffrwatts.astroplanner.android.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeffrwatts.astroplanner.fieldofview.FieldMarker
import com.jeffrwatts.astroplanner.fieldofview.FieldMarkerKind

/**
 * The variable (blue, named) and its chart's comparison or standard stars (yellow, with the
 * chart's labels) circled at the screen positions given (off-screen ones are skipped), upright.
 * Where stars crowd together (a field zoomed out) each circle shrinks to half the distance to its
 * nearest neighbour, and a label that finds no corner clear of the circles and other labels is
 * left out; zooming in brings them back. Used by field of view and the details picture. Labels have a dark shadow to read against stars.
 */
internal fun DrawScope.drawStarMarkers(placed: List<Pair<FieldMarker, Offset>>, textMeasurer: TextMeasurer) {
    val full = 12.dp.toPx()
    val smallest = 4.dp.toPx()
    val stroke = 2.dp.toPx()
    val margin = full * 4
    val shown = placed.filter { (_, c) -> c.x > -margin && c.x < size.width + margin && c.y > -margin && c.y < size.height + margin }
    val radii = shown.map { (marker, c) ->
        val nearest = shown.minOfOrNull { (_, o) -> if (o == c) Float.MAX_VALUE else (o - c).getDistance() } ?: Float.MAX_VALUE
        val base = if (marker.kind == FieldMarkerKind.TARGET) full * 1.3f else full
        (nearest / 2).coerceIn(smallest, base)
    }
    shown.forEachIndexed { i, (marker, c) ->
        val color = if (marker.kind == FieldMarkerKind.TARGET) TARGET_MARKER else COMPARISON_MARKER
        drawCircle(Color.Black.copy(alpha = 0.6f), radius = radii[i], center = c, style = Stroke(width = stroke * 2.5f))
        drawCircle(color, radius = radii[i], center = c, style = Stroke(width = stroke))
    }
    val taken = shown.mapIndexed { i, (_, c) -> Rect(c, radii[i]) }.toMutableList()
    // The variable's label is placed first, so it gets the best spot.
    shown.indices.sortedByDescending { shown[it].first.kind == FieldMarkerKind.TARGET }.forEach { i ->
        val (marker, c) = shown[i]
        val color = if (marker.kind == FieldMarkerKind.TARGET) TARGET_MARKER else COMPARISON_MARKER
        val text = textMeasurer.measure(marker.label, TextStyle(color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold, shadow = Shadow(Color.Black, blurRadius = 6f)))
        val w = text.size.width.toFloat()
        val h = text.size.height.toFloat()
        val near = radii[i] * 0.75f
        // Upper right, upper left, lower right, lower left: the first clear of every circle and label.
        val spot = listOf(
            Offset(c.x + near, c.y - near - h),
            Offset(c.x - near - w, c.y - near - h),
            Offset(c.x + near, c.y + near),
            Offset(c.x - near - w, c.y + near),
        ).map { Rect(it, Size(w, h)) }.firstOrNull { candidate ->
            taken.withIndex().none { (j, r) -> j != i && r.overlaps(candidate) }
        } ?: return@forEach
        taken += spot
        drawText(text, topLeft = spot.topLeft)
    }
}

private val COMPARISON_MARKER = Color(0xFFFFD700)
private val TARGET_MARKER = Color(0xFF7FD4FF)
