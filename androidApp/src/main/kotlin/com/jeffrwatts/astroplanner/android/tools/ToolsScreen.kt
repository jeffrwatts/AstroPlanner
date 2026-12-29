package com.jeffrwatts.astroplanner.android.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jeffrwatts.astroplanner.android.BuildConfig
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.alignment.CompassIcon
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.core.format.versionLabel
import com.jeffrwatts.astroplanner.credits.PRIVACY_POLICY_URL

/** Where each tile leads. */
data class ToolsActions(
    val onOpenAlignment: () -> Unit = {},
    val onOpenSites: () -> Unit = {},
    val onOpenEquipment: () -> Unit = {},
    val onOpenCredits: () -> Unit = {},
    val onOpenBackup: () -> Unit = {},
    val onSendFeedback: () -> Unit = {},
)

@Composable
fun ToolsRoute(actions: ToolsActions) {
    ToolsScreen(actions, appVersion = versionLabel(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
}

/**
 * The Tools tab: polar alignment as the large first tile, sites and equipment side by side, then
 * Your data (back up and restore) and the About rows. Nothing here holds state, so it has no ViewModel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(actions: ToolsActions, appVersion: String) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.tools_title)) }) },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ToolTile(
                icon = CompassIcon,
                title = stringResource(R.string.align_title),
                hint = stringResource(R.string.tools_alignment_hint),
                onClick = actions.onOpenAlignment,
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
                large = true,
                modifier = Modifier.fillMaxWidth(),
            )
            // Side by side; at large font sizes each tile grows taller rather than cutting its text.
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolTile(
                    icon = Icons.Filled.Place,
                    title = stringResource(R.string.sites_title),
                    hint = stringResource(R.string.tools_sites_hint),
                    onClick = actions.onOpenSites,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                ToolTile(
                    icon = TelescopeIcon,
                    title = stringResource(R.string.equipment_title),
                    hint = stringResource(R.string.tools_equipment_hint),
                    onClick = actions.onOpenEquipment,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
            Text(
                stringResource(R.string.tools_data_header),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 12.dp),
            )
            NavigationRow(stringResource(R.string.backup_title), actions.onOpenBackup)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                stringResource(R.string.settings_about_header),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 12.dp),
            )
            NavigationRow(stringResource(R.string.feedback_title), actions.onSendFeedback)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            NavigationRow(stringResource(R.string.credits_title), actions.onOpenCredits)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val uriHandler = LocalUriHandler.current
            NavigationRow(stringResource(R.string.privacy_policy_title)) { uriHandler.openUri(PRIVACY_POLICY_URL) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_version), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(appVersion, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** A full-width row that opens a screen: its title and a chevron. */
@Composable
private fun NavigationRow(title: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun ToolTile(
    icon: ImageVector,
    title: String,
    hint: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: Color = MaterialTheme.colorScheme.onSurface,
    large: Boolean = false,
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
        modifier = modifier.heightIn(min = if (large) 148.dp else 132.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(if (large) 36.dp else 28.dp))
            Text(
                title,
                style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(hint, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Preview
@Composable
private fun ToolsScreenPreview() {
    AstroPlannerTheme { ToolsScreen(ToolsActions(), appVersion = "2.0.0 (143)") }
}
