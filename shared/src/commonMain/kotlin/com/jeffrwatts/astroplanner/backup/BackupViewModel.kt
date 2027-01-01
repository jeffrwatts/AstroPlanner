package com.jeffrwatts.astroplanner.backup

import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.sqlite.SQLiteException
import com.jeffrwatts.astroplanner.backup.data.BackupCounts
import com.jeffrwatts.astroplanner.backup.data.BackupExport
import com.jeffrwatts.astroplanner.backup.data.BackupReadResult
import com.jeffrwatts.astroplanner.backup.data.ReadBackup
import com.jeffrwatts.astroplanner.backup.data.RestoreMode
import com.jeffrwatts.astroplanner.backup.data.UserDataRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The Backup screen (#163).
 *
 * - [export]: the backup is prepared as [BackupUiState.export]; the UI shows the system's save
 *   dialog for it and reports how that went with [exportFinished].
 * - Import: the UI reads the file the user picked and passes its text to [openBackup]; a valid
 *   backup waits in [BackupUiState.restore] until the user picks [restore] with a mode, or [cancelRestore].
 */
data class BackupUiState(
    val export: BackupExport? = null,
    val restore: ReadBackup? = null,
    val working: Boolean = false,
    val message: BackupMessage? = null,
)

sealed interface BackupMessage {
    data class Exported(val counts: BackupCounts) : BackupMessage
    data object ExportFailed : BackupMessage
    data class Restored(val counts: BackupCounts, val mode: RestoreMode) : BackupMessage
    data object NotABackup : BackupMessage
    data object TooNew : BackupMessage
    data object RestoreFailed : BackupMessage
}

enum class ExportOutcome { SAVED, CANCELLED, FAILED }

class BackupViewModel internal constructor(
    private val data: UserDataRepository,
    /** Fetches what a backup doesn't hold, such as the restored photometry targets' data. */
    private val afterRestore: () -> Unit = {},
    private val errors: ErrorReporter = ErrorReporter { },
) : ViewModel() {

    private val state = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = state.asStateFlow()

    fun export() {
        if (state.value.working) return
        state.update { it.copy(working = true, message = null) }
        viewModelScope.launch {
            val prepared = data.export()
            state.update { it.copy(export = prepared, working = false) }
        }
    }

    /** Ignored when no export is waiting, so a platform that reports twice cannot undo the first report. */
    fun exportFinished(outcome: ExportOutcome) {
        val counts = state.value.export?.counts ?: return
        if (outcome == ExportOutcome.FAILED) errors.report(HandledFailure("backup.export", "write_failed"))
        state.update {
            it.copy(
                export = null,
                message = when (outcome) {
                    ExportOutcome.SAVED -> BackupMessage.Exported(counts)
                    ExportOutcome.CANCELLED -> null
                    ExportOutcome.FAILED -> BackupMessage.ExportFailed
                },
            )
        }
    }

    /** [text] is the picked file's content; null when it could not be read. */
    fun openBackup(text: String?) {
        val result = text?.let(data::read) ?: BackupReadResult.NotABackup
        state.update {
            when (result) {
                is BackupReadResult.Valid -> it.copy(restore = result.backup, message = null)
                BackupReadResult.NotABackup -> it.copy(restore = null, message = BackupMessage.NotABackup)
                BackupReadResult.TooNew -> it.copy(restore = null, message = BackupMessage.TooNew)
            }
        }
    }

    fun restore(mode: RestoreMode) {
        val backup = state.value.restore ?: return
        if (state.value.working) return
        state.update { it.copy(restore = null, working = true, message = null) }
        viewModelScope.launch {
            val message = try {
                BackupMessage.Restored(data.restore(backup, mode), mode).also { afterRestore() }
            } catch (e: SQLiteException) {
                errors.report(HandledFailure("backup.restore", "database", details = mapOf("mode" to mode.name), cause = e))
                BackupMessage.RestoreFailed
            }
            state.update { it.copy(working = false, message = message) }
        }
    }

    fun cancelRestore() = state.update { it.copy(restore = null) }

    fun dismissMessage() = state.update { it.copy(message = null) }
}
