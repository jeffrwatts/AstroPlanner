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
    fun version1To2DropsTheRedSpotTableAndKeepsUserData() = runTest {
        createDatabaseAtVersion(1) { db ->
            db.execSQL("INSERT INTO observing_sites VALUES ('home', 'Home', 47.6, -122.3, 50.0, 'America/Los_Angeles', 5)")
            db.execSQL("INSERT INTO object_plans (objectId, bookmarkedAtEpochMillis, updatedAtEpochMillis) VALUES ('m51', 7, 7)")
            db.execSQL("INSERT INTO red_spot VALUES (0, 92.0, '2026-09-01', 1.8)")
        }

        val migrated = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).build().also { database = it }

        assertEquals(listOf("Home"), migrated.siteDao().observeSites().first().map { it.name })
        assertEquals(listOf("m51"), migrated.userDataDao().readAll().plans.map { it.objectId })
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'red_spot'", null).use {
                assertFalse(it.moveToFirst(), "red_spot should be gone")
            }
        }
    }

    private fun createDatabaseAtVersion(version: Int, seed: (SQLiteDatabase) -> Unit) {
        val schema = Json.parseToJsonElement(
            File("schemas/${AstroPlannerDatabase::class.qualifiedName}/$version.json").readText(),
        ).jsonObject.getValue("database").jsonObject
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            for (entity in schema.getValue("entities").jsonArray) {
                val table = entity.jsonObject.getValue("tableName").jsonPrimitive.content
                db.execSQL(entity.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                // Indices too, as Room created them; the upgrade's check compares them.
                entity.jsonObject["indices"]?.jsonArray?.forEach { index ->
                    db.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            // Views too, as Room created them; an upgrade drops and recreates them.
            schema["views"]?.jsonArray?.forEach { view ->
                val name = view.jsonObject.getValue("viewName").jsonPrimitive.content
                db.execSQL(view.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${VIEW_NAME}", name))
            }
            for (query in schema.getValue("setupQueries").jsonArray) db.execSQL(query.jsonPrimitive.content)
            db.version = version
            seed(db)
        }
    }
}
