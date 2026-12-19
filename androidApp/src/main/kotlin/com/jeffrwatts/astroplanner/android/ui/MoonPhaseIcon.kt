package com.jeffrwatts.astroplanner.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.jeffrwatts.astroplanner.astro.MoonPhase
import kotlin.math.abs

private val Lit = Color(0xFFF0DFA0)
private val Dark = Color(0xFF1C2840)
private val Rim = Color(0xFF4A5870)

/**
 * The Moon's phase as seen from the northern hemisphere: lit on the right while waxing, on the
 * left while waning. Decorative; the phase is also given in text beside it.
 */
@Composable
fun MoonPhaseIcon(phase: MoonPhase, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        val f = phase.illuminatedFraction.toFloat().coerceIn(0f, 1f)
        drawCircle(Dark, radius = r, center = center)
        drawCircle(Rim, radius = r, center = center, style = Stroke(width = 1.5f))
        if (f < 0.02f) return@Canvas

        // The lit part: half the disc on the lit side, closed by the terminator, an ellipse
        // whose half-width shrinks to zero at quarter phase.
        val terminatorHalfWidth = r * abs(2f * f - 1f)
        val disc = Rect(center, r)
        val terminator = Rect(center.x - terminatorHalfWidth, center.y - r, center.x + terminatorHalfWidth, center.y + r)
        val litSide = if (phase.isWaxing) 180f else -180f
        // A crescent's terminator bulges toward the lit side; a gibbous moon's away from it.
        val terminatorSweep = if (phase.isWaxing == (f < 0.5f)) -180f else 180f
        val lit = Path().apply {
            moveTo(center.x, center.y - r)
            arcTo(disc, startAngleDegrees = -90f, sweepAngleDegrees = litSide, forceMoveTo = false)
            arcTo(terminator, startAngleDegrees = 90f, sweepAngleDegrees = terminatorSweep, forceMoveTo = false)
            close()
        }
        drawPath(lit, Lit)
    }
}
