package com.jeffrwatts.astroplanner.backup.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import com.jeffrwatts.astroplanner.core.database.AstroPlannerDatabase
import com.jeffrwatts.astroplanner.core.database.PreloadDefaults
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectEntity
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSetupEntity
import com.jeffrwatts.astroplanner.photometry.data.local.AddedTargetEntity
import com.jeffrwatts.astroplanner.plans.data.local.FramingColumns
import com.jeffrwatts.astroplanner.plans.data.local.ObjectPlanEntity
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesEntity
import com.jeffrwatts.astroplanner.site.data.local.ObservingSiteEntity
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

/** Export, read and restore against the real tables, each phone a fresh in-memory database. */
@RunWith(RobolectricTestRunner::class)
class UserDataRepositoryTest {

    private val phones = mutableListOf<AstroPlannerDatabase>()
    private val clock = object : Clock { override fun now() = Instant.parse("2026-12-28T20:00:00Z") }

    @After
    fun closeDatabases() = phones.forEach { it.close() }

    private fun newPhone(): AstroPlannerDatabase =
        Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(ApplicationProvider.getApplicationContext())
            .addCallback(PreloadDefaults())
            .build()
            .also { phones += it }

    private fun AstroPlannerDatabase.repository() = DefaultUserDataRepository(userDataDao(), clock, timeZone = { TimeZone.UTC })

    private val home = ObservingSiteEntity("site-home", "Home", 47.6, -122.3, 50.0, "America/Los_Angeles", updatedAtEpochMillis = 100)
    private val refractor = EquipmentSetupEntity("setup-ref", "Refractor", "WO 71", 350.0, 1.0, "ASI 533", 3.76, 3008, 3008, updatedAtEpochMillis = 100)
    private val m51 = ObjectPlanEntity("m51", bookmarkedAtEpochMillis = 50, equipmentSetupId = "setup-ref", FramingColumns(202.5, 47.2, 30.0), updatedAtEpochMillis = 100)
    private val arp = CustomObjectEntity(
        "custom-arp274", "Arp 274", "Arp 274", 14.6, 5.4, "galaxy", "Interacting", "Virgo", "simbad",
        addedAtEpochMillis = 60, frameArcmin = 10, updatedAtEpochMillis = 100,
    )

    private suspend fun AstroPlannerDatabase.fill() {
        val dao = userDataDao()
        dao.upsertSites(listOf(home))
        dao.upsertSetups(listOf(refractor))
        dao.upsertPlans(listOf(m51))
        dao.upsertSavedObjects(listOf(arp))
        dao.upsertPhotometryTargets(listOf(AddedTargetEntity("vsx1", 70, updatedAtEpochMillis = 100)))
        dao.upsertPreferences(ObservingPreferencesEntity(minimumAltitudeDegrees = 25.0, updatedAtEpochMillis = 100))
        dao.ensureSiteSettingsRow()
        dao.setSelectedSite("site-home", 100)
        dao.setSelectedSetup("setup-ref", 100)
    }

    @Test
    fun aBackupRestoresEverythingOnAFreshPhone() = runTest {
        val old = newPhone().apply { fill() }
        val export = old.repository().export()
        assertEquals("AstroPlanner backup 2026-12-28.json", export.fileName)
        assertEquals(BackupCounts(sites = 2, equipmentSetups = 4, plans = 1, savedObjects = 1, photometryTargets = 1, settings = 3), export.counts)

        val fresh = newPhone()
        val read = assertIs<BackupReadResult.Valid>(fresh.repository().read(export.text))
        fresh.repository().restore(read.backup, RestoreMode.REPLACE)

        assertEquals(old.userDataDao().readAll(), fresh.userDataDao().readAll())
    }

    @Test
    fun replaceMakesThePhoneMatchTheBackup() = runTest {
        val backup = newPhone().repository().export().text // the preloaded site and presets only
        val phone = newPhone().apply { fill() }

        val read = assertIs<BackupReadResult.Valid>(phone.repository().read(backup))
        phone.repository().restore(read.backup, RestoreMode.REPLACE)

        val rows = phone.userDataDao().readAll()
        assertEquals(listOf("preloaded-mauna-kea-visitor-center"), rows.sites.map { it.id })
        assertEquals(emptyList(), rows.plans)
        assertEquals(emptyList(), rows.photometryTargets)
        assertNull(rows.preferences)
        assertNull(rows.selectedSite?.id)
    }

    @Test
    fun mergeAddsWhatIsMissingKeepsTheNewerCopyAndDeletesNothing() = runTest {
        val other = newPhone().apply { fill() }
        other.userDataDao().upsertSites(listOf(home.copy(name = "Home (older)", updatedAtEpochMillis = 10)))
        other.userDataDao().upsertSites(listOf(ObservingSiteEntity("site-dark", "Dark site", 46.0, -121.0, 900.0, "America/Los_Angeles", 200)))
        val backup = other.repository().export().text

        val phone = newPhone()
        phone.userDataDao().upsertSites(listOf(home.copy(name = "Home (newer)", updatedAtEpochMillis = 500)))
        phone.userDataDao().upsertPlans(listOf(ObjectPlanEntity("m42", 80, null, null, updatedAtEpochMillis = 90)))

        val read = assertIs<BackupReadResult.Valid>(phone.repository().read(backup))
        val written = phone.repository().restore(read.backup, RestoreMode.MERGE)

        val rows = phone.userDataDao().readAll()
        assertEquals("Home (newer)", rows.sites.single { it.id == "site-home" }.name, "the phone's copy is newer")
        assertEquals("Dark site", rows.sites.single { it.id == "site-dark" }.name)
        assertEquals(setOf("m42", "m51"), rows.plans.map { it.objectId }.toSet(), "nothing deleted")
        assertEquals("setup-ref", rows.plans.single { it.objectId == "m51" }.equipmentSetupId)
        assertEquals(25.0, rows.preferences?.minimumAltitudeDegrees)
        assertEquals(1, written.sites, "only the dark site; the presets and Home were not newer")
    }

    @Test
    fun aPlanWhoseSetupIsNotInTheBackupKeepsTheRest() = runTest {
        val text = """
            {"format": "astroplanner-backup", "version": 1, "exportedAtEpochMillis": 1,
             "plans": [{"objectId": "m51", "bookmarkedAtEpochMillis": 5, "equipmentSetupId": "gone", "updatedAtEpochMillis": 9}],
             "selectedSetup": {"id": "gone", "updatedAtEpochMillis": 9}}
        """.trimIndent()
        val phone = newPhone()

        val read = assertIs<BackupReadResult.Valid>(phone.repository().read(text))
        phone.repository().restore(read.backup, RestoreMode.MERGE)

        val rows = phone.userDataDao().readAll()
        assertEquals(ObjectPlanEntity("m51", 5, null, null, 9), rows.plans.single())
        assertNull(rows.selectedSetup?.id)
    }

    @Test
    fun filesThatAreNotUsableBackupsAreRefused() {
        val repository = newPhone().repository()
        assertEquals(BackupReadResult.NotABackup, repository.read("not json"))
        assertEquals(BackupReadResult.NotABackup, repository.read("""{"format": "something-else", "version": 1, "exportedAtEpochMillis": 1}"""))
        assertEquals(BackupReadResult.TooNew, repository.read("""{"format": "astroplanner-backup", "version": 2, "exportedAtEpochMillis": 1}"""))
        assertEquals(
            BackupReadResult.NotABackup,
            repository.read(
                """{"format": "astroplanner-backup", "version": 1, "exportedAtEpochMillis": 1,
                   "photometryTargets": [{"targetId": "a", "addedAtEpochMillis": 1, "updatedAtEpochMillis": 1},
                                         {"targetId": "a", "addedAtEpochMillis": 2, "updatedAtEpochMillis": 2}]}""",
            ),
            "the same id twice",
        )
    }

    @Test
    fun onlyFilesThatSayTheyAreBackupsAreReportedWhenRefused() {
        val reported = mutableListOf<String>()
        val repository = DefaultUserDataRepository(newPhone().userDataDao(), clock, timeZone = { TimeZone.UTC }, errors = {
            reported += (it as HandledFailure).key
        })
        repository.read("not json")
        repository.read("""{"format": "something-else", "version": 1, "exportedAtEpochMillis": 1}""")
        assertEquals(emptyList(), reported, "someone else's file is no fault")

        repository.read("""{"format": "astroplanner-backup", "version": 1, "exportedAtEpochMillis": "yesterday"}""")
        repository.read("""{"format": "astroplanner-backup", "version": 2, "exportedAtEpochMillis": 1}""")
        assertEquals(listOf("backup.read/unreadable", "backup.read/too_new"), reported)
    }
}
