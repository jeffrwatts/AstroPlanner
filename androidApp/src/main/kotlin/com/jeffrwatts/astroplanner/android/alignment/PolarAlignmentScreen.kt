package com.jeffrwatts.astroplanner.android.alignment

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.alignment.HorizontalDirection
import com.jeffrwatts.astroplanner.alignment.PointingMath
import com.jeffrwatts.astroplanner.alignment.PolarAlignmentUiState
import com.jeffrwatts.astroplanner.alignment.PolarAlignmentViewModel
import com.jeffrwatts.astroplanner.alignment.AlignmentTab
import com.jeffrwatts.astroplanner.alignment.model.SensorReliability
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.core.format.formatDecimal
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

@Composable
fun PolarAlignmentRoute(
    onBack: () -> Unit,
    onOpenSites: () -> Unit,
    viewModel: PolarAlignmentViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var cameraGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { cameraGranted = it }
    // Ask once, when the camera is first wanted; the guide works without it. Saved, so switching
    // tabs and back does not ask again.
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.tab) {
        if (uiState.tab == AlignmentTab.POINT && !cameraGranted && !asked) {
            asked = true
            launcher.launch(Manifest.permission.CAMERA)
        }
    }
    KeepScreenOn()
    PolarAlignmentScreen(
        uiState = uiState,
        cameraGranted = cameraGranted,
        actions = PolarAlignmentActions(
            onSelectTab = viewModel::selectTab,
            onFlipHorizontal = viewModel::flipHorizontal,
            onFlipVertical = viewModel::flipVertical,
            onBack = onBack,
            onOpenSites = onOpenSites,
        ),
    )
}

class PolarAlignmentActions(
    val onSelectTab: (AlignmentTab) -> Unit = {},
    val onFlipHorizontal: () -> Unit = {},
    val onFlipVertical: () -> Unit = {},
    val onBack: () -> Unit = {},
    val onOpenSites: () -> Unit = {},
)

/** Alignment takes minutes with hands on the mount; the screen should not time out. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PolarAlignmentScreen(
    uiState: PolarAlignmentUiState,
    cameraGranted: Boolean,
    actions: PolarAlignmentActions,
) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(uiState.onTarget) {
        if (uiState.onTarget) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.align_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabChooser(uiState.tab, actions.onSelectTab, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
            when (uiState.tab) {
                AlignmentTab.POINT -> PointTab(uiState, cameraGranted, actions)
                AlignmentTab.POLARIS_CLOCK -> PolarisClockTab(uiState, actions)
            }
        }
    }
}

@Composable
private fun PointTab(uiState: PolarAlignmentUiState, cameraGranted: Boolean, actions: PolarAlignmentActions) {
    Viewfinder(
        uiState = uiState,
        showCamera = cameraGranted,
        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
    )
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Guidance(uiState, actions.onOpenSites)
        Readouts(uiState)
        if (!cameraGranted) {
            Text(stringResource(R.string.align_camera_off), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(stringResource(R.string.align_tip_camera), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.align_tip_steel), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabChooser(tab: AlignmentTab, onSelect: (AlignmentTab) -> Unit, modifier: Modifier) {
    val options = listOf(AlignmentTab.POINT to R.string.align_tab_point, AlignmentTab.POLARIS_CLOCK to R.string.align_tab_clock)
    SingleChoiceSegmentedButtonRow(modifier) {
        options.forEachIndexed { index, (option, label) ->
            SegmentedButton(
                selected = tab == option,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
            ) { Text(stringResource(label)) }
        }
    }
}

/**
 * Where the phone points (the crosshair) and the pole, on rulers of altitude and azimuth. The
 * view spans [VIEW_DEGREES] across; a pole outside it is shown by an arrow at the edge.
 */
@Composable
private fun Viewfinder(uiState: PolarAlignmentUiState, showCamera: Boolean, modifier: Modifier) {
    val textMeasurer = rememberTextMeasurer()
    val onTarget = uiState.onTarget
    val lineColor = if (onTarget) ON_TARGET else GUIDE_RED
    val description = stringResource(R.string.align_view_description)
    val context = LocalContext.current
    val cameraDegrees = remember { backCameraWidthDegrees(context) }
    // Over the camera picture, the overlay spans what the camera sees, so markers sit on the real sky.
    val spanDegrees = if (showCamera && cameraDegrees != null) cameraDegrees else VIEW_DEGREES
    Box(modifier.clipToBounds().background(Color.Black).semantics { contentDescription = description }) {
        if (showCamera) CameraPreview(Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val pointing = uiState.pointing ?: return@Canvas
            val here = HorizontalDirection(pointing.altitudeDegrees, pointing.azimuthDegrees)
            val projection = Projection(size.width, spanDegrees)
            drawRulers(here, projection, lineColor, textMeasurer)
            uiState.polaris?.let { drawMarker(here, it, projection, POLARIS_COLOR, "Polaris", textMeasurer, ring = false) }
            uiState.pole?.let { drawMarker(here, it, projection, lineColor, "Pole", textMeasurer, ring = true) }
        }
    }
}

/**
 * Angles from the crosshair to screen pixels, as a camera lens maps them (gnomonic): a view
 * [spanDegrees] across [widthPixels]. Offsets past 80° are held there; they are off screen anyway.
 */
private class Projection(widthPixels: Float, spanDegrees: Double) {
    private val focalPixels = widthPixels / 2 / tan(Math.toRadians(spanDegrees / 2))
    val halfSpanDegrees = spanDegrees / 2

    fun pixels(degrees: Double): Float = (focalPixels * tan(Math.toRadians(degrees.coerceIn(-80.0, 80.0)))).toFloat()
}

private fun DrawScope.drawRulers(here: HorizontalDirection, projection: Projection, color: Color, textMeasurer: TextMeasurer) {
    val cx = size.width / 2
    val cy = size.height / 2
    val labelStyle = TextStyle(color = Color.White, fontSize = 14.sp)
    drawLine(color, Offset(0f, cy), Offset(size.width, cy), strokeWidth = 2.dp.toPx())
    drawLine(color, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 2.dp.toPx())
    val half = projection.halfSpanDegrees
    var az = ceil((here.azimuthDegrees - half) / 5.0) * 5.0
    while (az <= here.azimuthDegrees + half) {
        val x = cx + projection.pixels(az - here.azimuthDegrees)
        val major = az.roundToInt().mod(10) == 0
        val tick = (if (major) 14 else 7).dp.toPx()
        drawLine(color, Offset(x, cy - tick), Offset(x, cy + tick), strokeWidth = 2.dp.toPx())
        if (major) {
            val text = textMeasurer.measure("${az.roundToInt().mod(360)}°", labelStyle)
            drawText(text, topLeft = Offset(x - text.size.width / 2f, cy + tick + 2.dp.toPx()))
        }
        az += 5.0
    }
    var alt = ceil((here.altitudeDegrees - half) / 5.0) * 5.0
    while (alt <= here.altitudeDegrees + half) {
        if (alt in -90.0..90.0) {
            val y = cy - projection.pixels(alt - here.altitudeDegrees)
            val major = alt.roundToInt().mod(10) == 0
            val tick = (if (major) 14 else 7).dp.toPx()
            drawLine(color, Offset(cx - tick, y), Offset(cx + tick, y), strokeWidth = 2.dp.toPx())
            if (major && abs(alt - here.altitudeDegrees) > 1.5) {
                val text = textMeasurer.measure("${alt.roundToInt()}°", labelStyle)
                drawText(text, topLeft = Offset(cx + tick + 4.dp.toPx(), y - text.size.height / 2f))
            }
        }
        alt += 5.0
    }
}

/**
 * A target at its offset from the crosshair: right for east, up for higher. Azimuth offsets are
 * scaled by cos(altitude) so distances on screen are true angles on the sky.
 */
private fun DrawScope.drawMarker(
    here: HorizontalDirection,
    target: HorizontalDirection,
    projection: Projection,
    color: Color,
    label: String,
    textMeasurer: TextMeasurer,
    ring: Boolean,
) {
    val correction = PointingMath.correction(here, target)
    val altitudeRadians = Math.toRadians(here.altitudeDegrees)
    val dx = projection.pixels(correction.turnDegrees * cos(altitudeRadians))
    val dy = -projection.pixels(correction.raiseDegrees)
    val center = Offset(size.width / 2, size.height / 2)
    val margin = 28.dp.toPx()
    val style = TextStyle(color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    val inside = abs(dx) < size.width / 2 - margin && abs(dy) < size.height / 2 - margin
    if (inside) {
        val at = center + Offset(dx, dy)
        if (ring) {
            drawCircle(color, radius = 16.dp.toPx(), center = at, style = Stroke(3.dp.toPx()))
        } else {
            drawCircle(color, radius = 5.dp.toPx(), center = at)
        }
        // The pole's label to the lower left, Polaris's to the upper right, so the two never overlap.
        val text = textMeasurer.measure(label, style)
        val gap = 20.dp.toPx()
        val labelAt = if (ring) at + Offset(-gap - text.size.width, gap) else at + Offset(gap, -gap - text.size.height)
        drawText(text, topLeft = labelAt)
    } else if (ring) {
        // An arrow on the edge, pointing the way to the pole.
        val angle = atan2(dy, dx)
        val reach = minOf((size.width / 2 - margin) / abs(cos(angle)), (size.height / 2 - margin) / abs(sin(angle)))
        val tip = center + Offset(cos(angle) * reach, sin(angle) * reach)
        val back = 22.dp.toPx()
        val wing = 12.dp.toPx()
        val base = tip - Offset(cos(angle) * back, sin(angle) * back)
        val normal = Offset(-sin(angle), cos(angle)) * wing
        drawLine(color, tip, base + normal, strokeWidth = 4.dp.toPx())
        drawLine(color, tip, base - normal, strokeWidth = 4.dp.toPx())
        drawLine(color, tip, tip - Offset(cos(angle), sin(angle)) * (back * 2), strokeWidth = 4.dp.toPx())
        val text = textMeasurer.measure("$label ${hypot(correction.turnDegrees, correction.raiseDegrees).roundOrZero()}°", style)
        val labelAt = tip - Offset(cos(angle), sin(angle)) * (back * 2 + 24.dp.toPx())
        drawText(text, topLeft = labelAt - Offset(text.size.width / 2f, text.size.height / 2f))
    }
}

@Composable
private fun Guidance(uiState: PolarAlignmentUiState, onOpenSites: () -> Unit) {
    when {
        uiState.sensorUnavailable -> Text(stringResource(R.string.align_no_sensor), style = MaterialTheme.typography.titleLarge)
        uiState.needsLocation -> Column {
            Text(stringResource(R.string.align_needs_location), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onOpenSites) { Text(stringResource(R.string.sky_open_sites)) }
        }
        uiState.onTarget -> Text(
            stringResource(R.string.align_on_target),
            style = MaterialTheme.typography.headlineMedium,
            color = ON_TARGET,
        )
        else -> uiState.correction?.let { c ->
            val turn = abs(c.turnDegrees).roundOrZero()
            val raise = abs(c.raiseDegrees).roundOrZero()
            Column {
                Text(
                    when {
                        turn == 0 -> stringResource(R.string.align_turn_none)
                        c.turnDegrees > 0 -> stringResource(R.string.align_turn_right, turn)
                        else -> stringResource(R.string.align_turn_left, turn)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    when {
                        raise == 0 -> stringResource(R.string.align_raise_none)
                        c.raiseDegrees > 0 -> stringResource(R.string.align_raise, raise)
                        else -> stringResource(R.string.align_lower, raise)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
        }
    }
}

@Composable
private fun Readouts(uiState: PolarAlignmentUiState) {
    val style = MaterialTheme.typography.bodyLarge
    uiState.pointing?.let {
        Text(stringResource(R.string.align_pointing, formatDecimal(it.altitudeDegrees, 1), formatDecimal(it.azimuthDegrees, 1)), style = style)
    }
    uiState.pole?.let {
        Text(stringResource(R.string.align_pole, formatDecimal(it.altitudeDegrees, 1), formatDecimal(it.azimuthDegrees, 0)), style = style)
    }
    uiState.polaris?.let {
        Text(stringResource(R.string.align_polaris, formatDecimal(it.altitudeDegrees, 1), formatDecimal(it.azimuthDegrees, 1)), style = style)
    }
    uiState.pointing?.let { p ->
        val accuracy = p.headingAccuracyDegrees?.takeIf { it >= 0.5 }?.let { stringResource(R.string.align_heading_accuracy, it.roundToInt()) }
        val declination = stringResource(R.string.align_declination, formatDecimal(p.magneticDeclinationDegrees, 1, showPlus = true))
        Text(listOfNotNull(accuracy, declination).joinToString(" · "), style = style)
        val poor = p.reliability <= SensorReliability.LOW || (p.headingAccuracyDegrees ?: 0.0) > POOR_HEADING_DEGREES
        if (poor) {
            Text(stringResource(R.string.align_calibrate), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
        }
    }
}

/**
 * Degrees across the viewfinder without the camera picture (or a camera that does not report its
 * field): enough to see the pole from a rough start, fine enough to centre it.
 */
private const val VIEW_DEGREES = 40.0

/** Heading error beyond which the compass is worth recalibrating. */
private const val POOR_HEADING_DEGREES = 10.0

private val GUIDE_RED = Color(0xFFFF5252)
private val ON_TARGET = Color(0xFF69F0AE)
private val POLARIS_COLOR = Color(0xFFFFE082)

/** Rounds for display; a non-finite value (which the ViewModel already filters out) shows as 0 instead of throwing. */
private fun Double.roundOrZero(): Int = if (isFinite()) roundToInt() else 0
