package com.jeffrwatts.astroplanner.android.fieldofview

import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Rect
import com.jeffrwatts.astroplanner.fieldofview.FieldMarker
import com.jeffrwatts.astroplanner.fieldofview.FieldMarkerKind
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.size.Size as CoilSize
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.astro.ImageStretch
import com.jeffrwatts.astroplanner.core.format.formatDeclination
import com.jeffrwatts.astroplanner.core.format.formatFieldSize
import com.jeffrwatts.astroplanner.core.format.formatPixelScale
import com.jeffrwatts.astroplanner.core.format.formatRightAscension
import com.jeffrwatts.astroplanner.fieldofview.FieldOfViewUiState
import com.jeffrwatts.astroplanner.fieldofview.FieldOfViewViewModel
import com.jeffrwatts.astroplanner.fieldofview.Framing
import com.jeffrwatts.astroplanner.skyimage.data.SkyImage
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun FieldOfViewRoute(
    objectId: String,
    onBack: () -> Unit,
    viewModel: FieldOfViewViewModel = koinViewModel { parametersOf(objectId) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    FieldOfViewScreen(
        uiState = uiState,
        onBack = onBack,
        actions = FieldOfViewActions(
            onGesture = viewModel::onGesture,
            onSelectSetup = viewModel::selectSetup,
            onFlipHorizontal = viewModel::flipHorizontal,
            onFlipVertical = viewModel::flipVertical,
            onReset = viewModel::resetView,
            onContrast = viewModel::setContrast,
            onShowMarkers = viewModel::showMarkers,
            onSave = viewModel::save,
            onSavedShown = viewModel::savedShown,
        ),
    )
}

class FieldOfViewActions(
    val onGesture: (panX: Float, panY: Float, zoom: Float, rotation: Float, viewWidth: Float) -> Unit = { _, _, _, _, _ -> },
    val onSelectSetup: (Long) -> Unit = {},
    val onFlipHorizontal: () -> Unit = {},
    val onFlipVertical: () -> Unit = {},
    val onReset: () -> Unit = {},
    val onContrast: (Float) -> Unit = {},
    val onShowMarkers: (Boolean) -> Unit = {},
    val onSave: () -> Unit = {},
    val onSavedShown: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldOfViewScreen(uiState: FieldOfViewUiState, onBack: () -> Unit, actions: FieldOfViewActions) {
    val snackbarHostState = remember { SnackbarHostState() }
    val savedText = stringResource(R.string.fov_saved)
    // The snackbar runs in the screen's scope: clearing the flag ends this effect, not the snackbar.
    val scope = rememberCoroutineScope()
    if (uiState.justSaved) {
        LaunchedEffect(Unit) {
            scope.launch { snackbarHostState.showSnackbar(savedText) }
            actions.onSavedShown()
        }
    }
    val canSave = uiState.framing != null && uiState.image != null
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (canSave) {
                        // Writes to the object's My list item, saving the object if it is not there yet.
                        TextButton(onClick = actions.onSave) {
                            Text(stringResource(R.string.fov_save_framing), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val image = uiState.image
        val framing = uiState.framing
        if (uiState.notFound || image == null || framing == null) {
            if (uiState.notFound) {
                Text(stringResource(R.string.details_not_found), Modifier.padding(padding).padding(16.dp), style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            SkyView(uiState, image, framing, actions, Modifier.fillMaxWidth().aspectRatio(1f))
            Controls(uiState, framing, actions, Modifier.fillMaxWidth().verticalScroll(rememberScrollState()))
        }
    }
}

/**
 * The survey image under a fixed camera frame. The image is drawn with the view's [Framing]:
 * moved so the frame sits over [Framing.frameOffset], turned, flipped and scaled. Gestures report
 * up to the ViewModel, which updates the framing; nothing here fetches.
 */
@Composable
private fun SkyView(
    uiState: FieldOfViewUiState,
    image: SkyImage,
    framing: Framing,
    actions: FieldOfViewActions,
    modifier: Modifier,
) {
    // Bumped by "Try again" to restart a failed request (the URL alone would hit the same failure).
    var attempt by remember { mutableIntStateOf(0) }
    // Set when the primary image fails (for example, no image at this position yet), so the same
    // field is fetched from the fallback service instead.
    var useFallback by remember(image) { mutableStateOf(false) }
    val url = if (useFallback) image.fallbackUrl ?: image.url else image.url
    val context = LocalContext.current
    val request = remember(url, attempt) {
        ImageRequest.Builder(context)
            .data(url)
            // The full 3000 pixels, not the view's size: zooming in needs them.
            .size(CoilSize.ORIGINAL)
            .memoryCacheKey("$url#$attempt")
            .build()
    }
    val painter = rememberAsyncImagePainter(request)
    val painterState by painter.state.collectAsStateWithLifecycle()
    LaunchedEffect(painterState) {
        if (painterState is AsyncImagePainter.State.Error && !useFallback && image.fallbackUrl != null) useFallback = true
    }
    val textMeasurer = rememberTextMeasurer()
    val frameColor = MaterialTheme.colorScheme.primary
    val markerColor = MaterialTheme.colorScheme.tertiary
    val description = stringResource(R.string.fov_view_description, uiState.name, uiState.activeSetup?.name ?: "")
    var viewWidth by remember { mutableStateOf(0f) }
    // The sky's grey level in this image, measured once after it loads (off the main thread);
    // the slider then only maps contrast to a black point and never recomputes it.
    var background by remember(request) { mutableStateOf<Double?>(null) }
    val loaded = painterState is AsyncImagePainter.State.Success
    LaunchedEffect(request, loaded) {
        if (loaded) background = SkyBackground.measure(context, url)
    }

    Box(
        modifier
            .clipToBounds()
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, rotation ->
                    actions.onGesture(pan.x, pan.y, zoom, rotation, viewWidth)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            viewWidth = size.width
            drawRect(Color.Black)
            if (loaded) drawSkyImage(painter, image, framing, uiState.contrast, background)
            uiState.activeSetup?.let { setup ->
                val scale = framing.pixelsPerDegree(size.width).toFloat()
                val w = (setup.fieldOfView.widthDegrees * scale).toFloat()
                val h = (setup.fieldOfView.heightDegrees * scale).toFloat()
                drawRect(
                    frameColor,
                    topLeft = Offset((size.width - w) / 2, (size.height - h) / 2),
                    size = Size(w, h),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            if (uiState.showMarkers) drawMarkers(uiState.markers, framing, textMeasurer)
            drawCompass(framing, textMeasurer, markerColor)
        }
        when (painterState) {
            is AsyncImagePainter.State.Loading, AsyncImagePainter.State.Empty -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator()
                Text(stringResource(R.string.fov_loading), color = Color.White, style = MaterialTheme.typography.bodyLarge)
            }
            is AsyncImagePainter.State.Error -> if (!useFallback && image.fallbackUrl != null) {
                // Switching to the fallback on the next frame: keep showing progress meanwhile.
                CircularProgressIndicator()
            } else Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.fov_load_failed), color = Color.White, style = MaterialTheme.typography.bodyLarge)
                Button(onClick = { attempt++ }) { Text(stringResource(R.string.action_retry)) }
            }
            is AsyncImagePainter.State.Success -> Unit
        }
    }
}

private fun DrawScope.drawSkyImage(painter: AsyncImagePainter, image: SkyImage, framing: Framing, contrast: Float, background: Double?) {
    val scale = framing.pixelsPerDegree(size.width).toFloat()
    val side = (image.sizeDegrees * scale).toFloat()
    val (cx, cy) = framing.imageCenterOnScreen(size.width)
    withTransform({
        translate(size.width / 2 + cx.toFloat(), size.height / 2 + cy.toFloat())
        rotate(framing.rotationDegrees.toFloat(), pivot = Offset.Zero)
        scale(if (framing.flipHorizontal) -1f else 1f, if (framing.flipVertical) -1f else 1f, pivot = Offset.Zero)
    }) {
        translate(-side / 2, -side / 2) {
            with(painter) { draw(Size(side, side), colorFilter = stretchFilter(contrast, background)) }
        }
    }
}

/**
 * Darkens the sky by raising the black point to just under the image's measured background
 * ([ImageStretch]), then stretches what is left back to full range, so faint detail stands out
 * and stars stay white. SkyView's log scaling puts the background at a different grey in each
 * field, so it is measured per image; [contrast] 0 leaves the image as served. Dark images (the
 * bucket's) also get a lowered white point, which brightens faint nebulosity. The same gain and
 * offset on every channel keeps a colour image's hues.
 */
private fun stretchFilter(contrast: Float, background: Double?): ColorFilter? {
    if (contrast <= 0f || background == null) return null
    val stretch = ImageStretch.stretch(background, contrast.toDouble())
    val gain = stretch.gain.toFloat()
    val offset = (-stretch.blackPoint * stretch.gain).toFloat()
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                gain, 0f, 0f, 0f, offset,
                0f, gain, 0f, 0f, offset,
                0f, 0f, gain, 0f, offset,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

/**
 * The variable (blue, named) and its chart's comparison or standard stars (yellow, with the
 * chart's labels) circled where they are on the image, upright however it is turned or flipped.
 * Where stars crowd together (a field zoomed out) each circle shrinks to half the distance to its
 * nearest neighbour, and a label that finds no corner clear of the circles and other labels is
 * left out; zooming in brings them back. Labels have a dark shadow to read against stars.
 */
private fun DrawScope.drawMarkers(markers: List<FieldMarker>, framing: Framing, textMeasurer: TextMeasurer) {
    val full = 12.dp.toPx()
    val smallest = 4.dp.toPx()
    val stroke = 2.dp.toPx()
    val margin = full * 4
    val shown = markers.map { marker ->
        val (dx, dy) = framing.screenPositionOf(marker.offset, size.width)
        marker to Offset(size.width / 2 + dx.toFloat(), size.height / 2 + dy.toFloat())
    }.filter { (_, c) -> c.x > -margin && c.x < size.width + margin && c.y > -margin && c.y < size.height + margin }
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

/** N and E arms at right angles in the top-left corner, turning and mirroring with the image. */
private fun DrawScope.drawCompass(framing: Framing, textMeasurer: TextMeasurer, color: Color) {
    val arm = 36.dp.toPx()
    val origin = Offset(24.dp.toPx() + arm, 24.dp.toPx() + arm)
    val style = TextStyle(color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    listOf("N" to framing.northOnScreen, "E" to framing.eastOnScreen).forEach { (label, direction) ->
        val tip = origin + Offset(direction.first.toFloat(), direction.second.toFloat()) * arm
        drawLine(color, origin, tip, strokeWidth = 2.dp.toPx())
        val text = textMeasurer.measure(label, style)
        val labelCenter = origin + Offset(direction.first.toFloat(), direction.second.toFloat()) * (arm + 12.dp.toPx())
        drawText(text, topLeft = labelCenter - Offset(text.size.width / 2f, text.size.height / 2f))
    }
}

@Composable
private fun Controls(uiState: FieldOfViewUiState, framing: Framing, actions: FieldOfViewActions, modifier: Modifier) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SetupChooser(uiState, actions.onSelectSetup)
        uiState.activeSetup?.fieldOfView?.let { fov ->
            Text(
                stringResource(R.string.fov_frame, formatFieldSize(fov), formatPixelScale(fov)),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        uiState.frameCenter?.let {
            Text(
                stringResource(R.string.fov_center, formatRightAscension(it.rightAscensionHours), formatDeclination(it.declinationDegrees)),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Text(stringResource(R.string.fov_angle, framing.cameraAngleDegrees.roundToInt() % 360), style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = framing.flipHorizontal, onClick = actions.onFlipHorizontal, label = { Text(stringResource(R.string.fov_flip_horizontal)) })
            FilterChip(selected = framing.flipVertical, onClick = actions.onFlipVertical, label = { Text(stringResource(R.string.fov_flip_vertical)) })
            OutlinedButton(onClick = actions.onReset) { Text(stringResource(R.string.fov_reset)) }
            if (uiState.markers.isNotEmpty()) {
                FilterChip(selected = uiState.showMarkers, onClick = { actions.onShowMarkers(!uiState.showMarkers) }, label = { Text(stringResource(R.string.fov_star_labels)) })
            }
        }
        Text(stringResource(R.string.fov_contrast), style = MaterialTheme.typography.titleSmall)
        Slider(
            value = uiState.contrast,
            onValueChange = actions.onContrast,
            valueRange = FieldOfViewViewModel.MIN_CONTRAST..FieldOfViewViewModel.MAX_CONTRAST,
        )
        Text(stringResource(R.string.fov_credit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SetupChooser(uiState: FieldOfViewUiState, onSelect: (Long) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, enabled = uiState.setups.isNotEmpty()) {
            Text(uiState.activeSetup?.name ?: stringResource(R.string.fov_no_setup), style = MaterialTheme.typography.titleMedium)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            uiState.setups.forEach { setup ->
                DropdownMenuItem(
                    text = { Text(setup.name, style = MaterialTheme.typography.bodyLarge) },
                    onClick = {
                        expanded = false
                        onSelect(setup.id)
                    },
                )
            }
        }
    }
}
