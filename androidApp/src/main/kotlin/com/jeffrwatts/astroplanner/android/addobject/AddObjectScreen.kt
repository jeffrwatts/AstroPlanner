package com.jeffrwatts.astroplanner.android.addobject

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.addobject.AddObjectUiState
import com.jeffrwatts.astroplanner.addobject.AddObjectViewModel
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.core.format.formatDeclination
import com.jeffrwatts.astroplanner.core.format.formatRightAscension
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import com.jeffrwatts.astroplanner.lookup.model.LookupResult
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Connects the screen to its ViewModel. Everything below this is stateless and previewable. */
@Composable
fun AddObjectRoute(
    initialQuery: String,
    onBack: () -> Unit,
    /** Opens an object's details; [replace] is true once it was just saved (Back then returns to Sky Tonight). */
    onOpenObject: (objectId: String, replace: Boolean) -> Unit,
    viewModel: AddObjectViewModel = koinViewModel { parametersOf(initialQuery) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.savedId) {
        uiState.savedId?.let { id ->
            viewModel.savedHandled()
            onOpenObject(id, true)
        }
    }
    AddObjectScreen(
        uiState = uiState,
        actions = AddObjectActions(
            onBack = onBack,
            onQueryChange = viewModel::setQuery,
            onLookUp = viewModel::lookUp,
            onNameChange = viewModel::setName,
            onSave = viewModel::save,
            onOpenExisting = { id -> onOpenObject(id, false) },
        ),
    )
}

/** The events the screen sends up. */
data class AddObjectActions(
    val onBack: () -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onLookUp: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onOpenExisting: (String) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddObjectScreen(uiState: AddObjectUiState, actions: AddObjectActions) {
    val keyboard = LocalSoftwareKeyboardController.current
    val lookUp = {
        keyboard?.hide()
        actions.onLookUp()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.add_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        // The app draws edge to edge, so the window doesn't shrink for the keyboard: imePadding
        // makes the scrolling area end above it, so a focused field scrolls into view once
        // instead of bouncing on every keystroke.
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.add_intro), style = MaterialTheme.typography.bodyLarge)
            OutlinedTextField(
                value = uiState.query,
                onValueChange = actions.onQueryChange,
                label = { Text(stringResource(R.string.add_query_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { lookUp() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = lookUp,
                enabled = uiState.query.isNotBlank() && !uiState.isLooking,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                if (uiState.isLooking) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.add_look_up))
                }
            }
            when (val result = uiState.result) {
                null -> Unit
                is LookupResult.Found -> FoundCard(result.obj, uiState, actions)
                else -> Text(failureText(result), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun FoundCard(obj: FoundObject, uiState: AddObjectUiState, actions: AddObjectActions) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(obj.designation, style = MaterialTheme.typography.titleLarge)
            Text(
                listOfNotNull(obj.subType.takeIf { it.isNotBlank() }, obj.constellation).joinToString(" · "),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.details_coordinates, formatRightAscension(obj.rightAscensionHours), formatDeclination(obj.declinationDegrees)),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (obj.otherNames.isNotEmpty()) {
                Text(
                    stringResource(R.string.add_also_known_as, obj.otherNames.take(MAX_OTHER_NAMES).joinToString(", ")),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(stringResource(R.string.add_source, sourceName(obj.source)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            val existing = uiState.existingId
            if (existing != null) {
                Text(
                    stringResource(if (uiState.existingIsCatalog) R.string.add_in_catalog else R.string.add_already_saved),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Button(onClick = { actions.onOpenExisting(existing) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.add_open))
                }
            } else {
                OutlinedTextField(
                    value = uiState.name,
                    onValueChange = actions.onNameChange,
                    label = { Text(stringResource(R.string.add_name_label)) },
                    placeholder = { Text(obj.designation) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = actions.onSave,
                        enabled = !uiState.isSaving,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) { Text(stringResource(R.string.add_save)) }
                }
            }
        }
    }
}

@Composable
private fun failureText(result: LookupResult): String = stringResource(
    when (result) {
        LookupResult.NotFound -> R.string.add_not_found
        LookupResult.InvalidName -> R.string.add_invalid_name
        LookupResult.TooManyLookups -> R.string.add_too_many
        LookupResult.Offline -> R.string.add_offline
        else -> R.string.add_unavailable
    },
)

@Composable
private fun sourceName(source: String): String = when (source) {
    "catalog" -> stringResource(R.string.add_source_catalog)
    "openngc" -> "OpenNGC"
    "simbad" -> "SIMBAD (CDS)"
    "sesame" -> "SIMBAD / Sesame (CDS)"
    "ned" -> "NED (IPAC)"
    else -> source
}

private const val MAX_OTHER_NAMES = 6

@Preview
@Composable
private fun AddObjectFoundPreview() {
    AstroPlannerTheme {
        AddObjectScreen(
            AddObjectUiState(
                query = "Arp 273",
                name = "Arp 273",
                result = LookupResult.Found(
                    FoundObject("UGC 1810", listOf("Arp 273", "VV 323"), 2.358, 39.376, ObjectType.GALAXY, "Interacting Galaxies", "Andromeda", "sesame", null),
                ),
            ),
            AddObjectActions(),
        )
    }
}
