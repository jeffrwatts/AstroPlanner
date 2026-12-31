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
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.android.theme.SkyColors
import com.jeffrwatts.astroplanner.android.ui.CLOCK
import com.jeffrwatts.astroplanner.android.ui.DATE
import com.jeffrwatts.astroplanner.android.ui.ZONE
import com.jeffrwatts.astroplanner.android.ui.AltitudeText
import com.jeffrwatts.astroplanner.android.ui.AzimuthText
import com.jeffrwatts.astroplanner.android.ui.NightDatePicker
import com.jeffrwatts.astroplanner.android.ui.NightHeader
import com.jeffrwatts.astroplanner.android.ui.NightHeaderActions
import com.jeffrwatts.astroplanner.android.ui.SiteChoiceActions
import com.jeffrwatts.astroplanner.site.SiteChoiceUiState
import com.jeffrwatts.astroplanner.site.SiteChoiceViewModel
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
    onOpenSites: () -> Unit,
    onChoosePlace: () -> Unit,
    onOpenObject: (objectId: String, time: Instant) -> Unit,
    onLookUpOnline: (query: String, time: Instant) -> Unit,
    viewModel: SkyTonightViewModel = koinViewModel(),
    siteViewModel: SiteChoiceViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val site by siteViewModel.uiState.collectAsStateWithLifecycle()
    val location = rememberLocationRequest(onGranted = viewModel::useDeviceLocation, onDenied = viewModel::locationPermissionDenied)
    SkyTonightScreen(
        uiState = uiState,
        locationBlocked = location.blocked,
        site = site,
        siteActions = SiteChoiceActions(siteViewModel::selectSite, siteViewModel::selectDeviceLocation, onOpenSites),
        actions = SkyTonightActions(
            onOpenSites = onOpenSites,
            onUseMyLocation = location.onUseMyLocation,
            onChoosePlace = onChoosePlace,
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
        ),
    )
}

/** The events the screen sends up. */
data class SkyTonightActions(
    /** Opens Tools › Sites, to add, edit or allow the device location. */
    val onOpenSites: () -> Unit = {},
    /** Reads the device position, asking for the permission first if needed. */
    val onUseMyLocation: () -> Unit = {},
    /** Opens Add site, whose saved place becomes the active site. */
    val onChoosePlace: () -> Unit = {},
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
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyTonightScreen(
    uiState: SkyTonightUiState,
    actions: SkyTonightActions,
    locationBlocked: Boolean = false,
    site: SiteChoiceUiState? = null,
    siteActions: SiteChoiceActions = SiteChoiceActions(),
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val objects = uiState.objects
    val hasCatalog = !uiState.sky?.objects.isNullOrEmpty()
    // Short-lived UI-element state: open panels and dialogs. Saved across rotation.
    var pickingDate by remember { mutableStateOf(false) }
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
                title = { Text(stringResource(R.string.sky_title)) },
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
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                uiState.needsLocation -> LocationNeeded(uiState.locationStatus, locationBlocked, actions.onUseMyLocation, actions.onChoosePlace)
                objects == null || zone == null -> CenteredProgress()
                else -> {
                    // Fixed above the list: only the list scrolls.
                    uiState.nightView?.let { view ->
                        NightHeader(
                            view = view,
                            zone = zone,
                            actions = NightHeaderActions(actions.onShiftNights, actions.onScrubNight, actions.onShowTonight, actions.onReturnToNow),
                            onPickDate = { pickingDate = true },
                            site = site,
                            siteActions = siteActions,
                        )
                    }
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
                                ObjectRow(
                                    item = item,
                                    zone = zone,
                                    thumbnailUrl = uiState.thumbnails[item.id],
                                    moonPhase = uiState.sky?.moon?.phase,
                                    onClick = { actions.onOpenObject(item.id) },
                                )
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
private fun ObjectRow(
    item: SkyObject,
    zone: ZoneId,
    thumbnailUrl: String?,
    moonPhase: MoonPhase?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // At large font settings the Alt/Az column would squeeze the name into a narrow strip,
    // so it moves under the text instead.
    val stacked = LocalDensity.current.fontScale >= 1.5f
    val rowModifier = modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.background)
        .clickable(onClick = onClick)
        .heightIn(min = 64.dp)
        .padding(horizontal = 16.dp, vertical = 8.dp)
    val thumbnail = @Composable { ObjectThumbnail(item, thumbnailUrl, moonPhase, Modifier.size(56.dp)) }
    if (stacked) {
        Row(rowModifier, verticalAlignment = Alignment.Top) {
            thumbnail()
            Spacer(Modifier.width(12.dp))
            Column {
            ObjectText(item, zone)
            Row(verticalAlignment = Alignment.CenterVertically) {
                AltitudeText(item.position)
                Text("  ·  ", style = MaterialTheme.typography.bodyMedium)
                AzimuthText(item.position)
            }
            }
        }
    } else {
        Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
            thumbnail()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { ObjectText(item, zone) }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 12.dp)) {
                AltitudeText(item.position)
                AzimuthText(item.position)
            }
        }
    }
}

/** Name, catalog id or kind, and transit time. */
@Composable
private fun ObjectText(item: SkyObject, zone: ZoneId) {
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
            site = SiteChoiceUiState(siteName = "Mauna Kea Visitor Center"),
        )
    }
}
