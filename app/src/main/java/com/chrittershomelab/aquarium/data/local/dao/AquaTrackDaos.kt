package com.chrittershomelab.aquarium.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceLogEntity
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.SpeciesCareCacheEntity
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.SyncTombstoneEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterChangeEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.reminders.ReminderScheduleCalculator
import kotlinx.coroutines.flow.Flow

@Dao
interface TankDao {
    @Query("SELECT * FROM tanks ORDER BY id ASC")
    fun observeAllTanks(): Flow<List<TankEntity>>

    @Query("SELECT * FROM tanks ORDER BY id ASC")
    suspend fun getAllTanks(): List<TankEntity>

    @Query("SELECT * FROM tanks WHERE id = :tankId")
    fun observeTank(tankId: Long): Flow<TankEntity?>

    @Query("SELECT * FROM tanks WHERE id = :tankId")
    suspend fun getTankById(tankId: Long): TankEntity?

    @Query("SELECT COUNT(*) FROM tanks")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tank: TankEntity): Long

    @Update
    suspend fun update(tank: TankEntity)

    @Delete
    suspend fun delete(tank: TankEntity)

    @Query("DELETE FROM tanks")
    suspend fun deleteAll()
}

@Dao
interface TankFiltrationDao {
    @Query("SELECT * FROM tank_filtrations WHERE tankId = :tankId ORDER BY id ASC")
    fun observeFiltrationsForTank(tankId: Long): Flow<List<TankFiltrationEntity>>

    @Query("SELECT * FROM tank_filtrations WHERE tankId = :tankId ORDER BY id ASC")
    suspend fun getFiltrationsForTank(tankId: Long): List<TankFiltrationEntity>

    @Query("SELECT * FROM tank_filtrations ORDER BY tankId ASC, id ASC")
    suspend fun getAllFiltrations(): List<TankFiltrationEntity>

    @Query("SELECT * FROM tank_filtrations WHERE id = :filtrationId LIMIT 1")
    suspend fun getById(filtrationId: Long): TankFiltrationEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(filtration: TankFiltrationEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(filtrations: List<TankFiltrationEntity>): List<Long>

    @Update
    suspend fun update(filtration: TankFiltrationEntity)

    @Delete
    suspend fun delete(filtration: TankFiltrationEntity)

    @Query("DELETE FROM tank_filtrations WHERE id = :filtrationId")
    suspend fun deleteById(filtrationId: Long)

    @Query("DELETE FROM tank_filtrations WHERE tankId = :tankId")
    suspend fun deleteForTank(tankId: Long)

    @Query("DELETE FROM tank_filtrations")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceForTank(tankId: Long, filtrations: List<TankFiltrationEntity>) {
        deleteForTank(tankId)
        if (filtrations.isNotEmpty()) {
            insertAll(filtrations.map { it.copy(id = 0L, tankId = tankId) })
        }
    }
}

data class SpeciesNameKey(
    val commonName: String,
    val scientificName: String
)

@Dao
interface SpeciesDao {
    @Query("SELECT * FROM species ORDER BY category ASC, commonName COLLATE NOCASE ASC")
    fun observeAllSpecies(): Flow<List<SpeciesEntity>>

    @Query("SELECT * FROM species ORDER BY id ASC")
    suspend fun getAllSpecies(): List<SpeciesEntity>

    @Query(
        """
        SELECT * FROM species
        WHERE cachedImageUri IS NULL OR TRIM(cachedImageUri) = ''
        ORDER BY id ASC
        """
    )
    suspend fun getSpeciesMissingPhotos(): List<SpeciesEntity>

    @Query("SELECT * FROM species WHERE id = :speciesId")
    suspend fun getById(speciesId: Long): SpeciesEntity?

    @Query("SELECT * FROM species WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<SpeciesEntity>

    @Query("SELECT * FROM species WHERE scientificName = :scientificName LIMIT 1")
    suspend fun getByScientificName(scientificName: String): SpeciesEntity?

    @Query(
        """
        SELECT * FROM species
        WHERE LOWER(TRIM(commonName)) = LOWER(TRIM(:commonName))
          AND LOWER(TRIM(scientificName)) = LOWER(TRIM(:scientificName))
        LIMIT 1
        """
    )
    suspend fun getByCommonAndScientificName(
        commonName: String,
        scientificName: String
    ): SpeciesEntity?

    @Query("SELECT commonName, scientificName FROM species")
    suspend fun getAllNameKeys(): List<SpeciesNameKey>

    @Query("SELECT COUNT(*) FROM species")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(species: List<SpeciesEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(species: SpeciesEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(species: SpeciesEntity): Long

    @Update
    suspend fun update(species: SpeciesEntity)

    @Query("DELETE FROM species WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>): Int

    @Query("DELETE FROM species")
    suspend fun deleteAll()

    @Query(
        """
        UPDATE species
        SET cachedImageUri = :cachedImageUri,
            photoSource = :photoSource,
            photoVerified = :photoVerified
        WHERE id = :speciesId
        """
    )
    suspend fun updatePhotoMetadata(
        speciesId: Long,
        cachedImageUri: String?,
        photoSource: String?,
        photoVerified: Boolean
    )

    @Query("UPDATE species SET photoVerified = :verified WHERE id = :speciesId")
    suspend fun setPhotoVerified(speciesId: Long, verified: Boolean)

    @Query("UPDATE species SET commonName = :newName WHERE id = :id")
    suspend fun updateCommonName(id: Long, newName: String): Int
}

@Dao
interface TankStockDao {
    @Transaction
    @Query("SELECT * FROM tank_stock WHERE tankId = :tankId ORDER BY id ASC")
    fun observeStockForTank(tankId: Long): Flow<List<TankStockWithSpecies>>

    @Query("SELECT * FROM tank_stock ORDER BY tankId ASC, id ASC")
    fun observeAllStock(): Flow<List<TankStockEntity>>

    @Query("SELECT * FROM tank_stock ORDER BY tankId ASC, id ASC")
    suspend fun getAllStock(): List<TankStockEntity>

    @Query("SELECT * FROM tank_stock WHERE id = :stockId LIMIT 1")
    suspend fun getById(stockId: Long): TankStockEntity?

    @Query(
        """
        SELECT * FROM tank_stock
        WHERE tankId = :tankId AND speciesId = :speciesId AND sizeStage = :sizeStage
        LIMIT 1
        """
    )
    suspend fun findMatchingStock(
        tankId: Long,
        speciesId: Long,
        sizeStage: SizeStage
    ): TankStockEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(stock: TankStockEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(stock: TankStockEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(stockList: List<TankStockEntity>): List<Long>

    @Update
    suspend fun update(stock: TankStockEntity)

    @Delete
    suspend fun delete(stock: TankStockEntity)

    @Query("DELETE FROM tank_stock WHERE id = :stockId")
    suspend fun deleteById(stockId: Long)

    @Query("DELETE FROM tank_stock")
    suspend fun deleteAll()

    @Transaction
    suspend fun addOrIncrementStock(
        tankId: Long,
        speciesId: Long,
        quantityDelta: Int,
        sizeStage: SizeStage
    ) {
        if (quantityDelta <= 0) return
        val existing = findMatchingStock(tankId, speciesId, sizeStage)
        if (existing != null) {
            update(existing.copy(quantity = existing.quantity + quantityDelta))
        } else {
            insert(
                TankStockEntity(
                    tankId = tankId,
                    speciesId = speciesId,
                    quantity = quantityDelta,
                    sizeStage = sizeStage
                )
            )
        }
    }
}

@Dao
interface WaterLogDao {
    @Query("SELECT * FROM water_logs WHERE tankId = :tankId ORDER BY timestampMillis DESC")
    fun observeLogsForTank(tankId: Long): Flow<List<WaterLogEntity>>

    @Query("SELECT * FROM water_logs ORDER BY tankId ASC, timestampMillis DESC")
    suspend fun getAllLogs(): List<WaterLogEntity>

    @Query("SELECT * FROM water_logs WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): WaterLogEntity?

    @Query("SELECT * FROM water_logs WHERE tankId = :tankId ORDER BY timestampMillis DESC LIMIT 1")
    fun observeLatestLogForTank(tankId: Long): Flow<WaterLogEntity?>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(log: WaterLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(logs: List<WaterLogEntity>)

    @Update
    suspend fun update(log: WaterLogEntity)

    @Delete
    suspend fun delete(log: WaterLogEntity)

    @Query("DELETE FROM water_logs")
    suspend fun deleteAll()
}

@Dao
interface WaterChangeDao {
    @Query("SELECT * FROM water_changes WHERE tankId = :tankId ORDER BY timestamp DESC")
    fun observeWaterChangesForTank(tankId: Long): Flow<List<WaterChangeEntity>>

    @Query("SELECT * FROM water_changes ORDER BY timestamp DESC")
    fun observeAllWaterChanges(): Flow<List<WaterChangeEntity>>

    @Query("SELECT * FROM water_changes WHERE tankId = :tankId ORDER BY timestamp DESC")
    suspend fun getWaterChangesForTank(tankId: Long): List<WaterChangeEntity>

    @Query("SELECT * FROM water_changes ORDER BY tankId ASC, timestamp DESC")
    suspend fun getAllWaterChanges(): List<WaterChangeEntity>

    @Query("SELECT COUNT(*) FROM water_changes")
    suspend fun countAll(): Int

    @Query("SELECT * FROM water_changes WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): WaterChangeEntity?

    @Query("SELECT * FROM water_changes WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): WaterChangeEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(change: WaterChangeEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(changes: List<WaterChangeEntity>)

    @Update
    suspend fun update(change: WaterChangeEntity)

    @Delete
    suspend fun delete(change: WaterChangeEntity)

    @Query("DELETE FROM water_changes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM water_changes")
    suspend fun deleteAll()
}

@Dao
interface MaintenanceReminderDao {
    @Query("SELECT * FROM maintenance_reminders WHERE tankId = :tankId ORDER BY nextDueMillis ASC")
    fun observeRemindersForTank(tankId: Long): Flow<List<MaintenanceReminderEntity>>

    @Query("SELECT * FROM maintenance_reminders ORDER BY nextDueMillis ASC")
    fun observeAllReminders(): Flow<List<MaintenanceReminderEntity>>

    @Query("SELECT * FROM maintenance_reminders ORDER BY id ASC")
    suspend fun getAllReminders(): List<MaintenanceReminderEntity>

    @Query("SELECT * FROM maintenance_reminders WHERE enabled = 1 ORDER BY nextDueMillis ASC")
    suspend fun getEnabledReminders(): List<MaintenanceReminderEntity>

    @Query("SELECT * FROM maintenance_reminders WHERE id = :reminderId")
    suspend fun getById(reminderId: Long): MaintenanceReminderEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(reminder: MaintenanceReminderEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(reminders: List<MaintenanceReminderEntity>)

    @Update
    suspend fun update(reminder: MaintenanceReminderEntity)

    @Delete
    suspend fun delete(reminder: MaintenanceReminderEntity)

    @Query("DELETE FROM maintenance_reminders")
    suspend fun deleteAllReminders()

    @Query("UPDATE maintenance_reminders SET enabled = :enabled, updatedAtMillis = :updatedAtMillis WHERE id = :reminderId")
    suspend fun setEnabled(
        reminderId: Long,
        enabled: Boolean,
        updatedAtMillis: Long = System.currentTimeMillis()
    )

    @Query("UPDATE maintenance_reminders SET calendarEventId = :eventId WHERE id = :reminderId")
    suspend fun updateCalendarEventId(reminderId: Long, eventId: Long?)

    @Query("SELECT * FROM maintenance_logs WHERE tankId = :tankId ORDER BY completedAtMillis DESC LIMIT 30")
    fun observeLogsForTank(tankId: Long): Flow<List<MaintenanceLogEntity>>

    @Query("SELECT * FROM maintenance_logs ORDER BY completedAtMillis DESC LIMIT 50")
    fun observeAllCompletionLogs(): Flow<List<MaintenanceLogEntity>>

    @Query("SELECT * FROM maintenance_logs ORDER BY id ASC")
    suspend fun getAllCompletionLogs(): List<MaintenanceLogEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCompletionLog(log: MaintenanceLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCompletionLogs(logs: List<MaintenanceLogEntity>)

    @Query("DELETE FROM maintenance_logs")
    suspend fun deleteAllCompletionLogs()

    @Query("DELETE FROM maintenance_logs WHERE id = :logId")
    suspend fun deleteCompletionLogById(logId: Long)

    @Transaction
    suspend fun markCompletedAndAdvance(
        reminderId: Long,
        completedAtMillis: Long,
        notes: String = ""
    ): MaintenanceReminderEntity? {
        return markCompletedAndAdvanceWithRecord(reminderId, completedAtMillis, notes)?.updatedReminder
    }

    @Transaction
    suspend fun markCompletedAndAdvanceWithRecord(
        reminderId: Long,
        completedAtMillis: Long,
        notes: String = ""
    ): ReminderCompletionResult? {
        val reminder = getById(reminderId) ?: return null
        val previousNextDueMillis = reminder.nextDueMillis
        val previousEnabled = reminder.enabled
        val isOneTime = !reminder.isRepeating || reminder.intervalDays <= 0
        if (isOneTime) {
            val logId = insertCompletionLog(
                MaintenanceLogEntity(
                    reminderId = reminder.id,
                    tankId = reminder.tankId,
                    title = reminder.title,
                    type = reminder.type,
                    completedAtMillis = completedAtMillis,
                    notes = notes
                )
            )
            delete(reminder)
            val completedSnapshot = reminder.copy(
                enabled = false,
                updatedAtMillis = maxOf(completedAtMillis, System.currentTimeMillis())
            )
            return ReminderCompletionResult(
                updatedReminder = completedSnapshot,
                previousNextDueMillis = previousNextDueMillis,
                completionLogId = logId,
                previousEnabled = previousEnabled,
                deletedReminder = reminder
            )
        }

        val nextDueMillis = ReminderScheduleCalculator.computeCompletedRolloverMillis(
            repeatInterval = reminder.repeatInterval,
            repeatUnit = reminder.repeatUnit,
            repeatDayOfWeek = reminder.repeatDayOfWeek,
            fallbackIntervalDays = reminder.intervalDays,
            reminderHour = reminder.reminderHour,
            reminderMinute = reminder.reminderMinute,
            completedAtMillis = completedAtMillis
        )
        val updatedReminder = reminder.copy(
            nextDueMillis = nextDueMillis,
            updatedAtMillis = maxOf(completedAtMillis, System.currentTimeMillis())
        )
        update(updatedReminder)
        val logId = insertCompletionLog(
            MaintenanceLogEntity(
                reminderId = reminder.id,
                tankId = reminder.tankId,
                title = reminder.title,
                type = reminder.type,
                completedAtMillis = completedAtMillis,
                notes = notes
            )
        )
        return ReminderCompletionResult(
            updatedReminder = updatedReminder,
            previousNextDueMillis = previousNextDueMillis,
            completionLogId = logId,
            previousEnabled = previousEnabled,
            deletedReminder = null
        )
    }

    @Transaction
    suspend fun snoozeReminderBy(
        reminderId: Long,
        deltaMillis: Long
    ): MaintenanceReminderEntity? {
        val reminder = getById(reminderId) ?: return null
        val updated = reminder.copy(
            nextDueMillis = reminder.nextDueMillis + deltaMillis,
            updatedAtMillis = System.currentTimeMillis()
        )
        update(updated)
        return updated
    }

    @Transaction
    suspend fun undoCompletion(
        reminderId: Long,
        previousNextDueMillis: Long,
        completionLogId: Long,
        previousEnabled: Boolean = true,
        deletedReminder: MaintenanceReminderEntity? = null
    ): MaintenanceReminderEntity? {
        deleteCompletionLogById(completionLogId)
        val existing = getById(reminderId)
        if (existing != null) {
            val reverted = existing.copy(
                nextDueMillis = previousNextDueMillis,
                enabled = previousEnabled,
                updatedAtMillis = System.currentTimeMillis()
            )
            update(reverted)
            return reverted
        }
        if (deletedReminder != null) {
            val restored = deletedReminder.copy(
                nextDueMillis = previousNextDueMillis,
                enabled = previousEnabled,
                updatedAtMillis = System.currentTimeMillis()
            )
            insert(restored)
            return restored
        }
        return null
    }
}

data class ReminderCompletionResult(
    val updatedReminder: MaintenanceReminderEntity,
    val previousNextDueMillis: Long,
    val completionLogId: Long,
    val previousEnabled: Boolean = true,
    val deletedReminder: MaintenanceReminderEntity? = null
)

@Dao
interface SpeciesCareCacheDao {
    @Query("SELECT * FROM species_care_cache ORDER BY slug ASC")
    suspend fun getAll(): List<SpeciesCareCacheEntity>

    @Query("SELECT * FROM species_care_cache WHERE slug = :slug LIMIT 1")
    suspend fun getBySlug(slug: String): SpeciesCareCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SpeciesCareCacheEntity)

    @Query("DELETE FROM species_care_cache WHERE slug = :slug")
    suspend fun deleteBySlug(slug: String)

    @Query("SELECT COUNT(*) FROM species_care_cache")
    suspend fun count(): Int
}

@Dao
interface SyncTombstoneDao {
    @Query("SELECT * FROM sync_tombstones ORDER BY updatedAt ASC")
    suspend fun getAll(): List<SyncTombstoneEntity>

    @Query("SELECT * FROM sync_tombstones WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SyncTombstoneEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tombstone: SyncTombstoneEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tombstones: List<SyncTombstoneEntity>)

    @Query("DELETE FROM sync_tombstones WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM sync_tombstones WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}
