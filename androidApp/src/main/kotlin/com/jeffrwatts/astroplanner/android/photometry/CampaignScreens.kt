package com.jeffrwatts.astroplanner.android.photometry

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.android.ui.AltitudeText
import com.jeffrwatts.astroplanner.android.ui.AzimuthText
import com.jeffrwatts.astroplanner.android.ui.CLOCK
import com.jeffrwatts.astroplanner.android.ui.at
import com.jeffrwatts.astroplanner.android.ui.defaultPicture
import com.jeffrwatts.astroplanner.android.objectdetails.OpenInNewIcon
import com.jeffrwatts.astroplanner.campaigns.CampaignDetail
import com.jeffrwatts.astroplanner.campaigns.CampaignListItem
import com.jeffrwatts.astroplanner.campaigns.CampaignTargetRow
import com.jeffrwatts.astroplanner.campaigns.CampaignUiState
import com.jeffrwatts.astroplanner.campaigns.CampaignViewModel
import com.jeffrwatts.astroplanner.campaigns.CampaignsStatus
import com.jeffrwatts.astroplanner.campaigns.CampaignsUiState
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import java.time.ZoneId

/**
 * AAVSO's current photometry campaigns (ADR 0038), the third way to add to the Photometry tab: those
 * with a star up at the time shown first.
 */
@Composable
internal fun CampaignList(uiState: CampaignsUiState, onOpenCampaign: (Int) -> Unit) {
    val campaigns = uiState.campaigns
    val message = when {
        uiState.status == CampaignsStatus.LOADING -> R.string.campaigns_loading
        uiState.status == CampaignsStatus.UNAVAILABLE && campaigns.isNullOrEmpty() -> R.string.campaigns_unavailable
        campaigns.isNullOrEmpty() -> R.string.campaigns_none
        else -> null
    }
    if (message != null || campaigns == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
            Text(stringResource(message ?: R.string.campaigns_loading), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
        return
    }
    val zone = uiState.timeZoneId?.let { ZoneId.of(it) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                stringResource(R.string.campaigns_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            HorizontalDivider()
        }
        items(campaigns, key = { it.id }) { campaign ->
            CampaignRow(campaign, zone, onClick = { onOpenCampaign(campaign.id) })
            HorizontalDivider()
        }
        item { Credit() }
    }
}

@Composable
private fun CampaignRow(campaign: CampaignListItem, zone: ZoneId?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(campaign.title, style = MaterialTheme.typography.titleMedium)
            Text(campaign.dates, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(campaign.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Only with a location: without one, nothing is known about when the stars are up.
        if (zone != null) {
            val rise = campaign.nextRise
            val (text, highlighted) = when {
                campaign.upCount > 0 -> stringResource(R.string.campaigns_up, campaign.upCount) to true
                rise != null -> stringResource(R.string.my_list_rises, rise.at(zone).format(CLOCK)) to false
                else -> stringResource(R.string.campaigns_not_up) to false
            }
            Text(
                text,
                style = MaterialTheme.typography.titleSmall,
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

@Composable
private fun Credit() {
    Text(
        stringResource(R.string.campaigns_credit),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}

/** One campaign: what it asks for, its forum thread, and its targets to open and add. */
@Composable
fun CampaignRoute(campaignId: Int, onBack: () -> Unit, onOpenObject: (String) -> Unit) {
    val viewModel: CampaignViewModel = koinViewModel(key = "campaign-$campaignId") { parametersOf(campaignId) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CampaignScreen(campaignId, uiState, onBack, onOpenObject, onAdd = viewModel::add)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampaignScreen(campaignId: Int, uiState: CampaignUiState, onBack: () -> Unit, onOpenObject: (String) -> Unit = {}, onAdd: (String) -> Unit = {}) {
    val zone = uiState.timeZoneId?.let { ZoneId.of(it) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.campaign_title, campaignId)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        val campaign = uiState.campaign
        when {
            uiState.isMissing -> Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.TopCenter) {
                Text(stringResource(R.string.campaign_missing), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
            campaign == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                item { CampaignHeader(campaign) }
                items(campaign.targets) { target ->
                    val row = target.row
                    TargetRow(target, zone, onClick = row?.let { { onOpenObject(it.id) } }, onAdd = row?.let { { onAdd(it.id) } })
                    HorizontalDivider()
                }
                item { Credit() }
            }
        }
    }
}

@Composable
private fun CampaignHeader(campaign: CampaignDetail) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(campaign.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(
            "${campaign.dates} · ${campaign.requestedDataTypes}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (campaign.abstract.isNotEmpty()) Text(campaign.abstract, style = MaterialTheme.typography.bodyLarge)
        campaign.forumUrl?.let { url ->
            val description = stringResource(R.string.campaign_forum_description)
            OutlinedButton(onClick = { uriHandler.openUri(url) }, modifier = Modifier.semantics { contentDescription = description }) {
                Text(stringResource(R.string.campaign_forum))
                Spacer(Modifier.width(6.dp))
                Icon(OpenInNewIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        Text(
            stringResource(R.string.campaign_targets),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
    }
    HorizontalDivider()
}

/**
 * A target as the tab shows one, with the campaign's own spelling when VSX names it differently, and its
 * Add button; an unmatched name can't be opened or added.
 */
@Composable
private fun TargetRow(target: CampaignTargetRow, zone: ZoneId?, onClick: (() -> Unit)?, onAdd: (() -> Unit)?) {
    val row = target.row
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .alpha(if (row?.position != null && !row.isUp) 0.6f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(defaultPicture(SkyObjectKind.DEEP_SKY, row?.objectType ?: ObjectType.VARIABLE_STAR)),
            contentDescription = null,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(row?.name ?: target.name, style = MaterialTheme.typography.titleMedium)
            val secondary = MaterialTheme.colorScheme.onSurfaceVariant
            if (row == null) {
                Text(stringResource(R.string.campaign_unmatched), style = MaterialTheme.typography.bodyMedium, color = secondary)
                return@Column
            }
            if (row.name != target.name) Text(target.name, style = MaterialTheme.typography.bodyMedium, color = secondary)
            Text(row.description, style = MaterialTheme.typography.bodyMedium, color = secondary)
            if (target.range.isNotEmpty()) Text(target.range, style = MaterialTheme.typography.bodyMedium, color = secondary)
        }
        val position = row?.position
        if (row != null && position != null) Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 12.dp)) {
            if (row.isUp) {
                AltitudeText(position)
                AzimuthText(position)
            } else {
                Text(
                    row.rises?.takeIf { zone != null }?.let { stringResource(R.string.my_list_rises, it.at(zone!!).format(CLOCK)) }
                        ?: stringResource(R.string.my_list_never_rises),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.End,
                )
            }
        }
        if (row != null && onAdd != null) AddOrAdded(row.name, added = target.inPhotometry, onAdd = onAdd)
    }
}

/**
 * A result's Add button, or a tick once it is in the Photometry tab. Removing stays on the details screen,
 * so a tap on the tick can't take a target away.
 */
@Composable
internal fun AddOrAdded(name: String, added: Boolean, onAdd: () -> Unit) {
    if (added) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.CheckCircle, contentDescription = stringResource(R.string.photometry_in_photometry), tint = MaterialTheme.colorScheme.primary)
        }
    } else {
        IconButton(onClick = onAdd) {
            Icon(Icons.Outlined.AddCircle, contentDescription = stringResource(R.string.photometry_add_one, name), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Preview
@Composable
private fun CampaignListPreview() {
    AstroPlannerTheme {
        CampaignList(
            CampaignsUiState(
                campaigns = listOf(
                    CampaignListItem(938, "Phase-step δ Scuti", "14 Jul 2026 – 30 Apr 2027", "1 target · Photometry", upCount = 1),
                    CampaignListItem(926, "Monitoring Cataclysmic Variables", "Since 13 May 2026", "12 targets · Photometry"),
                ),
                status = CampaignsStatus.READY,
                timeZoneId = "Pacific/Honolulu",
            ),
            onOpenCampaign = {},
        )
    }
}
