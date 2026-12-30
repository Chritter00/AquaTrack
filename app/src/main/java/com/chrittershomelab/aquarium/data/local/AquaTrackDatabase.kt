package com.chrittershomelab.aquarium.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.chrittershomelab.aquarium.data.local.dao.MaintenanceReminderDao
import com.chrittershomelab.aquarium.data.local.dao.SpeciesCareCacheDao
import com.chrittershomelab.aquarium.data.local.dao.SpeciesDao
import com.chrittershomelab.aquarium.data.local.dao.SyncTombstoneDao
import com.chrittershomelab.aquarium.data.local.dao.TankDao
import com.chrittershomelab.aquarium.data.local.dao.TankFiltrationDao
import com.chrittershomelab.aquarium.data.local.dao.TankStockDao
import com.chrittershomelab.aquarium.data.local.dao.WaterChangeDao
import com.chrittershomelab.aquarium.data.local.dao.WaterLogDao
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceLogEntity
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.SpeciesCareCacheEntity
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.SyncTombstoneEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterChangeEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.model.TankStage
import com.chrittershomelab.aquarium.reminders.ReminderScheduleCalculator
import java.time.ZoneId
import java.util.UUID

@Database(
    entities = [
        TankEntity::class,
        TankFiltrationEntity::class,
        SpeciesEntity::class,
        TankStockEntity::class,
        WaterLogEntity::class,
        WaterChangeEntity::class,
        MaintenanceReminderEntity::class,
        MaintenanceLogEntity::class,
        SpeciesCareCacheEntity::class,
        SyncTombstoneEntity::class
    ],
    version = 25,
    exportSchema = true
)
@TypeConverters(AquaTrackConverters::class)
abstract class AquaTrackDatabase : RoomDatabase() {
    abstract fun tankDao(): TankDao
    abstract fun tankFiltrationDao(): TankFiltrationDao
    abstract fun speciesDao(): SpeciesDao
    abstract fun tankStockDao(): TankStockDao
    abstract fun waterLogDao(): WaterLogDao
    abstract fun waterChangeDao(): WaterChangeDao
    abstract fun maintenanceReminderDao(): MaintenanceReminderDao
    abstract fun speciesCareCacheDao(): SpeciesCareCacheDao
    abstract fun syncTombstoneDao(): SyncTombstoneDao

    companion object {
        const val DATABASE_NAME = "aquatrack.db"
        const val SCHEMA_VERSION = 25

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS `index_species_scientificName`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_species_scientificName` ON `species` (`scientificName`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_species_commonName_scientificName` ON `species` (`commonName`, `scientificName`)"
                )

                // Normalize v1 starter rows whose common/variety names changed in v2 without
                // disturbing row IDs, tank_stock foreign keys, or cached/verified photo metadata.
                db.execSQL(
                    """
                    UPDATE species
                    SET commonName = 'Panda Cory'
                    WHERE commonName = 'Panda Corydoras'
                      AND scientificName = 'Corydoras panda'
                      AND NOT EXISTS (
                        SELECT 1 FROM species s2
                        WHERE s2.commonName = 'Panda Cory' AND s2.scientificName = 'Corydoras panda'
                      )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE species
                    SET commonName = 'Betta'
                    WHERE commonName = 'Siamese Fighting Fish (Betta)'
                      AND scientificName = 'Betta splendens'
                      AND NOT EXISTS (
                        SELECT 1 FROM species s2
                        WHERE s2.commonName = 'Betta' AND s2.scientificName = 'Betta splendens'
                      )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE species
                    SET commonName = 'Otocinclus'
                    WHERE commonName = 'Otocinclus Catfish'
                      AND scientificName = 'Otocinclus vittatus'
                      AND NOT EXISTS (
                        SELECT 1 FROM species s2
                        WHERE s2.commonName = 'Otocinclus' AND s2.scientificName = 'Otocinclus vittatus'
                      )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE species
                    SET commonName = 'Nerite Snail'
                    WHERE commonName = 'Zebra Nerite Snail'
                      AND scientificName = 'Neritina natalensis'
                      AND NOT EXISTS (
                        SELECT 1 FROM species s2
                        WHERE s2.commonName = 'Nerite Snail' AND s2.scientificName = 'Neritina natalensis'
                      )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE species
                    SET scientificName = 'Anubias barteri var. nana'
                    WHERE commonName = 'Anubias Nana'
                      AND scientificName = 'Anubias barteri'
                      AND NOT EXISTS (
                        SELECT 1 FROM species s2
                        WHERE s2.commonName = 'Anubias Nana' AND s2.scientificName = 'Anubias barteri var. nana'
                      )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tanks` ADD COLUMN `sizePreset` TEXT DEFAULT NULL")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tank_filtrations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tankId` INTEGER NOT NULL,
                        `filterType` TEXT NOT NULL,
                        `mediaRating` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        FOREIGN KEY(`tankId`) REFERENCES `tanks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_tank_filtrations_tankId` ON `tank_filtrations` (`tankId`)"
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `water_logs` ADD COLUMN `ghDgh` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `water_logs` ADD COLUMN `khDkh` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `water_logs` ADD COLUMN `tdsPpm` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `water_logs` ADD COLUMN `phosphatePpm` REAL DEFAULT NULL")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tank_filtrations` ADD COLUMN `catalogId` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `tank_filtrations` ADD COLUMN `loadedGph` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `tank_filtrations` ADD COLUMN `emptyGph` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `tank_filtrations` ADD COLUMN `maxGal` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `tank_filtrations` ADD COLUMN `bioScore` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `tank_filtrations` ADD COLUMN `mediaBaskets` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `tank_filtrations` ADD COLUMN `wattage` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `tank_filtrations` ADD COLUMN `hasMechanical` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `tank_filtrations` ADD COLUMN `hasBiological` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `tank_filtrations` ADD COLUMN `hasChemical` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `species` ADD COLUMN `tempMinF` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `tempMaxF` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `phMin` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `phMax` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `ghMin` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `ghMax` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `khMin` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `khMax` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `tdsMin` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `tdsMax` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `maxNitratePpm` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `lightDemand` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `co2Required` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `feedingType` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `no3Demand` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `po4Demand` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `kDemand` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `feDemand` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `traceDemand` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `targetNo3Min` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `targetNo3Max` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `targetPo4Min` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `targetPo4Max` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `targetKMin` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `targetKMax` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `isFloater` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `species` ADD COLUMN `isEpiphyte` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `reminderHour` INTEGER NOT NULL DEFAULT ${ReminderScheduleCalculator.DEFAULT_REMINDER_HOUR}"
                )
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `reminderMinute` INTEGER NOT NULL DEFAULT ${ReminderScheduleCalculator.DEFAULT_REMINDER_MINUTE}"
                )
                val zoneId = ZoneId.systemDefault()
                db.query("SELECT `id`, `nextDueMillis` FROM `maintenance_reminders`").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val nextDueMillis = cursor.getLong(1)
                        val (hour, minute) = ReminderScheduleCalculator.extractLocalTime(
                            epochMillis = nextDueMillis,
                            zoneId = zoneId
                        )
                        db.execSQL(
                            "UPDATE `maintenance_reminders` SET `reminderHour` = ?, `reminderMinute` = ? WHERE `id` = ?",
                            arrayOf<Any>(hour, minute, id)
                        )
                    }
                }
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `tank_filtrations` ADD COLUMN `externalWaterVolumeGal` REAL NOT NULL DEFAULT 0.0"
                )
                val backfills = mapOf(
                    "fluval_107" to 0.7,
                    "fluval_207" to 0.9,
                    "fluval_307" to 1.3,
                    "fluval_407" to 1.7,
                    "fluval_fx2" to 2.0,
                    "fluval_fx4" to 3.5,
                    "fluval_fx6" to 5.0,
                    "eheim_classic_150" to 0.4,
                    "eheim_classic_250" to 0.7,
                    "eheim_classic_350" to 0.9,
                    "eheim_classic_600" to 1.2,
                    "oase_biomaster_250" to 0.8,
                    "oase_biomaster_350" to 1.1,
                    "oase_biomaster_600" to 1.3,
                    "oase_biomaster_850" to 1.5,
                    "aquaclear_20" to 0.25,
                    "aquaclear_30" to 0.25,
                    "aquaclear_50" to 0.5,
                    "aquaclear_70" to 0.75,
                    "aquaclear_110" to 1.0,
                    "seachem_tidal_35" to 0.25,
                    "seachem_tidal_55" to 0.5,
                    "seachem_tidal_75" to 0.85,
                    "seachem_tidal_110" to 1.0,
                    "generic_sump_20" to 10.0,
                    "generic_sump_40" to 20.0
                )
                backfills.forEach { (catalogId, volumeGal) ->
                    db.execSQL(
                        "UPDATE `tank_filtrations` SET `externalWaterVolumeGal` = ? WHERE LOWER(`catalogId`) = ?",
                        arrayOf<Any>(volumeGal, catalogId)
                    )
                }
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `waterChangeMinPercent` INTEGER DEFAULT NULL"
                )
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `waterChangeMaxPercent` INTEGER DEFAULT NULL"
                )
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `adjustForNitrates` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_9_10: Migration = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `calendarEventId` INTEGER DEFAULT NULL"
                )
            }
        }

        val MIGRATION_10_11: Migration = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `isWalstadMethod` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_11_12: Migration = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `water_logs` ADD COLUMN `updatedAtMillis` INTEGER DEFAULT NULL"
                )
            }
        }

        val MIGRATION_12_13: Migration = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `photoFileName` TEXT DEFAULT NULL"
                )
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `photoPanX` REAL NOT NULL DEFAULT 0.0"
                )
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `photoPanY` REAL NOT NULL DEFAULT 0.0"
                )
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `photoZoom` REAL NOT NULL DEFAULT 1.0"
                )
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `photoRotationDeg` REAL NOT NULL DEFAULT 0.0"
                )
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `photoUpdatedAt` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `lightHoursPerDay` REAL NOT NULL DEFAULT 8.0"
                )
            }
        }

        val MIGRATION_13_14: Migration = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `species_care_cache` (
                        `slug` TEXT NOT NULL,
                        `scientificName` TEXT NOT NULL,
                        `commonNames` TEXT NOT NULL DEFAULT '',
                        `rawJson` TEXT NOT NULL,
                        `sourceUrl` TEXT NOT NULL,
                        `maxLengthCm` REAL DEFAULT NULL,
                        `tempMinC` REAL DEFAULT NULL,
                        `tempMaxC` REAL DEFAULT NULL,
                        `phMin` REAL DEFAULT NULL,
                        `phMax` REAL DEFAULT NULL,
                        `diet` TEXT DEFAULT NULL,
                        `breedingSummary` TEXT DEFAULT NULL,
                        `tankGallons` TEXT DEFAULT NULL,
                        `groupOf` INTEGER DEFAULT NULL,
                        `iucnStatus` TEXT DEFAULT NULL,
                        `lede` TEXT DEFAULT NULL,
                        `fetchedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`slug`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_species_care_cache_scientificName` ON `species_care_cache` (`scientificName`)"
                )
            }
        }

        val MIGRATION_14_15: Migration = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `isPlanted` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    UPDATE `tanks` SET `isPlanted` = 1
                    WHERE `hasCo2` = 1
                       OR `isWalstadMethod` = 1
                       OR `waterType` = 'PLANTED_FRESHWATER'
                       OR `id` IN (
                           SELECT ts.`tankId` FROM `tank_stock` ts
                           INNER JOIN `species` s ON s.`id` = ts.`speciesId`
                           WHERE s.`category` = 'PLANT'
                       )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_15_16: Migration = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    UPDATE `tanks`
                    SET `waterType` = 'FRESHWATER',
                        `isPlanted` = 1
                    WHERE `waterType` = 'PLANTED_FRESHWATER'
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_16_17: Migration = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Deduplicate "Albino Bronze Cory" (Osteogaster aenea) into canonical
                // "Albino Cory" (Corydoras aeneus) while preserving all tank_stock rows.
                val canonicalId = db.query(
                    "SELECT `id` FROM `species` WHERE `commonName` = ? AND `scientificName` = ? LIMIT 1",
                    arrayOf("Albino Cory", "Corydoras aeneus")
                ).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getLong(0) else null
                }

                val duplicateId = db.query(
                    "SELECT `id` FROM `species` WHERE `commonName` = ? AND `scientificName` = ? LIMIT 1",
                    arrayOf("Albino Bronze Cory", "Osteogaster aenea")
                ).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getLong(0) else null
                }

                if (duplicateId != null) {
                    if (canonicalId != null && canonicalId != duplicateId) {
                        // Sum quantities where the same tank & sizeStage already reference both rows
                        db.execSQL(
                            """
                            UPDATE `tank_stock`
                            SET `quantity` = `quantity` + COALESCE((
                                SELECT dup.`quantity` FROM `tank_stock` dup
                                WHERE dup.`tankId` = `tank_stock`.`tankId`
                                  AND dup.`speciesId` = ?
                                  AND dup.`sizeStage` = `tank_stock`.`sizeStage`
                            ), 0)
                            WHERE `speciesId` = ?
                              AND EXISTS (
                                SELECT 1 FROM `tank_stock` dup
                                WHERE dup.`tankId` = `tank_stock`.`tankId`
                                  AND dup.`speciesId` = ?
                                  AND dup.`sizeStage` = `tank_stock`.`sizeStage`
                              )
                            """.trimIndent(),
                            arrayOf(duplicateId, canonicalId, duplicateId)
                        )
                        // Remove collided duplicate stock rows now merged into canonical row
                        db.execSQL(
                            """
                            DELETE FROM `tank_stock`
                            WHERE `speciesId` = ?
                              AND EXISTS (
                                SELECT 1 FROM `tank_stock` canon
                                WHERE canon.`tankId` = `tank_stock`.`tankId`
                                  AND canon.`speciesId` = ?
                                  AND canon.`sizeStage` = `tank_stock`.`sizeStage`
                              )
                            """.trimIndent(),
                            arrayOf(duplicateId, canonicalId)
                        )
                        // Repoint any remaining stock rows to canonical species ID
                        db.execSQL(
                            "UPDATE `tank_stock` SET `speciesId` = ? WHERE `speciesId` = ?",
                            arrayOf(canonicalId, duplicateId)
                        )
                        // Delete duplicate species row
                        db.execSQL(
                            "DELETE FROM `species` WHERE `id` = ?",
                            arrayOf(duplicateId)
                        )
                    } else if (canonicalId == null) {
                        // Preserve ID and foreign keys by renaming in place
                        db.execSQL(
                            """
                            UPDATE `species`
                            SET `commonName` = 'Albino Cory',
                                `scientificName` = 'Corydoras aeneus'
                            WHERE `id` = ?
                            """.trimIndent(),
                            arrayOf(duplicateId)
                        )
                    }
                }
            }
        }

        val MIGRATION_17_18: Migration = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `water_logs` ADD COLUMN `syncId` TEXT NOT NULL DEFAULT ''"
                )

                val idsToBackfill = mutableListOf<Long>()
                db.query(
                    "SELECT `id` FROM `water_logs` WHERE `syncId` IS NULL OR `syncId` = ''"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        idsToBackfill.add(cursor.getLong(0))
                    }
                }

                for (rowId in idsToBackfill) {
                    db.execSQL(
                        "UPDATE `water_logs` SET `syncId` = ? WHERE `id` = ?",
                        arrayOf<Any>(UUID.randomUUID().toString(), rowId)
                    )
                }

                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_water_logs_syncId` ON `water_logs` (`syncId`)"
                )
            }
        }

        val MIGRATION_18_19: Migration = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_tombstones` (
                        `id` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `tankId` TEXT NOT NULL,
                        `syncId` TEXT,
                        `deleted` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sync_tombstones_type` ON `sync_tombstones` (`type`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sync_tombstones_updatedAt` ON `sync_tombstones` (`updatedAt`)"
                )
            }
        }

        val MIGRATION_19_20: Migration = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `isPublicShowcase` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_20_21: Migration = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `water_changes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `syncId` TEXT NOT NULL,
                        `tankId` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `percentChanged` INTEGER NOT NULL,
                        `gallonsChanged` REAL NOT NULL,
                        `additives` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        FOREIGN KEY(`tankId`) REFERENCES `tanks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_water_changes_tankId` ON `water_changes` (`tankId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_water_changes_timestamp` ON `water_changes` (`timestamp`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_water_changes_syncId` ON `water_changes` (`syncId`)"
                )
            }
        }

        val MIGRATION_21_22: Migration = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `startDateMillis` INTEGER DEFAULT NULL"
                )
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `updatedAtMillis` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE `maintenance_reminders` SET `startDateMillis` = `nextDueMillis` WHERE `startDateMillis` IS NULL"
                )
            }
        }

        val MIGRATION_22_23: Migration = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `water_changes` ADD COLUMN `reminderId` INTEGER DEFAULT NULL"
                )
            }
        }

        val MIGRATION_23_24: Migration = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `isRepeating` INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `repeatInterval` INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `repeatUnit` TEXT NOT NULL DEFAULT 'DAYS'"
                )
                db.execSQL(
                    "ALTER TABLE `maintenance_reminders` ADD COLUMN `repeatDayOfWeek` INTEGER DEFAULT NULL"
                )
                // Backfill existing rows cleanly from intervalDays
                db.execSQL(
                    """
                    UPDATE `maintenance_reminders`
                    SET `isRepeating` = CASE WHEN `intervalDays` <= 0 THEN 0 ELSE 1 END,
                        `repeatUnit` = CASE WHEN `intervalDays` > 0 AND `intervalDays` % 7 = 0 THEN 'WEEKS' ELSE 'DAYS' END,
                        `repeatInterval` = CASE
                            WHEN `intervalDays` <= 0 THEN 1
                            WHEN `intervalDays` % 7 = 0 THEN `intervalDays` / 7
                            ELSE `intervalDays`
                        END
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_24_25: Migration = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `tankStage` TEXT NOT NULL DEFAULT 'ESTABLISHED'"
                )
                db.execSQL(
                    "ALTER TABLE `tanks` ADD COLUMN `cyclingStartedAt` INTEGER DEFAULT NULL"
                )
                // Migrate legacy "Stage: ..." lines out of free-text Equipment / Notes
                val updates = mutableListOf<Triple<Long, String, String>>()
                db.query("SELECT `id`, `notes` FROM `tanks`").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val rawNotes = cursor.getString(1) ?: ""
                        val (parsedStage, cleanedNotes) = TankStage.parseLegacyStageFromNotes(rawNotes)
                        if (parsedStage != null) {
                            updates.add(Triple(id, parsedStage.name, cleanedNotes))
                        }
                    }
                }
                for ((id, stageName, cleanedNotes) in updates) {
                    db.execSQL(
                        "UPDATE `tanks` SET `tankStage` = ?, `notes` = ? WHERE `id` = ?",
                        arrayOf<Any>(stageName, cleanedNotes, id)
                    )
                }
            }
        }

        @Volatile
        private var instance: AquaTrackDatabase? = null

        fun getInstance(context: Context): AquaTrackDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AquaTrackDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17,
                        MIGRATION_17_18,
                        MIGRATION_18_19,
                        MIGRATION_19_20,
                        MIGRATION_20_21,
                        MIGRATION_21_22,
                        MIGRATION_22_23,
                        MIGRATION_23_24,
                        MIGRATION_24_25
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
