package com.jeffrwatts.astroplanner.android.photometry

import androidx.lifecycle.compose.LifecycleStartEffect
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.photometry.model.TargetMatch
import com.jeffrwatts.astroplanner.photometry.model.objectType
import com.jeffrwatts.astroplanner.photometry.VariableListStatus
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.Image
import androidx.annotation.StringRes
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.android.ui.AltitudeText
import com.jeffrwatts.astroplanner.android.ui.AzimuthText
import com.jeffrwatts.astroplanner.android.ui.CLOCK
import com.jeffrwatts.astroplanner.android.ui.NightDatePicker
import com.jeffrwatts.astroplanner.android.ui.NightHeader
import com.jeffrwatts.astroplanner.android.ui.NightHeaderActions
import com.jeffrwatts.astroplanner.android.ui.SiteChoiceActions
import com.jeffrwatts.astroplanner.site.SiteChoiceUiState
import com.jeffrwatts.astroplanner.site.SiteChoiceViewModel
import com.jeffrwatts.astroplanner.android.ui.at
import com.jeffrwatts.astroplanner.android.ui.defaultPicture
import com.jeffrwatts.astroplanner.photometry.PhotometryRow
import com.jeffrwatts.astroplanner.photometry.PhotometryUiState
import com.jeffrwatts.astroplanner.photometry.PhotometryViewModel
import com.jeffrwatts.astroplanner.campaigns.CampaignsUiState
import com.jeffrwatts.astroplanner.campaigns.CampaignsViewModel
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinTimeZone
import org.koin.compose.viewmodel.koinViewModel
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The Photometry tab (ADR 0031, ADR 0032): the variable stars and standard fields the user added,
 * with the same site, date, time and Moon header as Sky and Plan (site and time are shared), those
 * up first. Search finds more three ways: variable stars, standard fields, and AAVSO's campaigns
 * (ADR 0038). Empty until the user adds one.
 */
@Composable
fun PhotometryRoute(
    onOpenObject: (objectId: String, time: Instant) -> Unit,
    onOpenCampaign: (Int) -> Unit = {},
    onOpenSites: () -> Unit = {},
    viewModel: PhotometryViewModel = koinViewModel(),
    siteViewModel: SiteChoiceViewModel = koinViewModel(),
    campaignsViewModel: CampaignsViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val site by siteViewModel.uiState.collectAsStateWithLifecycle()
    val campaigns by campaignsViewModel.uiState.collectAsStateWithLifecycle()
    // ADR 0033: files of added targets that have none are tried for only while the tab is showing.
    LifecycleStartEffect(viewModel) {
        viewModel.startFetchingPending()
        onStopOrDispose { viewModel.stopFetchingPending() }
    }
    PhotometryScreen(
        uiState,
        onOpenObject = { id -> onOpenObject(id, uiState.nightView?.time ?: Clock.System.now()) },
        onSearchKind = viewModel::searchKind,
        onSearch = viewModel::search,
        header = NightHeaderActions(viewModel::shiftNights, viewModel::scrubNight, viewModel::showTonight, viewModel::returnToNow),
        onSelectNight = viewModel::selectNight,
        campaigns = campaigns,
        onShowCampaigns = viewModel::showCampaigns,
        onFilterCampaigns = campaignsViewModel::filter,
        onOpenCampaign = onOpenCampaign,
        site = site,
        siteActions = SiteChoiceActions(siteViewModel::selectSite, siteViewModel::selectDeviceLocation, onOpenSites),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotometryScreen(
    uiState: PhotometryUiState,
    onOpenObject: (objectId: String) -> Unit = {},
    onSearchKind: (PhotometryKind) -> Unit = {},
    onSearch: (String) -> Unit = {},
    header: NightHeaderActions = NightHeaderActions(),
    onSelectNight: (LocalDate) -> Unit = {},
    campaigns: CampaignsUiState = CampaignsUiState(),
    onShowCampaigns: () -> Unit = {},
    onFilterCampaigns: (String) -> Unit = {},
    onOpenCampaign: (Int) -> Unit = {},
    site: SiteChoiceUiState? = null,
    siteActions: SiteChoiceActions = SiteChoiceActions(),
) {
    var pickingDate by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(uiState.isSearching) }
    val zone = uiState.timeZoneId?.let { ZoneId.of(it) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.photometry_title)) },
                actions = {
                    IconButton(onClick = {
                        if (searchOpen) {
                            onSearch("")
                            onFilterCampaigns("")
                        }
                        searchOpen = !searchOpen
                    }) {
                        Icon(
                            if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = stringResource(if (searchOpen) R.string.photometry_search_close else R.string.photometry_search),
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (searchOpen) {
            Column(Modifier.fillMaxSize().padding(padding)) {
                // Three ways to find a star: variable stars, standard fields, and AAVSO's campaigns (ADR 0038).
                val hint = when {
                    uiState.showsCampaigns -> R.string.photometry_search_hint_campaigns
                    uiState.searchKind == PhotometryKind.STANDARD_FIELD -> R.string.photometry_search_hint_fields
                    else -> R.string.photometry_search_hint
                }
                if (uiState.showsCampaigns) {
                    SearchField(campaigns.query, hint, onFilterCampaigns)
                } else {
                    SearchField(uiState.query, hint, onSearch)
                }
                KindChoice(uiState.searchKind, uiState.showsCampaigns, onSearchKind, onShowCampaigns)
                if (uiState.showsCampaigns) CampaignList(campaigns, onOpenCampaign) else TargetSearch(uiState, onOpenObject)
            }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            val view = uiState.nightView
            if (view != null && zone != null) {
                NightHeader(view, zone, header, onPickDate = { pickingDate = true }, site = site, siteActions = siteActions)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            val rows = uiState.rows
            when {
                rows == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                rows.isEmpty() -> EmptyTab(
                    onFindVariable = { onSearchKind(PhotometryKind.VARIABLE); searchOpen = true },
                    onBrowseFields = { onSearchKind(PhotometryKind.STANDARD_FIELD); searchOpen = true },
                    onOpenCampaigns = { onShowCampaigns(); searchOpen = true },
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(rows, key = { it.id }) { row ->
                        TargetRow(row, zone, onClick = { onOpenObject(row.id) })
                        HorizontalDivider()
                    }
                }
            }
        }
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

/** Nothing added yet: the ways to start. */
@Composable
private fun EmptyTab(onFindVariable: () -> Unit, onBrowseFields: () -> Unit, onOpenCampaigns: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.photometry_empty), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Button(onClick = onFindVariable) { Text(stringResource(R.string.photometry_search)) }
        OutlinedButton(onClick = onBrowseFields) { Text(stringResource(R.string.photometry_browse_fields)) }
        OutlinedButton(onClick = onOpenCampaigns) { Text(stringResource(R.string.photometry_campaigns_open)) }
    }
}

/** What the search looks for: variable stars, standard fields, or AAVSO's campaigns. */
@Composable
private fun KindChoice(kind: PhotometryKind, campaigns: Boolean, onChoose: (PhotometryKind) -> Unit, onChooseCampaigns: () -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        val options = listOf(PhotometryKind.VARIABLE to R.string.photometry_kind_variables, PhotometryKind.STANDARD_FIELD to R.string.photometry_kind_fields)
        val count = options.size + 1
        options.forEachIndexed { index, (option, label) ->
            SegmentedButton(
                selected = !campaigns && kind == option,
                onClick = { onChoose(option) },
                shape = SegmentedButtonDefaults.itemShape(index, count),
            ) { Text(stringResource(label), maxLines = 1) }
        }
        SegmentedButton(
            selected = campaigns,
            onClick = onChooseCampaigns,
            shape = SegmentedButtonDefaults.itemShape(options.size, count),
        ) { Text(stringResource(R.string.photometry_kind_campaigns), maxLines = 1) }
    }
}

@Composable
private fun SearchField(query: String, @StringRes hint: Int, onQueryChange: (String) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(hint)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        // Results update as you type; the search key just puts the keyboard away.
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focusRequester),
    )
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

/** Entries of the index matching the query, every standard field when browsing them, or why there are none yet. */
@Composable
private fun TargetSearch(uiState: PhotometryUiState, onOpenObject: (String) -> Unit) {
    val fields = uiState.searchKind == PhotometryKind.STANDARD_FIELD
    val message = when {
        uiState.listStatus == VariableListStatus.LOADING -> R.string.photometry_list_loading
        uiState.listStatus == VariableListStatus.UNAVAILABLE -> R.string.photometry_list_unavailable
        !uiState.isSearching && !fields -> R.string.photometry_search_prompt
        uiState.matches.isEmpty() -> if (fields) R.string.photometry_search_none_fields else R.string.photometry_search_none
        else -> null
    }
    if (message != null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
            Text(stringResource(message), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(uiState.matches, key = { it.id }) { match ->
            MatchRow(match, onClick = { onOpenObject(match.id) })
            HorizontalDivider()
        }
    }
}

@Composable
private fun MatchRow(match: TargetMatch, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(defaultPicture(SkyObjectKind.DEEP_SKY, match.kind.objectType)),
            contentDescription = null,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(match.name, style = MaterialTheme.typography.titleMedium)
            Text(match.typeLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(match.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (match.inPhotometry) {
            Icon(
                Icons.Filled.Check,
                contentDescription = stringResource(R.string.photometry_in_photometry),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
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
