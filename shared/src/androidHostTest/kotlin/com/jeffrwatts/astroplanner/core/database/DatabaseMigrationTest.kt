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

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build()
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

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build()
        database = migrated

        assertEquals(listOf("Home"), migrated.siteDao().observeSites().first().map { it.name })
        assertNull(migrated.objectImageDao().observe("m31").first())
    }

    @Test
    fun version3To4KeepsSitesAndAddsThePresetEquipment() = runTest {
        createDatabaseAtVersion(3) { db ->
            db.execSQL("INSERT INTO observing_sites (name, latitudeDegrees, longitudeDegrees, elevationMeters, timeZoneId) VALUES ('Home', 47.6, -122.3, 50.0, 'America/Los_Angeles')")
        }

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build()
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

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build()
        database = migrated

        assertEquals(listOf("Mine"), migrated.equipmentDao().observeSetups().first().map { it.name })
        assertNull(migrated.observingPreferencesDao().observe().first())
    }

    @Test
    fun version5To6KeepsPreferencesAndAddsAnEmptyRedSpotTable() = runTest {
        createDatabaseAtVersion(5) { db ->
            db.execSQL("INSERT INTO observing_preferences (id, minimumAltitudeDegrees) VALUES (0, 35.0)")
        }

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build()
        database = migrated

        assertEquals(35.0, migrated.observingPreferencesDao().observe().first()?.minimumAltitudeDegrees)
        assertNull(migrated.redSpotDao().observe().first())
    }

    @Test
    fun version7To8KeepsCatalogObjectsWithEmptyNewColumns() = runTest {
        createDatabaseAtVersion(7) { db ->
            db.execSQL("INSERT INTO deep_sky_objects VALUES ('m31', 'Andromeda Galaxy', 0.712, 41.27, 'galaxy', 'Spiral', 'Andromeda')")
        }

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build()
        database = migrated

        val m31 = migrated.deepSkyObjectDao().observeAll().first().single()
        assertEquals("Andromeda Galaxy", m31.displayName)
        assertEquals("", m31.designations)
        assertNull(m31.frameArcmin, "filled by the next catalog refresh")
    }

    @Test
    fun version8To9KeepsSavedObjectsAndAddsAnEmptyHiddenTable() = runTest {
        createDatabaseAtVersion(8) { db ->
            db.execSQL("INSERT INTO observing_preferences (id, minimumAltitudeDegrees) VALUES (0, 25.0)")
        }

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build()
        database = migrated

        assertEquals(25.0, migrated.observingPreferencesDao().observe().first()?.minimumAltitudeDegrees)
        assertEquals(emptyList(), migrated.hiddenObjectDao().observeAll().first())
    }

    @Test
    fun version9To10KeepsHiddenObjectsAndAddsAnEmptyMyList() = runTest {
        createDatabaseAtVersion(9) { db ->
            db.execSQL("INSERT INTO hidden_objects (objectId, hiddenAtEpochMillis) VALUES ('m40', 1)")
        }

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build()
        database = migrated

        assertEquals(listOf("m40"), migrated.hiddenObjectDao().observeAll().first().map { it.objectId })
        assertEquals(emptyList(), migrated.myListDao().observeAll().first())
    }

    @Test
    fun version10To11KeepsMyListAndAddsEmptyPhotometryTables() = runTest {
        createDatabaseAtVersion(10) { db ->
            db.execSQL("INSERT INTO hidden_objects (objectId, hiddenAtEpochMillis) VALUES ('m40', 1)")
        }

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build()
        database = migrated

        assertEquals(listOf("m40"), migrated.hiddenObjectDao().observeAll().first().map { it.objectId })
        assertEquals(emptyList(), migrated.photometryDao().observeTargets().first())
        assertEquals(emptyList(), migrated.photometryDao().observeComparisonStars("sa98").first())
    }

    @Test
    fun version11To12KeepsPhotometryTargetsAndAddsEmptyVariableTables() = runTest {
        createDatabaseAtVersion(11) { db ->
            db.execSQL(
                "INSERT INTO photometry_targets (targetId, displayName, kind, raHours, decDegrees, frameArcmin, chartId, position) " +
                    "VALUES ('sa98', 'SA 98', 'standard_field', 6.87, -0.3, 30, 'X1', 0)",
            )
        }

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build()
        database = migrated

        assertEquals(listOf("sa98"), migrated.photometryDao().observeTargets().first().map { it.targetId })
        assertEquals(0, migrated.variableStarDao().count())
        assertEquals(emptyList(), migrated.variableStarDao().observeAddedIds().first())
        assertEquals(null, migrated.variableStarDao().info())
    }

    @Test
    fun version12To13KeepsAddedStarsAndAddsEmptyPreparedTables() = runTest {
        createDatabaseAtVersion(12) { db ->
            db.execSQL("INSERT INTO added_variables (starId, addedAtEpochMillis) VALUES ('vsx7', 1)")
        }

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build()
        database = migrated

        assertEquals(listOf("vsx7"), migrated.variableStarDao().observeAddedIds().first())
        assertEquals(emptyList(), migrated.preparedStarDao().stars())
        assertEquals(emptyList(), migrated.preparedStarDao().observeComparisonStars("vsx7").first())
    }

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
            for (query in schema.getValue("setupQueries").jsonArray) it.execSQL(query.jsonPrimitive.content)
            it.version = version
            seed(it)
        }
    }
}
