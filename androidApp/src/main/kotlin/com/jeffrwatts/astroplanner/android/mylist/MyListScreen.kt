package com.jeffrwatts.astroplanner.android.mylist

import androidx.compose.foundation.background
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.ui.EmptyState
import com.jeffrwatts.astroplanner.android.ui.EmptyStateButton
import com.jeffrwatts.astroplanner.android.ui.EmptyStateOutlinedButton
import com.jeffrwatts.astroplanner.android.ui.ExampleBookmark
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
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.mylist.MyListRow
import com.jeffrwatts.astroplanner.mylist.MyListUiState
import com.jeffrwatts.astroplanner.mylist.MyListViewModel
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinTimeZone
import org.koin.compose.viewmodel.koinViewModel
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The Plan tab (ADR 0029): the objects saved from Objects and Photometry, with the same site, date,
 * time and Moon header as those tabs (site and time are shared), those up first.
 */
@Composable
fun MyListRoute(
    onOpenObject: (objectId: String, time: Instant) -> Unit,
    onOpenSites: () -> Unit = {},
    onBrowseObjects: () -> Unit = {},
    onGoToPhotometry: () -> Unit = {},
    viewModel: MyListViewModel = koinViewModel(),
    siteViewModel: SiteChoiceViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val site by siteViewModel.uiState.collectAsStateWithLifecycle()
    MyListScreen(
        uiState,
        // Details opens at the time shown, as from Tonight.
        onOpenObject = { id -> onOpenObject(id, uiState.nightView?.time ?: Clock.System.now()) },
        onRemove = viewModel::remove,
        onUndoRemove = viewModel::undoRemove,
        onRemovalShown = viewModel::removalShown,
        header = NightHeaderActions(viewModel::shiftNights, viewModel::scrubNight, viewModel::showTonight, viewModel::returnToNow),
        onSelectNight = viewModel::selectNight,
        site = site,
        siteActions = SiteChoiceActions(siteViewModel::selectSite, siteViewModel::selectDeviceLocation, onOpenSites),
        onBrowseObjects = onBrowseObjects,
        onGoToPhotometry = onGoToPhotometry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyListScreen(
    uiState: MyListUiState,
    onOpenObject: (objectId: String) -> Unit = {},
    onRemove: (objectId: String) -> Unit = {},
    onUndoRemove: () -> Unit = {},
    onRemovalShown: () -> Unit = {},
    header: NightHeaderActions = NightHeaderActions(),
    onSelectNight: (LocalDate) -> Unit = {},
    site: SiteChoiceUiState? = null,
    siteActions: SiteChoiceActions = SiteChoiceActions(),
    onBrowseObjects: () -> Unit = {},
    onGoToPhotometry: () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var pickingDate by remember { mutableStateOf(false) }
    val zone = uiState.timeZoneId?.let { ZoneId.of(it) }
    // Removes at once and offers Undo: a swipe is easy to make by accident while scrolling.
    uiState.removedName?.let { name ->
        val message = stringResource(R.string.my_list_removed, name)
        val undo = stringResource(R.string.action_undo)
        LaunchedEffect(name) {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(message, actionLabel = undo, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) onUndoRemove() else onRemovalShown()
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.my_list_title)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val rows = uiState.rows
        Column(Modifier.fillMaxSize().padding(padding)) {
            val view = uiState.nightView
            // An empty list hides the night controls, so the welcome and its buttons fit on screen.
            if (view != null && zone != null && !rows.isNullOrEmpty()) {
                // Fixed above the list, as on Objects: only the list scrolls.
                NightHeader(view, zone, header, onPickDate = { pickingDate = true }, site = site, siteActions = siteActions)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            when {
                rows == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                rows.isEmpty() -> EmptyState(title = stringResource(R.string.my_list_empty_title), body = stringResource(R.string.my_list_empty)) {
                    ExampleBookmark(stringResource(R.string.my_list_empty_example), stringResource(R.string.my_list_empty_example_description))
                    EmptyStateButton(stringResource(R.string.my_list_browse_objects), onBrowseObjects, Modifier.padding(top = 8.dp))
                    EmptyStateOutlinedButton(stringResource(R.string.my_list_go_to_photometry), onGoToPhotometry)
                }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(rows, key = { it.objectId }) { row ->
                        // Every entry opens its details, framed or not; Field of view is one tap from there.
                        RemovableRow(
                            row, zone,
                            onClick = { onOpenObject(row.objectId) },
                            onRemove = { onRemove(row.objectId) },
                        )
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

/** A row swiped right to left to remove it; screen readers get the same as an action on the row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemovableRow(row: MyListRow, zone: ZoneId?, onClick: () -> Unit, onRemove: () -> Unit) {
    val swipe = rememberSwipeToDismissBoxState()
    val removeLabel = stringResource(R.string.my_list_remove)
    SwipeToDismissBox(
        state = swipe,
        enableDismissFromStartToEnd = false,
        onDismiss = { onRemove() },
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(removeLabel, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .clickable(onClick = onClick)
                .semantics { customActions = listOf(CustomAccessibilityAction(removeLabel) { onRemove(); true }) }
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                // Below the horizon at the time shown: dimmed, but still readable and tappable.
                .alpha(if (row.position != null && !row.isUp) 0.6f else 1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fallback = painterResource(defaultPicture(row.kind, row.deepSkyType))
            AsyncImage(
                model = row.thumbnailUrl,
                contentDescription = null,
                placeholder = fallback,
                error = fallback,
                fallback = fallback,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(row.name, style = MaterialTheme.typography.titleMedium)
                row.description?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (row.transit != null && zone != null) {
                    Text(
                        stringResource(R.string.sky_transit, row.transit!!.at(zone).format(CLOCK)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                row.setupName?.let {
                    Text(stringResource(R.string.details_setup, it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            val position = row.position
            if (position != null) {
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 12.dp)) {
                    if (row.isUp) {
                        AltitudeText(position)
                        AzimuthText(position)
                    } else {
                        // Below the horizon: when it comes up matters more than where it is.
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
}

@Preview
@Composable
private fun MyListScreenPreview() {
    AstroPlannerTheme {
        MyListScreen(
            MyListUiState(
                rows = listOf(
                    MyListRow("ngc5367", "NGC 5367", "Reflection Nebula", SkyObjectKind.DEEP_SKY, ObjectType.NEBULA, null, "Seestar"),
                    MyListRow("jupiter", "Jupiter", "Planet", SkyObjectKind.PLANET, null, null, null),
                ),
            ),
        )
    }
}

@Preview
@Composable
private fun MyListEmptyPreview() {
    AstroPlannerTheme { MyListScreen(MyListUiState(rows = emptyList())) }
}
