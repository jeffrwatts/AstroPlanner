package com.jeffrwatts.astroplanner.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.site.SiteChoiceUiState

/** The events the site line and its sheet send up; the same on Sky, Photometry and Plan. */
data class SiteChoiceActions(
    val onSelectSite: (String) -> Unit = {},
    val onSelectDeviceLocation: () -> Unit = {},
    /** Opens Tools › Sites, to add or edit sites. */
    val onManageSites: () -> Unit = {},
)

/**
 * The observing site, the first line of the date header: a pin, the name in body type and a
 * chevron, opening [SiteSheet]. A long name is cut short rather than wrapped.
 */
@Composable
internal fun SiteLine(name: String, onClick: () -> Unit) {
    val description = stringResource(R.string.sky_change_site)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$description: $name"; role = Role.Button }
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(
            name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

/**
 * Switches the observing site from any tab's date header: the device location, then the saved
 * sites, the one in use checked. Adding and editing sites stay in Tools › Sites.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SiteSheet(
    uiState: SiteChoiceUiState,
    onDismiss: () -> Unit,
    onSelectSite: (String) -> Unit,
    onSelectDeviceLocation: () -> Unit,
    onOpenSites: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.padding(bottom = 16.dp)) {
            item {
                Text(
                    stringResource(R.string.sky_site_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                )
                SiteChoice(
                    icon = Icons.Filled.LocationOn,
                    title = stringResource(R.string.sky_current_location),
                    detail = stringResource(R.string.sky_site_sheet_device_detail),
                    selected = uiState.activeSiteId == null,
                    onClick = onSelectDeviceLocation,
                )
            }
            items(uiState.savedSites, key = { it.id }) { site ->
                SiteChoice(
                    icon = Icons.Filled.Place,
                    title = site.name,
                    detail = site.timeZoneId,
                    selected = site.id == uiState.activeSiteId,
                    onClick = { onSelectSite(site.id) },
                )
            }
            item {
                HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Surface(onClick = onOpenSites, color = Color.Transparent, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Row(
                        Modifier.padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            stringResource(R.string.sky_site_sheet_manage),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SiteChoice(icon: ImageVector, title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .heightIn(min = 64.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}
