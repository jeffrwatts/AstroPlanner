package com.jeffrwatts.astroplanner.android.photometry

import androidx.annotation.StringRes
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.android.ui.defaultPicture
import com.jeffrwatts.astroplanner.campaigns.CampaignsViewModel
import com.jeffrwatts.astroplanner.photometry.AddPhotometryTargetsUiState
import com.jeffrwatts.astroplanner.photometry.AddPhotometryTargetsViewModel
import com.jeffrwatts.astroplanner.photometry.VariableListStatus
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.TargetMatch
import com.jeffrwatts.astroplanner.photometry.model.objectType
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Adding to the Photometry tab, one screen per source, each shaped to its size: about 16,000 variable stars
 * are searched by name; the 24 standard fields and AAVSO's few campaigns are listed whole. A result is
 * added with its Add button, or opened in the details screen, which can add it too.
 */
@Composable
fun AddPhotometryTargetsRoute(kind: PhotometryKind, onBack: () -> Unit, onOpenObject: (String) -> Unit) {
    val viewModel: AddPhotometryTargetsViewModel = koinViewModel(key = "add-photometry-$kind") { parametersOf(kind) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AddPhotometryTargetsScreen(uiState, onBack, onSearch = viewModel::search, onAdd = viewModel::add, onOpenObject = onOpenObject)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPhotometryTargetsScreen(
    uiState: AddPhotometryTargetsUiState,
    onBack: () -> Unit,
    onSearch: (String) -> Unit = {},
    onAdd: (String) -> Unit = {},
    onOpenObject: (String) -> Unit = {},
) {
    val variables = uiState.kind == PhotometryKind.VARIABLE
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (variables) R.string.photometry_variables_title else R.string.photometry_fields_title)) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (variables) SearchField(uiState.query, R.string.photometry_search_hint, onSearch)
            val message = when {
                uiState.listStatus == VariableListStatus.LOADING -> R.string.photometry_list_loading
                uiState.listStatus == VariableListStatus.UNAVAILABLE -> R.string.photometry_list_unavailable
                variables && !uiState.isSearching -> R.string.photometry_search_prompt
                uiState.matches.isEmpty() -> R.string.photometry_search_none
                else -> null
            }
            if (message != null) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
                    Text(stringResource(message), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(uiState.matches, key = { it.id }) { match ->
                        MatchRow(match, onClick = { onOpenObject(match.id) }, onAdd = { onAdd(match.id) })
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

/** AAVSO's current campaigns (ADR 0038), the third way to add: few enough to list whole. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampaignsRoute(onBack: () -> Unit, onOpenCampaign: (Int) -> Unit, viewModel: CampaignsViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.campaigns_title)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) { CampaignList(uiState, onOpenCampaign) }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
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

@Composable
private fun MatchRow(match: TargetMatch, onClick: () -> Unit, onAdd: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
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
            if (match.summary.isNotEmpty()) {
                Text(match.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        AddOrAdded(match.name, added = match.inPhotometry, onAdd = onAdd)
    }
}

@Preview
@Composable
private fun FieldsPreview() {
    AstroPlannerTheme {
        AddPhotometryTargetsScreen(
            AddPhotometryTargetsUiState(
                kind = PhotometryKind.STANDARD_FIELD,
                matches = listOf(
                    TargetMatch("sa98", "SA 98", PhotometryKind.STANDARD_FIELD, "Landolt standard field", "30′ field · up 52°", inPhotometry = true),
                    TargetMatch("sa95", "SA 95", PhotometryKind.STANDARD_FIELD, "Landolt standard field", "30′ field · up 40°", inPhotometry = false),
                ),
                listStatus = VariableListStatus.READY,
            ),
            onBack = {},
        )
    }
}
