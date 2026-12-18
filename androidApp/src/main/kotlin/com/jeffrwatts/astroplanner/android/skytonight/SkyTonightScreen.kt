package com.jeffrwatts.astroplanner.android.skytonight

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.android.theme.SkyColors
import com.jeffrwatts.astroplanner.astro.MoonPhase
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
import java.time.ZonedDateTime
import kotlinx.datetime.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.time.Instant

/** Connects the screen to its ViewModel. Everything below this is stateless and previewable. */
@Composable
fun SkyTonightRoute(onOpenSettings: () -> Unit, viewModel: SkyTonightViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SkyTonightScreen(
        uiState = uiState,
        actions = SkyTonightActions(
            onOpenSettings = onOpenSettings,
            onRefresh = viewModel::refresh,
            onRefreshErrorShown = viewModel::refreshErrorShown,
            onSearchQueryChange = viewModel::setSearchQuery,
            onShiftNights = viewModel::shiftNights,
            onScrubNight = viewModel::scrubNight,
            onShowTonight = viewModel::showTonight,
            onSelectNight = viewModel::selectNight,
            onReturnToNow = viewModel::returnToNow,
        ),
    )
}

/** The events the screen sends up. */
data class SkyTonightActions(
    val onOpenSettings: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRefreshErrorShown: () -> Unit = {},
    val onSearchQueryChange: (String) -> Unit = {},
    val onShiftNights: (Int) -> Unit = {},
    val onScrubNight: (Float) -> Unit = {},
    val onShowTonight: () -> Unit = {},
    val onSelectNight: (LocalDate) -> Unit = {},
    val onReturnToNow: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyTonightScreen(uiState: SkyTonightUiState, actions: SkyTonightActions) {
    val snackbarHostState = remember { SnackbarHostState() }
    val objects = uiState.objects
    val hasCatalog = !uiState.sky?.objects.isNullOrEmpty()
    // Short-lived UI-element state: open panels and dialogs. Saved across rotation.
    var pickingDate by remember { mutableStateOf(false) }
    var sliderOpen by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(uiState.searchQuery.isNotEmpty()) }
    val zone = uiState.timeZoneId?.let { ZoneId.of(it) }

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
                        sliderOpen = sliderOpen,
                        onToggleSlider = { sliderOpen = !sliderOpen },
                        onShowTonight = { actions.onShowTonight(); sliderOpen = true },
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
                                ObjectRow(item, zone)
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
                        }
                    }
                }
            }
        }
    }

    if (pickingDate && zone != null && uiState.time != null) {
        NightDatePicker(
            initial = eveningDate(uiState, zone),
            onConfirm = { date -> actions.onSelectNight(date); sliderOpen = true; pickingDate = false },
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
    sliderOpen: Boolean,
    onToggleSlider: () -> Unit,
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
                eveningDate(uiState, zone).format(DATE),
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
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(enabled = night != null, onClickLabel = stringResource(if (sliderOpen) R.string.sky_hide_slider else R.string.sky_show_slider), onClick = onToggleSlider)
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(time.at(zone).format(DAY_TIME), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (night != null) {
                Icon(
                    if (sliderOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                )
            }
        }
        if (night == null) {
            Text(stringResource(R.string.sky_no_dark), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
        } else if (sliderOpen) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
                Text(night.darkStart.at(zone).format(CLOCK), style = MaterialTheme.typography.bodyLarge)
                Slider(
                    value = progress ?: 0f,
                    onValueChange = actions.onScrubNight,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                        .semantics { contentDescription = time.at(zone).format(DAY_TIME) },
                )
                Text(night.darkEnd.at(zone).format(CLOCK), style = MaterialTheme.typography.bodyLarge)
            }
        }
        Text(moonText(sky.moon, zone), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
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

/** "Moon 67% waxing · ↑ 21:16 · ↓ 04:02", or up/down all night. */
@Composable
private fun moonText(moon: MoonSummary, zone: ZoneId): String {
    val phase = stringResource(
        R.string.sky_moon,
        (moon.phase.illuminatedFraction * 100).roundToInt(),
        stringResource(if (moon.phase.isWaxing) R.string.sky_moon_waxing else R.string.sky_moon_waning),
    )
    val events = listOfNotNull(
        moon.riseDuringNight?.let { "↑ ${it.at(zone).format(CLOCK)}" },
        moon.setDuringNight?.let { "↓ ${it.at(zone).format(CLOCK)}" },
    ).ifEmpty { listOf(stringResource(if (moon.upAtDusk) R.string.sky_moon_up_all_night else R.string.sky_moon_down_all_night)) }
    return (listOf(phase) + events).joinToString(" · ")
}

@Composable
private fun ObjectRow(item: SkyObject, zone: ZoneId) {
    val up = item.position.altitudeDegrees > 0
    val direction = stringResource(if (item.position.isRising) R.string.sky_rising else R.string.sky_setting)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.titleMedium)
            val description = when (item.kind) {
                SkyObjectKind.DEEP_SKY -> item.description
                SkyObjectKind.PLANET -> stringResource(R.string.kind_planet)
                SkyObjectKind.MOON -> null // the name says it; phase is in the header
            }
            description?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val crossing = item.nextHorizonCrossing?.at(zone)?.format(CLOCK)
            Text(
                listOf(
                    stringResource(R.string.sky_transit, item.transit.at(zone).format(CLOCK)),
                    when {
                        crossing != null && up -> stringResource(R.string.sky_sets, crossing)
                        crossing != null -> stringResource(R.string.sky_rises, crossing)
                        up -> stringResource(R.string.sky_always_up)
                        else -> stringResource(R.string.sky_never_rises)
                    },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 12.dp)) {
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
            Text(
                stringResource(R.string.sky_azimuth, item.position.azimuthDegrees.roundToInt().toString(), compassPoint(item.position.azimuthDegrees)),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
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
private fun eveningDate(uiState: SkyTonightUiState, zone: ZoneId): java.time.LocalDate {
    val night = uiState.sky?.night
    val reference = if (night != null && uiState.nightProgress != null) night.darkStart else uiState.time ?: night?.darkStart
    return (reference ?: kotlin.time.Clock.System.now()).at(zone).toLocalDate()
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

private fun Instant.at(zone: ZoneId): ZonedDateTime =
    java.time.Instant.ofEpochMilli(toEpochMilliseconds()).atZone(zone)

private val DATE = DateTimeFormatter.ofPattern("EEE, MMM d")

/** "Sat 02:30 HST": the zone's abbreviation, so a planning site's time is obvious. */
private val DAY_TIME = DateTimeFormatter.ofPattern("EEE HH:mm zzz")
private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")

private val COMPASS = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")

private fun compassPoint(azimuthDegrees: Double): String = COMPASS[((azimuthDegrees / 22.5).roundToInt()) % 16]

@Preview
@Composable
private fun SkyTonightScreenPreview() {
    val now = Instant.parse("2026-12-19T07:30:00Z")
    val objects = listOf(
        SkyObject("jupiter", "Jupiter", null, SkyObjectKind.PLANET, SkyPosition(62.0, 140.0, true), Instant.parse("2026-12-19T10:10:00Z"), Instant.parse("2026-12-19T17:40:00Z")),
        SkyObject("m42", "Orion Nebula", "Emission Nebula · Orion (Ori)", SkyObjectKind.DEEP_SKY, SkyPosition(48.0, 120.0, true), Instant.parse("2026-12-19T09:05:00Z"), Instant.parse("2026-12-19T15:10:00Z")),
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
