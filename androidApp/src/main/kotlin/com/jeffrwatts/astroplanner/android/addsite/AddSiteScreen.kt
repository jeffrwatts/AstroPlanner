package com.jeffrwatts.astroplanner.android.addsite

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.jeffrwatts.astroplanner.addsite.AddSiteLocationStatus
import com.jeffrwatts.astroplanner.addsite.AddSiteUiState
import com.jeffrwatts.astroplanner.addsite.AddSiteViewModel
import com.jeffrwatts.astroplanner.addsite.SiteForm
import com.jeffrwatts.astroplanner.addsite.SiteFormError
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.model.PlaceSuggestion
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import org.koin.compose.viewmodel.koinViewModel

/** Connects the screen to its ViewModel, the location permission prompt and navigation. */
@Composable
fun AddSiteRoute(onBack: () -> Unit, viewModel: AddSiteViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) viewModel.useDeviceLocation() else viewModel.locationPermissionDenied()
    }
    LaunchedEffect(uiState.saved) { if (uiState.saved) onBack() }
    AddSiteScreen(
        uiState = uiState,
        actions = AddSiteActions(
            onClose = onBack,
            onSave = viewModel::save,
            onMapSettled = viewModel::onMapSettled,
            onUpdateForm = viewModel::updateForm,
            onUpdateQuery = viewModel::updateQuery,
            onChooseSuggestion = viewModel::chooseSuggestion,
            onUseDeviceLocation = {
                if (uiState.locationStatus == AddSiteLocationStatus.PERMISSION_NEEDED) {
                    permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                } else {
                    viewModel.useDeviceLocation()
                }
            },
        ),
    )
}

data class AddSiteActions(
    val onClose: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onMapSettled: (GeoLocation, Boolean) -> Unit = { _, _ -> },
    val onUpdateForm: (SiteForm) -> Unit = {},
    val onUpdateQuery: (String) -> Unit = {},
    val onChooseSuggestion: (PlaceSuggestion) -> Unit = {},
    val onUseDeviceLocation: () -> Unit = {},
)

/** A search bar, a map under a fixed centre pin, and the site's fields below (ADR 0035). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSiteScreen(uiState: AddSiteUiState, actions: AddSiteActions) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.site_add)) },
                navigationIcon = {
                    IconButton(onClick = actions.onClose) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel))
                    }
                },
                actions = {
                    TextButton(onClick = actions.onSave) {
                        Text(stringResource(R.string.action_save), style = MaterialTheme.typography.titleMedium)
                    }
                },
            )
        },
    ) { padding ->
        var searching by remember { mutableStateOf(false) }
        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
            PlaceSearch(uiState.query, uiState.suggestions, actions, onFocusChanged = { searching = it })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                SiteMap(uiState, actions)
                if (uiState.lookingUp) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.BottomCenter))
            }
            // Hidden while searching, so the keyboard leaves room for the map and the results.
            if (!searching) SiteFields(uiState, actions)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceSearch(query: String, suggestions: List<PlaceSuggestion>, actions: AddSiteActions, onFocusChanged: (Boolean) -> Unit) {
    val focus = LocalFocusManager.current
    // The text lives here so typing never waits on the ViewModel; a pick clears it there and here.
    var text by remember { mutableStateOf(query) }
    LaunchedEffect(query) { if (query.isEmpty()) text = "" }
    ExposedDropdownMenuBox(expanded = suggestions.isNotEmpty(), onExpandedChange = {}, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; actions.onUpdateQuery(it) },
            label = { Text(stringResource(R.string.add_site_search)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (text.isNotEmpty()) {
                    IconButton(onClick = { text = ""; actions.onUpdateQuery("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.add_site_search_clear))
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                .onFocusChanged { onFocusChanged(it.isFocused) },
        )
        ExposedDropdownMenu(expanded = suggestions.isNotEmpty(), onDismissRequest = {}) {
            suggestions.forEach { place ->
                DropdownMenuItem(
                    text = {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text(place.title, style = MaterialTheme.typography.titleMedium)
                            if (place.subtitle.isNotEmpty()) {
                                Text(place.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    onClick = { actions.onChooseSuggestion(place); focus.clearFocus() },
                )
            }
        }
    }
}

/**
 * The map moves under a pin fixed at its centre. A pan by the user is reported when the map comes
 * to rest; a move the ViewModel asks for is reported when its animation ends.
 */
@Composable
private fun SiteMap(uiState: AddSiteUiState, actions: AddSiteActions) {
    val camera = rememberCameraPositionState()
    var loaded by remember { mutableStateOf(false) }
    var satellite by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(uiState.cameraTarget?.id, loaded) {
        val target = uiState.cameraTarget ?: return@LaunchedEffect
        val latLng = LatLng(target.location.latitudeDegrees, target.location.longitudeDegrees)
        val zoom = camera.position.zoom.takeIf { it >= MIN_SITE_ZOOM } ?: SITE_ZOOM
        if (loaded) {
            camera.animate(CameraUpdateFactory.newLatLngZoom(latLng, zoom), MOVE_MILLIS)
        } else {
            camera.position = CameraPosition.fromLatLngZoom(latLng, zoom)
        }
        actions.onMapSettled(target.location, false)
    }
    LaunchedEffect(camera) {
        snapshotFlow { camera.isMoving }
            .distinctUntilChanged()
            .drop(1)
            .filter { moving -> !moving && camera.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE }
            .collect {
                val center = camera.position.target
                actions.onMapSettled(GeoLocation(center.latitude, center.longitude), true)
            }
    }

    Box(Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = camera,
            properties = MapProperties(mapType = if (satellite) MapType.HYBRID else MapType.TERRAIN),
            uiSettings = MapUiSettings(myLocationButtonEnabled = false, mapToolbarEnabled = false, zoomControlsEnabled = true),
            onMapLoaded = { loaded = true },
        ) {
            uiState.savedSites.forEach { site ->
                key(site.id) {
                    Marker(
                        state = rememberUpdatedMarkerState(LatLng(site.location.latitudeDegrees, site.location.longitudeDegrees)),
                        title = site.name,
                        alpha = 0.7f,
                    )
                }
            }
        }
        // The pin's tip marks the map's centre, so the icon sits half its height above it.
        Icon(
            Icons.Filled.LocationOn,
            contentDescription = stringResource(R.string.add_site_pin),
            tint = PIN_RED,
            modifier = Modifier.align(Alignment.Center).size(PIN_SIZE.dp).offset(y = (-PIN_SIZE / 2).dp),
        )
        FilterChip(
            selected = satellite,
            onClick = { satellite = !satellite },
            label = { Text(stringResource(R.string.add_site_satellite)) },
            colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
        )
        ExtendedFloatingActionButton(
            onClick = actions.onUseDeviceLocation,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
        ) {
            Text(
                stringResource(
                    when (uiState.locationStatus) {
                        AddSiteLocationStatus.PERMISSION_NEEDED -> R.string.location_allow
                        AddSiteLocationStatus.LOCATING -> R.string.add_site_locating
                        else -> R.string.add_site_my_location
                    },
                ),
            )
        }
    }
}

/**
 * The site's fields, filled from the pin and its lookups. The name is always shown; coordinates,
 * elevation and time zone are a summary line until the user opens them to edit. Typed coordinates
 * move the map.
 */
@Composable
private fun SiteFields(uiState: AddSiteUiState, actions: AddSiteActions) {
    // The text lives here so typing never waits on the ViewModel; a fill from the map (fillCount) replaces it.
    var text by remember(uiState.fillCount) { mutableStateOf(uiState.form) }
    val form = text.copy(error = uiState.form.error)
    val update: (SiteForm) -> Unit = { text = it; actions.onUpdateForm(it) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val showDetails = editing || (form.error != null && form.error != SiteFormError.NAME_BLANK)
    Surface(tonalElevation = 2.dp) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            form.error?.let { Text(errorText(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge) }
            Field(form.name, R.string.site_form_name, form.error == SiteFormError.NAME_BLANK) { update(form.copy(name = it)) }
            if (showDetails) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) {
                        Field(form.latitude, R.string.add_site_latitude, form.error == SiteFormError.LATITUDE_INVALID, KeyboardType.Decimal) { update(form.copy(latitude = it)) }
                    }
                    Box(Modifier.weight(1f)) {
                        Field(form.longitude, R.string.add_site_longitude, form.error == SiteFormError.LONGITUDE_INVALID, KeyboardType.Decimal) { update(form.copy(longitude = it)) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(0.4f)) {
                        Field(form.elevation, R.string.site_form_elevation, form.error == SiteFormError.ELEVATION_INVALID, KeyboardType.Decimal) { update(form.copy(elevation = it)) }
                    }
                    Box(Modifier.weight(0.6f)) {
                        Field(form.timeZoneId, R.string.add_site_time_zone, form.error == SiteFormError.TIME_ZONE_UNKNOWN) { update(form.copy(timeZoneId = it)) }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (uiState.pin == null) {
                            stringResource(R.string.add_site_pin_hint)
                        } else {
                            stringResource(R.string.add_site_summary, form.latitude, form.longitude, form.elevation, form.timeZoneId)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { editing = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.add_site_edit_details))
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(value: String, label: Int, isError: Boolean, keyboardType: KeyboardType = KeyboardType.Text, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun errorText(error: SiteFormError): String = stringResource(
    when (error) {
        SiteFormError.NAME_BLANK -> R.string.site_error_name
        SiteFormError.LATITUDE_INVALID -> R.string.site_error_latitude
        SiteFormError.LONGITUDE_INVALID -> R.string.site_error_longitude
        SiteFormError.ELEVATION_INVALID -> R.string.site_error_elevation
        SiteFormError.TIME_ZONE_UNKNOWN -> R.string.site_error_time_zone
    },
)

private const val SITE_ZOOM = 11f
private const val MIN_SITE_ZOOM = 8f
private const val MOVE_MILLIS = 700
private const val PIN_SIZE = 48

/** Strong red, visible on road, terrain and satellite maps alike. */
private val PIN_RED = Color(0xFFD50000)
