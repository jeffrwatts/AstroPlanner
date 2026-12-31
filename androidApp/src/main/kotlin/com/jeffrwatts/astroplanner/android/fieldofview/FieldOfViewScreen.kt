package com.jeffrwatts.astroplanner.android.fieldofview

import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import com.jeffrwatts.astroplanner.core.retry.pendingRetryDelayMillis
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import com.jeffrwatts.astroplanner.fieldofview.FieldMarker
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import com.jeffrwatts.astroplanner.android.ui.drawStarMarkers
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
    onAddEquipment: () -> Unit,
    viewModel: FieldOfViewViewModel = koinViewModel { parametersOf(objectId) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    FieldOfViewScreen(
        uiState = uiState,
        onBack = onBack,
        actions = FieldOfViewActions(
            onGesture = viewModel::onGesture,
            onSelectSetup = viewModel::selectSetup,
            onReset = viewModel::resetView,
            onAddEquipment = onAddEquipment,
            onShowMarkers = viewModel::showMarkers,
            onSave = viewModel::save,
            onSavedShown = viewModel::savedShown,
        ),
    )
}

class FieldOfViewActions(
    val onGesture: (panX: Float, panY: Float, zoom: Float, rotation: Float, viewWidth: Float) -> Unit = { _, _, _, _, _ -> },
    val onSelectSetup: (String) -> Unit = {},
    val onReset: () -> Unit = {},
    /** Opens the Equipment form; once saved, the new setup's frame shows here. */
    val onAddEquipment: () -> Unit = {},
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
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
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
 * moved so the frame sits over [Framing.frameOffset], turned and scaled. Gestures report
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
    // Bumped to restart a failed request (the URL alone would hit the same failure).
    var attempt by remember(image) { mutableIntStateOf(0) }
    val url = image.url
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
    // ADR 0033: no picture here yet (or no connection). Tried again with backoff while the screen
    // is started, unless it is made only once the target is added to Photometry.
    val lifecycleOwner = LocalLifecycleOwner.current
    val failed = painterState is AsyncImagePainter.State.Error
    val noPictureComing = uiState.addToGetPicture || uiState.lookUpAgainForPicture
    LaunchedEffect(failed, noPictureComing, attempt) {
        if (!failed || noPictureComing) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            delay(pendingRetryDelayMillis(attempt))
            attempt++
        }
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
            // The frame and star labels only make sense over the picture; without it they would
            // cover the loading or "no picture yet" text.
            if (loaded) uiState.activeSetup?.let { setup ->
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
            if (loaded && uiState.showMarkers) drawMarkers(uiState.markers, framing, textMeasurer)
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
            is AsyncImagePainter.State.Error -> Text(
                stringResource(
                    when {
                        uiState.addToGetPicture -> R.string.fov_add_to_photometry
                        uiState.lookUpAgainForPicture -> R.string.fov_look_up_again
                        else -> R.string.fov_picture_pending
                    },
                ),
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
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
    }) {
        translate(-side / 2, -side / 2) {
            with(painter) { draw(Size(side, side), colorFilter = stretchFilter(contrast, background)) }
        }
    }
}

/**
 * Darkens the sky by raising the black point to just under the image's measured background
 * ([ImageStretch]), then stretches what is left back to full range, so faint detail stands out
 * and stars stay white. The background sits at a different grey in each field, so it is measured
 * per image; [contrast] 0 leaves the image as served. Dark images also get a lowered white point,
 * which brightens faint nebulosity. The same gain and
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

/** The markers where [framing] puts their sky, upright however the image is turned. */
private fun DrawScope.drawMarkers(markers: List<FieldMarker>, framing: Framing, textMeasurer: TextMeasurer) {
    drawStarMarkers(
        markers.map { marker ->
            val (dx, dy) = framing.screenPositionOf(marker.offset, size.width)
            marker to Offset(size.width / 2 + dx.toFloat(), size.height / 2 + dy.toFloat())
        },
        textMeasurer,
    )
}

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
        if (uiState.setups.isEmpty()) {
            // No frame to place yet: equipment first. Angle, Save and Reset wait for a frame.
            AddEquipmentCard(uiState.name, actions.onAddEquipment)
            if (uiState.markers.isNotEmpty()) StarLabelsChip(uiState, actions)
        } else {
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
                // Save keeps where the frame points and its angle for this object; Reset goes back to the default.
                Button(onClick = actions.onSave) { Text(stringResource(R.string.fov_save)) }
                OutlinedButton(onClick = actions.onReset) { Text(stringResource(R.string.fov_reset)) }
                if (uiState.markers.isNotEmpty()) StarLabelsChip(uiState, actions)
            }
        }
        Text(stringResource(R.string.fov_credit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StarLabelsChip(uiState: FieldOfViewUiState, actions: FieldOfViewActions) {
    FilterChip(selected = uiState.showMarkers, onClick = { actions.onShowMarkers(!uiState.showMarkers) }, label = { Text(stringResource(R.string.fov_star_labels)) })
}

/** Before any equipment exists: what adding it gives, and the button that does. */
@Composable
private fun AddEquipmentCard(objectName: String, onAddEquipment: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.fov_add_setup_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.fov_add_setup_hint), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onAddEquipment, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.fov_add_equipment)) }
    }
}

@Composable
private fun SetupChooser(uiState: FieldOfViewUiState, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(uiState.activeSetup?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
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
