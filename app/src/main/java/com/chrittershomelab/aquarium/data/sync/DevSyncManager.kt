package com.chrittershomelab.aquarium.data.sync

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.File
import androidx.room.withTransaction
import com.chrittershomelab.aquarium.BuildConfig
import com.chrittershomelab.aquarium.data.local.AquaTrackDatabase
import com.chrittershomelab.aquarium.data.local.TankPhotoStorage
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceLogEntity
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.SpeciesCareCacheEntity
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Coordinates push/pull sync between AquaTrack's Room database and
 * the self-hosted Docker backend using last-write-wins timestamp resolution.
 */
class DevSyncManager(
    context: Context,
    private val database: AquaTrackDatabase,
    private val preferences: SyncPreferences,
    private val apiClient: SyncApiClient
) {
    private val appContext: Context = context.applicationContext
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _uiState = MutableStateFlow(
        DevSyncUiState(
            serverUrl = preferences.getServerUrl(),
            apiKey = preferences.getApiKey(),
            lastSyncTimestamp = preferences.getLastSyncTimestamp()
        )
    )
    val uiState: StateFlow<DevSyncUiState> = _uiState.asStateFlow()

    fun updateServerUrl(url: String) {
        _uiState.update { it.copy(serverUrl = url, errorMessage = null) }
        preferences.setServerUrl(url)
    }

    fun updateApiKey(apiKey: String) {
        _uiState.update { it.copy(apiKey = apiKey, errorMessage = null) }
        preferences.setApiKey(apiKey)
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    suspend fun testConnection() {
        val currentUrl = SyncPreferences.normalizeBaseUrl(_uiState.value.serverUrl)
        preferences.setServerUrl(currentUrl)
        _uiState.update {
            it.copy(
                serverUrl = currentUrl,
                isBusy = true,
                activeActionLabel = "Testing connection...",
                statusMessage = null,
                errorMessage = null
            )
        }

        val result = apiClient.checkHealth(currentUrl)
        result.fold(
            onSuccess = { health ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        statusMessage = "Connected (${health.status})."
                    )
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        errorMessage = error.localizedMessage ?: "Failed to reach server."
                    )
                }
            }
        )
    }

    suspend fun pushLocalData() {
        val currentUrl = SyncPreferences.normalizeBaseUrl(_uiState.value.serverUrl)
        val currentKey = _uiState.value.apiKey.trim().ifEmpty { SyncPreferences.DEFAULT_API_KEY }
        preferences.setServerUrl(currentUrl)
        preferences.setApiKey(currentKey)

        _uiState.update {
            it.copy(
                serverUrl = currentUrl,
                apiKey = currentKey,
                isBusy = true,
                activeActionLabel = "Pushing local data...",
                statusMessage = null,
                errorMessage = null
            )
        }

        val recordsResult = runCatching { collectLocalSyncRecords() }
        val records = recordsResult.getOrElse { error ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeActionLabel = null,
                    errorMessage = error.localizedMessage ?: "Failed to read local records."
                )
            }
            return
        }

        val pushResult = apiClient.pushLogs(currentUrl, currentKey, records)
        pushResult.fold(
            onSuccess = { response ->
                val count = response.synced ?: response.pushed ?: response.count ?: records.size
                val serverTime = response.serverTime ?: System.currentTimeMillis()
                preferences.setLastSyncTimestamp(serverTime)

                val photoSummary = runCatching {
                    syncMissingPhotos(currentUrl, currentKey)
                }.getOrElse { error ->
                    Log.e(SyncApiClient.TAG, "Photo diff sync pass failed unexpectedly", error)
                    PhotoUploadSummary(uploaded = 0, skipped = 0, missingLocal = 0, failed = 1)
                }

                val statusMsg = buildString {
                    append("Pushed $count record(s) to server.")
                    if (photoSummary.uploaded > 0) {
                        append(" Uploaded ${photoSummary.uploaded} photo(s).")
                    }
                    if (photoSummary.skipped > 0) {
                        append(" Skipped ${photoSummary.skipped} already synced.")
                    }
                    if (photoSummary.missingLocal > 0) {
                        append(" ${photoSummary.missingLocal} local photo(s) missing.")
                    }
                    if (photoSummary.failed > 0) {
                        append(" ${photoSummary.failed} photo upload(s) failed (see logs).")
                    }
                }

                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        lastSyncTimestamp = serverTime,
                        statusMessage = statusMsg
                    )
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        errorMessage = error.localizedMessage ?: "Push failed."
                    )
                }
            }
        )
    }

    private data class LocalPhotoRef(
        val category: String,
        val filename: String,
        val localSource: String,
        val tankId: Long? = null,
        val photoUpdatedAt: Long = 0L
    )

    private data class PhotoUploadSummary(
        val uploaded: Int,
        val skipped: Int,
        val missingLocal: Int,
        val failed: Int
    )

    private suspend fun syncMissingPhotos(
        baseUrl: String,
        apiKey: String
    ): PhotoUploadSummary = withContext(Dispatchers.IO) {
        val localPhotos = collectLocalPhotoRefs()
        if (localPhotos.isEmpty()) {
            if (BuildConfig.DEBUG) {
                Log.d(SyncApiClient.TAG, "No local tank or species photos referenced in database.")
            }
            return@withContext PhotoUploadSummary(uploaded = 0, skipped = 0, missingLocal = 0, failed = 0)
        }

        val serverListResult = apiClient.listServerMedia(baseUrl, apiKey)
        val serverMedia = serverListResult.getOrElse { error ->
            Log.e(
                SyncApiClient.TAG,
                "Failed to fetch server media list via GET /api/media/list: ${error.message}",
                error
            )
            return@withContext PhotoUploadSummary(
                uploaded = 0,
                skipped = 0,
                missingLocal = 0,
                failed = 1
            )
        }

        val serverTankFiles = serverMedia.tanks.toSet()
        val serverSpeciesFiles = serverMedia.species.toSet()
        val allServerFiles = serverMedia.files.toSet() + serverTankFiles + serverSpeciesFiles

        val missingPhotos = localPhotos.filter { ref ->
            when (ref.category) {
                CATEGORY_TANK -> ref.filename !in serverTankFiles && ref.filename !in allServerFiles
                CATEGORY_SPECIES -> ref.filename !in serverSpeciesFiles && ref.filename !in allServerFiles
                else -> ref.filename !in allServerFiles
            }
        }
        val skipped = localPhotos.size - missingPhotos.size

        if (BuildConfig.DEBUG) {
            Log.d(
                SyncApiClient.TAG,
                "Photo diff: local=${localPhotos.size}, server=${allServerFiles.size}, skipped=$skipped, missing=${missingPhotos.size}"
            )
        }

        var uploaded = 0
        var missingLocal = 0
        var failed = 0

        for ((index, ref) in missingPhotos.withIndex()) {
            val readResult = readPhotoBytes(ref)
            val bytes = readResult.first
            val mimeType = readResult.second

            if (bytes == null || bytes.isEmpty()) {
                missingLocal++
                Log.w(
                    SyncApiClient.TAG,
                    "Skipping missing/unreadable local ${ref.category} photo '${ref.filename}' (source='${ref.localSource}')"
                )
                continue
            }

            if (BuildConfig.DEBUG) {
                Log.d(
                    SyncApiClient.TAG,
                    "Photo sync [${index + 1}/${missingPhotos.size}]: uploading ${ref.category}/${ref.filename} (${bytes.size} bytes)"
                )
            }

            val uploadResult = apiClient.uploadMediaBytes(
                baseUrl = baseUrl,
                apiKey = apiKey,
                category = ref.category,
                filename = ref.filename,
                bytes = bytes,
                mimeType = mimeType
            )

            uploadResult.fold(
                onSuccess = { response ->
                    uploaded++
                    if (ref.tankId != null && ref.photoUpdatedAt > 0L) {
                        preferences.setLastUploadedPhotoTimestamp(ref.tankId, ref.photoUpdatedAt)
                    }
                    if (BuildConfig.DEBUG) {
                        Log.d(
                            SyncApiClient.TAG,
                            "Synced ${ref.category} photo '${ref.filename}' -> ${response.url ?: "/media/${ref.category}/${ref.filename}"}"
                        )
                    }
                },
                onFailure = { error ->
                    failed++
                    Log.e(
                        SyncApiClient.TAG,
                        "Photo upload failed for ${ref.category}/${ref.filename} (continuing sync): ${error.message}",
                        error
                    )
                }
            )
        }

        if (BuildConfig.DEBUG) {
            Log.d(
                SyncApiClient.TAG,
                "Photo diff sync complete: uploaded=$uploaded, skipped=$skipped, missingLocal=$missingLocal, failed=$failed"
            )
        }
        PhotoUploadSummary(
            uploaded = uploaded,
            skipped = skipped,
            missingLocal = missingLocal,
            failed = failed
        )
    }

    private suspend fun collectLocalPhotoRefs(): List<LocalPhotoRef> {
        val refs = LinkedHashMap<String, LocalPhotoRef>()

        database.tankDao().getAllTanks().forEach { tank ->
            val rawName = tank.photoFileName?.trim().orEmpty()
            if (rawName.isBlank()) return@forEach
            val fileName = extractStableFilename(rawName) ?: return@forEach
            val resolvedFile = TankPhotoStorage.resolveDisplayFile(appContext, rawName)
            val source = resolvedFile?.absolutePath ?: rawName
            refs["$CATEGORY_TANK:$fileName"] = LocalPhotoRef(
                category = CATEGORY_TANK,
                filename = fileName,
                localSource = source,
                tankId = tank.id,
                photoUpdatedAt = tank.photoUpdatedAt
            )
        }

        database.speciesDao().getAllSpecies().forEach { species ->
            val rawUri = species.cachedImageUri?.trim().orEmpty()
            if (rawUri.isBlank()) return@forEach
            if (rawUri.startsWith("http://", ignoreCase = true) ||
                rawUri.startsWith("https://", ignoreCase = true)
            ) {
                return@forEach
            }
            val fileName = extractStableFilename(rawUri) ?: return@forEach
            refs["$CATEGORY_SPECIES:$fileName"] = LocalPhotoRef(
                category = CATEGORY_SPECIES,
                filename = fileName,
                localSource = rawUri
            )
        }

        return refs.values.toList()
    }

    private fun extractStableFilename(rawPathOrUri: String): String? {
        val cleaned = rawPathOrUri.trim().substringBefore('?').substringBefore('#')
        if (cleaned.isBlank()) return null

        val lastSegment = if (cleaned.startsWith("content://", ignoreCase = true)) {
            runCatching { Uri.parse(cleaned).lastPathSegment }.getOrNull()
                ?.substringAfterLast('/')
        } else {
            cleaned.substringAfterLast('/').substringAfterLast('\\')
        }?.trim()

        if (lastSegment.isNullOrBlank()) return null
        return lastSegment.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }

    private fun readPhotoBytes(ref: LocalPhotoRef): Pair<ByteArray?, String> {
        val source = ref.localSource
        val fallbackMime = mimeTypeFromFilename(ref.filename)

        return try {
            when {
                source.startsWith("content://", ignoreCase = true) -> {
                    val uri = Uri.parse(source)
                    val resolvedMime = appContext.contentResolver.getType(uri)
                        ?.takeIf { it.startsWith("image/") }
                        ?: fallbackMime
                    val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    bytes to resolvedMime
                }

                source.startsWith("file://", ignoreCase = true) -> {
                    val uri = Uri.parse(source)
                    val path = uri.path ?: return null to fallbackMime
                    val file = File(path)
                    if (!file.exists() || !file.isFile || file.length() <= 0L) {
                        null to fallbackMime
                    } else {
                        file.readBytes() to fallbackMime
                    }
                }

                else -> {
                    val directFile = File(source)
                    val resolvedFile = if (directFile.exists() && directFile.isFile) {
                        directFile
                    } else if (ref.category == CATEGORY_TANK) {
                        TankPhotoStorage.resolveDisplayFile(appContext, source)
                    } else {
                        null
                    }
                    if (resolvedFile == null || !resolvedFile.exists() || !resolvedFile.isFile || resolvedFile.length() <= 0L) {
                        null to fallbackMime
                    } else {
                        resolvedFile.readBytes() to fallbackMime
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(
                SyncApiClient.TAG,
                "Failed to read local ${ref.category} photo '${ref.filename}' from '$source': ${e.javaClass.simpleName}: ${e.message}"
            )
            null to fallbackMime
        }
    }

    private fun mimeTypeFromFilename(filename: String): String =
        when (filename.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }

    suspend fun pullFromServer(since: Long = 0L) {
        val currentUrl = SyncPreferences.normalizeBaseUrl(_uiState.value.serverUrl)
        val currentKey = _uiState.value.apiKey.trim().ifEmpty { SyncPreferences.DEFAULT_API_KEY }
        preferences.setServerUrl(currentUrl)
        preferences.setApiKey(currentKey)

        _uiState.update {
            it.copy(
                serverUrl = currentUrl,
                apiKey = currentKey,
                isBusy = true,
                activeActionLabel = "Pulling from server...",
                statusMessage = null,
                errorMessage = null
            )
        }

        val pullResult = apiClient.pullLogs(currentUrl, currentKey, since)
        pullResult.fold(
            onSuccess = { response ->
                val mergeResult = runCatching { mergeIncomingRecords(response.logs) }
                mergeResult.fold(
                    onSuccess = { mergedCount ->
                        val newTimestamp = if (response.serverTime > 0L) {
                            response.serverTime
                        } else {
                            System.currentTimeMillis()
                        }
                        preferences.setLastSyncTimestamp(newTimestamp)
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                activeActionLabel = null,
                                lastSyncTimestamp = newTimestamp,
                                statusMessage = "Pulled ${response.logs.size} record(s); merged $mergedCount newer."
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                activeActionLabel = null,
                                errorMessage = error.localizedMessage ?: "Failed to merge server records."
                            )
                        }
                    }
                )
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        errorMessage = error.localizedMessage ?: "Pull failed."
                    )
                }
            }
        )
    }

    suspend fun exportServerSnapshot(): Result<SyncExportResponse> {
        val currentUrl = SyncPreferences.normalizeBaseUrl(_uiState.value.serverUrl)
        val currentKey = _uiState.value.apiKey.trim().ifEmpty { SyncPreferences.DEFAULT_API_KEY }
        return apiClient.exportSnapshot(currentUrl, currentKey)
    }

    suspend fun restoreFromExport() {
        val currentUrl = SyncPreferences.normalizeBaseUrl(_uiState.value.serverUrl)
        val currentKey = _uiState.value.apiKey.trim().ifEmpty { SyncPreferences.DEFAULT_API_KEY }
        preferences.setServerUrl(currentUrl)
        preferences.setApiKey(currentKey)

        _uiState.update {
            it.copy(
                serverUrl = currentUrl,
                apiKey = currentKey,
                isBusy = true,
                activeActionLabel = "Restoring snapshot from /api/export...",
                statusMessage = null,
                errorMessage = null
            )
        }

        val exportResult = apiClient.exportSnapshot(currentUrl, currentKey)
        exportResult.fold(
            onSuccess = { export ->
                val mergeResult = runCatching { mergeIncomingRecords(export.logs) }
                mergeResult.fold(
                    onSuccess = { mergedCount ->
                        val newTimestamp = if (export.exportedAt > 0L) {
                            export.exportedAt
                        } else {
                            System.currentTimeMillis()
                        }
                        preferences.setLastSyncTimestamp(newTimestamp)
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                activeActionLabel = null,
                                lastSyncTimestamp = newTimestamp,
                                statusMessage = "Restored ${export.logs.size} record(s) from export; merged $mergedCount newer."
                            )
                        }
                    },
                    onFailure = { error ->
                        Log.e(SyncApiClient.TAG, "Failed to merge export snapshot", error)
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                activeActionLabel = null,
                                errorMessage = error.localizedMessage ?: "Failed to merge export snapshot."
                            )
                        }
                    }
                )
            },
            onFailure = { error ->
                Log.e(SyncApiClient.TAG, "Export restore failed", error)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        errorMessage = error.localizedMessage ?: "Export restore failed."
                    )
                }
            }
        )
    }

    private suspend fun collectLocalSyncRecords(): List<SyncLogRecord> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val records = mutableListOf<SyncLogRecord>()

            database.tankDao().getAllTanks().forEach { tank ->
                val updatedAt = if (tank.photoUpdatedAt > 0L) tank.photoUpdatedAt else now
                val dataObj = buildJsonObject {
                    put("type", TYPE_TANK)
                    put("id", tank.id)
                    put("name", tank.name)
                    put("lengthIn", tank.lengthIn)
                    put("widthIn", tank.widthIn)
                    put("heightIn", tank.heightIn)
                    put("gallons", tank.gallons)
                    put("hasCo2", tank.hasCo2)
                    put("waterType", tank.waterType.name)
                    put("notes", tank.notes)
                    tank.sizePreset?.let { put("sizePreset", it) }
                    put("isWalstadMethod", tank.isWalstadMethod)
                    tank.photoFileName?.let { put("photoFileName", it) }
                    put("photoPanX", tank.photoPanX)
                    put("photoPanY", tank.photoPanY)
                    put("photoZoom", tank.photoZoom)
                    put("photoRotationDeg", tank.photoRotationDeg)
                    put("photoUpdatedAt", tank.photoUpdatedAt)
                    put("lightHoursPerDay", tank.lightHoursPerDay)
                    put("isPlanted", tank.isPlanted)
                }
                records.add(
                    SyncLogRecord(
                        id = "tank_${tank.id}",
                        tankId = tank.id.toString(),
                        dataJson = JsonPrimitive(dataObj.toString()),
                        updatedAt = updatedAt
                    )
                )
            }

            database.waterLogDao().getAllLogs().forEach { log ->
                val updatedAt = log.updatedAtMillis ?: log.timestampMillis
                val dataObj = buildJsonObject {
                    put("type", TYPE_WATER_LOG)
                    put("id", log.id)
                    put("tankId", log.tankId)
                    put("timestampMillis", log.timestampMillis)
                    put("ph", log.ph)
                    put("tempF", log.tempF)
                    put("ammoniaPpm", log.ammoniaPpm)
                    put("nitritePpm", log.nitritePpm)
                    put("nitratePpm", log.nitratePpm)
                    put("notes", log.notes)
                    log.ghDgh?.let { put("ghDgh", it) }
                    log.khDkh?.let { put("khDkh", it) }
                    log.tdsPpm?.let { put("tdsPpm", it) }
                    log.phosphatePpm?.let { put("phosphatePpm", it) }
                    put("updatedAtMillis", updatedAt)
                }
                records.add(
                    SyncLogRecord(
                        id = "water_log_${log.id}",
                        tankId = log.tankId.toString(),
                        dataJson = JsonPrimitive(dataObj.toString()),
                        updatedAt = updatedAt
                    )
                )
            }

            database.maintenanceReminderDao().getAllReminders().forEach { reminder ->
                val dataObj = buildJsonObject {
                    put("type", TYPE_MAINTENANCE_REMINDER)
                    put("id", reminder.id)
                    put("tankId", reminder.tankId)
                    put("title", reminder.title)
                    put("reminderType", reminder.type.name)
                    put("intervalDays", reminder.intervalDays)
                    put("nextDueMillis", reminder.nextDueMillis)
                    put("enabled", reminder.enabled)
                    put("reminderHour", reminder.reminderHour)
                    put("reminderMinute", reminder.reminderMinute)
                    reminder.waterChangeMinPercent?.let { put("waterChangeMinPercent", it) }
                    reminder.waterChangeMaxPercent?.let { put("waterChangeMaxPercent", it) }
                    put("adjustForNitrates", reminder.adjustForNitrates)
                }
                records.add(
                    SyncLogRecord(
                        id = "reminder_${reminder.id}",
                        tankId = reminder.tankId.toString(),
                        dataJson = JsonPrimitive(dataObj.toString()),
                        updatedAt = reminder.nextDueMillis
                    )
                )
            }

            database.maintenanceReminderDao().getAllCompletionLogs().forEach { log ->
                val dataObj = buildJsonObject {
                    put("type", TYPE_MAINTENANCE_LOG)
                    put("id", log.id)
                    log.reminderId?.let { put("reminderId", it) }
                    put("tankId", log.tankId)
                    put("title", log.title)
                    put("reminderType", log.type.name)
                    put("completedAtMillis", log.completedAtMillis)
                    put("notes", log.notes)
                }
                records.add(
                    SyncLogRecord(
                        id = "maintenance_log_${log.id}",
                        tankId = log.tankId.toString(),
                        dataJson = JsonPrimitive(dataObj.toString()),
                        updatedAt = log.completedAtMillis
                    )
                )
            }

            database.tankFiltrationDao().getAllFiltrations().forEach { filtration ->
                val dataObj = buildJsonObject {
                    put("type", TYPE_TANK_FILTRATION)
                    put("id", filtration.id)
                    put("tankId", filtration.tankId)
                    put("filterType", filtration.filterType.name)
                    put("mediaRating", filtration.mediaRating.name)
                    put("label", filtration.label)
                    put("enabled", filtration.enabled)
                    filtration.catalogId?.let { put("catalogId", it) }
                    filtration.loadedGph?.let { put("loadedGph", it) }
                    filtration.emptyGph?.let { put("emptyGph", it) }
                    filtration.maxGal?.let { put("maxGal", it) }
                    filtration.bioScore?.let { put("bioScore", it) }
                    put("mediaBaskets", filtration.mediaBaskets)
                    filtration.wattage?.let { put("wattage", it) }
                    put("hasMechanical", filtration.hasMechanical)
                    put("hasBiological", filtration.hasBiological)
                    put("hasChemical", filtration.hasChemical)
                    put("externalWaterVolumeGal", filtration.externalWaterVolumeGal)
                }
                records.add(
                    SyncLogRecord(
                        id = "filtration_${filtration.id}",
                        tankId = filtration.tankId.toString(),
                        dataJson = JsonPrimitive(dataObj.toString()),
                        updatedAt = now
                    )
                )
            }

            database.speciesDao().getAllSpecies().forEach { species ->
                val dataObj = buildJsonObject {
                    put("type", TYPE_SPECIES)
                    put("id", species.id)
                    put("commonName", species.commonName)
                    put("scientificName", species.scientificName)
                    put("category", species.category.name)
                    put("adultSizeIn", species.adultSizeIn)
                    put("baseBioloadScore", species.baseBioloadScore)
                    put("filtrationOffsetScore", species.filtrationOffsetScore)
                    put("growthRate", species.growthRate.name)
                    species.cachedImageUri?.let { put("cachedImageUri", it) }
                    species.photoSource?.let { put("photoSource", it) }
                    put("photoVerified", species.photoVerified)
                    species.tempMinF?.let { put("tempMinF", it) }
                    species.tempMaxF?.let { put("tempMaxF", it) }
                    species.phMin?.let { put("phMin", it) }
                    species.phMax?.let { put("phMax", it) }
                    species.ghMin?.let { put("ghMin", it) }
                    species.ghMax?.let { put("ghMax", it) }
                    species.khMin?.let { put("khMin", it) }
                    species.khMax?.let { put("khMax", it) }
                    species.tdsMin?.let { put("tdsMin", it) }
                    species.tdsMax?.let { put("tdsMax", it) }
                    species.maxNitratePpm?.let { put("maxNitratePpm", it) }
                    species.lightDemand?.let { put("lightDemand", it.name) }
                    species.co2Required?.let { put("co2Required", it.name) }
                    species.feedingType?.let { put("feedingType", it.name) }
                    species.no3Demand?.let { put("no3Demand", it.name) }
                    species.po4Demand?.let { put("po4Demand", it.name) }
                    species.kDemand?.let { put("kDemand", it.name) }
                    species.feDemand?.let { put("feDemand", it.name) }
                    species.traceDemand?.let { put("traceDemand", it.name) }
                    species.targetNo3Min?.let { put("targetNo3Min", it) }
                    species.targetNo3Max?.let { put("targetNo3Max", it) }
                    species.targetPo4Min?.let { put("targetPo4Min", it) }
                    species.targetPo4Max?.let { put("targetPo4Max", it) }
                    species.targetKMin?.let { put("targetKMin", it) }
                    species.targetKMax?.let { put("targetKMax", it) }
                    put("isFloater", species.isFloater)
                    put("isEpiphyte", species.isEpiphyte)
                }
                records.add(
                    SyncLogRecord(
                        id = "species_${species.id}",
                        tankId = "0",
                        dataJson = JsonPrimitive(dataObj.toString()),
                        updatedAt = now
                    )
                )
            }

            database.tankStockDao().getAllStock().forEach { stock ->
                val dataObj = buildJsonObject {
                    put("type", TYPE_TANK_STOCK)
                    put("id", stock.id)
                    put("tankId", stock.tankId)
                    put("speciesId", stock.speciesId)
                    put("quantity", stock.quantity)
                    put("sizeStage", stock.sizeStage.name)
                }
                records.add(
                    SyncLogRecord(
                        id = "stock_${stock.id}",
                        tankId = stock.tankId.toString(),
                        dataJson = JsonPrimitive(dataObj.toString()),
                        updatedAt = now
                    )
                )
            }

            database.speciesCareCacheDao().getAll().forEach { care ->
                val dataObj = buildJsonObject {
                    put("type", TYPE_SPECIES_CARE_CACHE)
                    put("slug", care.slug)
                    put("scientificName", care.scientificName)
                    put("commonNames", care.commonNames)
                    put("rawJson", care.rawJson)
                    put("sourceUrl", care.sourceUrl)
                    care.maxLengthCm?.let { put("maxLengthCm", it) }
                    care.tempMinC?.let { put("tempMinC", it) }
                    care.tempMaxC?.let { put("tempMaxC", it) }
                    care.phMin?.let { put("phMin", it) }
                    care.phMax?.let { put("phMax", it) }
                    care.diet?.let { put("diet", it) }
                    care.breedingSummary?.let { put("breedingSummary", it) }
                    care.tankGallons?.let { put("tankGallons", it) }
                    care.groupOf?.let { put("groupOf", it) }
                    care.iucnStatus?.let { put("iucnStatus", it) }
                    care.lede?.let { put("lede", it) }
                    put("fetchedAtMillis", care.fetchedAtMillis)
                }
                records.add(
                    SyncLogRecord(
                        id = "care_${care.slug}",
                        tankId = "0",
                        dataJson = JsonPrimitive(dataObj.toString()),
                        updatedAt = care.fetchedAtMillis
                    )
                )
            }

            records
        }

    /**
     * Upserts incoming records using last-write-wins:
     * only inserts or updates when incoming `updatedAt` is strictly newer than the local record's timestamp.
     */
    private suspend fun mergeIncomingRecords(incoming: List<SyncLogRecord>): Int =
        withContext(Dispatchers.IO) {
            if (incoming.isEmpty()) return@withContext 0

            val parsed = incoming.mapNotNull { record ->
                val obj = record.dataJsonObject(json) ?: return@mapNotNull null
                val type = obj.stringOrNull("type") ?: return@mapNotNull null
                Triple(record, type, obj)
            }

            // Apply parent records before child entities so foreign key references succeed.
            val ordered = parsed.sortedBy { (_, type, _) ->
                when (type) {
                    TYPE_TANK -> 0
                    TYPE_SPECIES -> 1
                    TYPE_SPECIES_CARE_CACHE -> 2
                    TYPE_TANK_FILTRATION -> 3
                    TYPE_TANK_STOCK -> 4
                    TYPE_MAINTENANCE_REMINDER -> 5
                    TYPE_WATER_LOG -> 6
                    TYPE_MAINTENANCE_LOG -> 7
                    else -> 99
                }
            }

            var mergedCount = 0

            database.withTransaction {
                val tankDao = database.tankDao()
                val filtrationDao = database.tankFiltrationDao()
                val speciesDao = database.speciesDao()
                val stockDao = database.tankStockDao()
                val careCacheDao = database.speciesCareCacheDao()
                val waterLogDao = database.waterLogDao()
                val reminderDao = database.maintenanceReminderDao()

                val existingTanksById = tankDao.getAllTanks().associateBy { it.id }.toMutableMap()
                val existingFiltrationsById = filtrationDao.getAllFiltrations().associateBy { it.id }.toMutableMap()
                val existingSpeciesList = speciesDao.getAllSpecies()
                val existingSpeciesById = existingSpeciesList.associateBy { it.id }.toMutableMap()
                val existingSpeciesByNameKey = existingSpeciesList.associateBy {
                    it.commonName.trim().lowercase() to it.scientificName.trim().lowercase()
                }.toMutableMap()
                val existingStockList = stockDao.getAllStock()
                val existingStockById = existingStockList.associateBy { it.id }.toMutableMap()
                val existingStockByCompositeKey = existingStockList.associateBy {
                    Triple(it.tankId, it.speciesId, it.sizeStage)
                }.toMutableMap()
                val existingCareCacheBySlug = careCacheDao.getAll().associateBy { it.slug }.toMutableMap()
                val existingWaterLogsById = waterLogDao.getAllLogs().associateBy { it.id }
                val existingRemindersById = reminderDao.getAllReminders().associateBy { it.id }.toMutableMap()
                val existingMaintenanceLogsById = reminderDao.getAllCompletionLogs().associateBy { it.id }

                for ((record, type, obj) in ordered) {
                    when (type) {
                        TYPE_TANK -> {
                            val tankId = obj.longOrNull("id") ?: record.tankId.toLongOrNull() ?: continue
                            val existing = existingTanksById[tankId]
                            val localUpdatedAt = existing?.photoUpdatedAt ?: -1L
                            if (existing != null && record.updatedAt <= localUpdatedAt) continue

                            val entity = TankEntity(
                                id = tankId,
                                name = obj.stringOrNull("name") ?: existing?.name ?: "Synced Tank",
                                lengthIn = obj.doubleOrNull("lengthIn") ?: existing?.lengthIn ?: 0.0,
                                widthIn = obj.doubleOrNull("widthIn") ?: existing?.widthIn ?: 0.0,
                                heightIn = obj.doubleOrNull("heightIn") ?: existing?.heightIn ?: 0.0,
                                gallons = obj.doubleOrNull("gallons") ?: existing?.gallons ?: 0.0,
                                hasCo2 = obj.booleanOrNull("hasCo2") ?: existing?.hasCo2 ?: false,
                                waterType = obj.stringOrNull("waterType")
                                    ?.let { name -> runCatching { WaterType.valueOf(name) }.getOrNull() }
                                    ?: existing?.waterType
                                    ?: WaterType.FRESHWATER,
                                notes = obj.stringOrNull("notes") ?: existing?.notes.orEmpty(),
                                sizePreset = obj.stringOrNull("sizePreset") ?: existing?.sizePreset,
                                isWalstadMethod = obj.booleanOrNull("isWalstadMethod") ?: existing?.isWalstadMethod ?: false,
                                photoFileName = obj.stringOrNull("photoFileName") ?: existing?.photoFileName,
                                photoPanX = obj.floatOrNull("photoPanX") ?: existing?.photoPanX ?: 0f,
                                photoPanY = obj.floatOrNull("photoPanY") ?: existing?.photoPanY ?: 0f,
                                photoZoom = obj.floatOrNull("photoZoom") ?: existing?.photoZoom ?: 1f,
                                photoRotationDeg = obj.floatOrNull("photoRotationDeg") ?: existing?.photoRotationDeg ?: 0f,
                                photoUpdatedAt = obj.longOrNull("photoUpdatedAt") ?: record.updatedAt,
                                lightHoursPerDay = obj.floatOrNull("lightHoursPerDay") ?: existing?.lightHoursPerDay ?: 8f,
                                isPlanted = obj.booleanOrNull("isPlanted") ?: existing?.isPlanted ?: false
                            )
                            if (existing == null) {
                                tankDao.insert(entity)
                            } else {
                                tankDao.update(entity)
                            }
                            existingTanksById[tankId] = entity
                            mergedCount++
                        }

                        TYPE_WATER_LOG -> {
                            val logId = obj.longOrNull("id") ?: continue
                            val tankId = obj.longOrNull("tankId") ?: record.tankId.toLongOrNull() ?: continue
                            if (!existingTanksById.containsKey(tankId)) continue

                            val existing = existingWaterLogsById[logId]
                            val localUpdatedAt = existing?.let { it.updatedAtMillis ?: it.timestampMillis } ?: -1L
                            if (existing != null && record.updatedAt <= localUpdatedAt) continue

                            val entity = WaterLogEntity(
                                id = logId,
                                tankId = tankId,
                                timestampMillis = obj.longOrNull("timestampMillis") ?: existing?.timestampMillis ?: record.updatedAt,
                                ph = obj.doubleOrNull("ph") ?: existing?.ph ?: 7.0,
                                tempF = obj.doubleOrNull("tempF") ?: existing?.tempF ?: 75.0,
                                ammoniaPpm = obj.doubleOrNull("ammoniaPpm") ?: existing?.ammoniaPpm ?: 0.0,
                                nitritePpm = obj.doubleOrNull("nitritePpm") ?: existing?.nitritePpm ?: 0.0,
                                nitratePpm = obj.doubleOrNull("nitratePpm") ?: existing?.nitratePpm ?: 0.0,
                                notes = obj.stringOrNull("notes") ?: existing?.notes.orEmpty(),
                                ghDgh = obj.doubleOrNull("ghDgh") ?: existing?.ghDgh,
                                khDkh = obj.doubleOrNull("khDkh") ?: existing?.khDkh,
                                tdsPpm = obj.doubleOrNull("tdsPpm") ?: existing?.tdsPpm,
                                phosphatePpm = obj.doubleOrNull("phosphatePpm") ?: existing?.phosphatePpm,
                                updatedAtMillis = obj.longOrNull("updatedAtMillis") ?: record.updatedAt
                            )
                            if (existing == null) {
                                waterLogDao.insert(entity)
                            } else {
                                waterLogDao.update(entity)
                            }
                            mergedCount++
                        }

                        TYPE_MAINTENANCE_REMINDER -> {
                            val reminderId = obj.longOrNull("id") ?: continue
                            val tankId = obj.longOrNull("tankId") ?: record.tankId.toLongOrNull() ?: continue
                            if (!existingTanksById.containsKey(tankId)) continue

                            val existing = existingRemindersById[reminderId]
                            val localUpdatedAt = existing?.nextDueMillis ?: -1L
                            if (existing != null && record.updatedAt <= localUpdatedAt) continue

                            val entity = MaintenanceReminderEntity(
                                id = reminderId,
                                tankId = tankId,
                                title = obj.stringOrNull("title") ?: existing?.title ?: "Reminder",
                                type = obj.stringOrNull("reminderType")
                                    ?.let { name -> runCatching { ReminderType.valueOf(name) }.getOrNull() }
                                    ?: existing?.type
                                    ?: ReminderType.WATER_CHANGE,
                                intervalDays = obj.intOrNull("intervalDays") ?: existing?.intervalDays ?: 7,
                                nextDueMillis = obj.longOrNull("nextDueMillis") ?: record.updatedAt,
                                enabled = obj.booleanOrNull("enabled") ?: existing?.enabled ?: true,
                                reminderHour = obj.intOrNull("reminderHour")
                                    ?: existing?.reminderHour
                                    ?: ReminderScheduleCalculator.DEFAULT_REMINDER_HOUR,
                                reminderMinute = obj.intOrNull("reminderMinute")
                                    ?: existing?.reminderMinute
                                    ?: ReminderScheduleCalculator.DEFAULT_REMINDER_MINUTE,
                                waterChangeMinPercent = obj.intOrNull("waterChangeMinPercent") ?: existing?.waterChangeMinPercent,
                                waterChangeMaxPercent = obj.intOrNull("waterChangeMaxPercent") ?: existing?.waterChangeMaxPercent,
                                adjustForNitrates = obj.booleanOrNull("adjustForNitrates") ?: existing?.adjustForNitrates ?: false,
                                calendarEventId = existing?.calendarEventId
                            )
                            if (existing == null) {
                                reminderDao.insert(entity)
                            } else {
                                reminderDao.update(entity)
                            }
                            existingRemindersById[reminderId] = entity
                            mergedCount++
                        }

                        TYPE_MAINTENANCE_LOG -> {
                            val logId = obj.longOrNull("id") ?: continue
                            val tankId = obj.longOrNull("tankId") ?: record.tankId.toLongOrNull() ?: continue
                            if (!existingTanksById.containsKey(tankId)) continue

                            val existing = existingMaintenanceLogsById[logId]
                            val localUpdatedAt = existing?.completedAtMillis ?: -1L
                            if (existing != null && record.updatedAt <= localUpdatedAt) continue

                            val rawReminderId = obj.longOrNull("reminderId")
                            val safeReminderId = rawReminderId?.takeIf { existingRemindersById.containsKey(it) }

                            val entity = MaintenanceLogEntity(
                                id = logId,
                                reminderId = safeReminderId,
                                tankId = tankId,
                                title = obj.stringOrNull("title") ?: existing?.title ?: "Maintenance",
                                type = obj.stringOrNull("reminderType")
                                    ?.let { name -> runCatching { ReminderType.valueOf(name) }.getOrNull() }
                                    ?: existing?.type
                                    ?: ReminderType.WATER_CHANGE,
                                completedAtMillis = obj.longOrNull("completedAtMillis") ?: record.updatedAt,
                                notes = obj.stringOrNull("notes") ?: existing?.notes.orEmpty()
                            )
                            if (existing == null) {
                                reminderDao.insertCompletionLog(entity)
                                mergedCount++
                            }
                            // MaintenanceLogEntity has no @Update DAO method; skip overwrite if same id exists
                        }

                        TYPE_TANK_FILTRATION -> {
                            val filtrationId = obj.longOrNull("id") ?: continue
                            val tankId = obj.longOrNull("tankId") ?: record.tankId.toLongOrNull() ?: continue
                            if (!existingTanksById.containsKey(tankId)) continue

                            val existing = existingFiltrationsById[filtrationId]
                            val localUpdatedAt = if (existing != null) 0L else -1L
                            if (existing != null && record.updatedAt <= localUpdatedAt) continue

                            val entity = TankFiltrationEntity(
                                id = filtrationId,
                                tankId = tankId,
                                filterType = obj.stringOrNull("filterType")
                                    ?.let { name -> runCatching { FilterType.valueOf(name) }.getOrNull() }
                                    ?: existing?.filterType
                                    ?: FilterType.HOB,
                                mediaRating = obj.stringOrNull("mediaRating")
                                    ?.let { name -> runCatching { FilterMediaRating.valueOf(name) }.getOrNull() }
                                    ?: existing?.mediaRating
                                    ?: FilterMediaRating.STANDARD,
                                label = obj.stringOrNull("label") ?: existing?.label.orEmpty(),
                                enabled = obj.booleanOrNull("enabled") ?: existing?.enabled ?: true,
                                catalogId = obj.stringOrNull("catalogId") ?: existing?.catalogId,
                                loadedGph = obj.doubleOrNull("loadedGph") ?: existing?.loadedGph,
                                emptyGph = obj.doubleOrNull("emptyGph") ?: existing?.emptyGph,
                                maxGal = obj.doubleOrNull("maxGal") ?: existing?.maxGal,
                                bioScore = obj.doubleOrNull("bioScore") ?: existing?.bioScore,
                                mediaBaskets = obj.intOrNull("mediaBaskets") ?: existing?.mediaBaskets ?: 1,
                                wattage = obj.doubleOrNull("wattage") ?: existing?.wattage,
                                hasMechanical = obj.booleanOrNull("hasMechanical") ?: existing?.hasMechanical ?: true,
                                hasBiological = obj.booleanOrNull("hasBiological") ?: existing?.hasBiological ?: true,
                                hasChemical = obj.booleanOrNull("hasChemical") ?: existing?.hasChemical ?: false,
                                externalWaterVolumeGal = obj.doubleOrNull("externalWaterVolumeGal")
                                    ?: existing?.externalWaterVolumeGal
                                    ?: 0.0
                            )
                            if (existing == null) {
                                filtrationDao.insert(entity)
                            } else {
                                filtrationDao.update(entity)
                            }
                            existingFiltrationsById[filtrationId] = entity
                            mergedCount++
                        }

                        TYPE_SPECIES -> {
                            val speciesId = obj.longOrNull("id") ?: continue
                            val commonName = obj.stringOrNull("commonName")?.takeIf { it.isNotBlank() }
                                ?: existingSpeciesById[speciesId]?.commonName
                                ?: continue
                            val scientificName = obj.stringOrNull("scientificName")
                                ?: existingSpeciesById[speciesId]?.scientificName
                                ?: ""
                            val nameKey = commonName.trim().lowercase() to scientificName.trim().lowercase()

                            val existing = existingSpeciesById[speciesId] ?: existingSpeciesByNameKey[nameKey]
                            val localUpdatedAt = if (existing != null) 0L else -1L
                            if (existing != null && record.updatedAt <= localUpdatedAt) continue

                            val targetId = existing?.id ?: speciesId
                            val entity = SpeciesEntity(
                                id = targetId,
                                commonName = commonName,
                                scientificName = scientificName,
                                category = obj.stringOrNull("category")
                                    ?.let { name -> runCatching { SpeciesCategory.valueOf(name) }.getOrNull() }
                                    ?: existing?.category
                                    ?: SpeciesCategory.FISH,
                                adultSizeIn = obj.doubleOrNull("adultSizeIn") ?: existing?.adultSizeIn ?: 0.0,
                                baseBioloadScore = obj.doubleOrNull("baseBioloadScore")
                                    ?: existing?.baseBioloadScore
                                    ?: 0.0,
                                filtrationOffsetScore = obj.doubleOrNull("filtrationOffsetScore")
                                    ?: existing?.filtrationOffsetScore
                                    ?: 0.0,
                                growthRate = obj.stringOrNull("growthRate")
                                    ?.let { name -> runCatching { GrowthRate.valueOf(name) }.getOrNull() }
                                    ?: existing?.growthRate
                                    ?: GrowthRate.MEDIUM,
                                cachedImageUri = obj.stringOrNull("cachedImageUri") ?: existing?.cachedImageUri,
                                photoSource = obj.stringOrNull("photoSource") ?: existing?.photoSource,
                                photoVerified = obj.booleanOrNull("photoVerified") ?: existing?.photoVerified ?: false,
                                tempMinF = obj.doubleOrNull("tempMinF") ?: existing?.tempMinF,
                                tempMaxF = obj.doubleOrNull("tempMaxF") ?: existing?.tempMaxF,
                                phMin = obj.doubleOrNull("phMin") ?: existing?.phMin,
                                phMax = obj.doubleOrNull("phMax") ?: existing?.phMax,
                                ghMin = obj.doubleOrNull("ghMin") ?: existing?.ghMin,
                                ghMax = obj.doubleOrNull("ghMax") ?: existing?.ghMax,
                                khMin = obj.doubleOrNull("khMin") ?: existing?.khMin,
                                khMax = obj.doubleOrNull("khMax") ?: existing?.khMax,
                                tdsMin = obj.doubleOrNull("tdsMin") ?: existing?.tdsMin,
                                tdsMax = obj.doubleOrNull("tdsMax") ?: existing?.tdsMax,
                                maxNitratePpm = obj.doubleOrNull("maxNitratePpm") ?: existing?.maxNitratePpm,
                                lightDemand = obj.stringOrNull("lightDemand")
                                    ?.let { name -> runCatching { LightDemand.valueOf(name) }.getOrNull() }
                                    ?: existing?.lightDemand,
                                co2Required = obj.stringOrNull("co2Required")
                                    ?.let { name -> runCatching { Co2Requirement.valueOf(name) }.getOrNull() }
                                    ?: existing?.co2Required,
                                feedingType = obj.stringOrNull("feedingType")
                                    ?.let { name -> runCatching { PlantFeedingType.valueOf(name) }.getOrNull() }
                                    ?: existing?.feedingType,
                                no3Demand = obj.stringOrNull("no3Demand")
                                    ?.let { name -> runCatching { DemandLevel.valueOf(name) }.getOrNull() }
                                    ?: existing?.no3Demand,
                                po4Demand = obj.stringOrNull("po4Demand")
                                    ?.let { name -> runCatching { DemandLevel.valueOf(name) }.getOrNull() }
                                    ?: existing?.po4Demand,
                                kDemand = obj.stringOrNull("kDemand")
                                    ?.let { name -> runCatching { DemandLevel.valueOf(name) }.getOrNull() }
                                    ?: existing?.kDemand,
                                feDemand = obj.stringOrNull("feDemand")
                                    ?.let { name -> runCatching { DemandLevel.valueOf(name) }.getOrNull() }
                                    ?: existing?.feDemand,
                                traceDemand = obj.stringOrNull("traceDemand")
                                    ?.let { name -> runCatching { DemandLevel.valueOf(name) }.getOrNull() }
                                    ?: existing?.traceDemand,
                                targetNo3Min = obj.doubleOrNull("targetNo3Min") ?: existing?.targetNo3Min,
                                targetNo3Max = obj.doubleOrNull("targetNo3Max") ?: existing?.targetNo3Max,
                                targetPo4Min = obj.doubleOrNull("targetPo4Min") ?: existing?.targetPo4Min,
                                targetPo4Max = obj.doubleOrNull("targetPo4Max") ?: existing?.targetPo4Max,
                                targetKMin = obj.doubleOrNull("targetKMin") ?: existing?.targetKMin,
                                targetKMax = obj.doubleOrNull("targetKMax") ?: existing?.targetKMax,
                                isFloater = obj.booleanOrNull("isFloater") ?: existing?.isFloater ?: false,
                                isEpiphyte = obj.booleanOrNull("isEpiphyte") ?: existing?.isEpiphyte ?: false
                            )
                            if (existing == null) {
                                speciesDao.insert(entity)
                            } else {
                                speciesDao.update(entity)
                            }
                            existingSpeciesById[targetId] = entity
                            existingSpeciesByNameKey[nameKey] = entity
                            mergedCount++
                        }

                        TYPE_TANK_STOCK -> {
                            val stockId = obj.longOrNull("id") ?: continue
                            val tankId = obj.longOrNull("tankId") ?: record.tankId.toLongOrNull() ?: continue
                            val speciesId = obj.longOrNull("speciesId") ?: continue
                            if (!existingTanksById.containsKey(tankId)) continue
                            if (!existingSpeciesById.containsKey(speciesId)) continue

                            val sizeStage = obj.stringOrNull("sizeStage")
                                ?.let { name -> runCatching { SizeStage.valueOf(name) }.getOrNull() }
                                ?: existingStockById[stockId]?.sizeStage
                                ?: SizeStage.ADULT
                            val compositeKey = Triple(tankId, speciesId, sizeStage)

                            val existing = existingStockById[stockId] ?: existingStockByCompositeKey[compositeKey]
                            val localUpdatedAt = if (existing != null) 0L else -1L
                            if (existing != null && record.updatedAt <= localUpdatedAt) continue

                            val targetId = existing?.id ?: stockId
                            val entity = TankStockEntity(
                                id = targetId,
                                tankId = tankId,
                                speciesId = speciesId,
                                quantity = obj.intOrNull("quantity") ?: existing?.quantity ?: 1,
                                sizeStage = sizeStage
                            )
                            if (existing == null) {
                                stockDao.insert(entity)
                            } else {
                                stockDao.update(entity)
                            }
                            existingStockById[targetId] = entity
                            existingStockByCompositeKey[compositeKey] = entity
                            mergedCount++
                        }

                        TYPE_SPECIES_CARE_CACHE -> {
                            val slug = obj.stringOrNull("slug")?.takeIf { it.isNotBlank() }
                                ?: record.id.removePrefix("care_").takeIf { it.isNotBlank() }
                                ?: continue
                            val existing = existingCareCacheBySlug[slug]
                            val localUpdatedAt = existing?.fetchedAtMillis ?: -1L
                            if (existing != null && record.updatedAt <= localUpdatedAt) continue

                            val entity = SpeciesCareCacheEntity(
                                slug = slug,
                                scientificName = obj.stringOrNull("scientificName")
                                    ?: existing?.scientificName
                                    ?: continue,
                                commonNames = obj.stringOrNull("commonNames") ?: existing?.commonNames.orEmpty(),
                                rawJson = obj.stringOrNull("rawJson") ?: existing?.rawJson ?: "{}",
                                sourceUrl = obj.stringOrNull("sourceUrl") ?: existing?.sourceUrl.orEmpty(),
                                maxLengthCm = obj.doubleOrNull("maxLengthCm") ?: existing?.maxLengthCm,
                                tempMinC = obj.doubleOrNull("tempMinC") ?: existing?.tempMinC,
                                tempMaxC = obj.doubleOrNull("tempMaxC") ?: existing?.tempMaxC,
                                phMin = obj.doubleOrNull("phMin") ?: existing?.phMin,
                                phMax = obj.doubleOrNull("phMax") ?: existing?.phMax,
                                diet = obj.stringOrNull("diet") ?: existing?.diet,
                                breedingSummary = obj.stringOrNull("breedingSummary") ?: existing?.breedingSummary,
                                tankGallons = obj.stringOrNull("tankGallons") ?: existing?.tankGallons,
                                groupOf = obj.intOrNull("groupOf") ?: existing?.groupOf,
                                iucnStatus = obj.stringOrNull("iucnStatus") ?: existing?.iucnStatus,
                                lede = obj.stringOrNull("lede") ?: existing?.lede,
                                fetchedAtMillis = obj.longOrNull("fetchedAtMillis") ?: record.updatedAt
                            )
                            careCacheDao.upsert(entity)
                            existingCareCacheBySlug[slug] = entity
                            mergedCount++
                        }
                    }
                }
            }

            mergedCount
        }

    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.longOrNull(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.intOrNull(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.doubleOrNull(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull

    private fun JsonObject.floatOrNull(key: String): Float? =
        (this[key] as? JsonPrimitive)?.floatOrNull

    private fun JsonObject.booleanOrNull(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    companion object {
        const val TYPE_TANK = "tank"
        const val TYPE_TANK_FILTRATION = "tank_filtration"
        const val TYPE_SPECIES = "species"
        const val TYPE_TANK_STOCK = "tank_stock"
        const val TYPE_SPECIES_CARE_CACHE = "species_care_cache"
        const val TYPE_WATER_LOG = "water_log"
        const val TYPE_MAINTENANCE_REMINDER = "maintenance_reminder"
        const val TYPE_MAINTENANCE_LOG = "maintenance_log"
        const val CATEGORY_TANK = "tank"
        const val CATEGORY_SPECIES = "species"
    }
}
