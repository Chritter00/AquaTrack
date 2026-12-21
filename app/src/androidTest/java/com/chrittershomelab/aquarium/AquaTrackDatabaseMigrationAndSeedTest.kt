package com.chrittershomelab.aquarium

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chrittershomelab.aquarium.data.backup.AquaTrackBackupManager
import com.chrittershomelab.aquarium.data.backup.BackupHealthInspector
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.AquaTrackDatabase
import com.chrittershomelab.aquarium.data.local.StarterCatalogSeed
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.model.FilterMediaRating
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.reminders.ReminderScheduleCalculator
import com.chrittershomelab.aquarium.reminders.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AquaTrackDatabaseMigrationAndSeedTest {

    private val testDbName = "aquatrack-migration-test.db"

    @After
    fun cleanup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(testDbName)
    }

    @Test
    fun migration1To3AndIdempotentSeedingAndBackupRestorePreserveAllData() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(testDbName)

        // Create a real v1 SQLite database containing an existing tank, stock, water log, reminder, and verified photo
        val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(testDbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `tanks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `lengthIn` REAL NOT NULL, `widthIn` REAL NOT NULL, `heightIn` REAL NOT NULL, `gallons` REAL NOT NULL, `hasCo2` INTEGER NOT NULL, `waterType` TEXT NOT NULL, `notes` TEXT NOT NULL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `species` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `commonName` TEXT NOT NULL, `scientificName` TEXT NOT NULL, `category` TEXT NOT NULL, `adultSizeIn` REAL NOT NULL, `baseBioloadScore` REAL NOT NULL, `filtrationOffsetScore` REAL NOT NULL, `growthRate` TEXT NOT NULL, `cachedImageUri` TEXT, `photoSource` TEXT, `photoVerified` INTEGER NOT NULL)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_species_scientificName` ON `species` (`scientificName`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_species_category` ON `species` (`category`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `tank_stock` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tankId` INTEGER NOT NULL, `speciesId` INTEGER NOT NULL, `quantity` INTEGER NOT NULL, `sizeStage` TEXT NOT NULL, FOREIGN KEY(`tankId`) REFERENCES `tanks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`speciesId`) REFERENCES `species`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_tank_stock_tankId` ON `tank_stock` (`tankId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_tank_stock_speciesId` ON `tank_stock` (`speciesId`)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tank_stock_tankId_speciesId_sizeStage` ON `tank_stock` (`tankId`, `speciesId`, `sizeStage`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `water_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tankId` INTEGER NOT NULL, `timestampMillis` INTEGER NOT NULL, `ph` REAL NOT NULL, `tempF` REAL NOT NULL, `ammoniaPpm` REAL NOT NULL, `nitritePpm` REAL NOT NULL, `nitratePpm` REAL NOT NULL, `notes` TEXT NOT NULL, FOREIGN KEY(`tankId`) REFERENCES `tanks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_water_logs_tankId` ON `water_logs` (`tankId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_water_logs_timestampMillis` ON `water_logs` (`timestampMillis`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `maintenance_reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tankId` INTEGER NOT NULL, `title` TEXT NOT NULL, `type` TEXT NOT NULL, `intervalDays` INTEGER NOT NULL, `nextDueMillis` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, FOREIGN KEY(`tankId`) REFERENCES `tanks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_maintenance_reminders_tankId` ON `maintenance_reminders` (`tankId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_maintenance_reminders_nextDueMillis` ON `maintenance_reminders` (`nextDueMillis`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `maintenance_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `reminderId` INTEGER, `tankId` INTEGER NOT NULL, `title` TEXT NOT NULL, `type` TEXT NOT NULL, `completedAtMillis` INTEGER NOT NULL, `notes` TEXT NOT NULL, FOREIGN KEY(`reminderId`) REFERENCES `maintenance_reminders`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`tankId`) REFERENCES `tanks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_maintenance_logs_reminderId` ON `maintenance_logs` (`reminderId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_maintenance_logs_tankId` ON `maintenance_logs` (`tankId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_maintenance_logs_completedAtMillis` ON `maintenance_logs` (`completedAtMillis`)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(helperConfig).use { v1Helper ->
            val v1Db = v1Helper.writableDatabase
            v1Db.execSQL("INSERT INTO tanks (id, name, lengthIn, widthIn, heightIn, gallons, hasCo2, waterType, notes) VALUES (42, 'My Custom 40B', 36.0, 18.0, 16.0, 40.0, 1, 'PLANTED_FRESHWATER', 'Keep untouched')")
            v1Db.execSQL("INSERT INTO species (id, commonName, scientificName, category, adultSizeIn, baseBioloadScore, filtrationOffsetScore, growthRate, cachedImageUri, photoSource, photoVerified) VALUES (7, 'Neon Tetra', 'Paracheirodon innesi', 'FISH', 1.5, 2.2, 0.0, 'MEDIUM', 'file:///cached/neon.jpg', 'iNaturalist', 1)")
            v1Db.execSQL("INSERT INTO species (id, commonName, scientificName, category, adultSizeIn, baseBioloadScore, filtrationOffsetScore, growthRate, cachedImageUri, photoSource, photoVerified) VALUES (8, 'Anubias Nana', 'Anubias barteri', 'PLANT', 6.0, 0.0, 1.8, 'SLOW', 'file:///cached/nana.jpg', 'Wikimedia Commons', 1)")
            v1Db.execSQL("INSERT INTO tank_stock (id, tankId, speciesId, quantity, sizeStage) VALUES (100, 42, 7, 12, 'ADULT')")
            v1Db.execSQL("INSERT INTO water_logs (id, tankId, timestampMillis, ph, tempF, ammoniaPpm, nitritePpm, nitratePpm, notes) VALUES (200, 42, 1700000000000, 7.0, 76.0, 0.0, 0.0, 10.0, 'v1 log')")
            v1Db.execSQL("INSERT INTO maintenance_reminders (id, tankId, title, type, intervalDays, nextDueMillis, enabled) VALUES (300, 42, 'Weekly WC', 'WATER_CHANGE', 7, 1700500000000, 1)")
        }

        val db = Room.databaseBuilder(context, AquaTrackDatabase::class.java, testDbName)
            .addMigrations(
                AquaTrackDatabase.MIGRATION_1_2,
                AquaTrackDatabase.MIGRATION_2_3,
                AquaTrackDatabase.MIGRATION_3_4,
                AquaTrackDatabase.MIGRATION_4_5,
                AquaTrackDatabase.MIGRATION_5_6,
                AquaTrackDatabase.MIGRATION_6_7,
                AquaTrackDatabase.MIGRATION_7_8,
                AquaTrackDatabase.MIGRATION_8_9,
                AquaTrackDatabase.MIGRATION_9_10,
                AquaTrackDatabase.MIGRATION_10_11,
                AquaTrackDatabase.MIGRATION_11_12
            )
            .build()

        try {
            StarterCatalogSeed.ensureSeeded(db)
            StarterCatalogSeed.ensureSeeded(db) // Idempotent second pass

            val tanks = db.tankDao().observeAllTanks().first()
            assertEquals(1, tanks.size)
            assertEquals("My Custom 40B", tanks.first().name)
            assertEquals(42L, tanks.first().id)
            assertNull(tanks.first().sizePreset)

            val stock = db.tankStockDao().observeStockForTank(42L).first()
            assertEquals(1, stock.size)
            assertEquals(12, stock.first().stock.quantity)

            val logs = db.waterLogDao().observeLogsForTank(42L).first()
            assertEquals(1, logs.size)
            assertEquals("v1 log", logs.first().notes)
            assertNull(logs.first().ghDgh)
            assertNull(logs.first().khDkh)
            assertNull(logs.first().tdsPpm)
            assertNull(logs.first().phosphatePpm)

            // Verify v4 optional planted-tank parameters persist and coexist with migrated rows
            val plantedLogId = db.waterLogDao().insert(
                WaterLogEntity(
                    tankId = 42L,
                    timestampMillis = 1700000100000L,
                    ph = 6.8,
                    tempF = 75.5,
                    ammoniaPpm = 0.0,
                    nitritePpm = 0.0,
                    nitratePpm = 15.0,
                    notes = "Planted check",
                    ghDgh = 6.0,
                    khDkh = 3.0,
                    tdsPpm = 180.0,
                    phosphatePpm = 0.5
                )
            )
            val updatedLogs = db.waterLogDao().observeLogsForTank(42L).first()
            assertEquals(2, updatedLogs.size)
            val plantedLog = updatedLogs.first { it.id == plantedLogId }
            assertEquals(6.0, plantedLog.ghDgh!!, 0.001)
            assertEquals(3.0, plantedLog.khDkh!!, 0.001)
            assertEquals(180.0, plantedLog.tdsPpm!!, 0.001)
            assertEquals(0.5, plantedLog.phosphatePpm!!, 0.001)

            val reminders = db.maintenanceReminderDao().observeRemindersForTank(42L).first()
            assertEquals(1, reminders.size)
            assertEquals("Weekly WC", reminders.first().title)
            val (expectedHour, expectedMinute) = ReminderScheduleCalculator.extractLocalTime(1700500000000L)
            assertEquals(expectedHour, reminders.first().reminderHour)
            assertEquals(expectedMinute, reminders.first().reminderMinute)

            // Verify snooze pushes nextDueMillis forward by 24h without creating a completion log
            val originalDue = reminders.first().nextDueMillis
            val snoozed = db.maintenanceReminderDao().snoozeReminderBy(300L, 86_400_000L)
            assertNotNull(snoozed)
            assertEquals(originalDue + 86_400_000L, snoozed!!.nextDueMillis)
            assertTrue(db.maintenanceReminderDao().getAllCompletionLogs().isEmpty())

            // Verify complete + undo restores due date and removes completion log
            val completion = db.maintenanceReminderDao().markCompletedAndAdvanceWithRecord(
                reminderId = 300L,
                completedAtMillis = 1700600000000L,
                notes = "Oops"
            )
            assertNotNull(completion)
            val expectedRollover = ReminderScheduleCalculator.computeCompletedRolloverMillis(
                repeatDays = reminders.first().intervalDays,
                reminderHour = expectedHour,
                reminderMinute = expectedMinute,
                completedAtMillis = 1700600000000L
            )
            assertEquals(expectedRollover, completion!!.updatedReminder.nextDueMillis)
            assertEquals(1, db.maintenanceReminderDao().getAllCompletionLogs().size)
            val reverted = db.maintenanceReminderDao().undoCompletion(
                reminderId = 300L,
                previousNextDueMillis = completion.previousNextDueMillis,
                completionLogId = completion.completionLogId
            )
            assertNotNull(reverted)
            assertEquals(snoozed.nextDueMillis, reverted!!.nextDueMillis)
            assertTrue(db.maintenanceReminderDao().getAllCompletionLogs().isEmpty())

            // Verify v3 filtration table works and cascades properly
            db.tankFiltrationDao().insert(
                TankFiltrationEntity(
                    tankId = 42L,
                    filterType = FilterType.CANISTER,
                    mediaRating = FilterMediaRating.HEAVY,
                    label = "Canister"
                )
            )
            assertEquals(1, db.tankFiltrationDao().getFiltrationsForTank(42L).size)

            val neon = db.speciesDao().getById(7L)
            assertNotNull(neon)
            assertEquals("file:///cached/neon.jpg", neon!!.cachedImageUri)
            assertTrue(neon.photoVerified)

            // Inserting custom species triggers reactive Room Flow update
            db.speciesDao().insert(
                SpeciesEntity(
                    commonName = "Rummy Nose Rasbora",
                    scientificName = "Sawbwa resplendens",
                    category = SpeciesCategory.FISH,
                    adultSizeIn = 1.4,
                    baseBioloadScore = 1.9,
                    filtrationOffsetScore = 0.0,
                    growthRate = GrowthRate.MEDIUM
                )
            )
            val updatedList = db.speciesDao().observeAllSpecies().first()
            assertEquals(StarterCatalogSeed.starterSpecies.size + 1, updatedList.size)

            // Verify JSON Backup & Restore plus BackupHealthInspector checks
            val prefs = AppPreferences(context)
            val backupManager = AquaTrackBackupManager(
                context = context,
                database = db,
                reminderScheduler = ReminderScheduler(context),
                preferences = prefs
            )
            val exportedJson = backupManager.exportToJson()
            val importResult = backupManager.importFromJson(exportedJson, replaceExisting = true)
            assertTrue(importResult.isSuccess)
            assertEquals(1, db.tankDao().count())
            assertEquals(1, db.tankFiltrationDao().getAllFiltrations().size)
            assertEquals(2, db.waterLogDao().getAllLogs().size)

            val healthReport = BackupHealthInspector.inspect(context, db, prefs)
            assertTrue(healthReport.checks.all { it.passed })
        } finally {
            db.close()
        }
    }
}
