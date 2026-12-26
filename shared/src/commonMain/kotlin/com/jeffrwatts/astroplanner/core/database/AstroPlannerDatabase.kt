package com.jeffrwatts.astroplanner.core.database

import com.jeffrwatts.astroplanner.photometry.data.local.ComparisonStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryDao
import com.jeffrwatts.astroplanner.photometry.data.local.AddedVariableEntity
import com.jeffrwatts.astroplanner.photometry.data.local.VariableListInfoEntity
import com.jeffrwatts.astroplanner.photometry.data.local.VariableStarDao
import com.jeffrwatts.astroplanner.photometry.data.local.PreparedComparisonStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PreparedStarDao
import com.jeffrwatts.astroplanner.photometry.data.local.PreparedStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.VariableStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryTargetEntity
import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectEntity
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectEntity
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentDao
import com.jeffrwatts.astroplanner.hidden.data.local.HiddenObjectDao
import com.jeffrwatts.astroplanner.hidden.data.local.HiddenObjectEntity
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSettingsEntity
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSetupEntity
import com.jeffrwatts.astroplanner.equipment.data.local.insertPresetEquipment
import com.jeffrwatts.astroplanner.site.data.local.ObservingSiteEntity
import com.jeffrwatts.astroplanner.image.data.local.ObjectImageDao
import com.jeffrwatts.astroplanner.image.data.local.ObjectImageEntity
import com.jeffrwatts.astroplanner.jupiter.data.local.RedSpotDao
import com.jeffrwatts.astroplanner.jupiter.data.local.RedSpotEntity
import com.jeffrwatts.astroplanner.mylist.data.local.MyListDao
import com.jeffrwatts.astroplanner.mylist.data.local.MyListItemEntity
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesDao
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesEntity
import com.jeffrwatts.astroplanner.site.data.local.SiteDao
import com.jeffrwatts.astroplanner.site.data.local.SiteSettingsEntity
import com.jeffrwatts.astroplanner.site.data.local.insertPreloadedSites
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

internal const val DATABASE_NAME = "astroplanner.db"

/**
 * Version history (schemas in `shared/schemas`):
 * 1. Deep-sky objects.
 * 2. Observing sites and site settings (new tables; automatic migration), with the preloaded
 *    sites inserted.
 * 3. Object photos (new table; automatic migration).
 * 4. Equipment setups and the selection (new tables; automatic migration), with the preset
 *    setups inserted.
 * 5. Observing preferences (new table; automatic migration). No row until the user changes a
 *    preference; the repository supplies defaults.
 * 6. The Great Red Spot's position (new table; automatic migration). No row until the first
 *    successful fetch; the repository supplies the built-in default.
 * 7. Objects the user looked up and saved (new table; automatic migration).
 * 8. Catalog v2's designations, aliases, catalogs, size and image frame on deep-sky objects (new
 *    columns; automatic migration). Empty until the next catalog refresh fills them.
 * 9. Objects the user hid from their lists (new table; automatic migration). Empty until the
 *    user hides one.
 * 10. My list: saved objects and framings (new table; automatic migration). Empty until the user
 *     saves one.
 * 11. Photometry targets and their comparison stars (new tables; automatic migration). Empty until
 *     the first refresh fills them.
 * 12. The searchable variable list, the variables the user added, and which list release is cached
 *     (new tables; automatic migration). Empty until the list is downloaded or a star is added.
 * 13. What the backend prepared for added list stars: their AAVSO chart and comparison stars
 *     (backend ADR 0008).
 */
@Database(
    entities = [
        DeepSkyObjectEntity::class, ObservingSiteEntity::class, SiteSettingsEntity::class, ObjectImageEntity::class,
        EquipmentSetupEntity::class, EquipmentSettingsEntity::class, ObservingPreferencesEntity::class,
        RedSpotEntity::class, CustomObjectEntity::class, HiddenObjectEntity::class, MyListItemEntity::class,
        PhotometryTargetEntity::class, ComparisonStarEntity::class,
        VariableStarEntity::class, AddedVariableEntity::class, VariableListInfoEntity::class,
        PreparedStarEntity::class, PreparedComparisonStarEntity::class,
    ],
    version = 13,
    autoMigrations = [
        AutoMigration(from = 1, to = 2, spec = Migration1To2::class),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = Migration3To4::class),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13),
    ],
)
@ConstructedBy(AstroPlannerDatabaseConstructor::class)
internal abstract class AstroPlannerDatabase : RoomDatabase() {
    abstract fun deepSkyObjectDao(): DeepSkyObjectDao
    abstract fun siteDao(): SiteDao
    abstract fun objectImageDao(): ObjectImageDao
    abstract fun equipmentDao(): EquipmentDao
    abstract fun observingPreferencesDao(): ObservingPreferencesDao
    abstract fun redSpotDao(): RedSpotDao
    abstract fun customObjectDao(): CustomObjectDao
    abstract fun hiddenObjectDao(): HiddenObjectDao
    abstract fun myListDao(): MyListDao
    abstract fun photometryDao(): PhotometryDao
    abstract fun variableStarDao(): VariableStarDao

    abstract fun preparedStarDao(): PreparedStarDao
}

/** Upgrades from version 1 get the preloaded sites that a new install gets in [PreloadDefaults]. */
internal class Migration1To2 : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) = insertPreloadedSites(connection)
}

/** Upgrades from version 3 get the preset equipment that a new install gets in [PreloadDefaults]. */
internal class Migration3To4 : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) = insertPresetEquipment(connection)
}

/** Inserts the preloaded sites and preset equipment when the database file is first created. */
internal object PreloadDefaults : RoomDatabase.Callback() {
    override fun onCreate(connection: SQLiteConnection) {
        insertPreloadedSites(connection)
        insertPresetEquipment(connection)
    }
}

// Room's compiler generates the actual implementations for each platform.
@Suppress("KotlinNoActualForExpect")
internal expect object AstroPlannerDatabaseConstructor : RoomDatabaseConstructor<AstroPlannerDatabase> {
    override fun initialize(): AstroPlannerDatabase
}

/**
 * Finishes a platform-specific builder with the settings shared by every platform: the bundled
 * SQLite driver (same SQLite version everywhere), queries off the main thread, and the
 * preloaded sites and preset equipment on a new install.
 */
internal fun RoomDatabase.Builder<AstroPlannerDatabase>.buildAstroPlannerDatabase(): AstroPlannerDatabase =
    setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addCallback(PreloadDefaults)
        .build()
