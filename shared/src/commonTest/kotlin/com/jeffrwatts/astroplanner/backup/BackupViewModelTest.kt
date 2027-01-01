package com.jeffrwatts.astroplanner.backup

import com.jeffrwatts.astroplanner.backup.data.BackupCounts
import com.jeffrwatts.astroplanner.backup.data.BackupExport
import com.jeffrwatts.astroplanner.backup.data.BackupFile
import com.jeffrwatts.astroplanner.backup.data.BackupReadResult
import com.jeffrwatts.astroplanner.backup.data.ReadBackup
import com.jeffrwatts.astroplanner.backup.data.RestoreMode
import com.jeffrwatts.astroplanner.backup.data.UserDataRepository
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class BackupViewModelTest {

    private val counts = BackupCounts(sites = 2, equipmentSetups = 3, plans = 4, savedObjects = 1, photometryTargets = 2)
    private val repository = FakeUserData(counts)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun anExportIsPreparedThenReportedOnceSaved() {
        val vm = BackupViewModel(repository)

        vm.export()
        assertEquals("backup.json", assertNotNull(vm.uiState.value.export).fileName)

        vm.exportFinished(ExportOutcome.SAVED)
        assertNull(vm.uiState.value.export)
        assertEquals(BackupMessage.Exported(counts), vm.uiState.value.message)
    }

    @Test
    fun aCancelledExportSaysNothingAndAFailedOneSaysSo() {
        val vm = BackupViewModel(repository)
        vm.export()
        vm.exportFinished(ExportOutcome.CANCELLED)
        assertNull(vm.uiState.value.message)

        vm.export()
        vm.exportFinished(ExportOutcome.FAILED)
        assertEquals(BackupMessage.ExportFailed, vm.uiState.value.message)
    }

    @Test
    fun aFailedSaveIsReportedButACancelledOneIsNot() {
        val reported = mutableListOf<String>()
        val vm = BackupViewModel(repository, errors = { reported += (it as HandledFailure).key })
        vm.export()
        vm.exportFinished(ExportOutcome.CANCELLED)
        vm.export()
        vm.exportFinished(ExportOutcome.FAILED)
        assertEquals(listOf("backup.export/write_failed"), reported)
    }

    @Test
    fun aValidFileWaitsForTheUserToChooseHowToRestore() {
        val vm = BackupViewModel(repository)

        vm.openBackup("ok")
        assertNotNull(vm.uiState.value.restore)

        vm.restore(RestoreMode.MERGE)
        assertNull(vm.uiState.value.restore)
        assertEquals(RestoreMode.MERGE, repository.restoredWith)
        assertEquals(BackupMessage.Restored(counts, RestoreMode.MERGE), vm.uiState.value.message)
    }

    @Test
    fun unusableFilesAreExplained() {
        val vm = BackupViewModel(repository)
        vm.openBackup("garbage")
        assertEquals(BackupMessage.NotABackup, vm.uiState.value.message)
        vm.openBackup("newer")
        assertEquals(BackupMessage.TooNew, vm.uiState.value.message)
        vm.openBackup(null)
        assertEquals(BackupMessage.NotABackup, vm.uiState.value.message, "a file that could not be read")
        assertNull(vm.uiState.value.restore)
    }

    @Test
    fun aRestoreFetchesTheRestoredTargetsData() {
        var fetched = 0
        val vm = BackupViewModel(repository, afterRestore = { fetched++ })

        vm.openBackup("ok")
        assertEquals(0, fetched)
        vm.restore(RestoreMode.REPLACE)

        assertEquals(1, fetched)
    }

    @Test
    fun cancellingARestoreWritesNothing() {
        val vm = BackupViewModel(repository)
        vm.openBackup("ok")
        vm.cancelRestore()
        assertNull(vm.uiState.value.restore)
        assertNull(repository.restoredWith)
    }
}

private class FakeUserData(private val counts: BackupCounts) : UserDataRepository {
    var restoredWith: RestoreMode? = null

    override suspend fun export() = BackupExport("backup.json", "{}", counts)

    override fun read(text: String): BackupReadResult = when (text) {
        "ok" -> BackupReadResult.Valid(ReadBackup(BackupFile(exportedAtEpochMillis = 1)))
        "newer" -> BackupReadResult.TooNew
        else -> BackupReadResult.NotABackup
    }

    override suspend fun restore(backup: ReadBackup, mode: RestoreMode): BackupCounts {
        restoredWith = mode
        return counts
    }
}
