package com.jeffrwatts.astroplanner.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * Upgrades real databases: each test builds a file at an old version from the exported schema in
 * `shared/schemas` (exactly what Room created on installed apps), stores data, then opens it with
 * the current [AstroPlannerDatabase]. Room migrates and validates the schema on open.
 */
@RunWith(RobolectricTestRunner::class)
class DatabaseMigrationTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val file = File(context.cacheDir, "migration-test.db").also { it.delete() }
    private var database: AstroPlannerDatabase? = null

    @After
    fun cleanUp() {
        database?.close()
        file.delete()
    }

    @Test
    fun version1To2KeepsDeepSkyObjectsAndAddsPreloadedSites() = runTest {
        createDatabaseAtVersion(1) { db ->
            db.execSQL(
                "INSERT INTO deep_sky_objects VALUES ('m31', 'Andromeda Galaxy', 0.712, 41.27, 'galaxy', 'Spiral', 'Andromeda')",
            )
        }

        val migrated = open()
        database = migrated

        assertEquals(listOf("m31"), migrated.deepSkyObjectDao().observeAll().first().map { it.objectId })
        assertEquals(listOf("Mauna Kea Visitor Center"), migrated.siteDao().observeSites().first().map { it.name })
        assertNull(migrated.siteDao().observeSettings().first())
    }

    @Test
    fun version2To3KeepsSitesAndAddsAnEmptyPhotoTable() = runTest {
        createDatabaseAtVersion(2) { db ->
            db.execSQL("INSERT INTO observing_sites (name, latitudeDegrees, longitudeDegrees, elevationMeters, timeZoneId) VALUES ('Home', 47.6, -122.3, 50.0, 'America/Los_Angeles')")
        }

        val migrated = open()
        database = migrated

        assertEquals(listOf("Home"), migrated.siteDao().observeSites().first().map { it.name })
        assertNull(migrated.objectImageDao().observe("m31").first())
    }

    @Test
    fun version3To4KeepsSitesAndAddsThePresetEquipment() = runTest {
        createDatabaseAtVersion(3) { db ->
            db.execSQL("INSERT INTO observing_sites (name, latitudeDegrees, longitudeDegrees, elevationMeters, timeZoneId) VALUES ('Home', 47.6, -122.3, 50.0, 'America/Los_Angeles')")
        }

        val migrated = open()
        database = migrated

        assertEquals(listOf("Home"), migrated.siteDao().observeSites().first().map { it.name })
        assertEquals(listOf("C8 with 0.63× reducer", "RedCat 61", "Seestar S30 Pro"), migrated.equipmentDao().observeSetups().first().map { it.name })
        assertNull(migrated.equipmentDao().observeSelectedSetupId().first())
    }

    @Test
    fun version4To5KeepsEquipmentAndDefaultsTheMinimumAltitude() = runTest {
        createDatabaseAtVersion(4) { db ->
            db.execSQL("INSERT INTO equipment_setups (name, telescope, focalLengthMillimeters, reducerFactor, camera, pixelSizeMicrometers, widthPixels, heightPixels) VALUES ('Mine', 'Scope', 500.0, 1.0, 'Cam', 3.76, 6248, 4176)")
        }

        val migrated = open()
        database = migrated

        assertEquals(listOf("Mine"), migrated.equipmentDao().observeSetups().first().map { it.name })
        assertNull(migrated.observingPreferencesDao().observe().first())
    }

    @Test
    fun version5To6KeepsPreferencesAndAddsAnEmptyRedSpotTable() = runTest {
        createDatabaseAtVersion(5) { db ->
            db.execSQL("INSERT INTO observing_preferences (id, minimumAltitudeDegrees) VALUES (0, 35.0)")
        }

        val migrated = open()
        database = migrated

        assertEquals(35.0, migrated.observingPreferencesDao().observe().first()?.minimumAltitudeDegrees)
        assertNull(migrated.redSpotDao().observe().first())
    }

    @Test
    fun version7To8KeepsCatalogObjectsWithEmptyNewColumns() = runTest {
        createDatabaseAtVersion(7) { db ->
            db.execSQL("INSERT INTO deep_sky_objects VALUES ('m31', 'Andromeda Galaxy', 0.712, 41.27, 'galaxy', 'Spiral', 'Andromeda')")
        }

        val migrated = open()
        database = migrated

        val m31 = migrated.deepSkyObjectDao().observeAll().first().single()
        assertEquals("Andromeda Galaxy", m31.displayName)
        assertEquals("", m31.designations)
        assertNull(m31.frameArcmin, "filled by the next catalog refresh")
    }

    @Test
    fun version8To9KeepsPreferences() = runTest {
        createDatabaseAtVersion(8) { db ->
            db.execSQL("INSERT INTO observing_preferences (id, minimumAltitudeDegrees) VALUES (0, 25.0)")
        }

        val migrated = open()
        database = migrated

        assertEquals(25.0, migrated.observingPreferencesDao().observe().first()?.minimumAltitudeDegrees)
    }

    @Test
    fun version9To10AddsAnEmptyMyList() = runTest {
        createDatabaseAtVersion(9) { db ->
            db.execSQL("INSERT INTO hidden_objects (objectId, hiddenAtEpochMillis) VALUES ('m40', 1)")
        }

        val migrated = open()
        database = migrated

        assertEquals(emptyList(), migrated.objectPlanDao().observeAll().first(), "My list's table is replaced by object plans at 16")
    }

    @Test
    fun version10To11KeepsMyListAndAddsEmptyPhotometryTables() = runTest {
        createDatabaseAtVersion(10) { db ->
            db.execSQL("INSERT INTO hidden_objects (objectId, hiddenAtEpochMillis) VALUES ('m40', 1)")
        }

        val migrated = open()
        database = migrated

        assertEquals(emptyList(), migrated.photometryDao().observeAddedIds().first())
        assertEquals(emptyList(), migrated.photometryDao().observeComparisonStars("sa98").first())
    }

    @Test
    fun version11To12KeepsPhotometryTargetsWhichVersion14Adds() = runTest {
        createDatabaseAtVersion(11) { db ->
            db.execSQL(
                "INSERT INTO photometry_targets (targetId, displayName, kind, raHours, decDegrees, frameArcmin, chartId, position) " +
                    "VALUES ('sa98', 'SA 98', 'standard_field', 6.87, -0.3, 30, 'X1', 0)",
            )
        }

        val migrated = open()
        database = migrated

        assertEquals(listOf("sa98"), migrated.photometryDao().observeAddedIds().first())
        assertEquals(0, migrated.photometryDao().indexCount())
        assertEquals(null, migrated.photometryDao().indexInfo())
    }

    @Test
    fun version12To13KeepsAddedStars() = runTest {
        createDatabaseAtVersion(12) { db ->
            db.execSQL("INSERT INTO added_variables (starId, addedAtEpochMillis) VALUES ('vsx7', 1)")
        }

        val migrated = open()
        database = migrated

        assertEquals(listOf("vsx7"), migrated.photometryDao().observeAddedIds().first())
        assertEquals(emptyList(), migrated.photometryDao().observeComparisonStars("vsx7").first())
    }

    @Test
    fun version13To14KeepsAddedStarsTheCachedListAndPhaseZeroTargets() = runTest {
        createDatabaseAtVersion(13) { db ->
            db.execSQL(
                "INSERT INTO variable_stars (starId, vsxOid, displayName, searchKey, raHours, decDegrees, variableType, magnitudeBright, magnitudeFaint, " +
                    "magnitudeBand, periodDays, periodUncertaintyDays, epochHjd, epochKind) VALUES " +
                    "('vsx136545', 136545, 'MP UMa', 'mpuma', 11.34, 39.35, 'DSCT', 11.74, 11.85, 'V', 0.0712805, 5e-8, 2456824.769, 'max'), " +
                    "('vsx25269', 25269, 'DY Peg', 'dypeg', 23.14, 17.21, 'SXPHE', 9.95, 10.62, 'V', 0.072926, 5e-7, 2447681.7623, 'max')",
            )
            db.execSQL("INSERT INTO added_variables (starId, addedAtEpochMillis) VALUES ('vsx25269', 1700000000000)")
            db.execSQL("INSERT INTO prepared_stars (starId, chartId, auid, fetchedAt) VALUES ('vsx25269', 'X1', '000-AAA-001', '2026-12-20')")
            db.execSQL("INSERT INTO prepared_comparison_stars (starId, auid, raHours, decDegrees, label, bandsJson, position) VALUES ('vsx25269', '000-AAA-002', 23.1, 17.2, '100', '[]', 0)")
            db.execSQL(
                "INSERT INTO photometry_targets (targetId, displayName, kind, raHours, decDegrees, frameArcmin, chartId, position) VALUES " +
                    "('mpuma', 'MP UMa', 'variable', 11.34, 39.35, 30, 'X2', 1), ('sa98', 'SA 98', 'standard_field', 6.87, -0.33, 30, 'X3', 3)",
            )
            db.execSQL("INSERT INTO comparison_stars (targetId, auid, raHours, decDegrees, label, bandsJson, position) VALUES ('mpuma', '000-BBB-001', 11.3, 39.5, '109', '[]', 0)")
            db.execSQL("INSERT INTO my_list_items (name, objectId, addedAtEpochMillis) VALUES ('MP UMa', 'mpuma', 1)")
        }

        val migrated = open()
        database = migrated
        val dao = migrated.photometryDao()

        assertEquals(2, dao.indexCount(), "the cached list is the index until the next download")
        assertEquals(null, dao.indexInfo(), "so the next refresh downloads the full index")
        val added = dao.observeAdded().first()
        assertEquals(listOf("vsx136545", "vsx25269"), added.map { it.entry.targetId }, "phase-zero targets first, as they were listed")
        assertEquals(30, added[0].entry.frameArcmin)
        assertEquals("variable", added[0].entry.kind)
        assertEquals(setOf("vsx136545", "vsx25269", "sa98"), dao.observeAddedIds().first().toSet(), "SA 98 shows once the index has fields")
        assertEquals(listOf(null, null), added.map { it.chartId }, "charts come again from the bucket")
        assertEquals(emptyList(), dao.observeComparisonStars("vsx25269").first())
    }

    @Test
    fun version14To15KeepsSavedObjectsWithoutAFrame() = runTest {
        createDatabaseAtVersion(14) { db ->
            db.execSQL(
                "INSERT INTO custom_objects (objectId, displayName, designation, raHours, decDegrees, type, subType, constellation, source, addedAtEpochMillis) " +
                    "VALUES ('custom-ugc1810', 'Rose Galaxy', 'UGC 1810', 2.358, 39.38, 'galaxy', 'Interacting Galaxies', 'Andromeda', 'simbad', 1)",
            )
        }

        val migrated = open()
        database = migrated

        val saved = migrated.customObjectDao().observeAll().first().single()
        assertEquals("Rose Galaxy", saved.displayName)
        assertEquals(null, saved.frameArcmin, "saved before lookups gave a frame")
    }

    @Test
    fun version15To16ReplacesMyListItemsWithEmptyObjectPlans() = runTest {
        createDatabaseAtVersion(15) { db ->
            db.execSQL("INSERT INTO my_list_items (name, objectId, addedAtEpochMillis) VALUES ('Whirlpool', 'm51', 1)")
            db.execSQL("INSERT INTO hidden_objects (objectId, hiddenAtEpochMillis) VALUES ('m40', 1)")
        }

        val migrated = open()
        database = migrated

        assertEquals(emptyList(), migrated.objectPlanDao().observeAll().first(), "old items are dropped, not carried over")
        migrated.objectPlanDao().setBookmark("m51", 2)
        assertEquals(listOf("m51"), migrated.objectPlanDao().observeAll().first().map { it.objectId })
    }

    @Test
    fun version16To17KeepsAddedTargetsAndAddsEmptyCampaigns() = runTest {
        createDatabaseAtVersion(16) { db ->
            db.execSQL(
                """INSERT INTO photometry_index (targetId, kind, displayName, searchKey, raHours, decDegrees, frameArcmin, vsxOid,
                   variableType, magnitudeBright, magnitudeFaint, magnitudeBand, periodDays, periodUncertaintyDays, epochHjd, epochKind)
                   VALUES ('vsx136545', 'variable', 'MP UMa', 'mpuma', 11.34, 39.35, 30, 136545, 'HADS', 11.74, 11.85, 'V', 0.0712805, 5e-8, 2456824.769, 'max')""",
            )
            db.execSQL("INSERT INTO added_targets (targetId, addedAtEpochMillis) VALUES ('vsx136545', 1)")
        }

        val migrated = open()
        database = migrated

        assertEquals(listOf("MP UMa"), migrated.photometryDao().observeAdded().first().map { it.entry.displayName }, "read through photometry_entries")
        assertEquals(emptyList(), migrated.campaignDao().observeCampaigns().first())
        assertNull(migrated.campaignDao().info())
    }

    @Test
    fun version17To18DropsHiddenObjectsAndKeepsBookmarks() = runTest {
        createDatabaseAtVersion(17) { db ->
            db.execSQL("INSERT INTO hidden_objects (objectId, hiddenAtEpochMillis) VALUES ('m40', 1)")
            db.execSQL("INSERT INTO object_plans (objectId, bookmarkedAtEpochMillis) VALUES ('m51', 2)")
        }

        val migrated = open()
        database = migrated

        assertEquals(listOf("m51"), migrated.objectPlanDao().observeAll().first().map { it.objectId })
        assertFalse("hidden_objects" in tableNames(), "the table is dropped")
    }

    /** The tables in the database file, read straight from SQLite. */
    private fun tableNames(): Set<String> =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                buildSet { while (c.moveToNext()) add(c.getString(0)) }
            }
        }

    private fun open(): AstroPlannerDatabase =
        Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).addMigrations(MIGRATION_13_14).build()

    private fun createDatabaseAtVersion(version: Int, seed: (SQLiteDatabase) -> Unit) {
        val schema = Json.parseToJsonElement(
            File("schemas/${AstroPlannerDatabase::class.qualifiedName}/$version.json").readText(),
        ).jsonObject.getValue("database").jsonObject
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        db.use {
            for (entity in schema.getValue("entities").jsonArray) {
                val table = entity.jsonObject.getValue("tableName").jsonPrimitive.content
                val sql = entity.jsonObject.getValue("createSql").jsonPrimitive.content
                it.execSQL(sql.replace("\${TABLE_NAME}", table))
                // Indices too, as Room created them; the upgrade's check compares them.
                entity.jsonObject["indices"]?.jsonArray?.forEach { index ->
                    it.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            // Views too (from version 17), as Room created them; an upgrade drops and recreates them.
            schema["views"]?.jsonArray?.forEach { view ->
                val name = view.jsonObject.getValue("viewName").jsonPrimitive.content
                it.execSQL(view.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${VIEW_NAME}", name))
            }
            for (query in schema.getValue("setupQueries").jsonArray) it.execSQL(query.jsonPrimitive.content)
            it.version = version
            seed(it)
        }
    }
}
