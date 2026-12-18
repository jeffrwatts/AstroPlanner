package com.jeffrwatts.astroplanner.core.database

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectEntity
import com.jeffrwatts.astroplanner.site.data.local.ObservingSiteEntity
import com.jeffrwatts.astroplanner.site.data.local.SiteDao
import com.jeffrwatts.astroplanner.site.data.local.SiteSettingsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

internal const val DATABASE_NAME = "astroplanner.db"

/**
 * Version history (schemas in `shared/schemas`):
 * 1. Deep-sky objects.
 * 2. Observing sites and site settings (new tables; automatic migration).
 */
@Database(
    entities = [DeepSkyObjectEntity::class, ObservingSiteEntity::class, SiteSettingsEntity::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@ConstructedBy(AstroPlannerDatabaseConstructor::class)
internal abstract class AstroPlannerDatabase : RoomDatabase() {
    abstract fun deepSkyObjectDao(): DeepSkyObjectDao
    abstract fun siteDao(): SiteDao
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
