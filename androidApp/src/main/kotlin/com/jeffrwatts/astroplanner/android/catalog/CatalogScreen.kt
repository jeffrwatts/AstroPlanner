package com.jeffrwatts.astroplanner.android.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.catalog.CatalogUiState
import com.jeffrwatts.astroplanner.catalog.CatalogViewModel
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import org.koin.androidx.compose.koinViewModel

/** Connects the screen to its ViewModel. Everything below this is stateless and previewable. */
@Composable
fun CatalogRoute(onOpenSettings: () -> Unit, viewModel: CatalogViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CatalogScreen(
        uiState = uiState,
        onRefresh = viewModel::refresh,
        onRefreshErrorShown = viewModel::refreshErrorShown,
        onTypeSelected = viewModel::onTypeSelected,
        onOpenSettings = onOpenSettings,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    uiState: CatalogUiState,
    onRefresh: () -> Unit,
    onRefreshErrorShown: () -> Unit,
    onTypeSelected: (ObjectType?) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val objects = uiState.objects

    // With cached data on screen, a failed refresh is a passing message, not a blocking error.
    val errorText = uiState.refreshError?.let { refreshErrorText(it) }
    if (errorText != null && !objects.isNullOrEmpty()) {
        LaunchedEffect(uiState.refreshError) {
            snackbarHostState.showSnackbar(errorText)
            onRefreshErrorShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.catalog_title)) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TypeFilterRow(
                availableTypes = uiState.availableTypes,
                selectedType = uiState.selectedType,
                onTypeSelected = onTypeSelected,
            )
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing && !objects.isNullOrEmpty(),
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    !objects.isNullOrEmpty() -> ObjectList(objects)
                    uiState.isRefreshing || objects == null -> CenteredProgress()
                    errorText != null -> EmptyMessage(text = errorText, onRetry = onRefresh)
                    else -> EmptyMessage(text = stringResource(R.string.catalog_empty), onRetry = onRefresh)
                }
            }
        }
    }
}

/** "All" plus one chip per available type. Hidden when there is nothing to filter. */
@Composable
private fun TypeFilterRow(
    availableTypes: List<ObjectType>,
    selectedType: ObjectType?,
    onTypeSelected: (ObjectType?) -> Unit,
) {
    if (availableTypes.size < 2) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TypeChip(
            label = stringResource(R.string.filter_all),
            selected = selectedType == null,
            onClick = { onTypeSelected(null) },
        )
        availableTypes.forEach { type ->
            TypeChip(
                label = typeLabel(type),
                selected = type == selectedType,
                onClick = { onTypeSelected(type) },
            )
        }
    }
}

@Composable
private fun TypeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.titleMedium) },
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

@Composable
private fun typeLabel(type: ObjectType): String = stringResource(
    when (type) {
        ObjectType.GALAXY -> R.string.type_galaxy
        ObjectType.NEBULA -> R.string.type_nebula
        ObjectType.CLUSTER -> R.string.type_cluster
        ObjectType.STAR -> R.string.type_star
        ObjectType.OTHER -> R.string.type_other
    },
)

@Composable
private fun ObjectList(objects: List<DeepSkyObject>) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(objects, key = { it.id }) { item ->
            ObjectRow(item)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun ObjectRow(item: DeepSkyObject) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = item.name, style = MaterialTheme.typography.titleMedium)
        Text(
            text = listOfNotNull(item.subType, constellationLabel(item)).joinToString(" · "),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "Orion (Ori)", or just the name when there is no abbreviation. */
private fun constellationLabel(item: DeepSkyObject): String? {
    val name = item.constellation ?: return null
    return item.constellationAbbreviation?.let { "$name ($it)" } ?: name
}

@Composable
private fun CenteredProgress() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun EmptyMessage(text: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Button(onClick = onRetry, modifier = Modifier.padding(top = 24.dp).heightIn(min = 56.dp)) {
            Text(stringResource(R.string.action_retry))
        }
    }
}

@Composable
private fun refreshErrorText(error: RefreshError): String = when (error) {
    RefreshError.NETWORK -> stringResource(R.string.error_network)
    RefreshError.INVALID_DATA -> stringResource(R.string.error_invalid_data)
}

@Preview
@Composable
private fun CatalogScreenPreview() {
    AstroPlannerTheme {
        CatalogScreen(
            uiState = CatalogUiState(
                objects = listOf(
                    DeepSkyObject("m42", "Orion Nebula", 5.59, -5.39, ObjectType.NEBULA, "Emission Nebula", "Orion", "Ori"),
                    DeepSkyObject("m31", "Andromeda Galaxy", 0.71, 41.27, ObjectType.GALAXY, "Spiral Galaxy", "Andromeda", "And"),
                ),
                selectedType = ObjectType.NEBULA,
                availableTypes = listOf(ObjectType.GALAXY, ObjectType.NEBULA),
            ),
            onRefresh = {},
            onRefreshErrorShown = {},
            onTypeSelected = {},
            onOpenSettings = {},
        )
    }
}
