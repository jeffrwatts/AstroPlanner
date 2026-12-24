package com.jeffrwatts.astroplanner.android.skytonight

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.platform.LocalResources
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.key
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.alignment.CompassIcon
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.android.theme.SkyColors
import com.jeffrwatts.astroplanner.android.ui.CLOCK
import com.jeffrwatts.astroplanner.android.ui.DATE
import com.jeffrwatts.astroplanner.android.ui.ZONE
import com.jeffrwatts.astroplanner.android.ui.MoonPhaseIcon
import com.jeffrwatts.astroplanner.android.ui.ObjectThumbnail
import com.jeffrwatts.astroplanner.astro.MoonPhase
import com.jeffrwatts.astroplanner.android.ui.at
import com.jeffrwatts.astroplanner.core.format.compassPoint
import com.jeffrwatts.astroplanner.core.format.differsFromPhoneZone
import com.jeffrwatts.astroplanner.core.format.wholeAzimuth
import com.jeffrwatts.astroplanner.skytonight.eveningDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinTimeZone
import com.jeffrwatts.astroplanner.android.ui.moonText
import com.jeffrwatts.astroplanner.astro.Night
import com.jeffrwatts.astroplanner.astro.SkyPosition
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.skytonight.MoonSummary
import com.jeffrwatts.astroplanner.skytonight.SkyObject
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
import com.jeffrwatts.astroplanner.skytonight.SkyTonight
import com.jeffrwatts.astroplanner.skytonight.SkyTonightUiState
import com.jeffrwatts.astroplanner.skytonight.SkyTonightViewModel
import org.koin.androidx.compose.koinViewModel
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt
import kotlin.time.Instant

/** Connects the screen to its ViewModel. Everything below this is stateless and previewable. */
@Composable
fun SkyTonightRoute(
    onOpenSettings: () -> Unit,
    onOpenAlignment: () -> Unit,
    onOpenObject: (objectId: String, time: Instant) -> Unit,
    onLookUpOnline: (query: String, time: Instant) -> Unit,
    viewModel: SkyTonightViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SkyTonightScreen(
        uiState = uiState,
        actions = SkyTonightActions(
            onOpenSettings = onOpenSettings,
            onOpenAlignment = onOpenAlignment,
            onOpenObject = { id -> uiState.time?.let { onOpenObject(id, it) } },
            onLookUpOnline = { query -> uiState.time?.let { onLookUpOnline(query, it) } },
            onRefresh = viewModel::refresh,
            onRefreshErrorShown = viewModel::refreshErrorShown,
            onSearchQueryChange = viewModel::setSearchQuery,
            onShiftNights = viewModel::shiftNights,
            onScrubNight = viewModel::scrubNight,
            onShowTonight = viewModel::showTonight,
            onSelectNight = viewModel::selectNight,
            onReturnToNow = viewModel::returnToNow,
            onHide = viewModel::hide,
            onUnhide = viewModel::unhide,
        ),
    )
}

/** The events the screen sends up. */
data class SkyTonightActions(
    val onOpenSettings: () -> Unit = {},
    val onOpenAlignment: () -> Unit = {},
    val onOpenObject: (objectId: String) -> Unit = {},
    /** Opens Add Object with the search text, for objects that aren't in the catalog. */
    val onLookUpOnline: (query: String) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRefreshErrorShown: () -> Unit = {},
    val onSearchQueryChange: (String) -> Unit = {},
    val onShiftNights: (Int) -> Unit = {},
    val onScrubNight: (Float) -> Unit = {},
    val onShowTonight: () -> Unit = {},
    val onSelectNight: (LocalDate) -> Unit = {},
    val onReturnToNow: () -> Unit = {},
    /** Hides an object from the list (ADR 0027); [onUnhide] undoes it. */
    val onHide: (objectId: String) -> Unit = {},
    val onUnhide: (objectId: String) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyTonightScreen(uiState: SkyTonightUiState, actions: SkyTonightActions) {
    val snackbarHostState = remember { SnackbarHostState() }
    val objects = uiState.objects
    val hasCatalog = !uiState.sky?.objects.isNullOrEmpty()
    // Short-lived UI-element state: open panels and dialogs. Saved across rotation.
    var pickingDate by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(uiState.searchQuery.isNotEmpty()) }
    val zone = uiState.timeZoneId?.let { ZoneId.of(it) }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val undoLabel = stringResource(R.string.action_undo)
    // Hides at once and offers Undo: a swipe is easy to make by accident while scrolling.
    val hideObject: (SkyObject) -> Unit = { item ->
        actions.onHide(item.id)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                resources.getString(R.string.sky_hidden, item.name),
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) actions.onUnhide(item.id)
        }
    }

    val errorText = uiState.refreshError?.let { refreshErrorText(it) }
    if (errorText != null && hasCatalog) {
        LaunchedEffect(uiState.refreshError) {
            snackbarHostState.showSnackbar(errorText)
            actions.onRefreshErrorShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        uiState.siteName ?: stringResource(R.string.sky_current_location),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = {
                        if (searchOpen) actions.onSearchQueryChange("")
                        searchOpen = !searchOpen
                    }) {
                        Icon(
                            if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = stringResource(if (searchOpen) R.string.sky_search_close else R.string.sky_search),
                        )
                    }
                    IconButton(onClick = actions.onOpenAlignment) {
                        Icon(CompassIcon, contentDescription = stringResource(R.string.align_open))
                    }
                    IconButton(onClick = actions.onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                uiState.needsLocation -> Message(stringResource(R.string.sky_needs_location), stringResource(R.string.sky_open_settings), actions.onOpenSettings)
                objects == null || zone == null -> CenteredProgress()
                else -> {
                    // Fixed above the list: only the list scrolls.
                    Header(
                        uiState = uiState,
                        zone = zone,
                        actions = actions,
                        onShowTonight = actions.onShowTonight,
                        onPickDate = { pickingDate = true },
                    )
                    if (searchOpen) SearchField(uiState.searchQuery, actions.onSearchQueryChange)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing && hasCatalog,
                        onRefresh = actions.onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(Modifier.fillMaxSize()) {
                            // No item keys: the order changes with the time, and the list should stay at
                            // the same position (the top, usually) rather than follow an object down.
                            items(objects) { item ->
                                // Keyed so swipe and menu state stay with the object, not the position.
                                key(item.id) {
                                    HideableObjectRow(
                                        item = item,
                                        hidden = item.id in uiState.hiddenIds,
                                        zone = zone,
                                        thumbnailUrl = uiState.thumbnails[item.id],
                                        moonPhase = uiState.sky?.moon?.phase,
                                        onClick = { actions.onOpenObject(item.id) },
                                        onHide = { hideObject(item) },
                                        onUnhide = { actions.onUnhide(item.id) },
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            if (objects.isEmpty()) {
                                item {
                                    when {
                                        uiState.searchQuery.isNotBlank() -> EmptyText(stringResource(R.string.sky_no_match))
                                        hasCatalog -> EmptyText(stringResource(R.string.sky_none_up))
                                        uiState.isRefreshing -> CenteredProgress()
                                        else -> Message(errorText ?: stringResource(R.string.sky_empty), stringResource(R.string.action_retry), actions.onRefresh)
                                    }
                                }
                            }
                            // Searching: offer a lookup outside the catalog, below any matches.
                            if (uiState.searchQuery.isNotBlank()) {
                                item {
                                    TextButton(
                                        onClick = { actions.onLookUpOnline(uiState.searchQuery.trim()) },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp),
                                    ) {
                                        Text(stringResource(R.string.sky_look_up_online, uiState.searchQuery.trim()), style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pickingDate && zone != null && uiState.time != null) {
        NightDatePicker(
            initial = uiState.eveningDate(zone.toKotlinTimeZone()).toJavaLocalDate(),
            onConfirm = { date -> actions.onSelectNight(date); pickingDate = false },
            onDismiss = { pickingDate = false },
        )
    }
}

/**
 * Night navigation and time, kept compact: ◀ date ▶ with a Tonight / Live / Now chip, the time
 * shown with a chevron that opens the dusk-to-dawn slider, and the Moon for the night.
 * Modeled on the earlier app's Sky Planner.
 */
@Composable
private fun Header(
    uiState: SkyTonightUiState,
    zone: ZoneId,
    actions: SkyTonightActions,
    onShowTonight: () -> Unit,
    onPickDate: () -> Unit,
) {
    val sky = uiState.sky ?: return
    val time = uiState.time ?: return
    val night = sky.night
    val progress = uiState.nightProgress
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { actions.onShiftNights(-1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.sky_previous_night))
            }
            Text(
                uiState.eveningDate(zone.toKotlinTimeZone()).toJavaLocalDate().format(DATE),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable(onClickLabel = stringResource(R.string.sky_pick_date), onClick = onPickDate)
                    .wrapContentHeight(),
            )
            IconButton(onClick = { actions.onShiftNights(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.sky_next_night))
            }
            when {
                !uiState.isLive -> ModeChip(stringResource(R.string.sky_now), selected = false, onClick = actions.onReturnToNow)
                progress != null -> ModeChip(stringResource(R.string.sky_live), selected = true, onClick = {})
                night != null -> ModeChip(stringResource(R.string.sky_tonight), selected = false, onClick = onShowTonight)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
            MoonPhaseIcon(sky.moon.phase, Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(moonText(sky.moon, zone), style = MaterialTheme.typography.bodyLarge)
        }
        when {
            night == null ->
                Text(stringResource(R.string.sky_no_dark), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
            // At night and while planning: dusk, the slider, dawn, then the time shown. By day,
            // live, there is no slider; Tonight brings it up.
            progress != null || !uiState.isLive -> {
                val timeText = shownTime(time, zone)
                // At large font settings the labels would leave no room for the slider, so the
                // time moves to its own line above it.
                val largeText = LocalDensity.current.fontScale >= 1.5f
                if (largeText) {
                    Text(timeText, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp, top = 4.dp))
                }
                Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(night.darkStart.at(zone).format(CLOCK), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(
                        value = progress ?: 0f,
                        onValueChange = actions.onScrubNight,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp).semantics { contentDescription = timeText },
                    )
                    Text(night.darkEnd.at(zone).format(CLOCK), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!largeText) {
                        // A fixed width, that of the widest time ("12:00 AM"), so the slider
                        // does not shift as the time changes.
                        val style = MaterialTheme.typography.titleMedium
                        val widest = timeText.replace(Regex("^\\d{1,2}:\\d{2}"), "12:00")
                        val width = with(LocalDensity.current) { rememberTextMeasurer().measure(widest, style).size.width.toDp() }
                        Text(
                            timeText,
                            style = style,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 12.dp).width(width + 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.sky_search_hint)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        // The list filters as you type; the search key just puts the keyboard away.
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focusRequester),
    )
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.titleMedium) },
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

@Composable
private fun ObjectRow(
    item: SkyObject,
    zone: ZoneId,
    thumbnailUrl: String?,
    moonPhase: MoonPhase?,
    onClick: () -> Unit,
    hidden: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // At large font settings the Alt/Az column would squeeze the name into a narrow strip,
    // so it moves under the text instead.
    val stacked = LocalDensity.current.fontScale >= 1.5f
    val rowModifier = modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.background)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = stringResource(R.string.sky_row_options))
        .heightIn(min = 64.dp)
        .padding(horizontal = 16.dp, vertical = 8.dp)
    val thumbnail = @Composable { ObjectThumbnail(item, thumbnailUrl, moonPhase, Modifier.size(56.dp)) }
    if (stacked) {
        Row(rowModifier, verticalAlignment = Alignment.Top) {
            thumbnail()
            Spacer(Modifier.width(12.dp))
            Column {
            ObjectText(item, zone, hidden)
            Row(verticalAlignment = Alignment.CenterVertically) {
                AltitudeText(item)
                Text("  ·  ", style = MaterialTheme.typography.bodyMedium)
                AzimuthText(item)
            }
            }
        }
    } else {
        Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
            thumbnail()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { ObjectText(item, zone, hidden) }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 12.dp)) {
                AltitudeText(item)
                AzimuthText(item)
            }
        }
    }
}

/**
 * A row that can be hidden: swiped right to left, or from the menu a long press opens, which
 * also offers Unhide for a hidden object found by search. Screen readers get the same as an
 * action on the row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HideableObjectRow(
    item: SkyObject,
    hidden: Boolean,
    zone: ZoneId,
    thumbnailUrl: String?,
    moonPhase: MoonPhase?,
    onClick: () -> Unit,
    onHide: () -> Unit,
    onUnhide: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val swipe = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    val hideLabel = stringResource(R.string.sky_hide)
    val unhideLabel = stringResource(R.string.sky_unhide)
    Box {
        SwipeToDismissBox(
            state = swipe,
            enableDismissFromStartToEnd = false,
            enableDismissFromEndToStart = !hidden,
            // The row springs back: in the list it disappears anyway, and in search it stays, marked hidden.
            onDismiss = {
                onHide()
                scope.launch { swipe.reset() }
            },
            backgroundContent = {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 24.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(hideLabel, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            },
        ) {
            ObjectRow(
                item, zone, thumbnailUrl, moonPhase, onClick,
                hidden = hidden,
                onLongClick = { menuOpen = true },
                modifier = Modifier.semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(if (hidden) unhideLabel else hideLabel) { if (hidden) onUnhide() else onHide(); true },
                    )
                },
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(if (hidden) unhideLabel else hideLabel, style = MaterialTheme.typography.bodyLarge) },
                onClick = {
                    menuOpen = false
                    if (hidden) onUnhide() else onHide()
                },
            )
        }
    }
}

/** Name, catalog id or kind, and transit time; "Hidden" first for a hidden object found by search. */
@Composable
private fun ObjectText(item: SkyObject, zone: ZoneId, hidden: Boolean = false) {
    if (hidden) {
        Text(stringResource(R.string.sky_hidden_label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    Text(item.name, style = MaterialTheme.typography.titleMedium)
    val description = when (item.kind) {
        SkyObjectKind.DEEP_SKY -> item.description
        SkyObjectKind.PLANET -> stringResource(R.string.kind_planet)
        SkyObjectKind.MOON -> null // the name says it; phase is in the header
    }
    description?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Text(
        stringResource(R.string.sky_transit, item.transit.at(zone).format(CLOCK)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** "Alt 34° ▲", the marker green when rising and orange when setting. */
@Composable
private fun AltitudeText(item: SkyObject) {
    val direction = stringResource(if (item.position.isRising) R.string.sky_rising else R.string.sky_setting)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "${item.position.altitudeDegrees.roundToInt()}°, $direction"
        },
    ) {
        Text(
            stringResource(R.string.sky_altitude, item.position.altitudeDegrees.roundToInt().toString()),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            if (item.position.isRising) " ▲" else " ▼",
            style = MaterialTheme.typography.titleMedium,
            color = if (item.position.isRising) SkyColors.Rising else SkyColors.Setting,
        )
    }
}

@Composable
private fun AzimuthText(item: SkyObject) {
    Text(
        stringResource(R.string.sky_azimuth, wholeAzimuth(item.position.azimuthDegrees).toString(), compassPoint(item.position.azimuthDegrees)),
        style = MaterialTheme.typography.bodyMedium,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NightDatePicker(initial: java.time.LocalDate, onConfirm: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // The picker works in UTC midnights; only the calendar date is used.
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis ?: return@TextButton onDismiss()
                val date = java.time.Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                onConfirm(LocalDate(date.year, date.monthValue, date.dayOfMonth))
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) { DatePicker(state = state) }
}

/** The date of the evening the shown night begins, so it does not flip at midnight. */
/**
 * The time shown, in the site's zone: "8:18 PM", with the zone when it differs from the phone's
 * (planning for Mauna Kea from Seattle). No weekday past midnight: AM already says it, and a
 * label that changes width would move the slider.
 */
private fun shownTime(time: Instant, zone: ZoneId): String {
    val local = time.at(zone)
    val otherZone = differsFromPhoneZone(time, zone.toKotlinTimeZone(), ZoneId.systemDefault().toKotlinTimeZone())
    return if (otherZone) "${local.format(CLOCK)} ${local.format(ZONE)}" else local.format(CLOCK)
}

@Composable
private fun Message(text: String, action: String, onAction: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Button(onClick = onAction, modifier = Modifier.padding(top = 24.dp).heightIn(min = 56.dp)) { Text(action) }
    }
}

@Composable
private fun EmptyText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(32.dp))
}

@Composable
private fun CenteredProgress() {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun refreshErrorText(error: RefreshError): String = when (error) {
    RefreshError.NETWORK -> stringResource(R.string.error_network)
    RefreshError.INVALID_DATA -> stringResource(R.string.error_invalid_data)
}

@Preview
@Composable
private fun SkyTonightScreenPreview() {
    val now = Instant.parse("2026-12-19T07:30:00Z")
    val objects = listOf(
        SkyObject("jupiter", "Jupiter", null, SkyObjectKind.PLANET, SkyPosition(62.0, 140.0, true), Instant.parse("2026-12-19T10:10:00Z")),
        SkyObject("m42", "Orion Nebula", "Emission Nebula · Orion (Ori)", SkyObjectKind.DEEP_SKY, SkyPosition(48.0, 120.0, true), Instant.parse("2026-12-19T09:05:00Z")),
    )
    AstroPlannerTheme {
        SkyTonightScreen(
            uiState = SkyTonightUiState(
                siteName = "Mauna Kea Visitor Center",
                timeZoneId = "Pacific/Honolulu",
                time = now,
                sky = SkyTonight(
                    night = Night(Instant.parse("2026-12-19T05:10:00Z"), Instant.parse("2026-12-19T15:40:00Z")),
                    moon = MoonSummary(MoonPhase(0.62, true), null, Instant.parse("2026-12-19T11:05:00Z"), upAtDusk = true),
                    objects = objects,
                ),
                objects = objects,
                nightProgress = 0.23f,
                isRefreshing = false,
            ),
            actions = SkyTonightActions(),
        )
    }
}
