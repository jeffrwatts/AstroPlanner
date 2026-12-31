package com.jeffrwatts.astroplanner.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeffrwatts.astroplanner.android.theme.SkyColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * A screen with nothing in it yet: an optional icon, a heading, a line on what the screen is for,
 * then [content] (an example picture, the buttons that fill it). Scrolls, so large text never
 * pushes the buttons off the screen.
 */
@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, icon: ImageVector? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        content()
    }
}

/** A full-width main button for an empty screen. */
@Composable
fun EmptyStateButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick = onClick, modifier = modifier.fillMaxWidth().widthIn(max = 480.dp).heightIn(min = 56.dp)) { Text(text) }
}

/** A full-width second button for an empty screen. */
@Composable
fun EmptyStateOutlinedButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().widthIn(max = 480.dp).heightIn(min = 56.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
    ) { Text(text) }
}

/** A choice with a line under it saying what it opens, as Photometry's Add sheet words it. */
@Composable
fun EmptyStateChoice(title: String, detail: String, onClick: () -> Unit, primary: Boolean = false) {
    val label = @Composable {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
    }
    val modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).heightIn(min = 64.dp)
    val shape = RoundedCornerShape(16.dp)
    if (primary) {
        Button(onClick = onClick, modifier = modifier, shape = shape) { label() }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier, shape = shape) { label() }
    }
}

/** A framed example picture with a caption under it. */
@Composable
private fun ExampleFrame(caption: String, description: String, picture: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clearAndSetSemantics { contentDescription = description },
    ) {
        picture()
        Text(
            caption,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f), RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

/**
 * A drawn example of the night chart a variable star's details show: its altitude through the
 * night with predicted maxima as blue dots, timed. A fixed picture, the same for everyone.
 */
@Composable
fun ExampleNightChart(caption: String, description: String) {
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
    val eventStyle = TextStyle(fontSize = 11.sp, color = SkyColors.PredictedEvent)
    ExampleFrame(caption, description) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1.9f).padding(start = 8.dp, end = 10.dp, top = 10.dp, bottom = 4.dp)) {
            val left = 30.dp.toPx()
            val bottom = size.height - 18.dp.toPx()
            val top = 4.dp.toPx()
            fun x(hour: Double) = (left + (size.width - left) * (hour - 19) / 10).toFloat()
            fun y(alt: Double) = (top + (bottom - top) * (90 - alt.coerceIn(-10.0, 90.0)) / 100).toFloat()
            fun star(hour: Double) = if (abs(hour - 24.5) < 6.2) 72 * cos((hour - 24.5) / 6.2 * PI / 2) else -8.0
            fun moon(hour: Double) = if (abs(hour - 20.5) < 4.2) 40 * cos((hour - 20.5) / 4.2 * PI / 2) else -8.0
            drawRect(Color.White.copy(alpha = 0.06f), topLeft = Offset(left, y(0.0)), size = androidx.compose.ui.geometry.Size(size.width - left, bottom - y(0.0)))
            listOf(0, 30, 60, 90).forEach { alt ->
                drawLine(Color.White.copy(alpha = if (alt == 0) 0.6f else 0.2f), Offset(left, y(alt.toDouble())), Offset(size.width, y(alt.toDouble())))
                val label = textMeasurer.measure("$alt°", labelStyle)
                drawText(label, topLeft = Offset(0f, y(alt.toDouble()) - label.size.height / 2f))
            }
            listOf(19 to "7 PM", 21 to "9 PM", 23 to "11 PM", 25 to "1 AM", 27 to "3 AM").forEach { (hour, text) ->
                drawLine(Color.White.copy(alpha = 0.12f), Offset(x(hour.toDouble()), top), Offset(x(hour.toDouble()), bottom))
                val label = textMeasurer.measure(text, labelStyle)
                drawText(label, topLeft = Offset((x(hour.toDouble()) - label.size.width / 2f).coerceAtLeast(left), bottom + 3.dp.toPx()))
            }
            // Each track is drawn only while it is above the horizon.
            fun track(alt: (Double) -> Double, color: Color, width: Float) {
                val path = Path()
                var drawing = false
                (0..100).forEach { i ->
                    val hour = 19 + i / 10.0
                    val up = alt(hour) >= 0
                    if (up && drawing) path.lineTo(x(hour), y(alt(hour))) else if (up) path.moveTo(x(hour), y(alt(hour)))
                    drawing = up
                }
                drawPath(path, color, style = Stroke(width))
            }
            track(::moon, SkyColors.MoonTrack, 2.dp.toPx())
            track(::star, SkyColors.ObjectTrack, 3.dp.toPx())
            listOf(21.7 to "Max 9:42 PM", 23.55 to "Max 11:33 PM", 25.4 to "Max 1:24 AM").forEachIndexed { i, (hour, text) ->
                val label = textMeasurer.measure(text, eventStyle)
                val labelTop = bottom - label.size.height * (if (i == 1) 2 else 1) - 4.dp.toPx()
                val dot = Offset(x(hour), y(star(hour)))
                drawLine(
                    SkyColors.PredictedEvent.copy(alpha = 0.6f), dot, Offset(dot.x, labelTop - 2.dp.toPx()), strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f)),
                )
                drawText(label, topLeft = Offset(dot.x - label.size.width / 2f, labelTop))
                drawCircle(Color.Black, radius = 5.5.dp.toPx(), center = dot)
                drawCircle(SkyColors.PredictedEvent, radius = 4.dp.toPx(), center = dot)
            }
        }
    }
}

/** A drawn example of the top of an object's page, with its bookmark button circled. */
@Composable
fun ExampleBookmark(caption: String, description: String) {
    ExampleFrame(caption, description) {
        // The top of an object's page as the app draws it, with the bookmark ringed and the rest dimmed.
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            Text("Andromeda Galaxy", style = MaterialTheme.typography.titleLarge, maxLines = 1, modifier = Modifier.weight(1f))
            Box(
                Modifier
                    .size(52.dp)
                    .border(6.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), CircleShape)
                    .padding(6.dp)
                    .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(BookmarkBorderIcon, contentDescription = null)
            }
        }
        Column(Modifier.fillMaxWidth().alpha(0.45f).padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
            ExampleGalaxy(Modifier.fillMaxWidth().aspectRatio(2.4f))
            Text(
                "M 31 · Spiral Galaxy · Andromeda",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExampleChip("Field of view")
                ExampleChip("AstroBin")
            }
        }
    }
}

/** A dark picture of a tilted galaxy among a few stars, standing in for an object's photo. */
@Composable
private fun ExampleGalaxy(modifier: Modifier) {
    Canvas(modifier.background(Color(0xFF111111))) {
        val stars = listOf(0.08f to 0.2f, 0.2f to 0.75f, 0.33f to 0.35f, 0.62f to 0.15f, 0.78f to 0.8f, 0.9f to 0.3f, 0.5f to 0.9f)
        stars.forEach { (fx, fy) -> drawCircle(Color.White.copy(alpha = 0.7f), 1.5.dp.toPx(), Offset(size.width * fx, size.height * fy)) }
        rotate(-35f) {
            val w = size.height * 1.1f
            val h = size.height * 0.32f
            drawOval(Color(0xFFBFB6A6).copy(alpha = 0.35f), Offset(center.x - w / 2, center.y - h / 2), Size(w, h))
            drawOval(Color(0xFFE8E0D0).copy(alpha = 0.7f), Offset(center.x - w / 5, center.y - h / 4), Size(w / 2.5f, h / 2))
            drawCircle(Color.White, h / 7, center)
        }
    }
}

@Composable
private fun ExampleChip(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}
