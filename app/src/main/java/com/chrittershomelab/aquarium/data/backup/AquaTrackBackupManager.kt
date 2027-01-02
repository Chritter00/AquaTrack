package com.chrittershomelab.aquarium.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.AquaTrackDatabase
import com.chrittershomelab.aquarium.data.local.StarterCatalogSeed
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceLogEntity
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterChangeEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.model.Co2Requirement
import com.chrittershomelab.aquarium.domain.model.DemandLevel
import com.chrittershomelab.aquarium.domain.model.FilterMediaRating
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.LightDemand
import com.chrittershomelab.aquarium.domain.model.PlantFeedingType
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.WaterType
import com.chrittershomelab.aquarium.reminders.ReminderScheduleCalculator
import com.chrittershomelab.aquarium.reminders.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File

data class BackupImportSummary(
    val tanksImported: Int,
    val filtrationsImported: Int,
    val speciesAddedOrUpdated: Int,
    val stockItemsImported: Int,
    val waterLogsImported: Int,
    val waterChangesImported: Int = 0,
    val remindersImported: Int,
    val maintenanceLogsImported: Int
)

/**
 * Portable JSON backup & restore for all user aquarium data:
 * tanks, filtration setups, species (including plants & custom entries),
 * tank stock, water chemistry logs, maintenance reminders, and completion history.
 */
class AquaTrackBackupManager(
    private val context: Context,
    private val database: AquaTrackDatabase,
    private val reminderScheduler: ReminderScheduler,
    private val preferences: AppPreferences
) {

    suspend fun exportToJson(): String = withContext(Dispatchers.IO) {
        val tanks = database.tankDao().getAllTanks()
        val filtrations = database.tankFiltrationDao().getAllFiltrations()
        val species = database.speciesDao().getAllSpecies()
        val stock = database.tankStockDao().getAllStock()
        val waterLogs = database.waterLogDao().getAllLogs()
        val waterChanges = database.waterChangeDao().getAllWaterChanges()
        val reminders = database.maintenanceReminderDao().getAllReminders()
        val maintenanceLogs = database.maintenanceReminderDao().getAllCompletionLogs()

        encodeBackupJson(
            tanks = tanks,
            filtrations = filtrations,
            species = species,
            stock = stock,
            waterLogs = waterLogs,
            waterChanges = waterChanges,
            reminders = reminders,
            maintenanceLogs = maintenanceLogs,
            exportedAtMillis = System.currentTimeMillis(),
            hardnessUnit = preferences.getHardnessUnit(),
            isExperiencedKeeper = preferences.isExperiencedKeeper()
        )
    }

    suspend fun exportToUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = exportToJson()
            val outputStream = context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Could not open destination file for writing.")
            outputStream.use { stream ->
                stream.write(payload.toByteArray(Charsets.UTF_8))
                stream.flush()
            }
            payload
        }
    }

    suspend fun importFromUri(uri: Uri, replaceExisting: Boolean): Result<BackupImportSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Could not open backup file for reading.")
                val jsonText = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                importFromJson(jsonText, replaceExisting).getOrThrow()
            }
        }

    suspend fun importFromJson(
        jsonString: String,
        replaceExisting: Boolean
    ): Result<BackupImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = parseBackupJson(jsonString)
            val photoDir = File(context.filesDir, "species_photos")

            val summary = database.withTransaction {
                val tankDao = database.tankDao()
                val filtrationDao = database.tankFiltrationDao()
                val speciesDao = database.speciesDao()
                val stockDao = database.tankStockDao()
                val waterLogDao = database.waterLogDao()
                val waterChangeDao = database.waterChangeDao()
                val reminderDao = database.maintenanceReminderDao()

                if (replaceExisting) {
                    val existingReminders = reminderDao.getAllReminders()
                    existingReminders.forEach { reminderScheduler.cancelReminder(it.id) }
                    reminderDao.deleteAllCompletionLogs()
                    reminderDao.deleteAllReminders()
                    waterChangeDao.deleteAll()
                    waterLogDao.deleteAll()
                    stockDao.deleteAll()
                    filtrationDao.deleteAll()
                    tankDao.deleteAll()
                    // Keep starter species + existing cached photos intact if not in payload;
                    // update/insert payload species cleanly below.
                }

                StarterCatalogSeed.seedMissingSpecies(speciesDao)

                val speciesIdMap = mutableMapOf<Long, Long>()
                var speciesTouched = 0
                for (sp in parsed.species) {
                    val resolvedLocalUri = resolveImportedPhotoUri(photoDir, sp.cachedImageUri)
                    val existing = speciesDao.getByCommonAndScientificName(sp.commonName, sp.scientificName)
                    if (existing != null) {
                        val shouldUpdatePhoto = resolvedLocalUri != null && existing.cachedImageUri.isNullOrBlank()
                        if (shouldUpdatePhoto) {
                            speciesDao.updatePhotoMetadata(
                                speciesId = existing.id,
                                cachedImageUri = resolvedLocalUri,
                                photoSource = sp.photoSource,
                                photoVerified = sp.photoVerified
                            )
                            speciesTouched++
                        }
                        speciesIdMap[sp.id] = existing.id
                    } else {
                        val newId = speciesDao.insert(
                            sp.copy(
                                id = 0L,
                                cachedImageUri = resolvedLocalUri,
                                photoSource = if (resolvedLocalUri != null) sp.photoSource else null,
                                photoVerified = if (resolvedLocalUri != null) sp.photoVerified else false
                            )
                        )
                        speciesIdMap[sp.id] = newId
                        speciesTouched++
                    }
                }

                val tankIdMap = mutableMapOf<Long, Long>()
                val tankWalstadByOldId = mutableMapOf<Long, Boolean>()
                for (tank in parsed.tanks) {
                    val newTankId = tankDao.insert(tank.copy(id = 0L))
                    tankIdMap[tank.id] = newTankId
                    tankWalstadByOldId[tank.id] = tank.isWalstadMethod
                }

                var filtrationsImported = 0
                val filtrationsByOldTankId = parsed.filtrations.groupBy { it.tankId }
                for ((oldTankId, tankFilters) in filtrationsByOldTankId) {
                    val mappedTankId = tankIdMap[oldTankId] ?: continue
                    val isWalstad = tankWalstadByOldId[oldTankId] ?: false
                    val sanitized = com.chrittershomelab.aquarium.domain.BioloadCalculator
                        .stripLegacyPlaceholderFiltersForWalstad(isWalstad, tankFilters)
                    for (filter in sanitized) {
                        filtrationDao.insert(filter.copy(id = 0L, tankId = mappedTankId))
                        filtrationsImported++
                    }
                }

                var stockImported = 0
                for (item in parsed.stock) {
                    val mappedTankId = tankIdMap[item.tankId] ?: continue
                    val mappedSpeciesId = speciesIdMap[item.speciesId] ?: continue
                    stockDao.addOrIncrementStock(
                        tankId = mappedTankId,
                        speciesId = mappedSpeciesId,
                        quantityDelta = item.quantity,
                        sizeStage = item.sizeStage
                    )
                    stockImported++
                }

                StarterCatalogSeed.deduplicateSpecies(speciesDao, stockDao)

                var waterLogsImported = 0
                for (log in parsed.waterLogs) {
                    val mappedTankId = tankIdMap[log.tankId] ?: continue
                    waterLogDao.insert(log.copy(id = 0L, tankId = mappedTankId))
                    waterLogsImported++
                }

                val reminderIdMap = mutableMapOf<Long, Long>()
                for (reminder in parsed.reminders) {
                    val mappedTankId = tankIdMap[reminder.tankId] ?: continue
                    val newReminderId = reminderDao.insert(reminder.copy(id = 0L, tankId = mappedTankId))
                    reminderIdMap[reminder.id] = newReminderId
                }

                var waterChangesImported = 0
                for (wc in parsed.waterChanges) {
                    val mappedTankId = tankIdMap[wc.tankId] ?: continue
                    val mappedReminderId = wc.reminderId?.let { reminderIdMap[it] }
                    val resolvedSyncId = if (!replaceExisting && waterChangeDao.getBySyncId(wc.syncId) != null) {
                        java.util.UUID.randomUUID().toString()
                    } else {
                        wc.syncId
                    }
                    waterChangeDao.insert(
                        wc.copy(
                            id = 0L,
                            syncId = resolvedSyncId,
                            tankId = mappedTankId,
                            reminderId = mappedReminderId
                        )
                    )
                    waterChangesImported++
                }

                var maintenanceLogsImported = 0
                for (mLog in parsed.maintenanceLogs) {
                    val mappedTankId = tankIdMap[mLog.tankId] ?: continue
                    val mappedReminderId = mLog.reminderId?.let { reminderIdMap[it] }
                    reminderDao.insertCompletionLog(
                        mLog.copy(
                            id = 0L,
                            tankId = mappedTankId,
                            reminderId = mappedReminderId
                        )
                    )
                    maintenanceLogsImported++
                }

                BackupImportSummary(
                    tanksImported = parsed.tanks.size,
                    filtrationsImported = filtrationsImported,
                    speciesAddedOrUpdated = speciesTouched,
                    stockItemsImported = stockImported,
                    waterLogsImported = waterLogsImported,
                    waterChangesImported = waterChangesImported,
                    remindersImported = reminderIdMap.size,
                    maintenanceLogsImported = maintenanceLogsImported
                )
            }

            parsed.hardnessUnit?.let { unit ->
                preferences.setHardnessUnit(unit)
            }
            parsed.isExperiencedKeeper?.let { experienced ->
                preferences.setExperiencedKeeper(experienced)
            }
            val firstTankId = database.tankDao().getAllTanks().firstOrNull()?.id
            preferences.setSelectedTankId(firstTankId)
            val enabledReminders = database.maintenanceReminderDao().getEnabledReminders()
            reminderScheduler.syncAll(enabledReminders)

            summary
        }
    }

    private fun resolveImportedPhotoUri(photoDir: File, rawUri: String?): String? {
        if (rawUri.isNullOrBlank()) return null
        val fileName = runCatching {
            val parsed = Uri.parse(rawUri)
            parsed.lastPathSegment ?: File(rawUri).name
        }.getOrElse { File(rawUri).name }
        if (fileName.isBlank()) return null
        val localFile = File(photoDir, fileName)
        return if (localFile.exists() && localFile.length() > 0L) {
            Uri.fromFile(localFile).toString()
        } else {
            null
        }
    }

    internal data class ParsedBackupPayload(
        val formatVersion: Int,
        val tanks: List<TankEntity>,
        val filtrations: List<TankFiltrationEntity>,
        val species: List<SpeciesEntity>,
        val stock: List<TankStockEntity>,
        val waterLogs: List<WaterLogEntity>,
        val waterChanges: List<WaterChangeEntity> = emptyList(),
        val reminders: List<MaintenanceReminderEntity>,
        val maintenanceLogs: List<MaintenanceLogEntity>,
        val hardnessUnit: HardnessUnit? = null,
        val isExperiencedKeeper: Boolean? = null
    )

    companion object {
        const val BACKUP_FORMAT_VERSION = 1

        internal fun encodeBackupJson(
            tanks: List<TankEntity>,
            filtrations: List<TankFiltrationEntity>,
            species: List<SpeciesEntity>,
            stock: List<TankStockEntity>,
            waterLogs: List<WaterLogEntity>,
            reminders: List<MaintenanceReminderEntity>,
            maintenanceLogs: List<MaintenanceLogEntity>,
            exportedAtMillis: Long = System.currentTimeMillis(),
            hardnessUnit: HardnessUnit? = null,
            isExperiencedKeeper: Boolean? = null,
            waterChanges: List<WaterChangeEntity> = emptyList()
        ): String {
            val root = buildJsonObject {
                put("app", "AquaTrack")
                put("formatVersion", BACKUP_FORMAT_VERSION)
                put("dbSchemaVersion", AquaTrackDatabase.SCHEMA_VERSION)
                put("exportedAtMillis", exportedAtMillis)
                hardnessUnit?.let { put("hardnessUnit", it.name) }
                isExperiencedKeeper?.let { put("isExperiencedKeeper", it) }
                put(
                    "tanks",
                    buildJsonArray {
                        tanks.forEach { t ->
                            add(
                                buildJsonObject {
                                    put("id", t.id)
                                    put("name", t.name)
                                    put("lengthIn", t.lengthIn)
                                    put("widthIn", t.widthIn)
                                    put("heightIn", t.heightIn)
                                    put("gallons", t.gallons)
                                    put("hasCo2", t.hasCo2)
                                    put("waterType", t.waterType.name)
                                    put("notes", t.notes)
                                    put("sizePreset", t.sizePreset)
                                    put("isWalstadMethod", t.isWalstadMethod)
                                    put("isPlanted", t.isPlanted)
                                    put("isPublicShowcase", t.isPublicShowcase)
                                    put("lightHoursPerDay", t.lightHoursPerDay.toDouble())
                                    put("photoFileName", t.photoFileName)
                                    put("photoPanX", t.photoPanX.toDouble())
                                    put("photoPanY", t.photoPanY.toDouble())
                                    put("photoZoom", t.photoZoom.toDouble())
                                    put("photoRotationDeg", t.photoRotationDeg.toDouble())
                                    put("photoUpdatedAt", t.photoUpdatedAt)
                                }
                            )
                        }
                    }
                )
                put(
                    "filtrations",
                    buildJsonArray {
                        filtrations.forEach { f ->
                            add(
                                buildJsonObject {
                                    put("id", f.id)
                                    put("tankId", f.tankId)
                                    put("filterType", f.filterType.name)
                                    put("mediaRating", f.mediaRating.name)
                                    put("label", f.label)
                                    put("enabled", f.enabled)
                                    f.catalogId?.let { put("catalogId", it) }
                                    f.loadedGph?.let { put("loadedGph", it) }
                                    f.emptyGph?.let { put("emptyGph", it) }
                                    f.maxGal?.let { put("maxGal", it) }
                                    f.bioScore?.let { put("bioScore", it) }
                                    put("mediaBaskets", f.mediaBaskets)
                                    f.wattage?.let { put("wattage", it) }
                                    put("hasMechanical", f.hasMechanical)
                                    put("hasBiological", f.hasBiological)
                                    put("hasChemical", f.hasChemical)
                                    put("externalWaterVolumeGal", f.externalWaterVolumeGal)
                                }
                            )
                        }
                    }
                )
                put(
                    "species",
                    buildJsonArray {
                        species.forEach { s ->
                            add(
                                buildJsonObject {
                                    put("id", s.id)
                                    put("commonName", s.commonName)
                                    put("scientificName", s.scientificName)
                                    put("category", s.category.name)
                                    put("adultSizeIn", s.adultSizeIn)
                                    put("baseBioloadScore", s.baseBioloadScore)
                                    put("filtrationOffsetScore", s.filtrationOffsetScore)
                                    put("growthRate", s.growthRate.name)
                                    put("cachedImageUri", s.cachedImageUri)
                                    put("photoSource", s.photoSource)
                                    put("photoVerified", s.photoVerified)
                                    s.tempMinF?.let { put("tempMinF", it) }
                                    s.tempMaxF?.let { put("tempMaxF", it) }
                                    s.phMin?.let { put("phMin", it) }
                                    s.phMax?.let { put("phMax", it) }
                                    s.ghMin?.let { put("ghMin", it) }
                                    s.ghMax?.let { put("ghMax", it) }
                                    s.khMin?.let { put("khMin", it) }
                                    s.khMax?.let { put("khMax", it) }
                                    s.tdsMin?.let { put("tdsMin", it) }
                                    s.tdsMax?.let { put("tdsMax", it) }
                                    s.maxNitratePpm?.let { put("maxNitratePpm", it) }
                                    s.lightDemand?.let { put("lightDemand", it.name) }
                                    s.co2Required?.let { put("co2Required", it.name) }
                                    s.feedingType?.let { put("feedingType", it.name) }
                                    s.no3Demand?.let { put("no3Demand", it.name) }
                                    s.po4Demand?.let { put("po4Demand", it.name) }
                                    s.kDemand?.let { put("kDemand", it.name) }
                                    s.feDemand?.let { put("feDemand", it.name) }
                                    s.traceDemand?.let { put("traceDemand", it.name) }
                                    s.targetNo3Min?.let { put("targetNo3Min", it) }
                                    s.targetNo3Max?.let { put("targetNo3Max", it) }
                                    s.targetPo4Min?.let { put("targetPo4Min", it) }
                                    s.targetPo4Max?.let { put("targetPo4Max", it) }
                                    s.targetKMin?.let { put("targetKMin", it) }
                                    s.targetKMax?.let { put("targetKMax", it) }
                                    put("isFloater", s.isFloater)
                                    put("isEpiphyte", s.isEpiphyte)
                                }
                            )
                        }
                    }
                )
                put(
                    "stock",
                    buildJsonArray {
                        stock.forEach { st ->
                            add(
                                buildJsonObject {
                                    put("id", st.id)
                                    put("tankId", st.tankId)
                                    put("speciesId", st.speciesId)
                                    put("quantity", st.quantity)
                                    put("sizeStage", st.sizeStage.name)
                                }
                            )
                        }
                    }
                )
                put(
                    "waterLogs",
                    buildJsonArray {
                        waterLogs.forEach { w ->
                            add(
                                buildJsonObject {
                                    put("id", w.id)
                                    put("tankId", w.tankId)
                                    put("timestampMillis", w.timestampMillis)
                                    put("ph", w.ph)
                                    put("tempF", w.tempF)
                                    put("ammoniaPpm", w.ammoniaPpm)
                                    put("nitritePpm", w.nitritePpm)
                                    put("nitratePpm", w.nitratePpm)
                                    put("notes", w.notes)
                                    w.ghDgh?.let { put("ghDgh", it) }
                                    w.khDkh?.let { put("khDkh", it) }
                                    w.tdsPpm?.let { put("tdsPpm", it) }
                                    w.phosphatePpm?.let { put("phosphatePpm", it) }
                                    w.updatedAtMillis?.let { put("updatedAtMillis", it) }
                                    put("syncId", w.syncId)
                                }
                            )
                        }
                    }
                )
                put(
                    "waterChanges",
                    buildJsonArray {
                        waterChanges.forEach { wc ->
                            add(
                                buildJsonObject {
                                    put("id", wc.id)
                                    put("syncId", wc.syncId)
                                    put("tankId", wc.tankId)
                                    put("timestamp", wc.timestamp)
                                    put("percentChanged", wc.percentChanged)
                                    put("gallonsChanged", wc.gallonsChanged)
                                    put("additives", wc.additives)
                                    put("notes", wc.notes)
                                    wc.reminderId?.let { put("reminderId", it) }
                                }
                            )
                        }
                    }
                )
                put(
                    "reminders",
                    buildJsonArray {
                        reminders.forEach { r ->
                            add(
                                buildJsonObject {
                                    put("id", r.id)
                                    put("tankId", r.tankId)
                                    put("title", r.title)
                                    put("type", r.type.name)
                                    put("intervalDays", r.intervalDays)
                                    put("nextDueMillis", r.nextDueMillis)
                                    put("enabled", r.enabled)
                                    put("reminderHour", r.reminderHour)
                                    put("reminderMinute", r.reminderMinute)
                                    r.waterChangeMinPercent?.let { put("waterChangeMinPercent", it) }
                                    r.waterChangeMaxPercent?.let { put("waterChangeMaxPercent", it) }
                                    put("adjustForNitrates", r.adjustForNitrates)
                                    r.startDateMillis?.let { put("startDateMillis", it) }
                                    put("updatedAtMillis", r.updatedAtMillis)
                                    put("isRepeating", r.isRepeating)
                                    put("repeatInterval", r.repeatInterval)
                                    put("repeatUnit", r.repeatUnit)
                                    r.repeatDayOfWeek?.let { put("repeatDayOfWeek", it) }
                                }
                            )
                        }
                    }
                )
                put(
                    "maintenanceLogs",
                    buildJsonArray {
                        maintenanceLogs.forEach { m ->
                            add(
                                buildJsonObject {
                                    put("id", m.id)
                                    put("reminderId", m.reminderId)
                                    put("tankId", m.tankId)
                                    put("title", m.title)
                                    put("type", m.type.name)
                                    put("completedAtMillis", m.completedAtMillis)
                                    put("notes", m.notes)
                                }
                            )
                        }
                    }
                )
            }
            return Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), root)
        }

        internal fun parseBackupJson(jsonString: String): ParsedBackupPayload {
            require(jsonString.isNotBlank()) { "Backup JSON is empty." }
            val root = Json.parseToJsonElement(jsonString).jsonObject
            val formatVersion = root.intOrDefault("formatVersion", 1)
            require(root.containsKey("tanks") && root.containsKey("species")) {
                "Invalid AquaTrack backup JSON: missing 'tanks' or 'species' arrays."
            }

            val tanks = root.arrayOrEmpty("tanks").mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val hasCo2 = obj.booleanOrDefault("hasCo2", false)
                val (waterType, isLegacyPlantedFreshwater) = WaterType.parseWithLegacyPlantedFlag(
                    obj.stringOrNull("waterType")
                )
                val isWalstadMethod = obj.booleanOrDefault("isWalstadMethod", false)
                val inferredPlanted = hasCo2 || isWalstadMethod || isLegacyPlantedFreshwater
                val rawIsPlanted = obj.booleanOrDefault("isPlanted", inferredPlanted) || isLegacyPlantedFreshwater
                val rawLightHours = obj.doubleOrDefault("lightHoursPerDay", 8.0).toFloat()
                val normalized = com.chrittershomelab.aquarium.domain.model.normalizeTankPlantFlags(
                    waterType = waterType,
                    isPlanted = rawIsPlanted,
                    hasCo2 = hasCo2,
                    isWalstadMethod = isWalstadMethod,
                    lightHoursPerDay = rawLightHours
                )
                TankEntity(
                    id = obj.longOrDefault("id", 0L),
                    name = obj.stringOrNull("name")?.trim()?.takeIf { it.isNotEmpty() }
                        ?: return@mapNotNull null,
                    lengthIn = obj.doubleOrDefault("lengthIn", 30.0).coerceAtLeast(1.0),
                    widthIn = obj.doubleOrDefault("widthIn", 12.0).coerceAtLeast(1.0),
                    heightIn = obj.doubleOrDefault("heightIn", 12.0).coerceAtLeast(1.0),
                    gallons = obj.doubleOrDefault("gallons", 20.0).coerceAtLeast(0.5),
                    hasCo2 = normalized.hasCo2,
                    waterType = normalized.waterType,
                    notes = obj.stringOrNull("notes").orEmpty(),
                    sizePreset = obj.stringOrNull("sizePreset"),
                    isWalstadMethod = normalized.isWalstadMethod,
                    photoFileName = obj.stringOrNull("photoFileName"),
                    photoPanX = obj.doubleOrDefault("photoPanX", 0.0).toFloat().coerceIn(-1f, 1f),
                    photoPanY = obj.doubleOrDefault("photoPanY", 0.0).toFloat().coerceIn(-1f, 1f),
                    photoZoom = obj.doubleOrDefault("photoZoom", 1.0).toFloat().coerceIn(1f, 5f),
                    photoRotationDeg = obj.doubleOrDefault("photoRotationDeg", 0.0).toFloat(),
                    photoUpdatedAt = obj.longOrDefault("photoUpdatedAt", 0L),
                    lightHoursPerDay = normalized.lightHoursPerDay,
                    isPlanted = normalized.isPlanted,
                    isPublicShowcase = obj.booleanOrDefault(
                        "isPublicShowcase",
                        obj.booleanOrDefault("is_public_showcase", false)
                    )
                )
            }

            val filtrations = root.arrayOrEmpty("filtrations").mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                TankFiltrationEntity(
                    id = obj.longOrDefault("id", 0L),
                    tankId = obj.longOrDefault("tankId", 0L),
                    filterType = parseEnum(obj.stringOrNull("filterType"), FilterType.HOB),
                    mediaRating = parseEnum(obj.stringOrNull("mediaRating"), FilterMediaRating.STANDARD),
                    label = obj.stringOrNull("label").orEmpty(),
                    enabled = obj.booleanOrDefault("enabled", true),
                    catalogId = obj.stringOrNull("catalogId"),
                    loadedGph = obj.doubleOrNull("loadedGph"),
                    emptyGph = obj.doubleOrNull("emptyGph"),
                    maxGal = obj.doubleOrNull("maxGal"),
                    bioScore = obj.doubleOrNull("bioScore"),
                    mediaBaskets = obj.intOrDefault("mediaBaskets", 1).coerceAtLeast(1),
                    wattage = obj.doubleOrNull("wattage"),
                    hasMechanical = obj.booleanOrDefault("hasMechanical", true),
                    hasBiological = obj.booleanOrDefault("hasBiological", true),
                    hasChemical = obj.booleanOrDefault("hasChemical", false),
                    externalWaterVolumeGal = obj.doubleOrDefault("externalWaterVolumeGal", 0.0).coerceAtLeast(0.0)
                )
            }

            val species = root.arrayOrEmpty("species").mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val common = obj.stringOrNull("commonName")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                val scientific = obj.stringOrNull("scientificName")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                SpeciesEntity(
                    id = obj.longOrDefault("id", 0L),
                    commonName = common,
                    scientificName = scientific,
                    category = parseEnum(obj.stringOrNull("category"), SpeciesCategory.FISH),
                    adultSizeIn = obj.doubleOrDefault("adultSizeIn", 2.0).coerceAtLeast(0.1),
                    baseBioloadScore = obj.doubleOrDefault("baseBioloadScore", 0.0).coerceAtLeast(0.0),
                    filtrationOffsetScore = obj.doubleOrDefault("filtrationOffsetScore", 0.0).coerceAtLeast(0.0),
                    growthRate = parseEnum(obj.stringOrNull("growthRate"), GrowthRate.MEDIUM),
                    cachedImageUri = obj.stringOrNull("cachedImageUri"),
                    photoSource = obj.stringOrNull("photoSource"),
                    photoVerified = obj.booleanOrDefault("photoVerified", false),
                    tempMinF = obj.doubleOrNull("tempMinF"),
                    tempMaxF = obj.doubleOrNull("tempMaxF"),
                    phMin = obj.doubleOrNull("phMin"),
                    phMax = obj.doubleOrNull("phMax"),
                    ghMin = obj.doubleOrNull("ghMin"),
                    ghMax = obj.doubleOrNull("ghMax"),
                    khMin = obj.doubleOrNull("khMin"),
                    khMax = obj.doubleOrNull("khMax"),
                    tdsMin = obj.doubleOrNull("tdsMin"),
                    tdsMax = obj.doubleOrNull("tdsMax"),
                    maxNitratePpm = obj.doubleOrNull("maxNitratePpm"),
                    lightDemand = parseNullableEnum<LightDemand>(obj.stringOrNull("lightDemand")),
                    co2Required = parseNullableEnum<Co2Requirement>(obj.stringOrNull("co2Required")),
                    feedingType = parseNullableEnum<PlantFeedingType>(obj.stringOrNull("feedingType")),
                    no3Demand = parseNullableEnum<DemandLevel>(obj.stringOrNull("no3Demand")),
                    po4Demand = parseNullableEnum<DemandLevel>(obj.stringOrNull("po4Demand")),
                    kDemand = parseNullableEnum<DemandLevel>(obj.stringOrNull("kDemand")),
                    feDemand = parseNullableEnum<DemandLevel>(obj.stringOrNull("feDemand")),
                    traceDemand = parseNullableEnum<DemandLevel>(obj.stringOrNull("traceDemand")),
                    targetNo3Min = obj.doubleOrNull("targetNo3Min"),
                    targetNo3Max = obj.doubleOrNull("targetNo3Max"),
                    targetPo4Min = obj.doubleOrNull("targetPo4Min"),
                    targetPo4Max = obj.doubleOrNull("targetPo4Max"),
                    targetKMin = obj.doubleOrNull("targetKMin"),
                    targetKMax = obj.doubleOrNull("targetKMax"),
                    isFloater = obj.booleanOrDefault("isFloater", false),
                    isEpiphyte = obj.booleanOrDefault("isEpiphyte", false)
                )
            }

            val stock = root.arrayOrEmpty("stock").mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val qty = obj.intOrDefault("quantity", 0)
                if (qty <= 0) return@mapNotNull null
                TankStockEntity(
                    id = obj.longOrDefault("id", 0L),
                    tankId = obj.longOrDefault("tankId", 0L),
                    speciesId = obj.longOrDefault("speciesId", 0L),
                    quantity = qty,
                    sizeStage = parseEnum(obj.stringOrNull("sizeStage"), SizeStage.ADULT)
                )
            }

            val waterLogs = root.arrayOrEmpty("waterLogs").mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                WaterLogEntity(
                    id = obj.longOrDefault("id", 0L),
                    tankId = obj.longOrDefault("tankId", 0L),
                    timestampMillis = obj.longOrDefault("timestampMillis", System.currentTimeMillis()),
                    ph = obj.doubleOrDefault("ph", 7.0),
                    tempF = obj.doubleOrDefault("tempF", 76.0),
                    ammoniaPpm = obj.doubleOrDefault("ammoniaPpm", 0.0).coerceAtLeast(0.0),
                    nitritePpm = obj.doubleOrDefault("nitritePpm", 0.0).coerceAtLeast(0.0),
                    nitratePpm = obj.doubleOrDefault("nitratePpm", 0.0).coerceAtLeast(0.0),
                    notes = obj.stringOrNull("notes").orEmpty(),
                    ghDgh = obj.doubleOrNull("ghDgh")?.coerceAtLeast(0.0),
                    khDkh = obj.doubleOrNull("khDkh")?.coerceAtLeast(0.0),
                    tdsPpm = obj.doubleOrNull("tdsPpm")?.coerceAtLeast(0.0),
                    phosphatePpm = obj.doubleOrNull("phosphatePpm")?.coerceAtLeast(0.0),
                    updatedAtMillis = obj.longOrNull("updatedAtMillis"),
                    syncId = obj.stringOrNull("syncId")?.takeIf { it.isNotBlank() }
                        ?: java.util.UUID.randomUUID().toString()
                )
            }

            val waterChanges = root.arrayOrEmpty("waterChanges").mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                WaterChangeEntity(
                    id = obj.longOrDefault("id", 0L),
                    syncId = obj.stringOrNull("syncId")?.takeIf { it.isNotBlank() }
                        ?: java.util.UUID.randomUUID().toString(),
                    tankId = obj.longOrDefault("tankId", 0L),
                    timestamp = obj.longOrDefault("timestamp", System.currentTimeMillis()),
                    percentChanged = obj.intOrDefault("percentChanged", 25).coerceIn(1, 100),
                    gallonsChanged = obj.doubleOrDefault("gallonsChanged", 0.0).coerceAtLeast(0.0),
                    additives = obj.stringOrNull("additives").orEmpty(),
                    notes = obj.stringOrNull("notes").orEmpty(),
                    reminderId = obj.longOrNull("reminderId")
                )
            }

            val reminders = root.arrayOrEmpty("reminders").mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val title = obj.stringOrNull("title")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                val nextDueMillis = obj.longOrDefault("nextDueMillis", System.currentTimeMillis())
                val (fallbackHour, fallbackMinute) = ReminderScheduleCalculator.extractLocalTime(nextDueMillis)
                val rawIntervalDays = obj.intOrDefault("intervalDays", 7)
                val (inferredRepeating, inferredInterval, inferredUnit) =
                    ReminderScheduleCalculator.inferRepeatFieldsFromLegacyInterval(rawIntervalDays)
                val isRepeating = obj.booleanOrNull("isRepeating") ?: inferredRepeating
                val repeatUnit = obj.stringOrNull("repeatUnit")
                    ?.let { ReminderScheduleCalculator.normalizeRepeatUnit(it) }
                    ?: inferredUnit
                val repeatInterval = obj.intOrDefault("repeatInterval", inferredInterval).coerceAtLeast(1)
                val repeatDayOfWeek = obj.intOrNull("repeatDayOfWeek")?.takeIf { it in 1..7 }
                MaintenanceReminderEntity(
                    id = obj.longOrDefault("id", 0L),
                    tankId = obj.longOrDefault("tankId", 0L),
                    title = title,
                    type = parseEnum(obj.stringOrNull("type"), ReminderType.CUSTOM),
                    intervalDays = if (isRepeating) rawIntervalDays.coerceAtLeast(1) else 0,
                    nextDueMillis = nextDueMillis,
                    enabled = obj.booleanOrDefault("enabled", true),
                    reminderHour = obj.intOrDefault("reminderHour", fallbackHour).coerceIn(0, 23),
                    reminderMinute = obj.intOrDefault("reminderMinute", fallbackMinute).coerceIn(0, 59),
                    waterChangeMinPercent = obj.intOrNull("waterChangeMinPercent")?.coerceIn(1, 100),
                    waterChangeMaxPercent = obj.intOrNull("waterChangeMaxPercent")?.coerceIn(1, 100),
                    adjustForNitrates = obj.booleanOrDefault("adjustForNitrates", false),
                    startDateMillis = obj.longOrNull("startDateMillis") ?: nextDueMillis,
                    updatedAtMillis = obj.longOrDefault("updatedAtMillis", 0L),
                    isRepeating = isRepeating,
                    repeatInterval = repeatInterval,
                    repeatUnit = repeatUnit,
                    repeatDayOfWeek = if (isRepeating && repeatUnit == ReminderScheduleCalculator.REPEAT_UNIT_WEEKS) repeatDayOfWeek else null
                )
            }

            val maintenanceLogs = root.arrayOrEmpty("maintenanceLogs").mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val title = obj.stringOrNull("title")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                MaintenanceLogEntity(
                    id = obj.longOrDefault("id", 0L),
                    reminderId = obj.longOrNull("reminderId"),
                    tankId = obj.longOrDefault("tankId", 0L),
                    title = title,
                    type = parseEnum(obj.stringOrNull("type"), ReminderType.CUSTOM),
                    completedAtMillis = obj.longOrDefault("completedAtMillis", System.currentTimeMillis()),
                    notes = obj.stringOrNull("notes").orEmpty()
                )
            }

            val hardnessUnit = root.stringOrNull("hardnessUnit")?.let { raw ->
                HardnessUnit.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
            }
            val isExperiencedKeeper = root.booleanOrNull("isExperiencedKeeper")

            return ParsedBackupPayload(
                formatVersion = formatVersion,
                tanks = tanks,
                filtrations = filtrations,
                species = species,
                stock = stock,
                waterLogs = waterLogs,
                waterChanges = waterChanges,
                reminders = reminders,
                maintenanceLogs = maintenanceLogs,
                hardnessUnit = hardnessUnit,
                isExperiencedKeeper = isExperiencedKeeper
            )
        }

        private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
            if (raw.isNullOrBlank()) return fallback
            return runCatching { enumValueOf<T>(raw.trim()) }.getOrDefault(fallback)
        }

        private inline fun <reified T : Enum<T>> parseNullableEnum(raw: String?): T? {
            if (raw.isNullOrBlank()) return null
            return runCatching { enumValueOf<T>(raw.trim()) }.getOrNull()
        }

        private fun JsonObject.arrayOrEmpty(key: String): JsonArray =
            (this[key] as? JsonArray) ?: JsonArray(emptyList())

        private fun JsonObject.stringOrNull(key: String): String? {
            val element: JsonElement = this[key] ?: return null
            if (element !is JsonPrimitive) return null
            return runCatching { element.contentOrNull }.getOrNull()
        }

        private fun JsonObject.longOrNull(key: String): Long? {
            val element = this[key] as? JsonPrimitive ?: return null
            return runCatching { element.longOrNull }.getOrNull()
        }

        private fun JsonObject.longOrDefault(key: String, default: Long): Long =
            longOrNull(key) ?: default

        private fun JsonObject.intOrNull(key: String): Int? {
            val element = this[key] as? JsonPrimitive ?: return null
            return runCatching { element.intOrNull }.getOrNull()
        }

        private fun JsonObject.intOrDefault(key: String, default: Int): Int =
            intOrNull(key) ?: default

        private fun JsonObject.doubleOrNull(key: String): Double? {
            val element = this[key] as? JsonPrimitive ?: return null
            return runCatching { element.doubleOrNull }.getOrNull()
        }

        private fun JsonObject.doubleOrDefault(key: String, default: Double): Double =
            doubleOrNull(key) ?: default

        private fun JsonObject.booleanOrNull(key: String): Boolean? {
            val element = this[key] as? JsonPrimitive ?: return null
            return runCatching { element.booleanOrNull }.getOrNull()
        }

        private fun JsonObject.booleanOrDefault(key: String, default: Boolean): Boolean =
            booleanOrNull(key) ?: default
    }
}
