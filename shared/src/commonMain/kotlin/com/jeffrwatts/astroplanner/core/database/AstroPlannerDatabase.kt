package com.jeffrwatts.astroplanner.core.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

internal const val DATABASE_NAME = "astroplanner.db"

@Database(entities = [DeepSkyObjectEntity::class], version = 1)
@ConstructedBy(AstroPlannerDatabaseConstructor::class)
internal abstract class AstroPlannerDatabase : RoomDatabase() {
    abstract fun deepSkyObjectDao(): DeepSkyObjectDao
}

// Room's compiler generates the actual implementations for each platform.
@Suppress("KotlinNoActualForExpect")
internal expect object AstroPlannerDatabaseConstructor : RoomDatabaseConstructor<AstroPlannerDatabase> {
    override fun initialize(): AstroPlannerDatabase
}

/**
 * Finishes a platform-specific builder with the settings shared by every platform: the bundled
 * SQLite driver (same SQLite version everywhere) and queries off the main thread.
 */
internal fun RoomDatabase.Builder<AstroPlannerDatabase>.buildAstroPlannerDatabase(): AstroPlannerDatabase =
    setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
