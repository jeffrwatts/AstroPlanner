package com.jeffrwatts.astroplanner.android.tools

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.backup.BackupMessage
import com.jeffrwatts.astroplanner.backup.BackupUiState
import com.jeffrwatts.astroplanner.backup.BackupViewModel
import com.jeffrwatts.astroplanner.backup.ExportOutcome
import com.jeffrwatts.astroplanner.backup.data.BackupCounts
import com.jeffrwatts.astroplanner.backup.data.RestoreMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import java.io.IOException
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A backup larger than this is not one the app wrote; it is refused without reading it all. */
private const val MAX_BACKUP_BYTES = 10 * 1024 * 1024

/**
 * Back up and restore (#163). The files go through the system's own save and open dialogs
 * (Storage Access Framework), so the user picks the place: Files, Google Drive, a USB drive.
 */
@Composable
fun BackupRoute(onBack: () -> Unit, viewModel: BackupViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pendingText = uiState.export?.text

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = pendingText
        if (uri == null || text == null) {
            viewModel.exportFinished(ExportOutcome.CANCELLED)
        } else {
            scope.launch {
                val saved = withContext(Dispatchers.IO) { context.writeText(uri, text) }
                viewModel.exportFinished(if (saved) ExportOutcome.SAVED else ExportOutcome.FAILED)
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch { viewModel.openBackup(withContext(Dispatchers.IO) { context.readText(uri) }) }
        }
    }

    // Shows the save dialog once per prepared backup, also across a configuration change.
    var shownFor by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(uiState.export) {
        val export = uiState.export ?: return@LaunchedEffect
        if (shownFor != export.text.hashCode().toString()) {
            shownFor = export.text.hashCode().toString()
            save.launch(export.fileName)
        }
    }

    BackupScreen(
        uiState = uiState,
        onBack = onBack,
        onExport = viewModel::export,
        onImport = { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
        onRestore = viewModel::restore,
        onCancelRestore = viewModel::cancelRestore,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    uiState: BackupUiState,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onRestore: (RestoreMode) -> Unit,
    onCancelRestore: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.backup_intro), style = MaterialTheme.typography.bodyLarge)
            Button(
                onClick = onExport,
                enabled = !uiState.working,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.backup_export)) }
            OutlinedButton(
                onClick = onImport,
                enabled = !uiState.working,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.backup_import)) }
            if (uiState.working) CircularProgressIndicator()
            uiState.message?.let { message ->
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                    Text(
                        messageText(message),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    )
                }
            }
        }
    }

    uiState.restore?.let { backup ->
        val savedOn = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withZone(ZoneId.systemDefault())
            .format(java.time.Instant.ofEpochMilli(backup.exportedAt.toEpochMilliseconds()))
        AlertDialog(
            onDismissRequest = onCancelRestore,
            title = { Text(stringResource(R.string.backup_restore_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.backup_restore_body, savedOn, countsText(backup.counts)))
                    Text(stringResource(R.string.backup_merge_hint))
                    Text(stringResource(R.string.backup_replace_hint))
                }
            },
            confirmButton = {
                TextButton(onClick = { onRestore(RestoreMode.MERGE) }) { Text(stringResource(R.string.backup_merge)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = onCancelRestore) { Text(stringResource(R.string.action_cancel)) }
                    TextButton(
                        onClick = { onRestore(RestoreMode.REPLACE) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(R.string.backup_replace)) }
                }
            },
        )
    }
}

@Composable
private fun messageText(message: BackupMessage): String = when (message) {
    is BackupMessage.Exported -> stringResource(R.string.backup_exported, countsText(message.counts))
    BackupMessage.ExportFailed -> stringResource(R.string.backup_export_failed)
    is BackupMessage.Restored -> when {
        message.mode == RestoreMode.REPLACE -> stringResource(R.string.backup_restored, countsText(message.counts))
        message.counts.total == 0 -> stringResource(R.string.backup_merged_nothing)
        else -> stringResource(R.string.backup_merged, countsText(message.counts))
    }
    BackupMessage.NotABackup -> stringResource(R.string.backup_not_a_backup)
    BackupMessage.TooNew -> stringResource(R.string.backup_too_new)
    BackupMessage.RestoreFailed -> stringResource(R.string.backup_restore_failed)
}

/** "2 sites, 3 equipment setups and your settings": the kinds present, in a sentence. */
@Composable
private fun countsText(counts: BackupCounts): String {
    val parts = listOfNotNull(
        counts.sites.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_count_sites, it, it) },
        counts.equipmentSetups.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_count_setups, it, it) },
        counts.plans.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_count_plans, it, it) },
        counts.savedObjects.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_count_saved_objects, it, it) },
        counts.photometryTargets.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_count_targets, it, it) },
        stringResource(R.string.backup_count_settings).takeIf { counts.settings > 0 },
    )
    return when (parts.size) {
        0 -> stringResource(R.string.backup_nothing)
        1 -> parts.single()
        else -> parts.dropLast(1).joinToString(", ") + " and " + parts.last()
    }
}

private fun Context.writeText(uri: Uri, text: String): Boolean = try {
    contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } != null
} catch (e: IOException) {
    false
} catch (e: SecurityException) {
    false
}

/** The file's text, or null when it can't be read or is far larger than any backup. */
private fun Context.readText(uri: Uri): String? = try {
    contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (out.size() <= MAX_BACKUP_BYTES) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        if (out.size() > MAX_BACKUP_BYTES) null else out.toByteArray().decodeToString()
    }
} catch (e: IOException) {
    null
} catch (e: SecurityException) {
    null
}

@Preview
@Composable
private fun BackupScreenPreview() {
    AstroPlannerTheme {
        BackupScreen(
            uiState = BackupUiState(message = BackupMessage.Exported(BackupCounts(2, 3, 12, 1, 2))),
            onBack = {},
            onExport = {},
            onImport = {},
            onRestore = {},
            onCancelRestore = {},
        )
    }
}
