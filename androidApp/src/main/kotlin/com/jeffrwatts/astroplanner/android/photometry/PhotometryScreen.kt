package com.jeffrwatts.astroplanner.android.photometry

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.ui.EmptyState
import com.jeffrwatts.astroplanner.android.ui.EmptyStateChoice
import com.jeffrwatts.astroplanner.android.ui.ExampleNightChart
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.android.ui.AltitudeText
import com.jeffrwatts.astroplanner.android.ui.AzimuthText
import com.jeffrwatts.astroplanner.android.ui.CLOCK
import com.jeffrwatts.astroplanner.android.ui.NightDatePicker
import com.jeffrwatts.astroplanner.android.ui.NightHeader
import com.jeffrwatts.astroplanner.android.ui.NightHeaderActions
import com.jeffrwatts.astroplanner.android.ui.SiteChoiceActions
import com.jeffrwatts.astroplanner.android.ui.at
import com.jeffrwatts.astroplanner.android.ui.defaultPicture
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.photometry.PhotometryRow
import com.jeffrwatts.astroplanner.photometry.PhotometryUiState
import com.jeffrwatts.astroplanner.photometry.PhotometryViewModel
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.site.SiteChoiceUiState
import com.jeffrwatts.astroplanner.site.SiteChoiceViewModel
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinTimeZone
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Photometry tab (ADR 0031, ADR 0032): the variable stars and standard fields the user added,
 * with the same site, date, time and Moon header as Sky and Plan (site and time are shared), those
 * up first. Add finds more three ways, each on its own screen: variable stars by name, the standard
 * fields, and AAVSO's campaigns (ADR 0038). Empty until the user adds one.
 */
@Composable
fun PhotometryRoute(
    onOpenObject: (objectId: String, time: Instant) -> Unit,
    onAdd: (AddFrom) -> Unit = {},
    onOpenSites: () -> Unit = {},
    viewModel: PhotometryViewModel = koinViewModel(),
    siteViewModel: SiteChoiceViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val site by siteViewModel.uiState.collectAsStateWithLifecycle()
    // ADR 0033: files of added targets that have none are tried for only while the tab is showing.
    LifecycleStartEffect(viewModel) {
        viewModel.startFetchingPending()
        onStopOrDispose { viewModel.stopFetchingPending() }
    }
    PhotometryScreen(
        uiState,
        onOpenObject = { id -> onOpenObject(id, uiState.nightView?.time ?: Clock.System.now()) },
        onAdd = onAdd,
        header = NightHeaderActions(viewModel::shiftNights, viewModel::scrubNight, viewModel::showTonight, viewModel::returnToNow),
        onSelectNight = viewModel::selectNight,
        site = site,
        siteActions = SiteChoiceActions(siteViewModel::selectSite, siteViewModel::selectDeviceLocation, onOpenSites),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotometryScreen(
    uiState: PhotometryUiState,
    onOpenObject: (objectId: String) -> Unit = {},
    onAdd: (AddFrom) -> Unit = {},
    header: NightHeaderActions = NightHeaderActions(),
    onSelectNight: (LocalDate) -> Unit = {},
    site: SiteChoiceUiState? = null,
    siteActions: SiteChoiceActions = SiteChoiceActions(),
) {
    var pickingDate by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    val zone = uiState.timeZoneId?.let { ZoneId.of(it) }
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.photometry_title)) }) },
        floatingActionButton = {
            // The empty tab shows the three ways itself.
            if (!uiState.rows.isNullOrEmpty()) {
                ExtendedFloatingActionButton(onClick = { choosing = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.photometry_add))
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val view = uiState.nightView
            // An empty tab hides the night controls, so the welcome and its buttons fit on screen.
            if (view != null && zone != null && !uiState.rows.isNullOrEmpty()) {
                NightHeader(view, zone, header, onPickDate = { pickingDate = true }, site = site, siteActions = siteActions)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            val rows = uiState.rows
            when {
                rows == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                rows.isEmpty() -> EmptyTab(onAdd)
                // Room at the end so the Add button never covers the last row's altitude.
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
                    items(rows, key = { it.id }) { row ->
                        TargetRow(row, zone, onClick = { onOpenObject(row.id) })
                        HorizontalDivider()
                    }
                }
            }
        }
    }
    if (choosing) {
        AddChoiceSheet(onChoose = { from -> choosing = false; onAdd(from) }, onDismiss = { choosing = false })
    }
    val view = uiState.nightView
    if (pickingDate && zone != null && view != null) {
        NightDatePicker(
            initial = view.eveningDate(zone.toKotlinTimeZone()).toJavaLocalDate(),
            onConfirm = { date -> onSelectNight(date); pickingDate = false },
            onDismiss = { pickingDate = false },
        )
    }
}

/** Nothing added yet: what the tab does, an example of its predicted maxima, and the three ways to add a target. */
@Composable
private fun EmptyTab(onAdd: (AddFrom) -> Unit) {
    EmptyState(title = stringResource(R.string.photometry_empty_title), body = stringResource(R.string.photometry_empty)) {
        ExampleNightChart(stringResource(R.string.photometry_empty_example), stringResource(R.string.photometry_empty_example_description))
        EmptyStateChoice(stringResource(R.string.photometry_search), stringResource(R.string.photometry_add_variable_detail), { onAdd(AddFrom.VARIABLES) }, primary = true)
        EmptyStateChoice(stringResource(R.string.photometry_campaigns_open), stringResource(R.string.photometry_add_campaign_detail), { onAdd(AddFrom.CAMPAIGNS) })
        EmptyStateChoice(stringResource(R.string.photometry_browse_fields), stringResource(R.string.photometry_add_field_detail), { onAdd(AddFrom.FIELDS) })
    }
}

/** Where a target is added from: the Add button's three choices. */
enum class AddFrom { VARIABLES, FIELDS, CAMPAIGNS }

/** The Add button's choices, each with what it holds, as large rows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddChoiceSheet(onChoose: (AddFrom) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.photometry_add_choose),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
        )
        val choices = listOf(
            Triple(AddFrom.VARIABLES, R.string.photometry_add_variable, R.string.photometry_add_variable_detail),
            Triple(AddFrom.FIELDS, R.string.photometry_add_field, R.string.photometry_add_field_detail),
            Triple(AddFrom.CAMPAIGNS, R.string.photometry_add_campaign, R.string.photometry_add_campaign_detail),
        )
        choices.forEach { (from, title, detail) ->
            Column(
                Modifier.fillMaxWidth().clickable { onChoose(from) }.heightIn(min = 64.dp).padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** A target as My list shows an object: picture, name, type, transit, and altitude or rise time. */
@Composable
private fun TargetRow(row: PhotometryRow, zone: ZoneId?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .alpha(if (row.position != null && !row.isUp) 0.6f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(defaultPicture(SkyObjectKind.DEEP_SKY, row.objectType)),
            contentDescription = null,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(row.name, style = MaterialTheme.typography.titleMedium)
            Text(row.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (row.inCampaign) {
                Text(stringResource(R.string.photometry_in_campaign), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (row.transit != null && zone != null) {
                Text(
                    stringResource(R.string.sky_transit, row.transit!!.at(zone).format(CLOCK)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val position = row.position
        if (position != null) {
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 12.dp)) {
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
        }
    }
}

@Preview
@Composable
private fun PhotometryScreenPreview() {
    AstroPlannerTheme {
        PhotometryScreen(
            PhotometryUiState(
                rows = listOf(
                    PhotometryRow("atoj1030204082002", "ATO J103.0204-08.2002", "δ Scuti variable · Monoceros (Mon)", PhotometryKind.VARIABLE),
                    PhotometryRow("sa98", "SA 98", "Landolt standard field · Monoceros (Mon)", PhotometryKind.STANDARD_FIELD),
                ),
            ),
        )
    }
}
