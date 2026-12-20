package com.jeffrwatts.astroplanner.android.alignment

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeffrwatts.astroplanner.alignment.ClockPosition
import com.jeffrwatts.astroplanner.alignment.PolarAlignmentUiState
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.core.format.formatDecimal
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.toJavaInstant

/**
 * Polaris's position around the pole as a clock face, for placing it in a polar scope or a
 * finder's reticle. Flips match the optics; the time is live.
 */
@Composable
fun PolarisClockTab(uiState: PolarAlignmentUiState, actions: PolarAlignmentActions) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val clock = uiState.clock
        val position = uiState.polarisPosition
        when {
            uiState.needsLocation -> {
                Text(stringResource(R.string.align_needs_location), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = actions.onOpenSettings) { Text(stringResource(R.string.sky_open_settings)) }
            }
            uiState.isSouthern || clock == null || position == null ->
                Text(stringResource(R.string.clock_southern), style = MaterialTheme.typography.titleLarge)
            else -> {
                Text(
                    stringResource(R.string.clock_polaris_at, clock.label),
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.fillMaxWidth(),
                )
                ClockFace(clock, Modifier.fillMaxWidth().widthIn(max = 420.dp).aspectRatio(1f))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val hours = position.hourAngleHours
                    val wholeHours = hours.toInt()
                    val minutes = ((hours - wholeHours) * 60).toInt()
                    Text(stringResource(R.string.clock_hour_angle, wholeHours, minutes), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.clock_distance, formatDecimal(position.distanceFromPoleDegrees, 2)), style = MaterialTheme.typography.bodyLarge)
                    uiState.time?.let { time ->
                        val zone = uiState.timeZoneId?.let(ZoneId::of) ?: ZoneId.systemDefault()
                        val text = time.toJavaInstant().atZone(zone).format(TIME)
                        Text(stringResource(R.string.clock_time, text), style = MaterialTheme.typography.bodyLarge)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = uiState.flipHorizontal, onClick = actions.onFlipHorizontal, label = { Text(stringResource(R.string.fov_flip_horizontal)) })
                        FilterChip(selected = uiState.flipVertical, onClick = actions.onFlipVertical, label = { Text(stringResource(R.string.fov_flip_vertical)) })
                    }
                    Text(stringResource(R.string.clock_flip_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** A 12-hour dial with the pole at its centre and Polaris on the ring at [clock]. */
@Composable
private fun ClockFace(clock: ClockPosition, modifier: Modifier) {
    val textMeasurer = rememberTextMeasurer()
    val ringColor = MaterialTheme.colorScheme.onSurface
    val description = stringResource(R.string.clock_description, clock.label)
    Canvas(modifier.semantics { contentDescription = description }) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension / 2 * 0.72f
        fun onDial(hours: Double, r: Float): Offset {
            val angle = hours / 12.0 * 2 * PI
            return center + Offset((sin(angle) * r).toFloat(), (-cos(angle) * r).toFloat())
        }
        drawCircle(ringColor.copy(alpha = 0.5f), radius, center, style = Stroke(2.dp.toPx()))
        // A tick every quarter hour, longer each hour.
        for (i in 0 until 48) {
            val hourMark = i % 4 == 0
            val inner = radius * if (hourMark) 0.86f else 0.93f
            drawLine(
                ringColor.copy(alpha = if (hourMark) 0.9f else 0.4f),
                onDial(i / 4.0, inner),
                onDial(i / 4.0, radius),
                strokeWidth = (if (hourMark) 3f else 1.5f).dp.toPx(),
            )
        }
        val numberStyle = TextStyle(color = ringColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        listOf(12, 3, 6, 9).forEach { hour ->
            val text = textMeasurer.measure(hour.toString(), numberStyle)
            val at = onDial(hour.toDouble(), radius * 1.18f)
            drawText(text, topLeft = at - Offset(text.size.width / 2f, text.size.height / 2f))
        }
        // The pole: a small cross.
        val arm = 8.dp.toPx()
        drawLine(ringColor, center - Offset(arm, 0f), center + Offset(arm, 0f), strokeWidth = 2.dp.toPx())
        drawLine(ringColor, center - Offset(0f, arm), center + Offset(0f, arm), strokeWidth = 2.dp.toPx())
        val star = onDial(clock.hours, radius)
        drawLine(POLARIS_DOT.copy(alpha = 0.6f), center, star, strokeWidth = 2.dp.toPx())
        drawCircle(POLARIS_DOT, radius = 11.dp.toPx(), center = star)
    }
}

private val POLARIS_DOT = Color(0xFFFFB74D)
private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm:ss a")
