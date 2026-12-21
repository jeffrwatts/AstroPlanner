package com.jeffrwatts.astroplanner.android.jupiter

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.android.ui.CLOCK
import com.jeffrwatts.astroplanner.android.ui.DATE
import com.jeffrwatts.astroplanner.android.ui.ZONE
import com.jeffrwatts.astroplanner.android.ui.at
import com.jeffrwatts.astroplanner.astro.Jupiter
import com.jeffrwatts.astroplanner.astro.JupiterEvent
import com.jeffrwatts.astroplanner.astro.JupiterEventKind
import com.jeffrwatts.astroplanner.astro.JupiterMoon
import com.jeffrwatts.astroplanner.astro.JupiterView
import com.jeffrwatts.astroplanner.jupiter.Dot
import com.jeffrwatts.astroplanner.jupiter.JupiterDisplay
import com.jeffrwatts.astroplanner.jupiter.JupiterNightEvent
import com.jeffrwatts.astroplanner.jupiter.JupiterUiState
import com.jeffrwatts.astroplanner.jupiter.JupiterViewModel
import com.jeffrwatts.astroplanner.jupiter.MoonLabelInput
import com.jeffrwatts.astroplanner.jupiter.Edge
import com.jeffrwatts.astroplanner.jupiter.MarkerSize
import com.jeffrwatts.astroplanner.jupiter.MoonLabelLayout
import com.jeffrwatts.astroplanner.jupiter.arrow
import com.jeffrwatts.astroplanner.jupiter.MoonStatus
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.Instant

/** Connects the screen to its ViewModel. Everything below this is stateless and previewable. */
@Composable
fun JupiterRoute(
    time: Instant,
    onBack: () -> Unit,
    viewModel: JupiterViewModel = koinViewModel { parametersOf(time) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    JupiterScreen(
        uiState = uiState,
        onBack = onBack,
        actions = JupiterActions(
            onShiftNights = viewModel::shiftNights,
            onScrubNight = viewModel::scrubNight,
            onReturnToNow = viewModel::returnToNow,
            onGoTo = viewModel::goTo,
        ),
    )
}

/** The events the screen sends up. */
data class JupiterActions(
    val onShiftNights: (Int) -> Unit = {},
    val onScrubNight: (Float) -> Unit = {},
    val onReturnToNow: () -> Unit = {},
    val onGoTo: (Instant) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JupiterScreen(uiState: JupiterUiState, onBack: () -> Unit, actions: JupiterActions) {
    val zone = uiState.timeZoneId?.let(ZoneId::of)
    // Saved, so the zoom survives rotation. Half the width shown, in Jupiter radii.
    var halfExtent by rememberSaveable { mutableFloatStateOf(DEFAULT_HALF_EXTENT) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.jupiter_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val view = uiState.view
            when {
                uiState.needsLocation -> Message(stringResource(R.string.sky_needs_location))
                view == null || zone == null -> Unit
                else -> {
                    TimeControls(uiState, zone, actions)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            JupiterPicture(
                                uiState = uiState,
                                view = view,
                                halfExtent = halfExtent,
                                onZoom = { factor -> halfExtent = (halfExtent / factor).coerceIn(MIN_HALF_EXTENT, MAX_HALF_EXTENT) },
                            )
                        }
                        item { Conditions(uiState, view) }
                        item {
                            Text(
                                stringResource(R.string.jupiter_events_title),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                            )
                        }
                        if (uiState.events.isEmpty()) {
                            item { Text(stringResource(R.string.jupiter_no_events), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp)) }
                        }
                        items(uiState.events) { item ->
                            EventRow(item, zone, onClick = { actions.onGoTo(item.event.time) })
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

/** ◀ date ▶ and a Now chip, then the dusk-to-dawn slider: the same controls as Sky Tonight. */
@Composable
private fun TimeControls(uiState: JupiterUiState, zone: ZoneId, actions: JupiterActions) {
    val time = uiState.time ?: return
    val night = uiState.night
    val timeText = "${time.at(zone).format(CLOCK)} ${time.at(zone).format(ZONE)}"
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { actions.onShiftNights(-1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.sky_previous_night))
            }
            Text(
                (night?.darkStart ?: time).at(zone).format(DATE),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).wrapContentHeight(),
            )
            IconButton(onClick = { actions.onShiftNights(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.sky_next_night))
            }
            FilterChip(
                selected = uiState.isLive,
                onClick = actions.onReturnToNow,
                label = { Text(stringResource(if (uiState.isLive) R.string.sky_live else R.string.sky_now), style = MaterialTheme.typography.titleMedium) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        Text(timeText, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp))
        if (night == null) {
            Text(stringResource(R.string.sky_no_dark), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(night.darkStart.at(zone).format(CLOCK), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = uiState.nightProgress ?: 0f,
                    onValueChange = actions.onScrubNight,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp).semantics { contentDescription = timeText },
                )
                Text(night.darkEnd.at(zone).format(CLOCK), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Jupiter with its moons, north up and east on the left, with zoom buttons over the corner. */
@Composable
private fun JupiterPicture(uiState: JupiterUiState, view: JupiterView, halfExtent: Float, onZoom: (Float) -> Unit) {
    val measurer = rememberTextMeasurer()
    val description = stringResource(R.string.jupiter_view_description)
    val behind = stringResource(R.string.jupiter_moon_behind)
    val eclipsed = stringResource(R.string.jupiter_moon_eclipsed)
    val density = LocalDensity.current
    val labelStyle = TextStyle(fontSize = 14.sp, color = Color.White)
    val labels = view.moons.associate { moon ->
        val name = JupiterDisplay.moonName(moon.moon)
        moon.moon to when (JupiterDisplay.moonStatus(moon)) {
            MoonStatus.VISIBLE -> name
            MoonStatus.BEHIND_JUPITER -> behind.format(name)
            MoonStatus.ECLIPSED -> eclipsed.format(name)
        }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = description }) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ -> if (zoom != 1f) onZoom(zoom) }
            },
        ) {
            val sky = lerp(Color.Black, DAYLIGHT_SKY, uiState.daylight)
            drawRect(sky)
            val pixelsPerRadius = size.width / (2f * halfExtent)
            val centre = Offset(size.width / 2f, size.height / 2f)
            val dim = if (uiState.isJupiterBelowHorizon) 0.35f else 1f
            drawJupiter(view, uiState, centre, pixelsPerRadius, dim)
            drawMoons(view, centre, pixelsPerRadius, measurer, labelStyle, labels, with(density) { 4.dp.toPx() })
            drawCompass(measurer)
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val zoomOut = stringResource(R.string.jupiter_zoom_out)
            val zoomIn = stringResource(R.string.jupiter_zoom_in)
            FilledTonalIconButton(
                onClick = { onZoom(1f / ZOOM_STEP) },
                modifier = Modifier.width(56.dp).heightIn(min = 48.dp).semantics { contentDescription = zoomOut },
            ) {
                Text("−", style = MaterialTheme.typography.headlineMedium)
            }
            FilledTonalIconButton(
                onClick = { onZoom(ZOOM_STEP) },
                modifier = Modifier.width(56.dp).heightIn(min = 48.dp).semantics { contentDescription = zoomIn },
            ) {
                Text("+", style = MaterialTheme.typography.headlineMedium)
            }
        }
    }
}

/** The planet: a flattened disk turned to its pole angle, with cloud bands and the Red Spot. */
private fun DrawScope.drawJupiter(view: JupiterView, uiState: JupiterUiState, centre: Offset, pixelsPerRadius: Float, dim: Float) {
    val wash = uiState.daylight * 0.75f
    fun tone(color: Color) = lerp(color, Color(0xFFF4F1EA), wash).copy(alpha = dim)
    val radius = pixelsPerRadius
    val polar = radius * Jupiter.POLAR_TO_EQUATORIAL_RATIO.toFloat()
    val outline = Path().apply { addOval(Rect(centre.x - radius, centre.y - polar, centre.x + radius, centre.y + polar)) }
    // East is on the left, so the pole's position angle (from north towards east) turns the picture
    // anticlockwise.
    rotate(degrees = -view.northPoleAngleDegrees.toFloat(), pivot = centre) {
        clipPath(outline) {
            drawRect(tone(Color(0xFFE8D9BC)), topLeft = Offset(centre.x - radius, centre.y - polar), size = Size(2 * radius, 2 * polar))
            for ((from, to, color) in BANDS) {
                val top = centre.y - polar * to
                val bottom = centre.y - polar * from
                drawRect(tone(color), topLeft = Offset(centre.x - radius, top), size = Size(2 * radius, bottom - top))
            }
            uiState.redSpotFromCentralMeridianDegrees?.let { offset ->
                val spot = JupiterDisplay.surfacePoint(offset, JupiterDisplay.RED_SPOT_LATITUDE_DEGREES, view.earthLatitudeDegrees)
                if (spot.isVisible) {
                    // Foreshortened towards the limb.
                    val width = 0.38f * radius * sqrt(max(0.05, 1 - spot.x * spot.x)).toFloat()
                    val height = 0.2f * radius
                    val spotCentre = Offset(centre.x + (spot.x * radius).toFloat(), centre.y - (spot.y * polar).toFloat())
                    drawOval(tone(RED_SPOT), topLeft = Offset(spotCentre.x - width / 2, spotCentre.y - height / 2), size = Size(width, height))
                }
            }
        }
    }
    // Shadows are drawn in the sky frame: the engine gives them as sky-plane offsets.
    for (moon in view.moons) {
        val shadow = moon.shadow ?: continue
        drawCircle(Color.Black.copy(alpha = dim), radius = max(0.05f * radius, 4.dp.toPx()), center = skyPoint(centre, pixelsPerRadius, shadow.eastRadii, shadow.northRadii))
    }
}

private fun DrawScope.drawMoons(
    view: JupiterView,
    centre: Offset,
    pixelsPerRadius: Float,
    measurer: TextMeasurer,
    style: TextStyle,
    labels: Map<JupiterMoon, String>,
    minimumDot: Float,
) {
    val dot = max(minimumDot, 0.04f * pixelsPerRadius)
    val ring = 1.5.dp.toPx()
    val plate = Color.Black.copy(alpha = 0.55f)
    val shadowDots = view.moons.mapNotNull { it.shadow }.map {
        val at = skyPoint(centre, pixelsPerRadius, it.eastRadii, it.northRadii)
        Dot(at.x, at.y, max(0.05f * pixelsPerRadius, 4.dp.toPx()))
    }
    // Measure everything first: the placement is shared with iOS and works on sizes and positions.
    val measured = view.moons.map { moon ->
        val status = JupiterDisplay.moonStatus(moon)
        val textStyle = style.copy(color = if (status == MoonStatus.VISIBLE) Color.White else Color(0xFFFFB066))
        val name = labels.getValue(moon.moon)
        MeasuredMoon(
            moon.moon,
            skyPoint(centre, pixelsPerRadius, moon.eastRadii, moon.northRadii),
            status,
            textStyle,
            measurer.measure(name, textStyle),
            // Each edge has its own arrow; the layout reserves that size and the draw reuses the text.
            Edge.values().associateWith { measurer.measure("${it.arrow} $name", textStyle) },
        )
    }
    val layout = MoonLabelLayout.place(
        moons = measured.map {
            MoonLabelInput(
                moon = it.moon,
                x = it.at.x,
                y = it.at.y,
                hasDot = it.status == MoonStatus.VISIBLE,
                dotRadius = dot + ring,
                labelWidth = it.label.size.width.toFloat(),
                labelHeight = it.label.size.height.toFloat(),
                markerSizes = it.markers.mapValues { (_, text) ->
                    MarkerSize(text.size.width.toFloat(), text.size.height.toFloat())
                },
            )
        },
        shadows = shadowDots,
        viewWidth = size.width,
        viewHeight = size.height,
        centreX = centre.x,
        centreY = centre.y,
        gap = 4.dp.toPx(),
    )
    val byMoon = measured.associateBy { it.moon }

    for (m in measured) {
        if (m.status == MoonStatus.VISIBLE) {
            // A dark ring keeps a moon visible against the pale disk.
            drawCircle(Color.Black, radius = dot + ring, center = m.at)
            drawCircle(Color.White, radius = dot, center = m.at)
        }
    }
    for (placed in layout.labels) {
        val m = byMoon.getValue(placed.moon)
        placed.leader?.let {
            drawLine(Color.White.copy(alpha = 0.8f), Offset(it.fromX, it.fromY), Offset(it.toX, it.toY), strokeWidth = 1.dp.toPx())
        }
        drawRect(plate, topLeft = Offset(placed.box.left, placed.box.top), size = Size(placed.box.width, placed.box.height))
        drawText(m.label, topLeft = Offset(placed.box.left, placed.box.top))
    }
    for (marker in layout.markers) {
        val m = byMoon.getValue(marker.moon)
        val text = m.markers.getValue(marker.edge)
        val topLeft = Offset(marker.box.left, marker.box.top)
        drawRect(plate, topLeft = topLeft, size = Size(marker.box.width, marker.box.height))
        drawText(text, topLeft = topLeft)
    }
}

private class MeasuredMoon(
    val moon: JupiterMoon,
    val at: Offset,
    val status: MoonStatus,
    val textStyle: TextStyle,
    val label: TextLayoutResult,
    val markers: Map<Edge, TextLayoutResult>,
)

/** "N" at the top and "E" on the left: north is up and east is on the left. */
private fun DrawScope.drawCompass(measurer: TextMeasurer) {
    val style = TextStyle(fontSize = 16.sp, color = Color(0xFFFFD27F))
    val north = measurer.measure("N", style)
    val east = measurer.measure("E", style)
    drawText(north, topLeft = Offset((size.width - north.size.width) / 2f, 6.dp.toPx()))
    drawText(east, topLeft = Offset(8.dp.toPx(), (size.height - east.size.height) / 2f))
}

/** East is on the left and north is up. */
private fun skyPoint(centre: Offset, pixelsPerRadius: Float, eastRadii: Double, northRadii: Double) =
    Offset(centre.x - (eastRadii * pixelsPerRadius).toFloat(), centre.y - (northRadii * pixelsPerRadius).toFloat())

@Composable
private fun Conditions(uiState: JupiterUiState, view: JupiterView) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        uiState.jupiterAltitudeDegrees?.let {
            Text(stringResource(R.string.jupiter_altitude, it.roundToInt()), style = MaterialTheme.typography.titleMedium)
        }
        if (uiState.isJupiterBelowHorizon) {
            Text(stringResource(R.string.jupiter_below_horizon), style = MaterialTheme.typography.bodyLarge)
        }
        if (uiState.isDaytime) {
            Text(stringResource(R.string.jupiter_daytime), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun EventRow(item: JupiterNightEvent, zone: ZoneId, onClick: () -> Unit) {
    val color = if (item.isBelowMinimumAltitude) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClickLabel = stringResource(R.string.jupiter_event_tap), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(item.event.time.at(zone).format(CLOCK), style = MaterialTheme.typography.titleMedium, color = color, modifier = Modifier.width(96.dp))
        Spacer(Modifier.width(8.dp))
        Text(eventText(item.event), style = MaterialTheme.typography.bodyLarge, color = color, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun eventText(event: JupiterEvent): String {
    val name = event.moon?.let { JupiterDisplay.moonName(it) }.orEmpty()
    val resource = when (event.kind) {
        JupiterEventKind.RED_SPOT_TRANSIT -> R.string.jupiter_event_red_spot
        JupiterEventKind.MOON_TRANSIT_START -> R.string.jupiter_event_transit_start
        JupiterEventKind.MOON_TRANSIT_END -> R.string.jupiter_event_transit_end
        JupiterEventKind.SHADOW_TRANSIT_START -> R.string.jupiter_event_shadow_start
        JupiterEventKind.SHADOW_TRANSIT_END -> R.string.jupiter_event_shadow_end
        JupiterEventKind.OCCULTATION_START -> R.string.jupiter_event_occultation_start
        JupiterEventKind.OCCULTATION_END -> R.string.jupiter_event_occultation_end
        JupiterEventKind.ECLIPSE_START -> R.string.jupiter_event_eclipse_start
        JupiterEventKind.ECLIPSE_END -> R.string.jupiter_event_eclipse_end
    }
    return stringResource(resource, name)
}

@Composable
private fun Message(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
}

/** Cloud bands as planetocentric-sine fractions of the polar radius: south edge, north edge, colour. */
private val BANDS = listOf(
    Triple(-0.62f, -0.40f, Color(0xFFB98B60)), // south equatorial belt
    Triple(0.18f, 0.40f, Color(0xFFB98B60)), // north equatorial belt
    Triple(-0.95f, -0.78f, Color(0xFFA78566)), // south polar region
    Triple(0.70f, 0.95f, Color(0xFFA78566)), // north polar region
    Triple(0.46f, 0.54f, Color(0xFFC59A74)), // north temperate belt
    Triple(-0.76f, -0.68f, Color(0xFFC59A74)), // south temperate belt
)

private val RED_SPOT = Color(0xFFD9602F)
private val DAYLIGHT_SKY = Color(0xFF8EC9F0)

/**
 * Half the picture's width in Jupiter radii. The default fits the disk (2 radii across) at half
 * the width; the smallest value fills the width with the disk; the largest holds Callisto's
 * whole orbit (26.4 radii).
 */
private const val DEFAULT_HALF_EXTENT = 2.0f
private const val MIN_HALF_EXTENT = 1.05f
private const val MAX_HALF_EXTENT = 28f
private const val ZOOM_STEP = 1.5f

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
private fun JupiterScreenPreview() {
    AstroPlannerTheme {
        JupiterScreen(JupiterUiState(needsLocation = true), onBack = {}, actions = JupiterActions())
    }
}
