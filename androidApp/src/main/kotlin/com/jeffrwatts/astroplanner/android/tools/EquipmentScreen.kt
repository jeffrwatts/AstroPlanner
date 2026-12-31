package com.jeffrwatts.astroplanner.android.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.astro.FieldOfView
import com.jeffrwatts.astroplanner.core.format.formatFactor
import com.jeffrwatts.astroplanner.core.format.formatFieldSize
import com.jeffrwatts.astroplanner.core.format.formatPixelScale
import com.jeffrwatts.astroplanner.equipment.model.CatalogCamera
import com.jeffrwatts.astroplanner.equipment.model.CatalogEntry
import com.jeffrwatts.astroplanner.equipment.model.CatalogReducer
import com.jeffrwatts.astroplanner.equipment.model.CatalogSmartTelescope
import com.jeffrwatts.astroplanner.equipment.model.CatalogTelescope
import com.jeffrwatts.astroplanner.equipment.model.EquipmentKind
import com.jeffrwatts.astroplanner.equipment.model.EquipmentSetup
import com.jeffrwatts.astroplanner.tools.EquipmentForm
import com.jeffrwatts.astroplanner.tools.EquipmentFormError
import com.jeffrwatts.astroplanner.tools.EquipmentPicker
import com.jeffrwatts.astroplanner.tools.EquipmentSuggestions
import com.jeffrwatts.astroplanner.tools.EquipmentUiState
import com.jeffrwatts.astroplanner.tools.EquipmentViewModel
import org.koin.androidx.compose.koinViewModel

/**
 * Connects the screen to its ViewModel. [addNew] (Field of view's Add equipment) opens the form
 * straight away and goes back once it closes, saved or not, to where the user came from.
 */
@Composable
fun EquipmentRoute(onBack: () -> Unit, addNew: Boolean = false, viewModel: EquipmentViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    if (addNew) {
        var requested by rememberSaveable { mutableStateOf(false) }
        // The form is seen open before its closing counts: the state arrives a frame after the request.
        var shown by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (!requested) {
                requested = true
                viewModel.openEquipmentForm()
            }
        }
        if (uiState.form != null) shown = true
        if (shown && uiState.form == null) LaunchedEffect(Unit) { onBack() }
    }
    EquipmentScreen(
        uiState = uiState,
        actions = EquipmentActions(
            onBack = onBack,
            onSelectSetup = viewModel::selectSetup,
            onDeleteSetup = viewModel::deleteSetup,
            onOpenEquipmentForm = viewModel::openEquipmentForm,
            onUpdateEquipmentForm = viewModel::updateEquipmentForm,
            onSaveEquipmentForm = viewModel::saveEquipmentForm,
            onDismissEquipmentForm = viewModel::dismissEquipmentForm,
            onOpenEquipmentPicker = viewModel::openEquipmentPicker,
            onUpdateEquipmentPickerQuery = viewModel::updateEquipmentPickerQuery,
            onChooseEquipment = viewModel::chooseEquipment,
            onDismissEquipmentPicker = viewModel::dismissEquipmentPicker,
            onSuggestEquipment = viewModel::suggestEquipment,
            onDismissEquipmentSuggestions = viewModel::dismissEquipmentSuggestions,
        ),
    )
}

/** The events the screen sends up, grouped so the screen's signature stays readable. */
data class EquipmentActions(
    val onBack: () -> Unit = {},
    val onSelectSetup: (String) -> Unit = {},
    val onDeleteSetup: (String) -> Unit = {},
    val onOpenEquipmentForm: () -> Unit = {},
    val onUpdateEquipmentForm: (EquipmentForm) -> Unit = {},
    val onSaveEquipmentForm: () -> Unit = {},
    val onDismissEquipmentForm: () -> Unit = {},
    val onOpenEquipmentPicker: (EquipmentKind) -> Unit = {},
    val onUpdateEquipmentPickerQuery: (String) -> Unit = {},
    val onChooseEquipment: (CatalogEntry) -> Unit = {},
    val onDismissEquipmentPicker: () -> Unit = {},
    val onSuggestEquipment: (EquipmentKind, String) -> Unit = { _, _ -> },
    val onDismissEquipmentSuggestions: () -> Unit = {},
)

/** The equipment setups, one of them selected, and the form to add one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EquipmentScreen(uiState: EquipmentUiState, actions: EquipmentActions) {
    var confirmDeleteSetup by remember { mutableStateOf<EquipmentSetup?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.equipment_title)) },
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
                SectionHeader(R.string.settings_equipment_header, R.string.settings_equipment_hint)
            }
            items(uiState.setups, key = { "setup-${it.id}" }) { setup ->
                SiteRow(
                    selected = setup.id == uiState.activeSetupId,
                    onSelect = { actions.onSelectSetup(setup.id) },
                    title = setup.name,
                    detail = "${setupParts(setup)}\n${fieldText(setup.fieldOfView)}",
                    trailing = {
                        TextButton(onClick = { confirmDeleteSetup = setup }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.site_delete))
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            item {
                OutlinedButton(
                    onClick = actions.onOpenEquipmentForm,
                    modifier = Modifier.padding(16.dp).heightIn(min = 56.dp),
                ) {
                    Text(stringResource(R.string.equipment_add), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }

    uiState.form?.let { EquipmentFormDialog(it, uiState.suggestions, actions) }
    uiState.picker?.let { EquipmentPickerDialog(it, actions) }
    confirmDeleteSetup?.let { setup ->
        AlertDialog(
            onDismissRequest = { confirmDeleteSetup = null },
            title = { Text(stringResource(R.string.equipment_delete_title, setup.name)) },
            confirmButton = {
                TextButton(onClick = { actions.onDeleteSetup(setup.id); confirmDeleteSetup = null }) {
                    Text(stringResource(R.string.site_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSetup = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** "Celestron C8 · 0.63× · ZWO ASI 294MC Pro"; the reducer only when there is one. */
@Composable
private fun setupParts(setup: EquipmentSetup): String = listOfNotNull(
    setup.telescope.ifBlank { null },
    setup.reducerFactor.takeIf { it != 1.0 }?.let { stringResource(R.string.equipment_reducer, formatFactor(it)) },
    setup.camera.ifBlank { null },
).joinToString(" · ")

/** "0.86° × 0.58° · 0.75″/px", "4.48° × 3.00° · 2.59″/px". */
@Composable
private fun fieldText(fov: FieldOfView): String =
    stringResource(R.string.equipment_field, formatFieldSize(fov), formatPixelScale(fov))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EquipmentFormDialog(state: EquipmentForm, suggestions: EquipmentSuggestions?, actions: EquipmentActions) {
    // The text lives here so typing never waits on the ViewModel's state flow (characters typed
    // quickly were lost); each change is still sent up for the preview and error handling. A pick
    // from the equipment list (fillCount) replaces it.
    var text by remember(state.fillCount) { mutableStateOf(state) }
    val form = text.copy(error = state.error)
    val update: (EquipmentForm) -> Unit = { text = it; actions.onUpdateEquipmentForm(it) }
    val resolutionError = form.error == EquipmentFormError.RESOLUTION_INVALID
    Dialog(onDismissRequest = actions.onDismissEquipmentForm, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.equipment_add)) },
                    navigationIcon = {
                        IconButton(onClick = actions.onDismissEquipmentForm) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel))
                        }
                    },
                    actions = {
                        TextButton(onClick = actions.onSaveEquipmentForm) {
                            Text(stringResource(R.string.action_save), style = MaterialTheme.typography.titleMedium)
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FieldOfViewSummary(state.fieldOfView)
                form.error?.let {
                    Text(equipmentErrorText(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
                }
                FormField(form.name, R.string.equipment_form_name, form.error == EquipmentFormError.NAME_BLANK) { update(form.copy(name = it)) }

                FormSectionHeader(R.string.equipment_section_telescope)
                AutocompleteField(form.telescope, R.string.equipment_form_telescope, EquipmentKind.TELESCOPE, suggestions, actions) {
                    update(form.copy(telescope = it))
                }
                FormField(form.focalLength, R.string.equipment_form_focal_length, form.error == EquipmentFormError.FOCAL_LENGTH_INVALID, KeyboardType.Decimal) {
                    update(form.copy(focalLength = it))
                }
                AutocompleteField(form.reducer, R.string.equipment_form_reducer_part, EquipmentKind.REDUCER, suggestions, actions) {
                    update(form.copy(reducer = it))
                }
                FormField(form.reducerFactor, R.string.equipment_form_reducer, form.error == EquipmentFormError.REDUCER_INVALID, KeyboardType.Decimal) {
                    update(form.copy(reducerFactor = it))
                }

                FormSectionHeader(R.string.equipment_section_camera)
                AutocompleteField(form.camera, R.string.equipment_form_camera, EquipmentKind.CAMERA, suggestions, actions) {
                    update(form.copy(camera = it))
                }
                FormField(form.pixelSize, R.string.equipment_form_pixel_size, form.error == EquipmentFormError.PIXEL_SIZE_INVALID, KeyboardType.Decimal) {
                    update(form.copy(pixelSize = it))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) {
                        FormField(form.widthPixels, R.string.equipment_form_width, resolutionError, KeyboardType.Number) { update(form.copy(widthPixels = it)) }
                    }
                    Box(Modifier.weight(1f)) {
                        FormField(form.heightPixels, R.string.equipment_form_height, resolutionError, KeyboardType.Number) { update(form.copy(heightPixels = it)) }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** The field the setup gives, at the top of the form so a pick shows its effect at once. */
@Composable
private fun FieldOfViewSummary(fov: FieldOfView?) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.equipment_field_label), style = MaterialTheme.typography.labelLarge)
            Text(
                fov?.let { fieldText(it) } ?: stringResource(R.string.equipment_field_pending),
                style = if (fov != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun FormSectionHeader(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp),
    )
}

/**
 * A text field that lists matching equipment under it as the user types: tapping one fills the
 * section, and text that matches nothing stays as typed. The list icon opens the whole list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutocompleteField(
    value: String,
    label: Int,
    kind: EquipmentKind,
    suggestions: EquipmentSuggestions?,
    actions: EquipmentActions,
    onValueChange: (String) -> Unit,
) {
    val matches = suggestions?.takeIf { it.kind == kind }?.results.orEmpty()
    val focus = LocalFocusManager.current
    ExposedDropdownMenuBox(expanded = matches.isNotEmpty(), onExpandedChange = {}) {
        OutlinedTextField(
            value = value,
            onValueChange = { onValueChange(it); actions.onSuggestEquipment(kind, it) },
            label = { Text(stringResource(label)) },
            supportingText = { Text(stringResource(R.string.equipment_autocomplete_hint)) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { actions.onDismissEquipmentSuggestions(); actions.onOpenEquipmentPicker(kind) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.List,
                        contentDescription = stringResource(chooseTitle(kind)),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = matches.isNotEmpty(), onDismissRequest = actions.onDismissEquipmentSuggestions) {
            matches.forEach { entry ->
                DropdownMenuItem(
                    text = {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text(entry.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                pickerDetail(entry),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = { actions.onChooseEquipment(entry); focus.clearFocus() },
                )
            }
        }
    }
}

/** The equipment list over the form: a search field and every match, tap one to fill the form. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EquipmentPickerDialog(state: EquipmentPicker, actions: EquipmentActions) {
    var query by remember { mutableStateOf(state.query) }
    Dialog(onDismissRequest = actions.onDismissEquipmentPicker, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(stringResource(chooseTitle(state.kind)))
                    },
                    navigationIcon = {
                        IconButton(onClick = actions.onDismissEquipmentPicker) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.equipment_picker_close))
                        }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; actions.onUpdateEquipmentPickerQuery(it) },
                    label = { Text(stringResource(R.string.equipment_picker_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                if (state.results.isEmpty()) {
                    Text(
                        stringResource(R.string.equipment_picker_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(state.results, key = { it.id }) { entry ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(onClickLabel = entry.name) { actions.onChooseEquipment(entry) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Text(entry.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                pickerDetail(entry),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

private fun chooseTitle(kind: EquipmentKind): Int = when (kind) {
    EquipmentKind.TELESCOPE -> R.string.equipment_choose_telescope
    EquipmentKind.CAMERA -> R.string.equipment_choose_camera
    EquipmentKind.REDUCER -> R.string.equipment_choose_reducer
}

/**
 * "2032 mm · Schmidt-Cassegrain · 203.2 mm aperture", "3.76 µm · 6248 × 4176 · IMX571 color",
 * "0.63× reducer · for Celestron C8, Celestron C11".
 */
@Composable
private fun pickerDetail(entry: CatalogEntry): String = when (entry) {
    is CatalogReducer -> {
        val kind = stringResource(
            if (entry.isBarlow) R.string.equipment_picker_barlow else R.string.equipment_picker_reducer,
            formatFactor(entry.factor),
        )
        if (entry.fits.isEmpty()) kind else stringResource(R.string.equipment_picker_fits, kind, entry.fits.joinToString(", "))
    }
    is CatalogTelescope -> entry.apertureMillimeters?.let {
        stringResource(R.string.equipment_picker_telescope_aperture, formatFactor(entry.focalLengthMillimeters), entry.designName, formatFactor(it))
    } ?: stringResource(R.string.equipment_picker_telescope, formatFactor(entry.focalLengthMillimeters), entry.designName)
    is CatalogCamera -> stringResource(
        R.string.equipment_picker_camera,
        formatFactor(entry.pixelSizeMicrometers),
        entry.widthPixels,
        entry.heightPixels,
        entry.sensor,
        stringResource(if (entry.isColor) R.string.equipment_picker_color else R.string.equipment_picker_mono),
    )
    is CatalogSmartTelescope -> stringResource(
        R.string.equipment_picker_smart,
        formatFactor(entry.focalLengthMillimeters),
        entry.sensor,
        formatFactor(entry.pixelSizeMicrometers),
        entry.widthPixels,
        entry.heightPixels,
    )
}

@Composable
private fun equipmentErrorText(error: EquipmentFormError): String = stringResource(
    when (error) {
        EquipmentFormError.NAME_BLANK -> R.string.equipment_error_name
        EquipmentFormError.FOCAL_LENGTH_INVALID -> R.string.equipment_error_focal_length
        EquipmentFormError.REDUCER_INVALID -> R.string.equipment_error_reducer
        EquipmentFormError.PIXEL_SIZE_INVALID -> R.string.equipment_error_pixel_size
        EquipmentFormError.RESOLUTION_INVALID -> R.string.equipment_error_resolution
    },
)

@Composable
private fun FormField(
    value: String,
    label: Int,
    isError: Boolean,
    keyboardType: KeyboardType = KeyboardType.Text,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
    )
}
