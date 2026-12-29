package com.jeffrwatts.astroplanner.android.tools

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.format.formatCoordinates
import com.jeffrwatts.astroplanner.core.format.formatDistance
import com.jeffrwatts.astroplanner.preferences.data.ObservingPreferencesRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.LocationFix
import com.jeffrwatts.astroplanner.site.model.ObservingSite
import com.jeffrwatts.astroplanner.tools.LocationStatus
import com.jeffrwatts.astroplanner.tools.SitesUiState
import com.jeffrwatts.astroplanner.tools.SitesViewModel
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant
import org.koin.androidx.compose.koinViewModel

/** Connects the screen to its ViewModel and to Android's location permission prompt. */
@Composable
fun SitesRoute(onBack: () -> Unit, onAddSite: () -> Unit, viewModel: SitesViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Android shows Precise and Approximate choices; either one lets the app read a position.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) viewModel.refreshLocation() else viewModel.locationPermissionDenied()
    }
    SitesScreen(
        uiState = uiState,
        actions = SitesActions(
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
            onAddSite = onAddSite,
            onChangeMinimumAltitude = viewModel::changeMinimumAltitude,
        ),
    )
}

/** The events the screen sends up, grouped so the screen's signature stays readable. */
data class SitesActions(
    val onBack: () -> Unit = {},
    val onSelectDeviceLocation: () -> Unit = {},
    val onSelectSite: (String) -> Unit = {},
    val onDeleteSite: (String) -> Unit = {},
    val onRefreshLocation: () -> Unit = {},
    val onRequestPermission: () -> Unit = {},
    val onAddSite: () -> Unit = {},
    val onChangeMinimumAltitude: (deltaDegrees: Double) -> Unit = {},
)

/** The device location and the saved sites, one of them selected, and the minimum altitude. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SitesScreen(uiState: SitesUiState, actions: SitesActions) {
    // Which site's delete confirmation is open. Short-lived UI-element state, so it stays here.
    var confirmDelete by remember { mutableStateOf<ObservingSite?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sites_title)) },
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
                SectionHeader(R.string.settings_site_header, R.string.settings_site_hint)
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
                    onClick = actions.onAddSite,
                    modifier = Modifier.padding(16.dp).heightIn(min = 56.dp),
                ) {
                    Text(stringResource(R.string.site_add), style = MaterialTheme.typography.titleMedium)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            item {
                SectionHeader(R.string.settings_observing_header, R.string.settings_minimum_altitude_hint)
                MinimumAltitudeStepper(uiState.minimumAltitudeDegrees, actions.onChangeMinimumAltitude)
                Spacer(Modifier.height(24.dp))
            }
        }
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
private fun DeviceLocationRow(selected: Boolean, lastFix: LocationFix?, status: LocationStatus, actions: SitesActions) {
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
                    StatusText(stringResource(R.string.location_too_imprecise, formatDistance(status.accuracyMeters)))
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
        detail = "${formatCoordinates(site.location)} · ${site.timeZoneId}",
        trailing = {
            TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.site_delete)) }
        },
    )
}

/** − 30° +, in 5° steps: large targets rather than a fine slider. */
@Composable
private fun MinimumAltitudeStepper(degrees: Double, onChange: (Double) -> Unit) {
    val range = ObservingPreferencesRepository.MINIMUM_ALTITUDE_RANGE
    val lower = stringResource(R.string.settings_minimum_altitude_lower)
    val raise = stringResource(R.string.settings_minimum_altitude_raise)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.settings_minimum_altitude), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        OutlinedButton(
            onClick = { onChange(-MINIMUM_ALTITUDE_STEP) },
            enabled = degrees > range.start,
            modifier = Modifier.heightIn(min = 56.dp).semantics { contentDescription = lower },
        ) {
            Text("−", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            stringResource(R.string.settings_minimum_altitude_value, degrees.roundToInt()),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        OutlinedButton(
            onClick = { onChange(MINIMUM_ALTITUDE_STEP) },
            enabled = degrees < range.endInclusive,
            modifier = Modifier.heightIn(min = 56.dp).semantics { contentDescription = raise },
        ) {
            Text("+", style = MaterialTheme.typography.titleLarge)
        }
    }
}

private const val MINIMUM_ALTITUDE_STEP = 5.0

/** "47.6100°, -122.3300° · ±30 m · 5 min ago" */
@Composable
private fun fixDetail(fix: LocationFix): String = listOfNotNull(
    formatCoordinates(fix.location),
    fix.accuracyMeters?.let { stringResource(R.string.location_accuracy, formatDistance(it)) },
    ageText(fix.recordedAt),
).joinToString(" · ")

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
private fun SitesScreenPreview() {
    AstroPlannerTheme {
        SitesScreen(
            uiState = SitesUiState(
                activeSite = ActiveSite.DeviceLocation(previewFix),
                lastDeviceFix = previewFix,
                savedSites = listOf(
                    ObservingSite("preview-site", "Mauna Kea Visitor Center", GeoLocation(19.761, -155.4558, 2804.0), "Pacific/Honolulu"),
                ),
                locationStatus = LocationStatus.Idle,
            ),
            actions = SitesActions(),
        )
    }
}
