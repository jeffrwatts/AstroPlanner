package com.jeffrwatts.astroplanner.android.objectdetails

import coil3.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.delay
import com.jeffrwatts.astroplanner.core.retry.pendingRetryDelayMillis
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import com.jeffrwatts.astroplanner.photometry.model.PendingState
import com.jeffrwatts.astroplanner.fieldofview.FieldMarker
import com.jeffrwatts.astroplanner.android.ui.drawStarMarkers
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import com.jeffrwatts.astroplanner.photometry.PhotometryDetails
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Image
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import com.jeffrwatts.astroplanner.android.ui.defaultPicture
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.jeffrwatts.astroplanner.android.ui.BookmarkBorderIcon
import com.jeffrwatts.astroplanner.android.ui.BookmarkIcon
import com.jeffrwatts.astroplanner.android.ui.NameDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.android.theme.SkyColors
import com.jeffrwatts.astroplanner.android.ui.CLOCK
import com.jeffrwatts.astroplanner.android.ui.DATE
import com.jeffrwatts.astroplanner.android.ui.MoonPhaseIcon
import com.jeffrwatts.astroplanner.android.ui.at
import com.jeffrwatts.astroplanner.android.ui.moonText
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.core.format.formatDeclination
import com.jeffrwatts.astroplanner.core.format.formatRightAscension
import com.jeffrwatts.astroplanner.objectdetails.ComputeObjectNightUseCase
import com.jeffrwatts.astroplanner.objectdetails.Coordinates
import com.jeffrwatts.astroplanner.objectdetails.ObjectDetailsUiState
import com.jeffrwatts.astroplanner.objectdetails.ObjectDetailsViewModel
import com.jeffrwatts.astroplanner.objectdetails.ObjectNight
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.time.Instant

@Composable
fun ObjectDetailsRoute(
    objectId: String,
    time: Instant,
    onBack: () -> Unit,
    onOpenFieldOfView: () -> Unit,
    onOpenJupiter: (time: Instant) -> Unit,
    viewModel: ObjectDetailsViewModel = koinViewModel { parametersOf(objectId, time) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val removed by viewModel.isRemoved.collectAsStateWithLifecycle()
    // ADR 0033: a pending target's file is tried for only while the screen is showing.
    LifecycleStartEffect(viewModel) {
        viewModel.startFetchingPending()
        onStopOrDispose { viewModel.stopFetchingPending() }
    }
    if (removed) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    ObjectDetailsScreen(
        uiState, onBack, onOpenFieldOfView,
        onOpenJupiter = { onOpenJupiter(time) },
        onRemove = viewModel::remove,
        onHide = viewModel::hide,
        onUnhide = viewModel::unhide,
        onSave = viewModel::saveToMyList,
        onRemoveFromList = viewModel::removeFromMyList,
        onUndoRemoveFromList = viewModel::undoRemoveFromMyList,
        onRemovalShown = viewModel::removalShown,
        onChooseSetup = viewModel::setEquipment,
        onAddToPhotometry = viewModel::addToPhotometry,
        onRemoveFromPhotometry = viewModel::removeFromPhotometry,
        onRename = viewModel::rename,
        onNameProblemShown = viewModel::nameProblemShown,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObjectDetailsScreen(
    uiState: ObjectDetailsUiState,
    onBack: () -> Unit,
    onOpenFieldOfView: () -> Unit = {},
    onOpenJupiter: () -> Unit = {},
    onRemove: () -> Unit = {},
    onHide: () -> Unit = {},
    onUnhide: () -> Unit = {},
    onSave: () -> Unit = {},
    onRemoveFromList: () -> Unit = {},
    onUndoRemoveFromList: () -> Unit = {},
    onRemovalShown: () -> Unit = {},
    onChooseSetup: (setupId: Long?) -> Unit = {},
    onAddToPhotometry: () -> Unit = {},
    onRemoveFromPhotometry: () -> Unit = {},
    onRename: (name: String) -> Unit = {},
    onNameProblemShown: () -> Unit = {},
) {
    var confirmingRemove by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    // The last name tried, so a refused one comes back in the dialog with the reason.
    var tried by rememberSaveable { mutableStateOf<String?>(null) }
    val zone = uiState.timeZoneId?.let(ZoneId::of) ?: ZoneId.systemDefault()
    // Saved, so the full-screen chart survives the rotation into landscape.
    var chartFullscreen by rememberSaveable { mutableStateOf(false) }
    val night = uiState.night
    if (chartFullscreen && night != null) {
        FullscreenChart(uiState.name, night, zone, uiState.time, onClose = { chartFullscreen = false }, photometry = uiState.photometry)
        return
    }
    val snackbarHostState = remember { SnackbarHostState() }
    // Removing takes the framing and setup with it, so it offers Undo rather than asking first.
    if (uiState.removedFromMyList) {
        val message = stringResource(R.string.my_list_removed, uiState.name)
        val undo = stringResource(R.string.action_undo)
        LaunchedEffect(Unit) {
            val result = snackbarHostState.showSnackbar(message, actionLabel = undo, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) onUndoRemoveFromList() else onRemovalShown()
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(uiState.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (!uiState.notFound && uiState.kind != null && uiState.canSaveToMyList) {
                        // Saving is the main action; it is undone the same way, so it needs no confirmation.
                        IconButton(onClick = if (uiState.isOnMyList) onRemoveFromList else onSave) {
                            Icon(
                                if (uiState.isOnMyList) BookmarkIcon else BookmarkBorderIcon,
                                contentDescription = stringResource(if (uiState.isOnMyList) R.string.details_remove_from_list else R.string.details_save),
                            )
                        }
                        if (uiState.hasMoreActions) MoreMenu(uiState, onHide, onUnhide, onRemoveFromList, onRename = { tried = null; renaming = true }, onDelete = { confirmingRemove = true })
                    }
                },
            )
        },
    ) { padding ->
        if (uiState.notFound) {
            Message(stringResource(R.string.details_not_found), Modifier.padding(padding))
            return@Scaffold
        }
        val onExpandChart = { chartFullscreen = true }
        val tools = DetailsTools(onOpenFieldOfView, onOpenJupiter, onChooseSetup, onAddToPhotometry, onRemoveFromPhotometry)
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            if (maxWidth > maxHeight && maxWidth >= TWO_PANE_MIN_WIDTH) {
                // Landscape: the object on the left, its night on the right.
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        Picture(uiState, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                        Header(uiState, tools, DetailsPadding)
                        About(uiState, PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp))
                    }
                    VerticalDivider()
                    // The night scrolls on its own, so a short landscape screen can't squeeze the chart flat.
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                        val chartHeight = max(LANDSCAPE_MIN_CHART, maxHeight * LANDSCAPE_CHART_SHARE)
                        Night(uiState, zone, onExpandChart, DetailsPadding, Modifier.verticalScroll(rememberScrollState()), chartHeight)
                    }
                }
            } else {
                // One column, in the order the page is read: what it is, its night, then the rest.
                // On a wide portrait screen it keeps a readable width instead of a huge picture.
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.widthIn(max = SINGLE_COLUMN_MAX_WIDTH)) {
                        Picture(uiState, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                        Header(uiState, tools, PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp))
                        if (uiState.night != null) HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        Night(uiState, zone, onExpandChart, PaddingValues(horizontal = 16.dp))
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        About(uiState, PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp))
                    }
                }
            }
        }
    }
    if (renaming) {
        NameDialog(
            title = stringResource(R.string.my_list_rename),
            initial = tried ?: uiState.myListName ?: uiState.name,
            problem = uiState.nameProblem,
            onConfirm = { name -> tried = name; onNameProblemShown(); onRename(name) },
            onDismiss = { renaming = false; onNameProblemShown() },
        )
        // Closes once the name is taken up; a refused name keeps it open with the reason.
        LaunchedEffect(uiState.myListName, uiState.nameProblem) {
            if (tried != null && uiState.nameProblem == null && uiState.myListName == tried?.trim()) renaming = false
        }
    }
    if (confirmingRemove) {
        RemoveDialog(
            uiState.name,
            onConfirm = { confirmingRemove = false; onRemove() },
            onDismiss = { confirmingRemove = false },
        )
    }
}

@Composable
private fun RemoveDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(R.string.details_remove_confirm, name), style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_remove)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Below this width a landscape window stays a single column. */
private val TWO_PANE_MIN_WIDTH = 600.dp

/** In landscape the chart takes this share of the pane's height, and never less than [LANDSCAPE_MIN_CHART]. */
private const val LANDSCAPE_CHART_SHARE = 0.6f
private val LANDSCAPE_MIN_CHART = 180.dp

/** The single column's widest, so a portrait tablet keeps a picture and chart of readable size. */
private val SINGLE_COLUMN_MAX_WIDTH = 640.dp

private val DetailsPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)

/** The screen's ways out to the object's other views. */
private class DetailsTools(
    val onOpenFieldOfView: () -> Unit,
    val onOpenJupiter: () -> Unit,
    val onChooseSetup: (Long?) -> Unit,
    val onAddToPhotometry: () -> Unit = {},
    val onRemoveFromPhotometry: () -> Unit = {},
)

/**
 * The less used actions, kept out of the way: hiding from Tonight (or showing again), or for a
 * saved object, which isn't hidden since saving says it is wanted, removing it from My list; and
 * deleting an object added by lookup, which asks first. Hiding and removing are reversible.
 */
@Composable
private fun MoreMenu(
    uiState: ObjectDetailsUiState,
    onHide: () -> Unit,
    onUnhide: () -> Unit,
    onRemoveFromList: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.details_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val toggle = when {
                uiState.isOnMyList -> R.string.details_remove_from_list to onRemoveFromList
                uiState.isHidden -> R.string.details_unhide to onUnhide
                uiState.canHide -> R.string.details_hide to onHide
                else -> null
            }
            if (uiState.isOnMyList) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.my_list_rename), style = MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; onRename() },
                )
            }
            if (toggle != null) {
                val (label, action) = toggle
                DropdownMenuItem(
                    text = { Text(stringResource(label), style = MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; action() },
                )
            }
            if (uiState.isCustom) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.details_remove), style = MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; onDelete() },
                )
            }
        }
    }
}

/** The saved object's equipment setup, chosen from the user's setups; shown once there are any. */
@Composable
private fun SetupChooser(uiState: ObjectDetailsUiState, onChoose: (Long?) -> Unit) {
    if (uiState.equipmentSetups.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val chosen = uiState.equipmentSetups.firstOrNull { it.id == uiState.equipmentSetupId }
    val description = stringResource(R.string.details_setup_choose)
    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = description }) {
            Text(
                chosen?.let { stringResource(R.string.details_setup, it.name) } ?: stringResource(R.string.details_setup_choose),
                style = MaterialTheme.typography.titleMedium,
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            uiState.equipmentSetups.forEach { setup ->
                DropdownMenuItem(
                    text = { Text(setup.name, style = MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; onChoose(setup.id) },
                )
            }
            if (chosen != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.details_setup_none), style = MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; onChoose(null) },
                )
            }
        }
    }
}

/** What the object is, and the buttons that open its other views. */
@Composable
private fun Header(uiState: ObjectDetailsUiState, tools: DetailsTools, padding: PaddingValues) {
    Column(Modifier.fillMaxWidth().padding(padding), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (uiState.isHidden) {
            Text(stringResource(R.string.details_hidden_label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        val savedAs = uiState.myListName?.takeIf { it != uiState.name }
        if (uiState.isOnMyList) {
            // The setup moves under the label when large text leaves no room beside it.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    savedAs?.let { stringResource(R.string.details_saved_as, it) } ?: stringResource(R.string.details_on_my_list),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                SetupChooser(uiState, tools.onChooseSetup)
            }
        }
        if (uiState.isCustom) {
            Text(stringResource(R.string.details_my_object), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        listOfNotNull(uiState.designation, uiState.description).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ToolRow(uiState, tools)
    }
}

/**
 * The buttons side by side, wrapping onto another line only when they do not fit: at large text
 * sizes each takes its own line.
 */
@Composable
private fun ToolRow(uiState: ObjectDetailsUiState, tools: DetailsTools) {
    val uriHandler = LocalUriHandler.current
    FlowRow(
        modifier = Modifier.padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // A variable star or standard field of the photometry index (ADR 0032) joins the Photometry tab here.
        if (uiState.isPhotometryTarget) {
            if (uiState.isInPhotometry) {
                OutlinedButton(onClick = tools.onRemoveFromPhotometry) { Text(stringResource(R.string.details_remove_from_photometry)) }
            } else {
                Button(onClick = tools.onAddToPhotometry) { Text(stringResource(R.string.details_add_to_photometry)) }
            }
        }
        // Survey images exist for catalog objects; the Moon and planets move against them.
        if (uiState.catalogId != null) {
            OutlinedButton(onClick = tools.onOpenFieldOfView) { Text(stringResource(R.string.details_field_of_view)) }
        }
        // Only Jupiter has a moons and Red Spot planner.
        if (uiState.isJupiter) {
            OutlinedButton(onClick = tools.onOpenJupiter) { Text(stringResource(R.string.details_jupiter_moons)) }
        }
        // Opens in the browser: how others have photographed it.
        uiState.astroBinUrl?.let { url ->
            val description = stringResource(R.string.details_see_on_astrobin)
            OutlinedButton(onClick = { uriHandler.openUri(url) }, modifier = Modifier.semantics { contentDescription = description }) {
                Text(stringResource(R.string.details_astrobin))
                Spacer(Modifier.width(6.dp))
                Icon(OpenInNewIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** The rest of what is known about the object: its other names, size and position. */
@Composable
private fun About(uiState: ObjectDetailsUiState, padding: PaddingValues) {
    Column(Modifier.fillMaxWidth().padding(padding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.details_about), style = MaterialTheme.typography.titleMedium)
        if (uiState.otherNames.isNotEmpty()) {
            Fact(stringResource(R.string.details_other_names), uiState.otherNames.joinToString(" · "))
        }
        uiState.sizeText?.let { Fact(stringResource(R.string.details_size), it) }
        uiState.photometry?.let { p ->
            p.periodText?.let { Fact(stringResource(R.string.details_period), it) }
            p.rangeText?.let { Fact(stringResource(R.string.details_range), it) }
            if (p.starCount > 0) {
                Fact(
                    stringResource(if (p.kind == PhotometryKind.STANDARD_FIELD) R.string.details_standard_stars else R.string.details_comparison_stars),
                    stringResource(R.string.details_star_count, p.starCount, p.bands.joinToString(" ")),
                )
            }
            p.chartId?.let { Fact(stringResource(R.string.details_aavso_chart), it) }
            val note = when (p.pending) {
                PendingState.NOT_ADDED -> R.string.details_pending_not_added
                PendingState.DOWNLOADING -> R.string.details_pending_downloading
                PendingState.WAITING_FOR_CONNECTION -> R.string.details_pending_waiting
                PendingState.PREPARING -> R.string.details_pending_preparing
                PendingState.TAKING_LONGER -> R.string.details_pending_taking_longer
                PendingState.PREPARED_TOMORROW -> R.string.details_pending_tomorrow
                null -> R.string.details_no_comparisons.takeIf { p.noComparisons }
            }
            if (note != null) {
                Text(
                    stringResource(note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        uiState.coordinates?.let { c ->
            Fact(
                stringResource(R.string.details_position),
                stringResource(
                    if (c.isJ2000) R.string.details_coordinates else R.string.details_coordinates_of_date,
                    formatRightAscension(c.rightAscensionHours),
                    formatDeclination(c.declinationDegrees),
                ),
            )
        }
    }
}

/** A label above its value. */
@Composable
private fun Fact(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

/** The night: dark hours, Moon, transit, and the altitude chart of the object and the Moon. */
@Composable
private fun Night(
    uiState: ObjectDetailsUiState,
    zone: ZoneId,
    onExpandChart: () -> Unit,
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 280.dp,
) {
    Column(modifier.fillMaxWidth().padding(padding), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val night = uiState.night
        if (night == null) {
            if (uiState.needsLocation) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.sky_needs_location), style = MaterialTheme.typography.bodyLarge)
            }
            return@Column
        }
        NightSummary(night, zone)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(chartHeight)) {
            NightAltitudeChart(
                night = night,
                zone = zone,
                shownTime = uiState.time,
                description = stringResource(R.string.details_chart_description, uiState.name),
                modifier = Modifier.fillMaxSize(),
                predicted = uiState.photometry?.events.orEmpty(),
            )
            IconButton(onClick = onExpandChart, modifier = Modifier.align(Alignment.TopEnd)) {
                Icon(FullscreenIcon, contentDescription = stringResource(R.string.details_chart_expand))
            }
        }
        Legend(uiState.name, uiState.photometry)
    }
}

/**
 * The object's photo, or its survey picture, or, without either (or while it loads, or if it fails),
 * the drawn picture for its type; the Moon shows its phase for the night. A survey picture sits on
 * black, which its sky blends into should its shape not match, with the survey's credit in the corner.
 */
@Composable
private fun Picture(uiState: ObjectDetailsUiState, modifier: Modifier) {
    val kind = uiState.kind ?: return
    val moonPhase = uiState.night?.moon?.phase
    if (kind == SkyObjectKind.MOON && moonPhase != null && uiState.imageUrl == null) {
        Box(modifier, contentAlignment = Alignment.Center) { MoonPhaseIcon(moonPhase, Modifier.fillMaxHeight(0.8f).aspectRatio(1f)) }
        return
    }
    val fallback = painterResource(defaultPicture(kind, uiState.deepSkyType))
    val description = stringResource(R.string.details_photo, uiState.name)
    if (uiState.imageUrl != null && uiState.imageIsSurvey) {
        // Credited only once the survey picture is shown, not over the drawn picture it falls back to.
        var loaded by remember(uiState.imageUrl) { mutableStateOf(false) }
        // ADR 0033: a picture not made yet is tried again with backoff while the screen is started.
        var attempt by remember(uiState.imageUrl) { mutableIntStateOf(0) }
        var failed by remember(uiState.imageUrl, attempt) { mutableStateOf(false) }
        val lifecycleOwner = LocalLifecycleOwner.current
        LaunchedEffect(failed, uiState.retryPicture) {
            if (!failed || !uiState.retryPicture) return@LaunchedEffect
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                delay(pendingRetryDelayMillis(attempt))
                attempt++
            }
        }
        val context = LocalContext.current
        val request = remember(uiState.imageUrl, attempt) {
            ImageRequest.Builder(context).data(uiState.imageUrl).memoryCacheKey("${uiState.imageUrl}#$attempt").build()
        }
        Box(modifier.background(Color.Black)) {
            AsyncImage(
                model = request,
                contentDescription = description,
                placeholder = fallback,
                error = fallback,
                onSuccess = { loaded = true },
                onError = { failed = true },
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            val heightDegrees = uiState.heroHeightDegrees
            if (loaded && heightDegrees != null && uiState.heroMarkers.isNotEmpty()) {
                HeroMarkers(uiState.heroMarkers, heightDegrees, Modifier.fillMaxSize())
            }
            if (loaded) Text(
                stringResource(R.string.details_survey_credit),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
            )
        }
    } else if (uiState.imageUrl != null) {
        AsyncImage(
            model = uiState.imageUrl,
            contentDescription = description,
            placeholder = fallback,
            error = fallback,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    } else {
        Image(fallback, contentDescription = null, contentScale = ContentScale.Fit, modifier = modifier.padding(vertical = 12.dp))
    }
}

/**
 * A photometry target's stars circled and labeled over its survey picture, as in field of view.
 * The picture is fitted 16:9 in the box, north up and east left, [heightDegrees] tall.
 */
@Composable
private fun HeroMarkers(markers: List<FieldMarker>, heightDegrees: Double, modifier: Modifier) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier) {
        val imageHeight = minOf(size.height, size.width * 9f / 16f)
        val pixelsPerDegree = imageHeight / heightDegrees
        drawStarMarkers(
            markers.map { marker ->
                marker to Offset(
                    (size.width / 2 - marker.offset.eastDegrees * pixelsPerDegree).toFloat(),
                    (size.height / 2 - marker.offset.northDegrees * pixelsPerDegree).toFloat(),
                )
            },
            textMeasurer,
        )
    }
}

@Composable
private fun NightSummary(night: ObjectNight, zone: ZoneId) {
    val title = night.night?.let { stringResource(R.string.details_night_of, it.darkStart.at(zone).format(DATE)) }
        ?: stringResource(R.string.sky_no_dark)
    Text(title, style = MaterialTheme.typography.titleMedium)
    night.night?.let {
        Text(stringResource(R.string.sky_dark, it.darkStart.at(zone).format(CLOCK), it.darkEnd.at(zone).format(CLOCK)), style = MaterialTheme.typography.bodyLarge)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        MoonPhaseIcon(night.moon.phase, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(moonText(night.moon, zone), style = MaterialTheme.typography.bodyLarge)
    }
    Text(
        stringResource(R.string.details_transit, night.transit.at(zone).format(CLOCK), night.transitAltitudeDegrees.roundToInt()),
        style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun Legend(name: String, photometry: PhotometryDetails? = null) {
    // One entry per line: side by side, a long object name squeezed "Moon" into a narrow column.
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LegendItem(SkyColors.ObjectTrack, name)
        LegendItem(SkyColors.MoonTrack, stringResource(R.string.details_moon))
        photometry?.let { PredictedLegendItem(it) }
    }
}

/**
 * The blue dot that marks a predicted maximum or minimum on the chart, with the prediction's
 * uncertainty. The times themselves are on the chart, labelled in full screen.
 */
@Composable
internal fun PredictedLegendItem(photometry: PhotometryDetails) {
    val kind = photometry.eventKind ?: return
    val uncertainty = photometry.uncertaintyText
    val maximum = kind == EventKind.MAXIMUM
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(SkyColors.PredictedEvent))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            when {
                uncertainty == null -> stringResource(if (maximum) R.string.details_no_maxima else R.string.details_no_minima)
                else -> stringResource(if (maximum) R.string.details_predicted_maximum else R.string.details_predicted_minimum, uncertainty)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
internal fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 20.dp, height = 4.dp).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Message(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

@Preview(widthDp = 891, heightDp = 411)
@Composable
private fun ObjectDetailsLandscapePreview() = ObjectDetailsPreview()

@Preview
@Composable
private fun ObjectDetailsPreview() {
    val time = Instant.parse("2025-01-02T08:00:00Z")
    val night = ComputeObjectNightUseCase()(SkyTarget.Fixed(5.5881, -5.3911), GeoLocation(19.8207, -155.4681, 4205.0), time)
    AstroPlannerTheme {
        ObjectDetailsScreen(
            ObjectDetailsUiState(
                name = "Orion Nebula",
                catalogId = "m42",
                description = "Emission Nebula · Orion (Ori)",
                coordinates = Coordinates(5.5881, -5.3911, isJ2000 = true),
                timeZoneId = "Pacific/Honolulu",
                time = time,
                night = night,
            ),
            onBack = {},
        )
    }
}
