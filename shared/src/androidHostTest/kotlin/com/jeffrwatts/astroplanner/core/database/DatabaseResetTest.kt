package com.jeffrwatts.astroplanner.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * The reset to version 1 (ADR 0039): a file from the earlier history (up to version 18) opens as a
 * fresh install, with the preloaded site and preset setups and nothing from before.
 */
@RunWith(RobolectricTestRunner::class)
class DatabaseResetTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val file = File(context.cacheDir, "reset-test.db").also { it.delete() }
    private var database: AstroPlannerDatabase? = null

    @After
    fun cleanUp() {
        database?.close()
        file.delete()
    }

    @Test
    fun aFileFromBeforeTheResetStartsFresh() = runTest {
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL("CREATE TABLE observing_sites (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
            old.execSQL("INSERT INTO observing_sites (name) VALUES ('Backyard')")
            old.version = 18
        }

        val opened = Room.databaseBuilder<AstroPlannerDatabase>(context, file.absolutePath).astroPlannerDefaults().build()
        database = opened

        assertEquals(listOf("Mauna Kea Visitor Center"), opened.siteDao().observeSites().first().map { it.name })
        assertEquals(3, opened.equipmentDao().observeSetups().first().size)
        assertFalse(opened.objectPlanDao().observeAll().first().any())
    }
}
