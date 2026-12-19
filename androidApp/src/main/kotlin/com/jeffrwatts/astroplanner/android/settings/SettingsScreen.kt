package com.jeffrwatts.astroplanner.android.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.settings.LocationStatus
import com.jeffrwatts.astroplanner.settings.SettingsUiState
import com.jeffrwatts.astroplanner.settings.SettingsViewModel
import com.jeffrwatts.astroplanner.settings.SiteForm
import com.jeffrwatts.astroplanner.settings.SiteFormError
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.LocationFix
import com.jeffrwatts.astroplanner.site.model.ObservingSite
import org.koin.androidx.compose.koinViewModel
import kotlin.time.Clock
import kotlin.time.Instant

/** Connects the screen to its ViewModel and to Android's location permission prompt. */
@Composable
fun SettingsRoute(onBack: () -> Unit, viewModel: SettingsViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Android shows Precise and Approximate choices; either one lets the app read a position.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) viewModel.refreshLocation() else viewModel.locationPermissionDenied()
    }
    SettingsScreen(
        uiState = uiState,
        actions = SettingsActions(
            onBack = onBack,
            onSelectDeviceLocation = viewModel::selectDeviceLocation,
            onSelectSite = viewModel::selectSite,
            onDeleteSite = viewModel::deleteSite,
            onRefreshLocation = viewModel::refreshLocation,
            onRequestPermission = {
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            },
            onOpenSiteForm = viewModel::openSiteForm,
            onUpdateSiteForm = viewModel::updateSiteForm,
            onFillSiteFormFromDevice = viewModel::fillSiteFormFromDevice,
            onSaveSiteForm = viewModel::saveSiteForm,
            onDismissSiteForm = viewModel::dismissSiteForm,
        ),
    )
}

/** The events the screen sends up, grouped so the screen's signature stays readable. */
data class SettingsActions(
    val onBack: () -> Unit = {},
    val onSelectDeviceLocation: () -> Unit = {},
    val onSelectSite: (Long) -> Unit = {},
    val onDeleteSite: (Long) -> Unit = {},
    val onRefreshLocation: () -> Unit = {},
    val onRequestPermission: () -> Unit = {},
    val onOpenSiteForm: () -> Unit = {},
    val onUpdateSiteForm: (SiteForm) -> Unit = {},
    val onFillSiteFormFromDevice: () -> Unit = {},
    val onSaveSiteForm: () -> Unit = {},
    val onDismissSiteForm: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(uiState: SettingsUiState, actions: SettingsActions) {
    // Which site's delete confirmation is open. Short-lived UI-element state, so it stays here.
    var confirmDelete by remember { mutableStateOf<ObservingSite?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            item {
                Text(
                    stringResource(R.string.settings_site_header),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                )
                Text(
                    stringResource(R.string.settings_site_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            item {
                val active = uiState.activeSite
                DeviceLocationRow(
                    selected = active is ActiveSite.DeviceLocation,
                    lastFix = uiState.lastDeviceFix,
                    status = uiState.locationStatus,
                    actions = actions,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            items(uiState.savedSites, key = { it.id }) { site ->
                SavedSiteRow(
                    site = site,
                    selected = (uiState.activeSite as? ActiveSite.Saved)?.site?.id == site.id,
                    onSelect = { actions.onSelectSite(site.id) },
                    onDelete = { confirmDelete = site },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            item {
                OutlinedButton(
                    onClick = actions.onOpenSiteForm,
                    modifier = Modifier.padding(16.dp).heightIn(min = 56.dp),
                ) {
                    Text(stringResource(R.string.site_add), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }

    uiState.siteForm?.let { form ->
        SiteFormDialog(
            form = form,
            canUseDevicePosition = uiState.lastDeviceFix != null,
            actions = actions,
        )
    }
    confirmDelete?.let { site ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.site_delete_title, site.name)) },
            confirmButton = {
                TextButton(onClick = { actions.onDeleteSite(site.id); confirmDelete = null }) {
                    Text(stringResource(R.string.site_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun DeviceLocationRow(selected: Boolean, lastFix: LocationFix?, status: LocationStatus, actions: SettingsActions) {
    SiteRow(
        selected = selected,
        onSelect = actions.onSelectDeviceLocation,
        title = stringResource(R.string.site_current_location),
        detail = lastFix?.let { fixDetail(it) } ?: stringResource(R.string.location_none),
    ) {
        if (!selected) return@SiteRow
        when (status) {
            LocationStatus.Locating -> {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                StatusText(stringResource(R.string.location_locating))
            }
            LocationStatus.PermissionNeeded -> {
                StatusText(stringResource(R.string.location_permission_needed))
                StatusText(stringResource(R.string.location_permission_hint))
                Button(onClick = actions.onRequestPermission, modifier = Modifier.padding(top = 8.dp).heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.location_allow))
                }
            }
            LocationStatus.Unavailable, is LocationStatus.TooImprecise, LocationStatus.Idle -> {
                if (status == LocationStatus.Unavailable) StatusText(stringResource(R.string.location_unavailable))
                if (status is LocationStatus.TooImprecise) {
                    StatusText(stringResource(R.string.location_too_imprecise, distanceText(status.accuracyMeters)))
                }
                OutlinedButton(onClick = actions.onRefreshLocation, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.location_refresh))
                }
            }
        }
    }
}

@Composable
private fun SavedSiteRow(site: ObservingSite, selected: Boolean, onSelect: () -> Unit, onDelete: () -> Unit) {
    SiteRow(
        selected = selected,
        onSelect = onSelect,
        title = site.name,
        detail = "${coordinatesText(site.location)} · ${site.timeZoneId}",
        trailing = {
            TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.site_delete)) }
        },
    )
}

/** A selectable row: radio button, title, detail line, optional extra content below. */
@Composable
private fun SiteRow(
    selected: Boolean,
    onSelect: () -> Unit,
    title: String,
    detail: String,
    trailing: @Composable () -> Unit = {},
    below: @Composable () -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .heightIn(min = 72.dp)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing()
        }
        Column(Modifier.padding(start = 48.dp)) { below() }
    }
}

@Composable
private fun StatusText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun SiteFormDialog(form: SiteForm, canUseDevicePosition: Boolean, actions: SettingsActions) {
    AlertDialog(
        onDismissRequest = actions.onDismissSiteForm,
        title = { Text(stringResource(R.string.site_add)) },
        text = {
            // Scrolls so every field stays reachable with the keyboard open.
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FormField(form.name, R.string.site_form_name, form.error == SiteFormError.NAME_BLANK) {
                    actions.onUpdateSiteForm(form.copy(name = it))
                }
                FormField(form.latitude, R.string.site_form_latitude, form.error == SiteFormError.LATITUDE_INVALID, KeyboardType.Decimal) {
                    actions.onUpdateSiteForm(form.copy(latitude = it))
                }
                FormField(form.longitude, R.string.site_form_longitude, form.error == SiteFormError.LONGITUDE_INVALID, KeyboardType.Decimal) {
                    actions.onUpdateSiteForm(form.copy(longitude = it))
                }
                FormField(form.elevation, R.string.site_form_elevation, form.error == SiteFormError.ELEVATION_INVALID, KeyboardType.Decimal) {
                    actions.onUpdateSiteForm(form.copy(elevation = it))
                }
                FormField(form.timeZoneId, R.string.site_form_time_zone, form.error == SiteFormError.TIME_ZONE_UNKNOWN) {
                    actions.onUpdateSiteForm(form.copy(timeZoneId = it))
                }
                form.error?.let {
                    Text(errorText(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
                }
                if (canUseDevicePosition) {
                    TextButton(onClick = actions.onFillSiteFormFromDevice, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.site_form_use_current))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = actions.onSaveSiteForm) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = actions.onDismissSiteForm) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun FormField(
    value: String,
    label: Int,
    isError: Boolean,
    keyboardType: KeyboardType = KeyboardType.Text,
    onValueChange: (String) -> Unit,
) {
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

/** "47.6100°, -122.3300° · ±30 m · 5 min ago" */
@Composable
private fun fixDetail(fix: LocationFix): String = listOfNotNull(
    coordinatesText(fix.location),
    fix.accuracyMeters?.let { stringResource(R.string.location_accuracy, distanceText(it)) },
    ageText(fix.recordedAt),
).joinToString(" · ")

private fun coordinatesText(location: GeoLocation): String =
    "%.4f°, %.4f°".format(location.latitudeDegrees, location.longitudeDegrees)

private fun distanceText(meters: Double): String =
    if (meters < 1_000) "%.0f m".format(meters) else "%.0f km".format(meters / 1_000)

@Composable
private fun ageText(recordedAt: Instant, now: Instant = Clock.System.now()): String {
    val minutes = (now - recordedAt).inWholeMinutes
    return when {
        minutes < 1 -> stringResource(R.string.age_just_now)
        minutes < 60 -> stringResource(R.string.age_minutes, minutes.toInt())
        minutes < 48 * 60 -> stringResource(R.string.age_hours, (minutes / 60).toInt())
        else -> stringResource(R.string.age_days, (minutes / (24 * 60)).toInt())
    }
}

private val previewFix = LocationFix(GeoLocation(47.61, -122.33), "America/Los_Angeles", Clock.System.now(), 30.0)

@Preview
@Composable
private fun SettingsScreenPreview() {
    AstroPlannerTheme {
        SettingsScreen(
            uiState = SettingsUiState(
                activeSite = ActiveSite.DeviceLocation(previewFix),
                lastDeviceFix = previewFix,
                savedSites = listOf(
                    ObservingSite(1, "Mauna Kea Visitor Center", GeoLocation(19.761, -155.4558, 2804.0), "Pacific/Honolulu"),
                ),
                locationStatus = LocationStatus.Idle,
            ),
            actions = SettingsActions(),
        )
    }
}
