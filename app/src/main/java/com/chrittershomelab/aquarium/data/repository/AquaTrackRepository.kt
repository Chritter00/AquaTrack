package com.chrittershomelab.aquarium.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.AquaTrackDatabase
import com.chrittershomelab.aquarium.data.local.StarterCatalogSeed
import com.chrittershomelab.aquarium.data.local.dao.ReminderCompletionResult
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceLogEntity
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.SyncTombstoneEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterChangeEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.WaterChangeVolumeRange
import com.chrittershomelab.aquarium.domain.model.FilterMediaRating
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.reminders.CalendarSyncManager
import com.chrittershomelab.aquarium.reminders.ReminderScheduleCalculator
import com.chrittershomelab.aquarium.reminders.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit

data class WaterChangeCompletionResult(
    val waterChangeId: Long,
    val updatedReminder: MaintenanceReminderEntity?,
    val previousNextDueMillis: Long?,
    val deletedReminder: MaintenanceReminderEntity? = null
)

class AquaTrackRepository(
    private val database: AquaTrackDatabase,
    private val reminderScheduler: ReminderScheduler,
    private val preferences: AppPreferences? = null,
    private val plantCareCatalogRepository: PlantCareCatalogRepository? = null,
    private val calendarSyncManager: CalendarSyncManager? = null
) {
    private val tankDao = database.tankDao()
    private val filtrationDao = database.tankFiltrationDao()
    private val speciesDao = database.speciesDao()
    private val stockDao = database.tankStockDao()
    private val waterLogDao = database.waterLogDao()
    private val waterChangeDao = database.waterChangeDao()
    private val reminderDao = database.maintenanceReminderDao()
    private val tombstoneDao = database.syncTombstoneDao()

    private suspend fun recordTombstone(
        id: String,
        type: String,
        tankId: Long,
        syncId: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        tombstoneDao.upsert(
            SyncTombstoneEntity(
                id = id,
                type = type,
                tankId = tankId.toString(),
                syncId = syncId,
                deleted = true,
                updatedAt = updatedAt
            )
        )
    }

    suspend fun ensureSeededAndScheduled() {
        val plantProfiles = runCatching {
            plantCareCatalogRepository?.loadByScientificName().orEmpty()
        }.getOrDefault(emptyMap())
        StarterCatalogSeed.ensureSeeded(
            database = database,
            plantProfilesBySci = plantProfiles
        )
        reconcileLegacyWaterChanges()
        val enabled = reminderDao.getEnabledReminders()
        reminderScheduler.syncAll(enabled)
    }

    /**
     * One-time safe backfill that migrates any legacy WATER_CHANGE maintenance completion
     * records missing a corresponding [WaterChangeEntity] entry (matching tank + time within
     * 2 minutes or deterministic syncId), so Home, Water, and Care remain consistent.
     */
    suspend fun reconcileLegacyWaterChanges(): Int = withContext(Dispatchers.IO) {
        if (preferences?.hasBackfilledLegacyWaterChanges() == true) return@withContext 0
        var insertedCount = 0
        database.withTransaction {
            val allMaintenanceLogs = reminderDao.getAllCompletionLogs()
            val legacyWcLogs = allMaintenanceLogs.filter { it.type == ReminderType.WATER_CHANGE }
            if (legacyWcLogs.isNotEmpty()) {
                val existingChanges = waterChangeDao.getAllWaterChanges().toMutableList()
                val existingSyncIds = existingChanges.map { it.syncId }.toMutableSet()
                val tombstonedSyncIds = tombstoneDao.getAll()
                    .mapNotNull { it.syncId }
                    .toSet()
                val tanksById = tankDao.getAllTanks().associateBy { it.id }
                val remindersById = reminderDao.getAllReminders().associateBy { it.id }

                val toInsert = mutableListOf<WaterChangeEntity>()
                for (log in legacyWcLogs) {
                    val tank = tanksById[log.tankId] ?: continue
                    val deterministicSyncId = "legacy_wc_maint_${log.id}"
                    if (deterministicSyncId in existingSyncIds || deterministicSyncId in tombstonedSyncIds) {
                        continue
                    }
                    val alreadyLinked = existingChanges.any { wc ->
                        wc.tankId == log.tankId &&
                            kotlin.math.abs(wc.timestamp - log.completedAtMillis) <= 120_000L
                    }
                    if (alreadyLinked) continue

                    val reminder = log.reminderId?.let { remindersById[it] }
                    val parsedPercent = parseLegacyWaterChangePercent(log.title, log.notes)
                        ?: reminder?.let { WaterChangeVolumeRange.resolveTargetPercent(it) }
                        ?: 25
                    val percent = parsedPercent.coerceIn(1, 100)
                    val rawGallons = if (tank.gallons > 0.0) tank.gallons * (percent / 100.0) else 0.0
                    val roundedGallons = if (rawGallons > 0.0) {
                        (kotlin.math.round(rawGallons * 10.0) / 10.0).coerceAtLeast(0.1)
                    } else {
                        0.0
                    }

                    val entity = WaterChangeEntity(
                        syncId = deterministicSyncId,
                        tankId = log.tankId,
                        timestamp = log.completedAtMillis,
                        percentChanged = percent,
                        gallonsChanged = roundedGallons,
                        additives = "",
                        notes = log.notes.trim(),
                        reminderId = log.reminderId
                    )
                    toInsert += entity
                    existingChanges += entity
                    existingSyncIds += deterministicSyncId
                }

                if (toInsert.isNotEmpty()) {
                    waterChangeDao.insertAll(toInsert)
                    insertedCount = toInsert.size
                }
            }
        }
        preferences?.setBackfilledLegacyWaterChanges(true)
        insertedCount
    }

    private fun parseLegacyWaterChangePercent(title: String, notes: String): Int? {
        val percentRegex = Regex("""(\d{1,3})\s*%""")
        val fromTitle = percentRegex.find(title)
            ?.groupValues?.getOrNull(1)
            ?.toIntOrNull()
            ?.takeIf { it in 1..100 }
        if (fromTitle != null) return fromTitle
        return percentRegex.find(notes)
            ?.groupValues?.getOrNull(1)
            ?.toIntOrNull()
            ?.takeIf { it in 1..100 }
    }

    // Tanks
    fun observeAllTanks(): Flow<List<TankEntity>> = tankDao.observeAllTanks()

    fun observeTank(tankId: Long): Flow<TankEntity?> = tankDao.observeTank(tankId)

    suspend fun getAllTanks(): List<TankEntity> = tankDao.getAllTanks()

    suspend fun getTotalTankCount(): Int = tankDao.count()

    suspend fun getTotalWaterChangeCount(): Int = waterChangeDao.countAll()

    suspend fun saveTank(tank: TankEntity): Long {
        return if (tank.id == 0L) {
            tankDao.insert(tank)
        } else {
            tankDao.update(tank)
            tank.id
        }
    }

    suspend fun saveTankWithFiltrations(
        tank: TankEntity,
        filtrations: List<TankFiltrationEntity>
    ): Long {
        val savedTankId = saveTank(tank)
        filtrationDao.replaceForTank(savedTankId, filtrations)
        return savedTankId
    }

    suspend fun deleteTank(tank: TankEntity) {
        val now = System.currentTimeMillis()
        val tankReminders = reminderDao.observeRemindersForTank(tank.id).first()
        tankReminders.forEach { reminderScheduler.cancelReminder(it.id) }
        val filtrations = filtrationDao.getFiltrationsForTank(tank.id)
        val stockList = stockDao.getAllStock().filter { it.tankId == tank.id }
        val waterLogs = waterLogDao.getAllLogs().filter { it.tankId == tank.id }
        val tombstones = mutableListOf(
            SyncTombstoneEntity(
                id = "tank_${tank.id}",
                type = "tank",
                tankId = tank.id.toString(),
                deleted = true,
                updatedAt = now
            )
        )
        tankReminders.forEach {
            tombstones.add(SyncTombstoneEntity("reminder_${it.id}", "maintenance_reminder", tank.id.toString(), null, true, now))
        }
        filtrations.forEach {
            tombstones.add(SyncTombstoneEntity("filtration_${it.id}", "tank_filtration", tank.id.toString(), null, true, now))
        }
        stockList.forEach {
            tombstones.add(SyncTombstoneEntity("stock_${it.id}", "tank_stock", tank.id.toString(), null, true, now))
        }
        waterLogs.forEach {
            tombstones.add(SyncTombstoneEntity("water_log_${it.id}", "water_log", tank.id.toString(), it.syncId, true, now))
        }
        tombstoneDao.upsertAll(tombstones)
        tankDao.delete(tank)
    }

    // Filtration
    fun observeFiltrationsForTank(tankId: Long): Flow<List<TankFiltrationEntity>> =
        filtrationDao.observeFiltrationsForTank(tankId)

    suspend fun getFiltrationsForTank(tankId: Long): List<TankFiltrationEntity> =
        filtrationDao.getFiltrationsForTank(tankId)

    suspend fun addFiltration(
        tankId: Long,
        filterType: FilterType,
        mediaRating: FilterMediaRating = FilterMediaRating.STANDARD,
        label: String = "",
        enabled: Boolean = true,
        catalogId: String? = null,
        loadedGph: Double? = null,
        emptyGph: Double? = null,
        maxGal: Double? = null,
        bioScore: Double? = null,
        mediaBaskets: Int = 1,
        wattage: Double? = null,
        hasMechanical: Boolean = true,
        hasBiological: Boolean = true,
        hasChemical: Boolean = false,
        externalWaterVolumeGal: Double = 0.0
    ): Long {
        return filtrationDao.insert(
            TankFiltrationEntity(
                tankId = tankId,
                filterType = filterType,
                mediaRating = mediaRating,
                label = label.trim(),
                enabled = enabled,
                catalogId = catalogId,
                loadedGph = loadedGph,
                emptyGph = emptyGph,
                maxGal = maxGal,
                bioScore = bioScore,
                mediaBaskets = mediaBaskets,
                wattage = wattage,
                hasMechanical = hasMechanical,
                hasBiological = hasBiological,
                hasChemical = hasChemical,
                externalWaterVolumeGal = externalWaterVolumeGal.coerceAtLeast(0.0)
            )
        )
    }

    suspend fun updateFiltration(filtration: TankFiltrationEntity) {
        filtrationDao.update(filtration)
    }

    suspend fun deleteFiltration(filtrationId: Long) {
        val existing = filtrationDao.getById(filtrationId)
        if (existing != null) {
            recordTombstone("filtration_${existing.id}", "tank_filtration", existing.tankId)
        }
        filtrationDao.deleteById(filtrationId)
    }

    suspend fun replaceFiltrationsForTank(tankId: Long, filtrations: List<TankFiltrationEntity>) {
        filtrationDao.replaceForTank(tankId, filtrations)
    }

    // Species & Stock
    fun observeAllSpecies(): Flow<List<SpeciesEntity>> = speciesDao.observeAllSpecies()

    suspend fun getSpeciesById(speciesId: Long): SpeciesEntity? = speciesDao.getById(speciesId)

    suspend fun addCustomSpecies(species: SpeciesEntity): Long {
        val trimmedCommon = species.commonName.trim()
        val trimmedScientific = species.scientificName.trim()
        val existing = speciesDao.getByCommonAndScientificName(trimmedCommon, trimmedScientific)
        return if (existing != null) {
            speciesDao.update(
                existing.copy(
                    commonName = trimmedCommon,
                    scientificName = trimmedScientific,
                    category = species.category,
                    adultSizeIn = species.adultSizeIn,
                    baseBioloadScore = species.baseBioloadScore,
                    filtrationOffsetScore = species.filtrationOffsetScore,
                    growthRate = species.growthRate,
                    tempMinF = species.tempMinF ?: existing.tempMinF,
                    tempMaxF = species.tempMaxF ?: existing.tempMaxF,
                    phMin = species.phMin ?: existing.phMin,
                    phMax = species.phMax ?: existing.phMax,
                    ghMin = species.ghMin ?: existing.ghMin,
                    ghMax = species.ghMax ?: existing.ghMax,
                    khMin = species.khMin ?: existing.khMin,
                    khMax = species.khMax ?: existing.khMax
                )
            )
            existing.id
        } else {
            speciesDao.insert(
                species.copy(
                    commonName = trimmedCommon,
                    scientificName = trimmedScientific
                )
            )
        }
    }

    suspend fun renameSpecies(id: Long, newName: String): Result<String> {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Common name cannot be blank."))
        }
        val current = speciesDao.getById(id)
            ?: return Result.failure(IllegalStateException("Species entry no longer exists."))
        if (trimmed == current.commonName) {
            return Result.success(trimmed)
        }
        val duplicate = speciesDao.getByCommonAndScientificName(trimmed, current.scientificName)
        if (duplicate != null && duplicate.id != id) {
            return Result.failure(
                IllegalArgumentException(
                    "Another '${current.scientificName}' entry is already named '$trimmed'."
                )
            )
        }
        return try {
            speciesDao.updateCommonName(id, trimmed)
            Result.success(trimmed)
        } catch (_: SQLiteConstraintException) {
            Result.failure(
                IllegalArgumentException(
                    "Another '${current.scientificName}' entry is already named '$trimmed'."
                )
            )
        }
    }

    suspend fun deleteSpeciesByIds(ids: List<Long>, photosDir: File? = null): Int {
        val uniqueIds = ids.distinct()
        if (uniqueIds.isEmpty()) return 0

        val (toDelete, deletedCount, remainingSpecies) = database.withTransaction {
            val fetched = uniqueIds.chunked(DELETE_CHUNK_SIZE).flatMap { speciesDao.getByIds(it) }
            if (fetched.isEmpty()) {
                return@withTransaction Triple(emptyList<SpeciesEntity>(), 0, emptyList<SpeciesEntity>())
            }
            val now = System.currentTimeMillis()
            tombstoneDao.upsertAll(
                fetched.map {
                    SyncTombstoneEntity(
                        id = "species_${it.id}",
                        type = "species",
                        tankId = "0",
                        deleted = true,
                        updatedAt = now
                    )
                }
            )
            val removed = uniqueIds.chunked(DELETE_CHUNK_SIZE).sumOf { speciesDao.deleteByIds(it) }
            val remaining = if (photosDir != null) speciesDao.getAllSpecies() else emptyList()
            Triple(fetched, removed, remaining)
        }

        if (deletedCount > 0 && photosDir != null) {
            withContext(Dispatchers.IO) {
                cleanupOrphanedSpeciesPhotos(
                    deletedSpecies = toDelete,
                    remainingSpecies = remainingSpecies,
                    photosDir = photosDir
                )
            }
        }
        return deletedCount
    }

    fun observeAllStock(): Flow<List<TankStockEntity>> = stockDao.observeAllStock()

    fun observeStockForTank(tankId: Long): Flow<List<TankStockWithSpecies>> =
        stockDao.observeStockForTank(tankId)

    suspend fun addSpeciesToTank(
        tankId: Long,
        speciesId: Long,
        quantity: Int,
        sizeStage: SizeStage
    ) {
        stockDao.addOrIncrementStock(
            tankId = tankId,
            speciesId = speciesId,
            quantityDelta = quantity,
            sizeStage = sizeStage
        )
    }

    suspend fun updateStockQuantity(stock: TankStockEntity, newQuantity: Int) {
        if (newQuantity <= 0) {
            recordTombstone("stock_${stock.id}", "tank_stock", stock.tankId)
            stockDao.delete(stock)
        } else {
            tombstoneDao.deleteById("stock_${stock.id}")
            stockDao.update(stock.copy(quantity = newQuantity))
        }
    }

    suspend fun removeStock(stockId: Long) {
        val existing = stockDao.getById(stockId)
        if (existing != null) {
            recordTombstone("stock_${existing.id}", "tank_stock", existing.tankId)
        }
        stockDao.deleteById(stockId)
    }

    // Water Logs
    fun observeWaterLogsForTank(tankId: Long): Flow<List<WaterLogEntity>> =
        waterLogDao.observeLogsForTank(tankId)

    fun observeLatestWaterLog(tankId: Long): Flow<WaterLogEntity?> =
        waterLogDao.observeLatestLogForTank(tankId)

    suspend fun addWaterLog(log: WaterLogEntity): Long = waterLogDao.insert(log)

    suspend fun updateWaterLog(log: WaterLogEntity) = waterLogDao.update(log)

    suspend fun deleteWaterLog(log: WaterLogEntity) {
        recordTombstone("water_log_${log.id}", "water_log", log.tankId, syncId = log.syncId)
        waterLogDao.delete(log)
    }

    // Water Changes (single source of truth shared across Home, Water, and Care)
    fun observeWaterChangesForTank(tankId: Long): Flow<List<WaterChangeEntity>> =
        waterChangeDao.observeWaterChangesForTank(tankId)

    fun observeAllWaterChanges(): Flow<List<WaterChangeEntity>> =
        waterChangeDao.observeAllWaterChanges()

    suspend fun getWaterChangesForTank(tankId: Long): List<WaterChangeEntity> =
        waterChangeDao.getWaterChangesForTank(tankId)

    suspend fun addWaterChange(change: WaterChangeEntity): Long = waterChangeDao.insert(change)

    suspend fun updateWaterChange(change: WaterChangeEntity) = waterChangeDao.update(change)

    suspend fun deleteWaterChange(change: WaterChangeEntity) {
        recordTombstone("water_change_${change.id}", "water_change", change.tankId, syncId = change.syncId)
        waterChangeDao.delete(change)
    }

    /**
     * Atomically inserts a [WaterChangeEntity] and, when [reminderId] is provided, advances
     * that reminder's nextDueMillis in the same Room transaction WITHOUT creating a duplicate
     * [MaintenanceLogEntity] row.
     */
    suspend fun logWaterChangeAndOptionallyAdvanceReminder(
        tankId: Long,
        timestamp: Long,
        percentChanged: Int,
        gallonsChanged: Double,
        additives: String,
        notes: String,
        reminderId: Long? = null
    ): WaterChangeCompletionResult {
        val cleanPercent = percentChanged.coerceIn(1, 100)
        val cleanGallons = gallonsChanged.coerceAtLeast(0.0)
        val cleanAdditives = additives.trim()
        val cleanNotes = notes.trim()
        val previousEventId = reminderId?.let { reminderDao.getById(it)?.calendarEventId }

        val txResult = database.withTransaction {
            val targetReminder = reminderId?.let { reminderDao.getById(it) }
            val wcId = waterChangeDao.insert(
                WaterChangeEntity(
                    tankId = tankId,
                    timestamp = timestamp,
                    percentChanged = cleanPercent,
                    gallonsChanged = cleanGallons,
                    additives = cleanAdditives,
                    notes = cleanNotes,
                    reminderId = targetReminder?.id
                )
            )

            var updatedReminder: MaintenanceReminderEntity? = null
            var previousNextDueMillis: Long? = null
            var deletedReminder: MaintenanceReminderEntity? = null
            if (targetReminder != null) {
                previousNextDueMillis = targetReminder.nextDueMillis
                val isOneTime = !targetReminder.isRepeating || targetReminder.intervalDays <= 0
                if (isOneTime) {
                    deletedReminder = targetReminder
                    updatedReminder = targetReminder.copy(
                        enabled = false,
                        updatedAtMillis = maxOf(timestamp, System.currentTimeMillis())
                    )
                    reminderDao.delete(targetReminder)
                } else {
                    val nextDueMillis = ReminderScheduleCalculator.computeCompletedRolloverMillis(
                        repeatInterval = targetReminder.repeatInterval,
                        repeatUnit = targetReminder.repeatUnit,
                        repeatDayOfWeek = targetReminder.repeatDayOfWeek,
                        fallbackIntervalDays = targetReminder.intervalDays,
                        reminderHour = targetReminder.reminderHour,
                        reminderMinute = targetReminder.reminderMinute,
                        completedAtMillis = timestamp
                    )
                    val updated = targetReminder.copy(
                        nextDueMillis = nextDueMillis,
                        updatedAtMillis = maxOf(timestamp, System.currentTimeMillis())
                    )
                    reminderDao.update(updated)
                    updatedReminder = updated
                }
            }

            WaterChangeCompletionResult(
                waterChangeId = wcId,
                updatedReminder = updatedReminder,
                previousNextDueMillis = previousNextDueMillis,
                deletedReminder = deletedReminder
            )
        }

        // Persist last-used additives per tank for pre-selection next time
        preferences?.setLastWaterChangeAdditives(tankId, cleanAdditives)

        // Update notification schedule and calendar outside the DB transaction
        txResult.updatedReminder?.let { updated ->
            if (txResult.deletedReminder != null) {
                reminderScheduler.cancelReminder(updated.id)
                recordTombstone("reminder_${updated.id}", "maintenance_reminder", updated.tankId)
            } else {
                reminderScheduler.clearNotification(updated.id)
                reminderScheduler.scheduleReminder(updated)
            }

            val syncManager = calendarSyncManager
            if (syncManager != null) {
                val tankName = tankDao.getTankById(updated.tankId)?.name.orEmpty()
                val summary = buildString {
                    append("$cleanPercent% (${"%.1f".format(cleanGallons)} gal)")
                    if (cleanAdditives.isNotBlank()) append(" • $cleanAdditives")
                    if (cleanNotes.isNotBlank()) append(" • $cleanNotes")
                }
                if (previousEventId != null) {
                    syncManager.markEventCompleted(
                        eventId = previousEventId,
                        title = updated.title,
                        tankName = tankName,
                        completedAtMillis = timestamp,
                        notes = summary
                    )
                }
                if (txResult.deletedReminder == null && updated.enabled) {
                    val nextEventId = syncManager.upsertEvent(
                        reminder = updated.copy(calendarEventId = null),
                        tankName = tankName,
                        notes = buildCalendarNotes(updated),
                        forceInsert = true
                    )
                    if (nextEventId != previousEventId) {
                        reminderDao.updateCalendarEventId(updated.id, nextEventId)
                    }
                } else if (txResult.deletedReminder == null && previousEventId != null) {
                    reminderDao.updateCalendarEventId(updated.id, null)
                }
            }
        }

        return txResult
    }

    suspend fun undoWaterChangeCompletion(
        waterChangeId: Long,
        reminderId: Long?,
        previousNextDueMillis: Long?,
        previousEnabled: Boolean = true,
        deletedReminder: MaintenanceReminderEntity? = null
    ): MaintenanceReminderEntity? {
        val currentEventId = reminderId?.let { reminderDao.getById(it)?.calendarEventId }
        val existingChange = waterChangeDao.getById(waterChangeId)
        val reverted = database.withTransaction {
            if (existingChange != null) {
                recordTombstone("water_change_${existingChange.id}", "water_change", existingChange.tankId, syncId = existingChange.syncId)
                waterChangeDao.delete(existingChange)
            } else {
                waterChangeDao.deleteById(waterChangeId)
            }

            if (reminderId != null && previousNextDueMillis != null) {
                val reminder = reminderDao.getById(reminderId)
                if (reminder != null) {
                    val restored = reminder.copy(
                        nextDueMillis = previousNextDueMillis,
                        enabled = previousEnabled,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    reminderDao.update(restored)
                    return@withTransaction restored
                } else if (deletedReminder != null) {
                    tombstoneDao.deleteById("reminder_${deletedReminder.id}")
                    val restored = deletedReminder.copy(
                        nextDueMillis = previousNextDueMillis,
                        enabled = previousEnabled,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    reminderDao.insert(restored)
                    return@withTransaction restored
                }
            }
            null
        }

        if (reverted != null) {
            reminderScheduler.scheduleReminder(reverted)
            val syncManager = calendarSyncManager
            if (syncManager != null) {
                if (currentEventId != null) {
                    syncManager.deleteEvent(currentEventId)
                }
                if (reverted.enabled) {
                    val tankName = tankDao.getTankById(reverted.tankId)?.name.orEmpty()
                    val newEventId = syncManager.upsertEvent(
                        reminder = reverted.copy(calendarEventId = null),
                        tankName = tankName,
                        notes = buildCalendarNotes(reverted),
                        forceInsert = true
                    )
                    reminderDao.updateCalendarEventId(reverted.id, newEventId)
                } else if (currentEventId != null) {
                    reminderDao.updateCalendarEventId(reverted.id, null)
                }
            }
        }
        return reverted
    }

    // Reminders & Completion Logs
    fun observeRemindersForTank(tankId: Long): Flow<List<MaintenanceReminderEntity>> =
        reminderDao.observeRemindersForTank(tankId)

    fun observeAllReminders(): Flow<List<MaintenanceReminderEntity>> =
        reminderDao.observeAllReminders()

    fun observeMaintenanceLogsForTank(tankId: Long): Flow<List<MaintenanceLogEntity>> =
        reminderDao.observeLogsForTank(tankId)

    fun observeAllMaintenanceLogs(): Flow<List<MaintenanceLogEntity>> =
        reminderDao.observeAllCompletionLogs()

    suspend fun createOrUpdateReminder(
        id: Long = 0L,
        tankId: Long,
        title: String,
        type: ReminderType,
        intervalDays: Int,
        dueInDays: Int? = null,
        reminderHour: Int = ReminderScheduleCalculator.DEFAULT_REMINDER_HOUR,
        reminderMinute: Int = ReminderScheduleCalculator.DEFAULT_REMINDER_MINUTE,
        enabled: Boolean = true,
        waterChangeMinPercent: Int? = null,
        waterChangeMaxPercent: Int? = null,
        adjustForNitrates: Boolean = false,
        startDateMillis: Long? = null,
        isRepeating: Boolean = true,
        repeatInterval: Int = 1,
        repeatUnit: String = ReminderScheduleCalculator.REPEAT_UNIT_DAYS,
        repeatDayOfWeek: Int? = null
    ): Long {
        val normalizedUnit = ReminderScheduleCalculator.normalizeRepeatUnit(repeatUnit)
        val safeRepeatInterval = repeatInterval.coerceAtLeast(1)
        val safeDayOfWeek = if (isRepeating && normalizedUnit == ReminderScheduleCalculator.REPEAT_UNIT_WEEKS) {
            repeatDayOfWeek?.takeIf { it in 1..7 }
        } else {
            null
        }
        val safeInterval = if (isRepeating) {
            if (intervalDays > 0) intervalDays else ReminderScheduleCalculator.computeEffectiveIntervalDays(
                isRepeating = true,
                repeatInterval = safeRepeatInterval,
                repeatUnit = normalizedUnit
            )
        } else {
            0
        }
        val resolvedTitle = title.trim().ifEmpty { type.displayName }
        val safeHour = reminderHour.coerceIn(0, 23)
        val safeMinute = reminderMinute.coerceIn(0, 59)
        val now = System.currentTimeMillis()
        val existing = if (id > 0L) reminderDao.getById(id) else null
        val resolvedStartDate = when {
            startDateMillis != null -> ReminderScheduleCalculator.computeFromStartDate(
                startDateMillis = startDateMillis,
                reminderHour = safeHour,
                reminderMinute = safeMinute
            )
            dueInDays != null -> ReminderScheduleCalculator.computeNextDueMillis(
                dueInDays = dueInDays,
                reminderHour = safeHour,
                reminderMinute = safeMinute
            )
            existing != null -> existing.startDateMillis ?: ReminderScheduleCalculator.applyTimeToExistingDate(
                existingDueMillis = existing.nextDueMillis,
                reminderHour = safeHour,
                reminderMinute = safeMinute
            )
            else -> ReminderScheduleCalculator.computeNextDueMillis(
                dueInDays = if (isRepeating) safeInterval.coerceAtLeast(1) else 0,
                reminderHour = safeHour,
                reminderMinute = safeMinute
            )
        }
        val computedDueFromSchedule = ReminderScheduleCalculator.computeInitialNextDueMillis(
            startDateMillis = resolvedStartDate,
            reminderHour = safeHour,
            reminderMinute = safeMinute,
            isRepeating = isRepeating,
            repeatUnit = normalizedUnit,
            repeatDayOfWeek = safeDayOfWeek
        )
        val nextDue = when {
            startDateMillis != null -> {
                val existingStartNormalized = existing?.startDateMillis?.let {
                    ReminderScheduleCalculator.computeFromStartDate(it, existing.reminderHour, existing.reminderMinute)
                }
                if (existing != null &&
                    existingStartNormalized == resolvedStartDate &&
                    existing.reminderHour == safeHour &&
                    existing.reminderMinute == safeMinute &&
                    existing.isRepeating == isRepeating &&
                    existing.repeatUnit == normalizedUnit &&
                    existing.repeatDayOfWeek == safeDayOfWeek &&
                    existing.repeatInterval == safeRepeatInterval
                ) {
                    existing.nextDueMillis
                } else {
                    computedDueFromSchedule
                }
            }
            dueInDays != null -> computedDueFromSchedule
            existing != null &&
                existing.reminderHour == safeHour &&
                existing.reminderMinute == safeMinute &&
                existing.isRepeating == isRepeating &&
                existing.repeatUnit == normalizedUnit &&
                existing.repeatDayOfWeek == safeDayOfWeek -> existing.nextDueMillis
            existing != null -> ReminderScheduleCalculator.applyTimeToExistingDate(
                existingDueMillis = existing.nextDueMillis,
                reminderHour = safeHour,
                reminderMinute = safeMinute
            )
            else -> computedDueFromSchedule
        }

        val normalizedMin: Int?
        val normalizedMax: Int?
        val normalizedAdjust: Boolean
        if (type == ReminderType.WATER_CHANGE) {
            val rawMin = waterChangeMinPercent?.coerceIn(1, 100)
            val rawMax = waterChangeMaxPercent?.coerceIn(1, 100)
            when {
                rawMin != null && rawMax != null -> {
                    normalizedMin = minOf(rawMin, rawMax)
                    normalizedMax = maxOf(rawMin, rawMax)
                }
                rawMin != null -> {
                    normalizedMin = rawMin
                    normalizedMax = rawMin
                }
                rawMax != null -> {
                    normalizedMin = rawMax
                    normalizedMax = rawMax
                }
                else -> {
                    normalizedMin = null
                    normalizedMax = null
                }
            }
            normalizedAdjust = adjustForNitrates
        } else {
            normalizedMin = null
            normalizedMax = null
            normalizedAdjust = false
        }

        val entity = MaintenanceReminderEntity(
            id = id,
            tankId = tankId,
            title = resolvedTitle,
            type = type,
            intervalDays = safeInterval,
            nextDueMillis = nextDue,
            enabled = enabled,
            reminderHour = safeHour,
            reminderMinute = safeMinute,
            waterChangeMinPercent = normalizedMin,
            waterChangeMaxPercent = normalizedMax,
            adjustForNitrates = normalizedAdjust,
            calendarEventId = existing?.calendarEventId,
            startDateMillis = resolvedStartDate,
            updatedAtMillis = now,
            isRepeating = isRepeating,
            repeatInterval = safeRepeatInterval,
            repeatUnit = normalizedUnit,
            repeatDayOfWeek = safeDayOfWeek
        )
        val savedId = if (id == 0L) {
            reminderDao.insert(entity)
        } else {
            reminderDao.update(entity)
            id
        }
        val saved = entity.copy(id = savedId)
        reminderScheduler.clearNotification(saved.id)
        reminderScheduler.scheduleReminder(saved)
        syncReminderCalendarState(saved)
        return saved.id
    }

    suspend fun toggleReminderEnabled(reminder: MaintenanceReminderEntity, enabled: Boolean) {
        val now = System.currentTimeMillis()
        val updated = reminder.copy(enabled = enabled, updatedAtMillis = now)
        reminderDao.setEnabled(reminder.id, enabled, updatedAtMillis = now)
        reminderScheduler.scheduleReminder(updated)
        syncReminderCalendarState(updated)
    }

    suspend fun deleteReminder(reminder: MaintenanceReminderEntity) {
        if (reminder.calendarEventId != null) {
            calendarSyncManager?.deleteEvent(reminder.calendarEventId)
        }
        recordTombstone("reminder_${reminder.id}", "maintenance_reminder", reminder.tankId)
        reminderDao.delete(reminder)
        reminderScheduler.cancelReminder(reminder.id)
    }

    suspend fun markReminderComplete(
        reminderId: Long,
        notes: String = "",
        completedAtMillis: Long = System.currentTimeMillis()
    ): MaintenanceReminderEntity? {
        return markReminderCompleteWithUndo(
            reminderId = reminderId,
            notes = notes,
            completedAtMillis = completedAtMillis
        )?.updatedReminder
    }

    suspend fun markReminderCompleteWithUndo(
        reminderId: Long,
        notes: String = "",
        completedAtMillis: Long = System.currentTimeMillis()
    ): ReminderCompletionResult? {
        val trimmedNotes = notes.trim()
        val previousEventId = reminderDao.getById(reminderId)?.calendarEventId
        val result = reminderDao.markCompletedAndAdvanceWithRecord(
            reminderId = reminderId,
            completedAtMillis = completedAtMillis,
            notes = trimmedNotes
        )
        if (result != null) {
            if (result.deletedReminder != null) {
                reminderScheduler.cancelReminder(reminderId)
                recordTombstone("reminder_$reminderId", "maintenance_reminder", result.deletedReminder.tankId)
            } else {
                reminderScheduler.clearNotification(reminderId)
                reminderScheduler.scheduleReminder(result.updatedReminder)
            }

            val syncManager = calendarSyncManager
            if (syncManager != null) {
                val tankName = tankDao.getTankById(result.updatedReminder.tankId)?.name.orEmpty()
                if (previousEventId != null) {
                    syncManager.markEventCompleted(
                        eventId = previousEventId,
                        title = result.updatedReminder.title,
                        tankName = tankName,
                        completedAtMillis = completedAtMillis,
                        notes = trimmedNotes
                    )
                }
                if (result.deletedReminder == null && result.updatedReminder.enabled) {
                    val nextEventId = syncManager.upsertEvent(
                        reminder = result.updatedReminder.copy(calendarEventId = null),
                        tankName = tankName,
                        notes = buildCalendarNotes(result.updatedReminder),
                        forceInsert = true
                    )
                    if (nextEventId != previousEventId) {
                        reminderDao.updateCalendarEventId(result.updatedReminder.id, nextEventId)
                    }
                } else if (result.deletedReminder == null && previousEventId != null) {
                    reminderDao.updateCalendarEventId(result.updatedReminder.id, null)
                }
            }
        }
        return result
    }

    suspend fun snoozeReminder(
        reminderId: Long,
        durationMillis: Long = TimeUnit.DAYS.toMillis(1)
    ): MaintenanceReminderEntity? {
        val updated = reminderDao.snoozeReminderBy(reminderId, durationMillis)
        if (updated != null) {
            reminderScheduler.clearNotification(reminderId)
            reminderScheduler.scheduleReminder(updated)
            syncReminderCalendarState(updated)
        }
        return updated
    }

    suspend fun undoReminderCompletion(
        reminderId: Long,
        previousNextDueMillis: Long,
        completionLogId: Long,
        previousEnabled: Boolean = true,
        deletedReminder: MaintenanceReminderEntity? = null
    ): MaintenanceReminderEntity? {
        val currentEventId = reminderDao.getById(reminderId)?.calendarEventId
        if (deletedReminder != null) {
            tombstoneDao.deleteById("reminder_${deletedReminder.id}")
        }
        val reverted = reminderDao.undoCompletion(
            reminderId = reminderId,
            previousNextDueMillis = previousNextDueMillis,
            completionLogId = completionLogId,
            previousEnabled = previousEnabled,
            deletedReminder = deletedReminder
        )
        if (reverted != null) {
            reminderScheduler.scheduleReminder(reverted)
            val syncManager = calendarSyncManager
            if (syncManager != null) {
                if (currentEventId != null) {
                    syncManager.deleteEvent(currentEventId)
                }
                if (reverted.enabled) {
                    val tankName = tankDao.getTankById(reverted.tankId)?.name.orEmpty()
                    val newEventId = syncManager.upsertEvent(
                        reminder = reverted.copy(calendarEventId = null),
                        tankName = tankName,
                        notes = buildCalendarNotes(reverted),
                        forceInsert = true
                    )
                    reminderDao.updateCalendarEventId(reverted.id, newEventId)
                } else if (currentEventId != null) {
                    reminderDao.updateCalendarEventId(reverted.id, null)
                }
            }
        }
        return reverted
    }

    /**
     * Ensures every enabled reminder is upserted into the currently selected calendar.
     * When [replaceExistingEvents] is true (for example, after switching target calendars),
     * previously synced events are deleted first and re-inserted into the new calendar.
     */
    suspend fun syncAllEnabledRemindersToCalendar(replaceExistingEvents: Boolean = false): Int {
        val syncManager = calendarSyncManager ?: return 0
        if (replaceExistingEvents) {
            val allReminders = reminderDao.getAllReminders()
            for (reminder in allReminders) {
                if (reminder.calendarEventId != null) {
                    syncManager.deleteEvent(reminder.calendarEventId)
                    reminderDao.updateCalendarEventId(reminder.id, null)
                }
            }
        }

        val tankNamesById = tankDao.getAllTanks().associate { it.id to it.name }
        val enabledReminders = reminderDao.getEnabledReminders()
        var syncedCount = 0
        for (reminder in enabledReminders) {
            val effectiveReminder = if (replaceExistingEvents) {
                reminder.copy(calendarEventId = null)
            } else {
                reminder
            }
            val eventId = syncManager.upsertEvent(
                reminder = effectiveReminder,
                tankName = tankNamesById[reminder.tankId].orEmpty(),
                notes = buildCalendarNotes(effectiveReminder),
                forceInsert = replaceExistingEvents
            )
            if (eventId != null) {
                if (eventId != reminder.calendarEventId || replaceExistingEvents) {
                    reminderDao.updateCalendarEventId(reminder.id, eventId)
                }
                syncedCount++
            }
        }
        return syncedCount
    }

    private suspend fun syncReminderCalendarState(reminder: MaintenanceReminderEntity) {
        val syncManager = calendarSyncManager ?: return
        if (reminder.enabled) {
            val tankName = tankDao.getTankById(reminder.tankId)?.name.orEmpty()
            val eventId = syncManager.upsertEvent(
                reminder = reminder,
                tankName = tankName,
                notes = buildCalendarNotes(reminder)
            )
            if (eventId != null && eventId != reminder.calendarEventId) {
                reminderDao.updateCalendarEventId(reminder.id, eventId)
            }
        } else if (reminder.calendarEventId != null) {
            syncManager.deleteEvent(reminder.calendarEventId)
            reminderDao.updateCalendarEventId(reminder.id, null)
        }
    }

    private fun buildCalendarNotes(reminder: MaintenanceReminderEntity): String {
        val repeatSummary = ReminderScheduleCalculator.formatRepeatSummary(
            isRepeating = reminder.isRepeating,
            repeatInterval = reminder.repeatInterval,
            repeatUnit = reminder.repeatUnit,
            repeatDayOfWeek = reminder.repeatDayOfWeek,
            intervalDays = reminder.intervalDays
        )
        val parts = mutableListOf(repeatSummary)
        if (reminder.type == ReminderType.WATER_CHANGE) {
            val rangeLabel = WaterChangeVolumeRange.resolve(reminder).format()
            val adjustTag = if (reminder.adjustForNitrates) " (NO₃-scaled)" else ""
            parts += "Target water change: $rangeLabel$adjustTag"
        }
        return parts.joinToString("\n")
    }

    companion object {
        private const val DELETE_CHUNK_SIZE = 500

        /**
         * Deletes cached species photo files inside [photosDir] that belonged to [deletedSpecies]
         * and are no longer referenced by any entry in [remainingSpecies].
         */
        internal fun cleanupOrphanedSpeciesPhotos(
            deletedSpecies: List<SpeciesEntity>,
            remainingSpecies: List<SpeciesEntity>,
            photosDir: File
        ): Int {
            if (deletedSpecies.isEmpty() || !photosDir.isDirectory) return 0

            val referencedFileNames = remainingSpecies
                .mapNotNull { extractPhotoFileName(it.cachedImageUri) }
                .toHashSet()

            val candidateFileNames = linkedSetOf<String>()
            val deletedPrefixes = deletedSpecies.map { "species_${it.id}_" }

            for (species in deletedSpecies) {
                val fileName = extractPhotoFileName(species.cachedImageUri)
                if (fileName != null && fileName !in referencedFileNames) {
                    candidateFileNames += fileName
                }
            }

            photosDir.listFiles()?.forEach { file ->
                if (
                    file.isFile &&
                    deletedPrefixes.any { file.name.startsWith(it) } &&
                    file.name !in referencedFileNames
                ) {
                    candidateFileNames += file.name
                }
            }

            var removedFiles = 0
            val canonicalPhotosDir = runCatching { photosDir.canonicalFile }.getOrNull()
            for (fileName in candidateFileNames) {
                val file = File(photosDir, fileName)
                val isInsidePhotosDir = canonicalPhotosDir == null ||
                    runCatching { file.canonicalFile.parentFile == canonicalPhotosDir }.getOrDefault(false)
                if (isInsidePhotosDir && file.exists() && file.isFile) {
                    if (runCatching { file.delete() }.getOrDefault(false)) {
                        removedFiles++
                    }
                }
            }
            return removedFiles
        }

        internal fun extractPhotoFileName(cachedImageUri: String?): String? {
            if (cachedImageUri.isNullOrBlank()) return null
            val rawPath = runCatching {
                val parsed = URI(cachedImageUri)
                when {
                    parsed.scheme.equals("file", ignoreCase = true) -> parsed.path
                    parsed.scheme == null -> cachedImageUri
                    else -> parsed.path
                }
            }.getOrNull() ?: cachedImageUri
            val normalized = rawPath.substringBefore('?').substringBefore('#')
            val fileName = normalized.substringAfterLast('/').substringAfterLast('\\').trim()
            return fileName.takeIf { it.isNotEmpty() && it != "." && it != ".." }
        }
    }
}
