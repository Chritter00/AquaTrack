package com.chrittershomelab.aquarium.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.util.Log
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import androidx.room.InvalidationTracker
import androidx.room.withTransaction
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.chrittershomelab.aquarium.BuildConfig
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.AquaTrackDatabase
import com.chrittershomelab.aquarium.data.local.TankPhotoStorage
import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val apiClient: SyncApiClient,
    private val networkResolver: NetworkResolver = NetworkResolver(context),
    private val appPreferences: AppPreferences? = null
) {
    private val appContext: Context = context.applicationContext
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val monitorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var pendingRecheckJob: Job? = null
    private var autoSyncJob: Job? = null
    private var dbObserver: InvalidationTracker.Observer? = null
    private val endpointMutex = Mutex()
    private val syncMutex = Mutex()
    private val localMutationVersion = AtomicLong(0L)

    @Volatile
    private var isMergingRemote: Boolean = false

    @Volatile
    private var lastRemoteMergeEndMs: Long = 0L

    private val _hasUnsyncedChanges = MutableStateFlow(preferences.hasUnsyncedChanges())
    val hasUnsyncedChanges: StateFlow<Boolean> = _hasUnsyncedChanges.asStateFlow()

    @Volatile
    private var hasVerifiedEndpoint: Boolean = false

    @Volatile
    private var activeEndpoint: String? = null

    @Volatile
    private var lastEndpointResolution: EndpointResolutionResult? = null

    private val _uiState = MutableStateFlow(
        DevSyncUiState(
            localServerUrl = preferences.getLocalServerUrl(),
            remoteServerUrl = preferences.getRemoteServerUrl(),
            homeWifiSsid = preferences.getHomeWifiSsid(),
            apiKey = preferences.getApiKey(),
            connectionType = networkResolver.getConnectionType(),
            currentWifiSsid = networkResolver.getCurrentWifiSsid(),
            isOnHomeWifi = networkResolver.isOnHomeWifi(preferences.getHomeWifiSsid()),
            lastSyncTimestamp = preferences.getLastSyncTimestamp(),
            lastPullTimestamp = preferences.getLastPullTimestamp()
        )
    )
    val uiState: StateFlow<DevSyncUiState> = _uiState.asStateFlow()

    /**
     * Registers a [ConnectivityManager.NetworkCallback] scoped to the application context
     * so switching between home Wi-Fi and mobile data automatically re-evaluates endpoints.
     */
    fun startNetworkMonitoring() {
        if (networkCallback != null) return
        networkCallback = networkResolver.registerNetworkCallback {
            scheduleBackgroundResolve()
        }
        scheduleBackgroundResolve(delayMs = 200L)
    }

    fun stopNetworkMonitoring() {
        pendingRecheckJob?.cancel()
        pendingRecheckJob = null
        networkResolver.unregisterNetworkCallback(networkCallback)
        networkCallback = null
    }

    /**
     * Observes all Room database tables so any local insert, update, or delete
     * marks the store dirty for the next conditional 5-second background sync.
     * Remote pulls executed inside [mergeIncomingRecords] are excluded.
     */
    fun startLocalChangeTracking() {
        if (dbObserver != null) return
        val observer = object : InvalidationTracker.Observer(SYNCED_TABLE_NAMES) {
            override fun onInvalidated(tables: Set<String>) {
                val now = System.currentTimeMillis()
                val withinMergeWindow = isMergingRemote ||
                    (now - lastRemoteMergeEndMs < REMOTE_MERGE_SUPPRESSION_MS && !_hasUnsyncedChanges.value)
                if (withinMergeWindow) {
                    return
                }
                markDirty(tables)
            }
        }
        dbObserver = observer
        database.invalidationTracker.addObserver(observer)
    }

    fun stopLocalChangeTracking() {
        dbObserver?.let { database.invalidationTracker.removeObserver(it) }
        dbObserver = null
    }

    fun markDirty(tables: Set<String> = emptySet()) {
        localMutationVersion.incrementAndGet()
        if (!_hasUnsyncedChanges.value) {
            _hasUnsyncedChanges.value = true
            preferences.setHasUnsyncedChanges(true)
            Log.d(
                SyncApiClient.TAG,
                "Marked local data dirty for auto-sync${if (tables.isNotEmpty()) " (tables=$tables)" else ""}"
            )
        }
    }

    private fun clearDirtyIfUnchanged(versionAtSyncStart: Long) {
        if (localMutationVersion.get() == versionAtSyncStart) {
            _hasUnsyncedChanges.value = false
            preferences.setHasUnsyncedChanges(false)
        }
    }

    /**
     * Starts a periodic 5-second check while the app is in the foreground.
     * Skips syncing entirely when there are no unsynced local changes.
     */
    fun startAutoSyncLoop() {
        if (autoSyncJob?.isActive == true) return
        autoSyncJob = monitorScope.launch {
            while (isActive) {
                delay(AUTO_SYNC_INTERVAL_MS)
                checkAndAutoSyncIfDirty()
            }
        }
    }

    fun stopAutoSyncLoop() {
        autoSyncJob?.cancel()
        autoSyncJob = null
    }

    suspend fun checkAndAutoSyncIfDirty(): SyncResult? {
        if (!_hasUnsyncedChanges.value && !preferences.hasUnsyncedChanges()) {
            return null
        }
        Log.d(SyncApiClient.TAG, "Dirty flag set — running silent conditional auto-sync")
        return runCatching { syncNow(silent = true) }.getOrNull()
    }

    private fun resetVerifiedEndpoint() {
        hasVerifiedEndpoint = false
        activeEndpoint = null
        lastEndpointResolution = null
    }

    private fun scheduleBackgroundResolve(delayMs: Long = 800L) {
        if (hasVerifiedEndpoint && activeEndpoint != null) return
        pendingRecheckJob?.cancel()
        pendingRecheckJob = monitorScope.launch {
            if (delayMs > 0L) delay(delayMs)
            if (hasVerifiedEndpoint && activeEndpoint != null) return@launch
            val state = _uiState.value
            if (state.localServerUrl.isNotBlank() || state.remoteServerUrl.isNotBlank()) {
                resolveActiveBaseUrl(persistInputs = false, force = false)
            } else {
                val connectionType = networkResolver.getConnectionType()
                val currentSsid = networkResolver.getCurrentWifiSsid()
                _uiState.update {
                    it.copy(
                        connectionType = connectionType,
                        currentWifiSsid = currentSsid,
                        isOnHomeWifi = false,
                        activeServerUrl = null,
                        activeEndpointSource = ActiveEndpointSource.OFFLINE
                    )
                }
            }
        }
    }

    fun updateLocalServerUrl(url: String) {
        val changed = SyncPreferences.normalizeBaseUrl(url) !=
            SyncPreferences.normalizeBaseUrl(_uiState.value.localServerUrl)
        if (changed) resetVerifiedEndpoint()
        _uiState.update { it.copy(localServerUrl = url, errorMessage = null) }
        preferences.setLocalServerUrl(url)
    }

    fun updateRemoteServerUrl(url: String) {
        val changed = SyncPreferences.normalizeBaseUrl(url) !=
            SyncPreferences.normalizeBaseUrl(_uiState.value.remoteServerUrl)
        if (changed) resetVerifiedEndpoint()
        _uiState.update { it.copy(remoteServerUrl = url, errorMessage = null) }
        preferences.setRemoteServerUrl(url)
    }

    fun updateHomeWifiSsid(ssid: String) {
        val cleaned = SyncPreferences.normalizeSsid(ssid)
        val changed = cleaned != SyncPreferences.normalizeSsid(_uiState.value.homeWifiSsid)
        if (changed) resetVerifiedEndpoint()
        val onHomeWifi = networkResolver.isOnHomeWifi(cleaned)
        _uiState.update {
            it.copy(
                homeWifiSsid = ssid,
                isOnHomeWifi = onHomeWifi,
                errorMessage = null
            )
        }
        preferences.setHomeWifiSsid(cleaned)
    }

    /**
     * Captures the currently connected Wi-Fi SSID as the saved Home Wi-Fi network.
     * Returns the detected SSID, or `null` if unavailable (not on Wi-Fi, permission missing,
     * or location services disabled).
     */
    fun useCurrentWifiSsid(): String? {
        val ssid = networkResolver.getCurrentWifiSsid() ?: return null
        updateHomeWifiSsid(ssid)
        scheduleBackgroundResolve(delayMs = 150L)
        return ssid
    }

    fun hasLocationPermission(): Boolean = networkResolver.hasLocationPermission()

    fun isLocationEnabled(): Boolean = networkResolver.isLocationEnabled()

    fun getConnectionType(): ConnectionType = networkResolver.getConnectionType()

    @Deprecated("Use updateLocalServerUrl or updateRemoteServerUrl instead.")
    fun updateServerUrl(url: String) {
        val normalized = SyncPreferences.normalizeBaseUrl(url)
        if (SyncPreferences.isLikelyLocalUrl(normalized)) {
            updateLocalServerUrl(url)
        } else {
            updateRemoteServerUrl(url)
        }
    }

    fun updateApiKey(apiKey: String) {
        _uiState.update {
            it.copy(
                apiKey = apiKey,
                authCheck = EndpointAuthResult(),
                statusMessage = null,
                errorMessage = null
            )
        }
        preferences.setApiKey(apiKey)
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    /**
     * Concurrently pings `/api/health` on both configured endpoints (skipping blank URLs)
     * off the main thread and applies the home Wi-Fi binding selection rules:
     * 1. Both HTTP 200: local if on saved homeWifiSsid, remote otherwise.
     * 2. Only local HTTP 200: local.
     * 3. Only remote HTTP 200: remote.
     * 4. Neither HTTP 200: offline (keeps preferred fallback URL).
     */
    suspend fun resolveActiveBaseUrl(
        persistInputs: Boolean = true,
        force: Boolean = false
    ): EndpointResolutionResult =
        withContext(Dispatchers.IO) {
            if (!force && hasVerifiedEndpoint) {
                val cached = activeEndpoint
                val cachedResult = lastEndpointResolution
                if (cached != null && cachedResult != null) {
                    return@withContext cachedResult
                }
            }

            endpointMutex.withLock {
                if (!force && hasVerifiedEndpoint) {
                    val cached = activeEndpoint
                    val cachedResult = lastEndpointResolution
                    if (cached != null && cachedResult != null) {
                        return@withLock cachedResult
                    }
                }

                val currentState = _uiState.value
                val localUrl = SyncPreferences.normalizeBaseUrl(currentState.localServerUrl)
                val remoteUrl = SyncPreferences.normalizeBaseUrl(currentState.remoteServerUrl)
                val homeSsid = SyncPreferences.normalizeSsid(currentState.homeWifiSsid)

            if (persistInputs) {
                preferences.setLocalServerUrl(localUrl)
                preferences.setRemoteServerUrl(remoteUrl)
                preferences.setHomeWifiSsid(homeSsid)
            }

            val connectionType = networkResolver.getConnectionType()
            val currentSsid = networkResolver.getCurrentWifiSsid()
            val onHomeWifi = networkResolver.isOnHomeWifi(homeSsid)

            _uiState.update {
                it.copy(
                    localServerUrl = if (persistInputs) localUrl else it.localServerUrl,
                    remoteServerUrl = if (persistInputs) remoteUrl else it.remoteServerUrl,
                    homeWifiSsid = if (persistInputs) homeSsid else it.homeWifiSsid,
                    connectionType = connectionType,
                    currentWifiSsid = currentSsid,
                    isOnHomeWifi = onHomeWifi,
                    isCheckingEndpoints = true,
                    localPing = EndpointPingResult(
                        url = localUrl,
                        status = if (localUrl.isBlank()) EndpointPingStatus.UNCONFIGURED else EndpointPingStatus.CHECKING
                    ),
                    remotePing = EndpointPingResult(
                        url = remoteUrl,
                        status = if (remoteUrl.isBlank()) EndpointPingStatus.UNCONFIGURED else EndpointPingStatus.CHECKING
                    )
                )
            }

            val (localPing, remotePing) = coroutineScope {
                val localDeferred = async {
                    if (localUrl.isBlank()) {
                        EndpointPingResult(url = "", status = EndpointPingStatus.UNCONFIGURED)
                    } else {
                        apiClient.pingHealth(localUrl, SyncApiClient.LOCAL_PING_TIMEOUT_MS)
                    }
                }
                val remoteDeferred = async {
                    if (remoteUrl.isBlank()) {
                        EndpointPingResult(url = "", status = EndpointPingStatus.UNCONFIGURED)
                    } else {
                        apiClient.pingHealth(remoteUrl, SyncApiClient.REMOTE_PING_TIMEOUT_MS)
                    }
                }
                localDeferred.await() to remoteDeferred.await()
            }

            val localOk = localPing.status == EndpointPingStatus.OK
            val remoteOk = remotePing.status == EndpointPingStatus.OK

            val fallbackUrl = when {
                onHomeWifi && localUrl.isNotBlank() -> localUrl
                remoteUrl.isNotBlank() -> remoteUrl
                localUrl.isNotBlank() -> localUrl
                else -> null
            }

            val remoteSource = when {
                localUrl.isBlank() -> ActiveEndpointSource.REMOTE_ONLY
                connectionType == ConnectionType.CELLULAR -> ActiveEndpointSource.REMOTE_CELLULAR
                connectionType == ConnectionType.WIFI && !onHomeWifi -> ActiveEndpointSource.REMOTE_AWAY_WIFI
                else -> ActiveEndpointSource.REMOTE_OTHER
            }

            val (activeUrl, source) = when {
                localOk && remoteOk -> {
                    val localSource = if (onHomeWifi) {
                        ActiveEndpointSource.LOCAL_HOME_WIFI
                    } else {
                        ActiveEndpointSource.LOCAL_ONLY
                    }
                    localUrl to localSource
                }
                localOk -> {
                    val localSource = if (onHomeWifi) {
                        ActiveEndpointSource.LOCAL_HOME_WIFI
                    } else {
                        ActiveEndpointSource.LOCAL_ONLY
                    }
                    localUrl to localSource
                }
                remoteOk -> remoteUrl to remoteSource
                else -> null to ActiveEndpointSource.OFFLINE
            }

            val result = EndpointResolutionResult(
                activeUrl = activeUrl,
                fallbackUrl = fallbackUrl,
                source = source,
                connectionType = connectionType,
                currentSsid = currentSsid,
                isOnHomeWifi = onHomeWifi,
                localPing = localPing,
                remotePing = remotePing
            )

            _uiState.update {
                it.copy(
                    activeServerUrl = activeUrl,
                    activeEndpointSource = source,
                    connectionType = connectionType,
                    currentWifiSsid = currentSsid,
                    isOnHomeWifi = onHomeWifi,
                    localPing = localPing,
                    remotePing = remotePing,
                    isCheckingEndpoints = false
                )
            }

            if (localOk || remoteOk) {
                activeEndpoint = activeUrl
                lastEndpointResolution = result
                hasVerifiedEndpoint = true
            } else {
                activeEndpoint = null
                lastEndpointResolution = null
                hasVerifiedEndpoint = false
            }

            if (BuildConfig.DEBUG) {
                Log.d(
                    SyncApiClient.TAG,
                    "Resolved endpoint: active=${activeUrl ?: "OFFLINE"} source=$source " +
                        "conn=$connectionType ssid=${currentSsid ?: "<unreadable>"} onHome=$onHomeWifi " +
                        "local=${localPing.status}(${localPing.httpCode ?: "-"}) " +
                        "remote=${remotePing.status}(${remotePing.httpCode ?: "-"})"
                )
            }
            result
            }
        }

    suspend fun testConnection() {
        val currentApiKey = _uiState.value.apiKey.trim()
        _uiState.update {
            it.copy(
                isBusy = true,
                activeActionLabel = "Testing both connections...",
                authCheck = EndpointAuthResult(),
                statusMessage = null,
                errorMessage = null
            )
        }

        val resolution = resolveActiveBaseUrl(persistInputs = true, force = true)
        val hasAnyUrl = resolution.localPing.status != EndpointPingStatus.UNCONFIGURED ||
            resolution.remotePing.status != EndpointPingStatus.UNCONFIGURED

        if (!hasAnyUrl) {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeActionLabel = null,
                    errorMessage = "Configure a Local or Remote Server Address first."
                )
            }
            return
        }

        val activeUrl = resolution.activeUrl
        if (activeUrl == null) {
            val fallbackHint = resolution.fallbackUrl?.let { " Fallback: $it." }.orEmpty()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeActionLabel = null,
                    authCheck = EndpointAuthResult(
                        status = AuthCheckStatus.UNREACHABLE,
                        errorMessage = "Neither server returned HTTP 200."
                    ),
                    errorMessage = "Unreachable — neither server returned HTTP 200.$fallbackHint"
                )
            }
            return
        }

        val activeLabel = formatActiveSourceLabel(resolution.source)
        if (currentApiKey.isEmpty()) {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeActionLabel = null,
                    authCheck = EndpointAuthResult(
                        url = activeUrl,
                        status = AuthCheckStatus.MISSING_KEY,
                        errorMessage = "API key is empty."
                    ),
                    errorMessage = "Server reachable ($activeLabel: $activeUrl), but API key is empty."
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                activeActionLabel = "Validating API key on $activeLabel...",
                authCheck = EndpointAuthResult(
                    url = activeUrl,
                    status = AuthCheckStatus.CHECKING
                )
            )
        }

        val timeoutMs = if (SyncPreferences.isLikelyLocalUrl(activeUrl)) {
            SyncApiClient.LOCAL_PING_TIMEOUT_MS
        } else {
            SyncApiClient.REMOTE_PING_TIMEOUT_MS
        }
        val authResult = apiClient.verifyApiKey(
            baseUrl = activeUrl,
            apiKey = currentApiKey,
            timeoutMs = timeoutMs
        )

        when (authResult.status) {
            AuthCheckStatus.VALID -> {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        authCheck = authResult,
                        statusMessage = "Connected / Active: $activeLabel ($activeUrl) — API key verified.",
                        errorMessage = null
                    )
                }
            }
            AuthCheckStatus.INVALID_KEY -> {
                val codeSuffix = authResult.httpCode?.let { " (HTTP $it)" }.orEmpty()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        authCheck = authResult,
                        statusMessage = null,
                        errorMessage = "Server reachable ($activeLabel: $activeUrl), but API key is invalid$codeSuffix."
                    )
                }
            }
            AuthCheckStatus.MISSING_KEY -> {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        authCheck = authResult,
                        statusMessage = null,
                        errorMessage = "Server reachable ($activeLabel: $activeUrl), but API key is empty."
                    )
                }
            }
            AuthCheckStatus.UNREACHABLE -> {
                val detail = authResult.errorMessage?.let { " ($it)" }.orEmpty()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        authCheck = authResult,
                        statusMessage = null,
                        errorMessage = "Unreachable — connection error verifying API key on $activeUrl$detail."
                    )
                }
            }
            AuthCheckStatus.ERROR, AuthCheckStatus.IDLE, AuthCheckStatus.CHECKING -> {
                val detail = authResult.errorMessage?.let { " ($it)" }.orEmpty()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        authCheck = authResult,
                        statusMessage = null,
                        errorMessage = "Server reachable ($activeLabel: $activeUrl), but API key check failed$detail."
                    )
                }
            }
        }
    }

    private fun resolveRequiredApiKey(): String {
        val currentKey = _uiState.value.apiKey.trim().ifEmpty { SyncPreferences.DEFAULT_API_KEY }
        preferences.setApiKey(currentKey)
        return currentKey
    }

    /**
     * Unified bidirectional sync using Last-Write-Wins (updated_at) and tombstones:
     * 1. Concurrently ping /api/health on Local and Remote URLs (default to Local if both return 200).
     * 2. Pull GET /api/sync/pull?since=0 and merge newer remote creates/updates/tombstones in parent-first order.
     * 3. Push local records + pending tombstones that are newer than or missing on the server (Android species always win ties).
     * 4. Upload any missing tank/species photos via syncMissingPhotos().
     * 5. Update lastSyncTimestamp and return a structured [SyncResult].
     */
    suspend fun syncNow(silent: Boolean = false): SyncResult = withContext(Dispatchers.IO) {
        syncMutex.withLock {
        val currentKey = resolveRequiredApiKey()

        if (!silent) {
            _uiState.update {
                it.copy(
                    apiKey = currentKey,
                    isBusy = true,
                    activeActionLabel = "Resolving server endpoint...",
                    statusMessage = null,
                    errorMessage = null
                )
            }
        }

        // 1. Resolve active endpoint concurrently (defaults to Local URL if both return HTTP 200)
        val resolution = resolveActiveBaseUrl(persistInputs = !silent)
        val currentUrl = resolution.activeUrl
        if (currentUrl == null) {
            val errMsg = "Offline — no configured sync server is reachable."
            if (!silent) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        errorMessage = errMsg
                    )
                }
            }
            return@withContext SyncResult(success = false, errorMessage = errMsg)
        }

        // 2. Pull full snapshot from server so we can accurately diff both directions
        if (!silent) {
            _uiState.update { it.copy(activeActionLabel = "Pulling latest changes...") }
        }
        val pullResult = apiClient.pullChanges(currentUrl, currentKey, since = 0L)
        val pullResponse = pullResult.getOrElse { error ->
            val errMsg = error.localizedMessage ?: "Pull failed."
            if (!silent) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        errorMessage = errMsg
                    )
                }
            }
            return@withContext SyncResult(success = false, activeUrl = currentUrl, errorMessage = errMsg)
        }

        // Build lookup maps of server timestamps, payloads, and species sources before merging
        val serverTimestampById = HashMap<String, Long>(pullResponse.logs.size)
        val serverTimestampBySyncId = HashMap<String, Long>()
        val serverJsonById = HashMap<String, JsonObject>(pullResponse.logs.size)
        val serverJsonBySyncId = HashMap<String, JsonObject>()
        val serverSpeciesSourceById = HashMap<String, String>()
        for (rec in pullResponse.logs) {
            serverTimestampById[rec.id] = rec.updatedAt
            rec.syncId?.takeIf { it.isNotBlank() }?.let { serverTimestampBySyncId[it] = rec.updatedAt }
            val obj = rec.dataJsonObject(json)
            if (obj != null) {
                serverJsonById[rec.id] = obj
                rec.syncId?.takeIf { it.isNotBlank() }?.let { serverJsonBySyncId[it] = obj }
                if (obj.stringOrNull("type") == TYPE_SPECIES) {
                    serverSpeciesSourceById[rec.id] = obj.stringOrNull("source").orEmpty().lowercase()
                }
            }
        }

        val pulledCount = runCatching { mergeIncomingRecords(pullResponse.logs) }.getOrElse { error ->
            val errMsg = error.localizedMessage ?: "Failed to merge pulled records."
            if (!silent) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        errorMessage = errMsg
                    )
                }
            }
            return@withContext SyncResult(success = false, activeUrl = currentUrl, errorMessage = errMsg)
        }

        val pullServerTime = if (pullResponse.resolvedServerTime > 0L) {
            pullResponse.resolvedServerTime
        } else {
            System.currentTimeMillis()
        }

        // 3. Collect local Room records + pending local tombstones that are newer than or missing on server
        if (!silent) {
            _uiState.update { it.copy(activeActionLabel = "Pushing newer local changes...") }
        }
        val mutationVersionAtPushStart = localMutationVersion.get()
        val allLocalRecords = runCatching { collectLocalSyncRecords() }.getOrElse { error ->
            val errMsg = error.localizedMessage ?: "Failed to read local records."
            if (!silent) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        errorMessage = errMsg
                    )
                }
            }
            return@withContext SyncResult(
                success = false,
                pulledCount = pulledCount,
                activeUrl = currentUrl,
                serverTime = pullServerTime,
                errorMessage = errMsg
            )
        }

        val recordsToPush = allLocalRecords.filter { local ->
            val serverTs = serverTimestampById[local.id]
                ?: local.syncId?.let { serverTimestampBySyncId[it] }
            if (serverTs == null) {
                true
            } else {
                val localObj = local.dataJsonObject(json)
                val serverObj = serverJsonById[local.id]
                    ?: local.syncId?.let { serverJsonBySyncId[it] }
                val type = localObj?.stringOrNull("type")
                when (type) {
                    TYPE_SPECIES -> {
                        val serverSource = serverSpeciesSourceById[local.id]
                        serverSource != "android" ||
                            localObj == null ||
                            serverObj == null ||
                            !jsonObjectsEquivalent(localObj, serverObj)
                    }
                    TYPE_TANK_FILTRATION, TYPE_TANK_STOCK -> {
                        localObj == null ||
                            serverObj == null ||
                            !jsonObjectsEquivalent(localObj, serverObj)
                    }
                    TYPE_TANK -> {
                        val hasRealTimestamp = (localObj?.longOrNull("photoUpdatedAt") ?: 0L) > 0L
                        if (hasRealTimestamp) {
                            local.updatedAt > serverTs
                        } else {
                            localObj == null ||
                                serverObj == null ||
                                !jsonObjectsEquivalent(localObj, serverObj, ignoreKeys = setOf("photoUpdatedAt"))
                        }
                    }
                    else -> local.updatedAt > serverTs
                }
            }
        }

        var pushedCount = 0
        var finalServerTime = pullServerTime
        if (recordsToPush.isNotEmpty()) {
            val pushResult = apiClient.pushLogs(currentUrl, currentKey, recordsToPush)
            pushResult.fold(
                onSuccess = { response ->
                    pushedCount = response.synced ?: response.pushed ?: response.count ?: recordsToPush.size
                    finalServerTime = response.serverTime ?: pullServerTime
                },
                onFailure = { error ->
                    preferences.setLastPullTimestamp(pullServerTime)
                    val errMsg = error.localizedMessage ?: "Push failed."
                    if (!silent) {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                activeActionLabel = null,
                                lastPullTimestamp = pullServerTime,
                                errorMessage = errMsg
                            )
                        }
                    }
                    return@withContext SyncResult(
                        success = false,
                        pulledCount = pulledCount,
                        activeUrl = currentUrl,
                        serverTime = pullServerTime,
                        errorMessage = errMsg
                    )
                }
            )
        }

        // 4. Download any tank/species photos missing locally, then upload any missing on server
        val downloadSummary = runCatching {
            downloadMissingPhotos(currentUrl, currentKey, updateProgress = !silent)
        }.getOrElse { error ->
            Log.e(SyncApiClient.TAG, "Photo download sync pass failed unexpectedly", error)
            PhotoDownloadSummary(downloaded = 0, notFound = 0, failed = 1)
        }
        if (!silent) {
            _uiState.update { it.copy(activeActionLabel = "Syncing missing photos...") }
        }
        val photoSummary = runCatching {
            syncMissingPhotos(currentUrl, currentKey)
        }.getOrElse { error ->
            Log.e(SyncApiClient.TAG, "Photo diff sync pass failed unexpectedly", error)
            PhotoUploadSummary(uploaded = 0, skipped = 0, missingLocal = 0, failed = 1)
        }

        // 5. Update sync timestamps, clear dirty flag if no newer local edits occurred, and update UI state
        preferences.setLastPullTimestamp(pullServerTime)
        preferences.setLastSyncTimestamp(finalServerTime)
        clearDirtyIfUnchanged(mutationVersionAtPushStart)

        val result = SyncResult(
            success = true,
            pulledCount = pulledCount,
            pushedCount = pushedCount,
            photosUploaded = photoSummary.uploaded,
            activeUrl = currentUrl,
            serverTime = finalServerTime
        )

        val statusMsg = buildString {
            when {
                pulledCount > 0 || pushedCount > 0 -> {
                    append("Synced ($pulledCount pulled, $pushedCount pushed).")
                }
                else -> append("Synced — already up to date.")
            }
            if (downloadSummary.downloaded > 0) {
                append(" Downloaded ${downloadSummary.downloaded} photo(s).")
            }
            if (downloadSummary.failed > 0) {
                append(" ${downloadSummary.failed} photo download(s) failed.")
            }
            if (photoSummary.uploaded > 0) {
                append(" Uploaded ${photoSummary.uploaded} photo(s).")
            }
            if (photoSummary.failed > 0) {
                append(" ${photoSummary.failed} photo upload(s) failed.")
            }
        }

        _uiState.update {
            it.copy(
                isBusy = false,
                activeActionLabel = null,
                lastSyncTimestamp = finalServerTime,
                lastPullTimestamp = pullServerTime,
                statusMessage = if (silent) it.statusMessage else statusMsg,
                errorMessage = if (silent) it.errorMessage else null
            )
        }

        result
        }
    }

    suspend fun pushLocalData() {
        val currentKey = resolveRequiredApiKey()

        _uiState.update {
            it.copy(
                apiKey = currentKey,
                isBusy = true,
                activeActionLabel = "Resolving server endpoint...",
                statusMessage = null,
                errorMessage = null
            )
        }

        val resolution = resolveActiveBaseUrl(persistInputs = true)
        val currentUrl = resolution.activeUrl
        if (currentUrl == null) {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeActionLabel = null,
                    errorMessage = "Offline — no configured sync server is reachable."
                )
            }
            return
        }

        _uiState.update { it.copy(activeActionLabel = "Pulling latest changes...") }

        // Step 1: Pull remote changes since last pull timestamp
        val lastPullSince = preferences.getLastPullTimestamp()
        val pullResult = apiClient.pullChanges(currentUrl, currentKey, lastPullSince)
        val pullResponse = pullResult.getOrElse { error ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeActionLabel = null,
                    errorMessage = error.localizedMessage ?: "Pull before push failed."
                )
            }
            return
        }

        // Step 2: Upsert pulled records into Room (matching by syncId, preserving newer local edits)
        val pulledMergedCount = runCatching { mergeIncomingRecords(pullResponse.logs) }.getOrElse { error ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeActionLabel = null,
                    errorMessage = error.localizedMessage ?: "Failed to merge pulled records."
                )
            }
            return
        }

        val pullServerTime = if (pullResponse.resolvedServerTime > 0L) {
            pullResponse.resolvedServerTime
        } else {
            System.currentTimeMillis()
        }

        _uiState.update {
            it.copy(activeActionLabel = "Pushing local data...")
        }

        // Step 3: Push local records to server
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
                val serverTime = response.serverTime ?: pullServerTime
                preferences.setLastPullTimestamp(pullServerTime)
                preferences.setLastSyncTimestamp(serverTime)

                val photoSummary = runCatching {
                    syncMissingPhotos(currentUrl, currentKey)
                }.getOrElse { error ->
                    Log.e(SyncApiClient.TAG, "Photo diff sync pass failed unexpectedly", error)
                    PhotoUploadSummary(uploaded = 0, skipped = 0, missingLocal = 0, failed = 1)
                }

                val statusMsg = buildString {
                    append("Pulled ${pullResponse.logs.size} (merged $pulledMergedCount); pushed $count record(s).")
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
                        lastPullTimestamp = pullServerTime,
                        statusMessage = statusMsg
                    )
                }
            },
            onFailure = { error ->
                // Still advance lastPullTimestamp if the pull & merge succeeded
                preferences.setLastPullTimestamp(pullServerTime)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeActionLabel = null,
                        lastPullTimestamp = pullServerTime,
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

    private data class PhotoDownloadSummary(
        val downloaded: Int,
        val notFound: Int,
        val failed: Int
    )

    private sealed class MissingPhotoTask {
        data class Tank(val entity: TankEntity, val rawPhotoFileName: String) : MissingPhotoTask()
        data class Species(val entity: SpeciesEntity, val rawCachedImageUri: String) : MissingPhotoTask()
    }

    /**
     * Downloads any tank display photos or custom species photos referenced in Room whose local
     * file is missing on disk. Updates each Room entity's photo path/URI field atomically after
     * saving, never overwriting a valid local photo on 404 or error.
     */
    private suspend fun downloadMissingPhotos(
        baseUrl: String,
        apiKey: String,
        updateProgress: Boolean = true
    ): PhotoDownloadSummary = withContext(Dispatchers.IO) {
        val tasks = mutableListOf<MissingPhotoTask>()

        database.tankDao().getAllTanks().forEach { tank ->
            val rawName = tank.photoFileName?.trim().orEmpty()
            if (rawName.isBlank()) return@forEach
            val existingLocal = TankPhotoStorage.resolveDisplayFile(appContext, rawName)
            if (existingLocal == null) {
                tasks.add(MissingPhotoTask.Tank(tank, rawName))
            }
        }

        database.speciesDao().getAllSpecies().forEach { species ->
            val rawUri = species.cachedImageUri?.trim().orEmpty()
            if (rawUri.isBlank()) return@forEach
            if (rawUri.startsWith("http://", ignoreCase = true) ||
                rawUri.startsWith("https://", ignoreCase = true)
            ) {
                return@forEach
            }
            val existingLocal = SpeciesPhotoRepository.resolveLocalPhotoFile(appContext, rawUri)
            if (existingLocal == null) {
                tasks.add(MissingPhotoTask.Species(species, rawUri))
            }
        }

        if (tasks.isEmpty()) {
            return@withContext PhotoDownloadSummary(downloaded = 0, notFound = 0, failed = 0)
        }

        val speciesPhotosDir = File(appContext.filesDir, SpeciesPhotoRepository.SPECIES_PHOTOS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        val tankPhotosDir = TankPhotoStorage.photosDir(appContext)

        var downloaded = 0
        var notFound = 0
        var failed = 0

        for ((index, task) in tasks.withIndex()) {
            if (updateProgress) {
                _uiState.update {
                    it.copy(activeActionLabel = "Downloading photos (${index + 1}/${tasks.size})...")
                }
            }

            when (task) {
                is MissingPhotoTask.Tank -> {
                    val tank = task.entity
                    when (val result = apiClient.downloadTankPhoto(baseUrl, apiKey, tank.id)) {
                        is SyncApiClient.MediaDownloadResult.Success -> {
                            val ext = extFromContentTypeOrName(result.contentType, task.rawPhotoFileName)
                            val targetName = resolveSafeLocalFileName(
                                rawName = task.rawPhotoFileName,
                                fallbackBase = "${tank.id}_display",
                                ext = ext
                            )
                            val targetFile = File(tankPhotosDir, targetName)
                            if (writeBytesAtomically(targetFile, result.bytes)) {
                                val updatedTank = tank.copy(
                                    photoFileName = targetName,
                                    photoUpdatedAt = if (tank.photoUpdatedAt > 0L) {
                                        tank.photoUpdatedAt
                                    } else {
                                        System.currentTimeMillis()
                                    }
                                )
                                database.tankDao().update(updatedTank)
                                downloaded++
                                if (BuildConfig.DEBUG) {
                                    Log.d(
                                        SyncApiClient.TAG,
                                        "Restored tank photo [${index + 1}/${tasks.size}]: tankId=${tank.id} -> ${targetFile.absolutePath} (${result.bytes.size} bytes)"
                                    )
                                }
                            } else {
                                failed++
                                Log.w(SyncApiClient.TAG, "Failed to write restored tank photo for tankId=${tank.id} to ${targetFile.absolutePath}")
                            }
                        }
                        is SyncApiClient.MediaDownloadResult.NotFound -> {
                            notFound++
                            Log.w(SyncApiClient.TAG, "Tank photo not found on server (404) for tankId=${tank.id}: ${result.url}")
                        }
                        is SyncApiClient.MediaDownloadResult.Error -> {
                            failed++
                            Log.w(
                                SyncApiClient.TAG,
                                "Failed to download tank photo for tankId=${tank.id} (status=${result.httpCode ?: "n/a"}, url=${result.url ?: "n/a"}): ${result.message}"
                            )
                        }
                    }
                }

                is MissingPhotoTask.Species -> {
                    val species = task.entity
                    val remoteFilename = extractStableFilename(task.rawCachedImageUri)
                    when (val result = apiClient.downloadSpeciesPhoto(baseUrl, apiKey, species.id, remoteFilename)) {
                        is SyncApiClient.MediaDownloadResult.Success -> {
                            val ext = extFromContentTypeOrName(result.contentType, remoteFilename)
                            val targetName = resolveSafeLocalFileName(
                                rawName = remoteFilename,
                                fallbackBase = "species_${species.id}",
                                ext = ext
                            )
                            val targetFile = File(speciesPhotosDir, targetName)
                            if (writeBytesAtomically(targetFile, result.bytes)) {
                                val localUri = Uri.fromFile(targetFile).toString()
                                database.speciesDao().update(species.copy(cachedImageUri = localUri))
                                appPreferences?.setSpeciesPhotoUpdatedAt(species.id, System.currentTimeMillis())
                                downloaded++
                                if (BuildConfig.DEBUG) {
                                    Log.d(
                                        SyncApiClient.TAG,
                                        "Restored species photo [${index + 1}/${tasks.size}]: speciesId=${species.id} -> $localUri (${result.bytes.size} bytes)"
                                    )
                                }
                            } else {
                                failed++
                                Log.w(SyncApiClient.TAG, "Failed to write restored species photo for speciesId=${species.id} to ${targetFile.absolutePath}")
                            }
                        }
                        is SyncApiClient.MediaDownloadResult.NotFound -> {
                            notFound++
                            Log.w(SyncApiClient.TAG, "Species photo not found on server (404) for speciesId=${species.id}: ${result.url}")
                        }
                        is SyncApiClient.MediaDownloadResult.Error -> {
                            failed++
                            Log.w(
                                SyncApiClient.TAG,
                                "Failed to download species photo for speciesId=${species.id} (status=${result.httpCode ?: "n/a"}, url=${result.url ?: "n/a"}): ${result.message}"
                            )
                        }
                    }
                }
            }
        }

        if (downloaded > 0) {
            refreshImageCaches()
        }

        Log.d(
            SyncApiClient.TAG,
            "Photo download sync complete: downloaded=$downloaded, notFound=$notFound, failed=$failed (checked=${tasks.size})"
        )
        PhotoDownloadSummary(downloaded = downloaded, notFound = notFound, failed = failed)
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun refreshImageCaches() {
        runCatching {
            val loader = appContext.imageLoader
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }.onFailure { err ->
            Log.w(SyncApiClient.TAG, "Failed to clear Coil image caches after photo restore: ${err.message}")
        }
    }

    private fun extFromContentTypeOrName(contentType: String?, rawName: String?): String {
        val ct = contentType?.lowercase().orEmpty()
        return when {
            ct.contains("png") -> "png"
            ct.contains("webp") -> "webp"
            ct.contains("jpeg") || ct.contains("jpg") -> "jpg"
            else -> when (rawName?.substringAfterLast('.', "")?.substringBefore('?')?.lowercase()) {
                "png" -> "png"
                "webp" -> "webp"
                else -> "jpg"
            }
        }
    }

    private fun resolveSafeLocalFileName(
        rawName: String?,
        fallbackBase: String,
        ext: String
    ): String {
        val extracted = rawName?.let { extractStableFilename(it) }
        if (!extracted.isNullOrBlank()) {
            val currentExt = extracted.substringAfterLast('.', "").lowercase()
            return if (currentExt in setOf("jpg", "jpeg", "png", "webp")) {
                extracted
            } else {
                "$extracted.$ext"
            }
        }
        return "$fallbackBase.$ext"
    }

    private fun writeBytesAtomically(destination: File, bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        return try {
            destination.parentFile?.mkdirs()
            val temp = File(destination.parentFile, "${destination.name}.tmp")
            temp.writeBytes(bytes)
            if (destination.exists()) {
                destination.delete()
            }
            if (!temp.renameTo(destination)) {
                temp.copyTo(destination, overwrite = true)
                temp.delete()
            }
            destination.exists() && destination.length() > 0L
        } catch (e: Exception) {
            Log.w(SyncApiClient.TAG, "writeBytesAtomically failed for ${destination.absolutePath}: ${e.message}")
            false
        }
    }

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
                CATEGORY_TANK -> {
                    val lastUploaded = ref.tankId?.let { preferences.getLastUploadedPhotoTimestamp(it) } ?: 0L
                    val hasUniqueOnServer = ref.tankId != null && serverTankFiles.any { name ->
                        name.contains("_${ref.tankId}_")
                    }
                    val upToDate = hasUniqueOnServer && ref.photoUpdatedAt > 0L && ref.photoUpdatedAt <= lastUploaded
                    !upToDate
                }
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
                mimeType = mimeType,
                tankId = ref.tankId
            )

            uploadResult.fold(
                onSuccess = { response ->
                    uploaded++
                    val serverFilename = response.photoFileName ?: response.filename ?: ref.filename
                    if (ref.tankId != null) {
                        val stamp = maxOf(ref.photoUpdatedAt, response.photoUpdatedAt ?: 0L)
                        if (stamp > 0L) {
                            preferences.setLastUploadedPhotoTimestamp(ref.tankId, stamp)
                        }
                    }
                    if (BuildConfig.DEBUG) {
                        Log.d(
                            SyncApiClient.TAG,
                            "Synced ${ref.category} photo '${ref.filename}' -> server='$serverFilename' (${response.mediaUrl ?: response.url ?: "/media/${ref.category}/$serverFilename"})"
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
                    } else if (ref.category == CATEGORY_SPECIES) {
                        SpeciesPhotoRepository.resolveLocalPhotoFile(appContext, source)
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
        val currentKey = resolveRequiredApiKey()

        _uiState.update {
            it.copy(
                apiKey = currentKey,
                isBusy = true,
                activeActionLabel = "Resolving server endpoint...",
                statusMessage = null,
                errorMessage = null
            )
        }

        val resolution = resolveActiveBaseUrl(persistInputs = true)
        val currentUrl = resolution.activeUrl
        if (currentUrl == null) {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeActionLabel = null,
                    errorMessage = "Offline — no configured sync server is reachable."
                )
            }
            return
        }

        _uiState.update { it.copy(activeActionLabel = "Pulling from server...") }

        val pullResult = apiClient.pullChanges(currentUrl, currentKey, since)
        pullResult.fold(
            onSuccess = { response ->
                val mergeResult = runCatching { mergeIncomingRecords(response.logs) }
                mergeResult.fold(
                    onSuccess = { mergedCount ->
                        val downloadSummary = runCatching {
                            downloadMissingPhotos(currentUrl, currentKey, updateProgress = true)
                        }.getOrElse { error ->
                            Log.e(SyncApiClient.TAG, "Photo download after pull failed unexpectedly", error)
                            PhotoDownloadSummary(downloaded = 0, notFound = 0, failed = 1)
                        }
                        val newTimestamp = if (response.resolvedServerTime > 0L) {
                            response.resolvedServerTime
                        } else {
                            System.currentTimeMillis()
                        }
                        preferences.setLastPullTimestamp(newTimestamp)
                        preferences.setLastSyncTimestamp(newTimestamp)
                        val statusMsg = buildString {
                            append("Pulled ${response.logs.size} record(s); merged $mergedCount newer.")
                            if (downloadSummary.downloaded > 0) {
                                append(" Downloaded ${downloadSummary.downloaded} photo(s).")
                            }
                            if (downloadSummary.failed > 0) {
                                append(" ${downloadSummary.failed} photo download(s) failed.")
                            }
                        }
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                activeActionLabel = null,
                                lastSyncTimestamp = newTimestamp,
                                lastPullTimestamp = newTimestamp,
                                statusMessage = statusMsg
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
        val currentKey = resolveRequiredApiKey()
        val resolution = resolveActiveBaseUrl(persistInputs = true)
        val currentUrl = resolution.activeUrl
            ?: return Result.failure(IllegalStateException("Offline — no configured sync server is reachable."))
        return apiClient.exportSnapshot(currentUrl, currentKey)
    }

    suspend fun restoreFromExport(): Result<Int> {
        val currentKey = resolveRequiredApiKey()

        _uiState.update {
            it.copy(
                apiKey = currentKey,
                isBusy = true,
                activeActionLabel = "Resolving server endpoint...",
                statusMessage = null,
                errorMessage = null
            )
        }

        val resolution = resolveActiveBaseUrl(persistInputs = true)
        val currentUrl = resolution.activeUrl
        if (currentUrl == null) {
            val message = "Offline — no configured sync server is reachable."
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeActionLabel = null,
                    errorMessage = message
                )
            }
            return Result.failure(IllegalStateException(message))
        }

        _uiState.update { it.copy(activeActionLabel = "Restoring snapshot from /api/export...") }

        val exportResult = apiClient.exportSnapshot(currentUrl, currentKey)
        return exportResult.fold(
            onSuccess = { export ->
                val mergeResult = runCatching { mergeIncomingRecords(export.logs) }
                mergeResult.fold(
                    onSuccess = { mergedCount ->
                        val downloadSummary = runCatching {
                            downloadMissingPhotos(currentUrl, currentKey, updateProgress = true)
                        }.getOrElse { error ->
                            Log.e(SyncApiClient.TAG, "Photo download after export restore failed unexpectedly", error)
                            PhotoDownloadSummary(downloaded = 0, notFound = 0, failed = 1)
                        }
                        val newTimestamp = if (export.exportedAt > 0L) {
                            export.exportedAt
                        } else {
                            System.currentTimeMillis()
                        }
                        preferences.setLastSyncTimestamp(newTimestamp)
                        val statusMsg = buildString {
                            append("Restored ${export.logs.size} record(s) from export; merged $mergedCount newer.")
                            if (downloadSummary.downloaded > 0) {
                                append(" Downloaded ${downloadSummary.downloaded} photo(s).")
                            }
                            if (downloadSummary.failed > 0) {
                                append(" ${downloadSummary.failed} photo download(s) failed.")
                            }
                        }
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                activeActionLabel = null,
                                lastSyncTimestamp = newTimestamp,
                                statusMessage = statusMsg
                            )
                        }
                        Result.success(export.logs.size)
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
                        Result.failure(error)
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
                Result.failure(error)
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
                    put("isPublicShowcase", tank.isPublicShowcase)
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
                    put("syncId", log.syncId)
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
                        updatedAt = updatedAt,
                        syncId = log.syncId
                    )
                )
            }

            database.waterChangeDao().getAllWaterChanges().forEach { change ->
                val dataObj = buildJsonObject {
                    put("type", TYPE_WATER_CHANGE)
                    put("id", change.id)
                    put("syncId", change.syncId)
                    put("tankId", change.tankId)
                    put("timestamp", change.timestamp)
                    put("percentChanged", change.percentChanged)
                    put("gallonsChanged", change.gallonsChanged)
                    put("additives", change.additives)
                    put("notes", change.notes)
                    change.reminderId?.let { put("reminderId", it) }
                    put("updatedAtMillis", change.timestamp)
                }
                records.add(
                    SyncLogRecord(
                        id = "water_change_${change.id}",
                        tankId = change.tankId.toString(),
                        dataJson = JsonPrimitive(dataObj.toString()),
                        updatedAt = change.timestamp,
                        syncId = change.syncId
                    )
                )
            }

            database.maintenanceReminderDao().getAllReminders().forEach { reminder ->
                val effectiveUpdatedAt = if (reminder.updatedAtMillis > 0L) reminder.updatedAtMillis else now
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
                    reminder.startDateMillis?.let { put("startDateMillis", it) }
                    put("updatedAtMillis", effectiveUpdatedAt)
                    put("isRepeating", reminder.isRepeating)
                    put("repeatInterval", reminder.repeatInterval)
                    put("repeatUnit", reminder.repeatUnit)
                    reminder.repeatDayOfWeek?.let { put("repeatDayOfWeek", it) }
                }
                records.add(
                    SyncLogRecord(
                        id = "reminder_${reminder.id}",
                        tankId = reminder.tankId.toString(),
                        dataJson = JsonPrimitive(dataObj.toString()),
                        updatedAt = effectiveUpdatedAt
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
                    put("source", "android")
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

            // Include pending local tombstones so deletions sync to the server and Web UI
            database.syncTombstoneDao().getAll().forEach { tombstone ->
                val dataObj = buildJsonObject {
                    put("type", tombstone.type)
                    put("id", tombstone.id)
                    put("tankId", tombstone.tankId)
                    tombstone.syncId?.let { put("syncId", it) }
                    put("deleted", true)
                    put("is_deleted", 1)
                    put("updatedAtMillis", tombstone.updatedAt)
                }
                records.add(
                    SyncLogRecord(
                        id = tombstone.id,
                        tankId = tombstone.tankId,
                        dataJson = JsonPrimitive(dataObj.toString()),
                        updatedAt = tombstone.updatedAt,
                        syncId = tombstone.syncId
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
                    TYPE_WATER_CHANGE -> 6
                    TYPE_MAINTENANCE_LOG -> 7
                    else -> 99
                }
            }

            var mergedCount = 0

            isMergingRemote = true
            try {
            database.withTransaction {
                val tankDao = database.tankDao()
                val filtrationDao = database.tankFiltrationDao()
                val speciesDao = database.speciesDao()
                val stockDao = database.tankStockDao()
                val careCacheDao = database.speciesCareCacheDao()
                val waterLogDao = database.waterLogDao()
                val waterChangeDao = database.waterChangeDao()
                val reminderDao = database.maintenanceReminderDao()
                val tombstoneDao = database.syncTombstoneDao()

                val existingTanksById = tankDao.getAllTanks().associateBy { it.id }.toMutableMap()
                val existingFiltrationsById = filtrationDao.getAllFiltrations().associateBy { it.id }.toMutableMap()
                val existingSpeciesList = speciesDao.getAllSpecies()
                val existingSpeciesById = existingSpeciesList.associateBy { it.id }.toMutableMap()
                val existingSpeciesByNameKey = existingSpeciesList.associateBy {
                    it.commonName.trim().lowercase() to it.scientificName.trim().lowercase()
                }.toMutableMap()
                val existingSpeciesBySyncId = mutableMapOf<String, SpeciesEntity>()
                val speciesIdRemap = mutableMapOf<Long, Long>()
                val existingStockList = stockDao.getAllStock()
                val existingStockById = existingStockList.associateBy { it.id }.toMutableMap()
                val existingStockByCompositeKey = existingStockList.associateBy {
                    Triple(it.tankId, it.speciesId, it.sizeStage)
                }.toMutableMap()
                val existingCareCacheBySlug = careCacheDao.getAll().associateBy { it.slug }.toMutableMap()
                val existingWaterLogs = waterLogDao.getAllLogs()
                val existingWaterLogsById = existingWaterLogs.associateBy { it.id }.toMutableMap()
                val existingWaterLogsBySyncId = existingWaterLogs.associateBy { it.syncId }.toMutableMap()
                val existingWaterChanges = waterChangeDao.getAllWaterChanges()
                val existingWaterChangesById = existingWaterChanges.associateBy { it.id }.toMutableMap()
                val existingWaterChangesBySyncId = existingWaterChanges.associateBy { it.syncId }.toMutableMap()
                val existingRemindersById = reminderDao.getAllReminders().associateBy { it.id }.toMutableMap()
                val existingMaintenanceLogsById = reminderDao.getAllCompletionLogs().associateBy { it.id }.toMutableMap()
                val existingTombstonesById = tombstoneDao.getAll().associateBy { it.id }.toMutableMap()

                for ((record, type, obj) in ordered) {
                    val isDeleted = obj.booleanOrNull("deleted") == true ||
                        obj.intOrNull("is_deleted") == 1 ||
                        obj.booleanOrNull("is_deleted") == true
                    val incomingTs = obj.longOrNull("updatedAtMillis") ?: record.updatedAt

                    if (isDeleted) {
                        val localTombstone = existingTombstonesById[record.id]
                        if (localTombstone != null && localTombstone.updatedAt > incomingTs) {
                            continue
                        }

                        var deletedLocal = false
                        when (type) {
                            TYPE_TANK -> {
                                val tankId = obj.longOrNull("id") ?: record.id.removePrefix("tank_").toLongOrNull() ?: record.tankId.toLongOrNull()
                                val existing = tankId?.let { existingTanksById[it] }
                                val localTs = existing?.photoUpdatedAt ?: -1L
                                if (existing != null && incomingTs >= localTs) {
                                    tankDao.delete(existing)
                                    existingTanksById.remove(existing.id)
                                    deletedLocal = true
                                }
                            }
                            TYPE_TANK_FILTRATION -> {
                                val filtrationId = obj.longOrNull("id") ?: record.id.removePrefix("filtration_").toLongOrNull()
                                val existing = filtrationId?.let { existingFiltrationsById[it] }
                                if (existing != null && incomingTs >= 0L) {
                                    filtrationDao.deleteById(existing.id)
                                    existingFiltrationsById.remove(existing.id)
                                    deletedLocal = true
                                }
                            }
                            TYPE_SPECIES -> {
                                val speciesId = obj.longOrNull("id") ?: record.id.removePrefix("species_").toLongOrNull()
                                val existing = speciesId?.let { existingSpeciesById[it] }
                                if (existing != null && incomingTs >= 0L) {
                                    val oldNameKey = existing.commonName.trim().lowercase() to existing.scientificName.trim().lowercase()
                                    speciesDao.deleteByIds(listOf(existing.id))
                                    existingSpeciesById.remove(existing.id)
                                    if (existingSpeciesByNameKey[oldNameKey]?.id == existing.id) {
                                        existingSpeciesByNameKey.remove(oldNameKey)
                                    }
                                    deletedLocal = true
                                }
                            }
                            TYPE_TANK_STOCK -> {
                                val stockId = obj.longOrNull("id") ?: record.id.removePrefix("stock_").toLongOrNull()
                                val existing = stockId?.let { existingStockById[it] }
                                if (existing != null && incomingTs >= 0L) {
                                    stockDao.deleteById(existing.id)
                                    existingStockById.remove(existing.id)
                                    existingStockByCompositeKey.remove(Triple(existing.tankId, existing.speciesId, existing.sizeStage))
                                    deletedLocal = true
                                }
                            }
                            TYPE_WATER_LOG -> {
                                val incomingSyncId = obj.stringOrNull("syncId")?.takeIf { it.isNotBlank() }
                                    ?: obj.stringOrNull("sync_id")?.takeIf { it.isNotBlank() }
                                    ?: record.syncId?.takeIf { it.isNotBlank() }
                                val logId = obj.longOrNull("id") ?: record.id.removePrefix("water_log_").toLongOrNull()
                                val existing = (incomingSyncId?.let { existingWaterLogsBySyncId[it] ?: waterLogDao.getBySyncId(it) })
                                    ?: logId?.let { existingWaterLogsById[it] }
                                val localTs = existing?.let { it.updatedAtMillis ?: it.timestampMillis } ?: -1L
                                if (existing != null && incomingTs >= localTs) {
                                    waterLogDao.delete(existing)
                                    existingWaterLogsById.remove(existing.id)
                                    existingWaterLogsBySyncId.remove(existing.syncId)
                                    deletedLocal = true
                                }
                            }
                            TYPE_WATER_CHANGE -> {
                                val incomingSyncId = obj.stringOrNull("syncId")?.takeIf { it.isNotBlank() }
                                    ?: obj.stringOrNull("sync_id")?.takeIf { it.isNotBlank() }
                                    ?: record.syncId?.takeIf { it.isNotBlank() }
                                val changeId = obj.longOrNull("id") ?: record.id.removePrefix("water_change_").toLongOrNull()
                                val existing = (incomingSyncId?.let { existingWaterChangesBySyncId[it] ?: waterChangeDao.getBySyncId(it) })
                                    ?: changeId?.let { existingWaterChangesById[it] }
                                val localTs = existing?.timestamp ?: -1L
                                if (existing != null && incomingTs >= localTs) {
                                    waterChangeDao.delete(existing)
                                    existingWaterChangesById.remove(existing.id)
                                    existingWaterChangesBySyncId.remove(existing.syncId)
                                    deletedLocal = true
                                }
                            }
                            TYPE_MAINTENANCE_REMINDER -> {
                                val reminderId = obj.longOrNull("id") ?: record.id.removePrefix("reminder_").toLongOrNull()
                                val existing = reminderId?.let { existingRemindersById[it] }
                                val localTs = existing?.nextDueMillis ?: -1L
                                if (existing != null && incomingTs >= localTs) {
                                    reminderDao.delete(existing)
                                    existingRemindersById.remove(existing.id)
                                    deletedLocal = true
                                }
                            }
                            TYPE_MAINTENANCE_LOG -> {
                                val logId = obj.longOrNull("id") ?: record.id.removePrefix("maintenance_log_").toLongOrNull()
                                val existing = logId?.let { existingMaintenanceLogsById[it] }
                                val localTs = existing?.completedAtMillis ?: -1L
                                if (existing != null && incomingTs >= localTs) {
                                    reminderDao.deleteCompletionLogById(existing.id)
                                    existingMaintenanceLogsById.remove(existing.id)
                                    deletedLocal = true
                                }
                            }
                            TYPE_SPECIES_CARE_CACHE -> {
                                val slug = obj.stringOrNull("slug")?.takeIf { it.isNotBlank() }
                                    ?: record.id.removePrefix("care_").takeIf { it.isNotBlank() }
                                val existing = slug?.let { existingCareCacheBySlug[it] }
                                val localTs = existing?.fetchedAtMillis ?: -1L
                                if (existing != null && incomingTs >= localTs) {
                                    careCacheDao.deleteBySlug(existing.slug)
                                    existingCareCacheBySlug.remove(existing.slug)
                                    deletedLocal = true
                                }
                            }
                        }

                        val newTombstone = SyncTombstoneEntity(
                            id = record.id,
                            type = type,
                            tankId = record.tankId,
                            syncId = record.syncId ?: obj.stringOrNull("syncId"),
                            deleted = true,
                            updatedAt = incomingTs
                        )
                        if (localTombstone == null || incomingTs > localTombstone.updatedAt) {
                            tombstoneDao.upsert(newTombstone)
                            existingTombstonesById[record.id] = newTombstone
                            if (deletedLocal) mergedCount++
                        }
                        continue
                    }

                    // If local has a strictly newer deletion tombstone, keep the deletion so it wins & pushes back
                    val localTombstone = existingTombstonesById[record.id]
                    if (localTombstone != null && localTombstone.updatedAt > incomingTs) {
                        continue
                    }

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
                                photoFileName = obj.stringOrNull("photoFileName")?.trim()?.takeIf { it.isNotBlank() }
                                    ?: existing?.photoFileName,
                                photoPanX = obj.floatOrNull("photoPanX") ?: existing?.photoPanX ?: 0f,
                                photoPanY = obj.floatOrNull("photoPanY") ?: existing?.photoPanY ?: 0f,
                                photoZoom = obj.floatOrNull("photoZoom") ?: existing?.photoZoom ?: 1f,
                                photoRotationDeg = obj.floatOrNull("photoRotationDeg") ?: existing?.photoRotationDeg ?: 0f,
                                photoUpdatedAt = obj.longOrNull("photoUpdatedAt") ?: record.updatedAt,
                                lightHoursPerDay = obj.floatOrNull("lightHoursPerDay") ?: existing?.lightHoursPerDay ?: 8f,
                                isPlanted = obj.booleanOrNull("isPlanted") ?: existing?.isPlanted ?: false,
                                isPublicShowcase = obj.booleanOrNull("isPublicShowcase")
                                    ?: obj.booleanOrNull("is_public_showcase")
                                    ?: existing?.isPublicShowcase
                                    ?: false
                            )
                            if (existing == null) {
                                tankDao.insert(entity)
                                existingTanksById[tankId] = entity
                                mergedCount++
                            } else if (entity.copy(photoUpdatedAt = existing.photoUpdatedAt) != existing) {
                                tankDao.update(entity)
                                existingTanksById[tankId] = entity
                                mergedCount++
                            } else {
                                existingTanksById[tankId] = existing
                            }
                        }

                        TYPE_WATER_LOG -> {
                            val incomingSyncId = obj.stringOrNull("syncId")?.takeIf { it.isNotBlank() }
                                ?: obj.stringOrNull("sync_id")?.takeIf { it.isNotBlank() }
                                ?: record.syncId?.takeIf { it.isNotBlank() }
                            val logId = obj.longOrNull("id")
                            val tankId = obj.longOrNull("tankId") ?: record.tankId.toLongOrNull() ?: continue
                            if (!existingTanksById.containsKey(tankId)) continue

                            // Match by syncId first to prevent duplicates across web & mobile;
                            // fall back to numeric Room ID for legacy records.
                            val existing = (incomingSyncId?.let {
                                existingWaterLogsBySyncId[it] ?: waterLogDao.getBySyncId(it)
                            }) ?: logId?.let { existingWaterLogsById[it] }

                            val incomingUpdatedAt = obj.longOrNull("updatedAtMillis") ?: record.updatedAt
                            val localUpdatedAt = existing?.let { it.updatedAtMillis ?: it.timestampMillis } ?: -1L
                            if (existing != null && incomingUpdatedAt <= localUpdatedAt) continue

                            val resolvedSyncId = existing?.syncId
                                ?: incomingSyncId
                                ?: java.util.UUID.randomUUID().toString()
                            val targetId = when {
                                existing != null -> existing.id
                                logId != null && !existingWaterLogsById.containsKey(logId) -> logId
                                else -> 0L
                            }

                            val entity = WaterLogEntity(
                                id = targetId,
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
                                updatedAtMillis = incomingUpdatedAt,
                                syncId = resolvedSyncId
                            )
                            val savedEntity = if (existing == null) {
                                val insertedId = waterLogDao.insert(entity)
                                mergedCount++
                                entity.copy(id = insertedId)
                            } else if (entity.copy(updatedAtMillis = existing.updatedAtMillis) != existing) {
                                waterLogDao.update(entity)
                                mergedCount++
                                entity
                            } else {
                                existing
                            }
                            existingWaterLogsById[savedEntity.id] = savedEntity
                            existingWaterLogsBySyncId[savedEntity.syncId] = savedEntity
                        }

                        TYPE_WATER_CHANGE -> {
                            val incomingSyncId = obj.stringOrNull("syncId")?.takeIf { it.isNotBlank() }
                                ?: obj.stringOrNull("sync_id")?.takeIf { it.isNotBlank() }
                                ?: record.syncId?.takeIf { it.isNotBlank() }
                            val changeId = obj.longOrNull("id")
                            val tankId = obj.longOrNull("tankId") ?: record.tankId.toLongOrNull() ?: continue
                            if (!existingTanksById.containsKey(tankId)) continue

                            val existing = (incomingSyncId?.let {
                                existingWaterChangesBySyncId[it] ?: waterChangeDao.getBySyncId(it)
                            }) ?: changeId?.let { existingWaterChangesById[it] }

                            val incomingUpdatedAt = obj.longOrNull("updatedAtMillis") ?: record.updatedAt
                            val localUpdatedAt = existing?.timestamp ?: -1L
                            if (existing != null && incomingUpdatedAt <= localUpdatedAt) continue

                            val resolvedSyncId = existing?.syncId
                                ?: incomingSyncId
                                ?: java.util.UUID.randomUUID().toString()
                            val targetId = when {
                                existing != null -> existing.id
                                changeId != null && !existingWaterChangesById.containsKey(changeId) -> changeId
                                else -> 0L
                            }

                            val entity = WaterChangeEntity(
                                id = targetId,
                                syncId = resolvedSyncId,
                                tankId = tankId,
                                timestamp = obj.longOrNull("timestamp") ?: existing?.timestamp ?: record.updatedAt,
                                percentChanged = obj.intOrNull("percentChanged") ?: existing?.percentChanged ?: 25,
                                gallonsChanged = obj.doubleOrNull("gallonsChanged") ?: existing?.gallonsChanged ?: 0.0,
                                additives = obj.stringOrNull("additives") ?: existing?.additives.orEmpty(),
                                notes = obj.stringOrNull("notes") ?: existing?.notes.orEmpty(),
                                reminderId = obj.longOrNull("reminderId") ?: existing?.reminderId
                            )
                            val savedEntity = if (existing == null) {
                                val insertedId = waterChangeDao.insert(entity)
                                mergedCount++
                                entity.copy(id = insertedId)
                            } else if (entity != existing) {
                                waterChangeDao.update(entity)
                                mergedCount++
                                entity
                            } else {
                                existing
                            }
                            existingWaterChangesById[savedEntity.id] = savedEntity
                            existingWaterChangesBySyncId[savedEntity.syncId] = savedEntity
                        }

                        TYPE_MAINTENANCE_REMINDER -> {
                            val reminderId = obj.longOrNull("id") ?: continue
                            val tankId = obj.longOrNull("tankId") ?: record.tankId.toLongOrNull() ?: continue
                            if (!existingTanksById.containsKey(tankId)) continue

                            val existing = existingRemindersById[reminderId]
                            val incomingUpdatedAt = obj.longOrNull("updatedAtMillis") ?: record.updatedAt
                            val localUpdatedAt = existing?.updatedAtMillis ?: -1L
                            if (existing != null && existing.updatedAtMillis > 0L && incomingUpdatedAt <= localUpdatedAt) continue

                            val incomingNextDue = obj.longOrNull("nextDueMillis")
                                ?: existing?.nextDueMillis
                                ?: record.updatedAt
                            val rawIntervalDays = obj.intOrNull("intervalDays") ?: existing?.intervalDays ?: 7
                            val (inferredRepeating, inferredInterval, inferredUnit) =
                                ReminderScheduleCalculator.inferRepeatFieldsFromLegacyInterval(rawIntervalDays)
                            val incomingIsRepeating = obj.booleanOrNull("isRepeating")
                                ?: if (obj.containsKey("intervalDays")) inferredRepeating else (existing?.isRepeating ?: inferredRepeating)
                            val incomingRepeatUnit = obj.stringOrNull("repeatUnit")
                                ?.let { ReminderScheduleCalculator.normalizeRepeatUnit(it) }
                                ?: existing?.repeatUnit
                                ?: inferredUnit
                            val incomingRepeatInterval = obj.intOrNull("repeatInterval")?.coerceAtLeast(1)
                                ?: existing?.repeatInterval
                                ?: inferredInterval
                            val incomingRepeatDayOfWeek = obj.intOrNull("repeatDayOfWeek")?.takeIf { it in 1..7 }
                                ?: existing?.repeatDayOfWeek
                            val entity = MaintenanceReminderEntity(
                                id = reminderId,
                                tankId = tankId,
                                title = obj.stringOrNull("title") ?: existing?.title ?: "Reminder",
                                type = obj.stringOrNull("reminderType")
                                    ?.let { name -> runCatching { ReminderType.valueOf(name) }.getOrNull() }
                                    ?: existing?.type
                                    ?: ReminderType.WATER_CHANGE,
                                intervalDays = if (incomingIsRepeating) rawIntervalDays.coerceAtLeast(1) else 0,
                                nextDueMillis = incomingNextDue,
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
                                calendarEventId = existing?.calendarEventId,
                                startDateMillis = obj.longOrNull("startDateMillis") ?: existing?.startDateMillis ?: incomingNextDue,
                                updatedAtMillis = incomingUpdatedAt,
                                isRepeating = incomingIsRepeating,
                                repeatInterval = incomingRepeatInterval,
                                repeatUnit = incomingRepeatUnit,
                                repeatDayOfWeek = if (incomingIsRepeating && incomingRepeatUnit == ReminderScheduleCalculator.REPEAT_UNIT_WEEKS) incomingRepeatDayOfWeek else null
                            )
                            if (existing == null) {
                                reminderDao.insert(entity)
                                existingRemindersById[reminderId] = entity
                                mergedCount++
                            } else if (entity.copy(updatedAtMillis = existing.updatedAtMillis) != existing) {
                                reminderDao.update(entity)
                                existingRemindersById[reminderId] = entity
                                mergedCount++
                            } else {
                                existingRemindersById[reminderId] = existing
                            }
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
                                existingFiltrationsById[filtrationId] = entity
                                mergedCount++
                            } else if (entity != existing) {
                                filtrationDao.update(entity)
                                existingFiltrationsById[filtrationId] = entity
                                mergedCount++
                            } else {
                                existingFiltrationsById[filtrationId] = existing
                            }
                        }

                        TYPE_SPECIES -> {
                            val speciesId = obj.longOrNull("id")
                                ?: record.id.removePrefix("species_").toLongOrNull()
                                ?: continue
                            val incomingSyncId = obj.stringOrNull("syncId")?.takeIf { it.isNotBlank() }
                                ?: obj.stringOrNull("sync_id")?.takeIf { it.isNotBlank() }
                                ?: record.syncId?.takeIf { it.isNotBlank() }
                            val existingBySyncId = incomingSyncId?.let { existingSpeciesBySyncId[it] }
                            val existingById = existingSpeciesById[speciesId] ?: speciesDao.getById(speciesId)
                            val commonName = obj.stringOrNull("commonName")?.trim()?.takeIf { it.isNotBlank() }
                                ?: existingBySyncId?.commonName?.trim()?.takeIf { it.isNotBlank() }
                                ?: existingById?.commonName?.trim()?.takeIf { it.isNotBlank() }
                                ?: continue
                            val scientificName = (
                                obj.stringOrNull("scientificName")
                                    ?: existingBySyncId?.scientificName
                                    ?: existingById?.scientificName
                                    ?: ""
                                ).trim()
                            val nameKey = commonName.lowercase() to scientificName.lowercase()

                            val existingByName = existingSpeciesByNameKey[nameKey]
                                ?: speciesDao.getByCommonAndScientificName(commonName, scientificName)

                            // Match order: syncId -> (commonName, scientificName) -> id.
                            // Always merge into the row owning the unique (commonName, scientificName) key
                            // to prevent SQLITE_CONSTRAINT_UNIQUE (2067).
                            val primaryCandidate = existingBySyncId ?: existingById
                            val existing = when {
                                primaryCandidate != null && existingByName != null && primaryCandidate.id != existingByName.id -> {
                                    Log.w(
                                        SyncApiClient.TAG,
                                        "Species name collision during sync: remoteId=$speciesId matches local id=${primaryCandidate.id} " +
                                            "but ('$commonName', '$scientificName') belongs to local id=${existingByName.id}; merging into id=${existingByName.id}"
                                    )
                                    existingByName
                                }
                                else -> primaryCandidate ?: existingByName
                            }
                            val targetId = existing?.id ?: speciesId
                            speciesIdRemap[speciesId] = targetId

                            val localPhotoUpdatedAt = if (existing != null) {
                                appPreferences?.getSpeciesPhotoUpdatedAt(targetId) ?: 0L
                            } else {
                                -1L
                            }
                            if (existing != null && record.updatedAt <= localPhotoUpdatedAt) {
                                if (incomingSyncId != null) existingSpeciesBySyncId[incomingSyncId] = existing
                                continue
                            }

                            val incomingUri = obj.stringOrNull("cachedImageUri")
                            val incomingSource = obj.stringOrNull("photoSource")
                            val incomingVerified = obj.booleanOrNull("photoVerified")
                            val incomingIsCustomOrVerified =
                                incomingSource == "Local Photo" || incomingVerified == true
                            val existingLocalFile = existing?.cachedImageUri?.let {
                                SpeciesPhotoRepository.resolveLocalPhotoFile(appContext, it)
                            }
                            val incomingIsLocalFile = !incomingUri.isNullOrBlank() &&
                                !incomingUri.startsWith("http://", ignoreCase = true) &&
                                !incomingUri.startsWith("https://", ignoreCase = true)
                            val incomingLocalFile = if (incomingIsLocalFile) {
                                SpeciesPhotoRepository.resolveLocalPhotoFile(appContext, incomingUri)
                            } else {
                                null
                            }
                            // Only preserve the existing local photo if it is newer/verified and the server
                            // isn't sending a custom/verified photo to replace it.
                            val preserveLocalPhoto = existing != null && existingLocalFile != null && (
                                (existing.photoSource == "Local Photo" && localPhotoUpdatedAt >= record.updatedAt) ||
                                    (incomingUri.isNullOrBlank() && existing.photoVerified) ||
                                    (incomingIsLocalFile && incomingLocalFile == null && !incomingIsCustomOrVerified && existing.photoVerified)
                                )

                            val resolvedUri = if (preserveLocalPhoto) {
                                existing.cachedImageUri
                            } else {
                                incomingUri ?: existing?.cachedImageUri
                            }
                            val resolvedSource = if (preserveLocalPhoto) {
                                existing.photoSource
                            } else {
                                incomingSource ?: existing?.photoSource
                            }
                            val resolvedVerified = if (preserveLocalPhoto) {
                                existing.photoVerified
                            } else {
                                incomingVerified ?: existing?.photoVerified ?: false
                            }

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
                                cachedImageUri = resolvedUri,
                                photoSource = resolvedSource,
                                photoVerified = resolvedVerified,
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
                            val savedSpecies: SpeciesEntity = if (existing == null) {
                                val insertedId = speciesDao.insertIgnore(entity)
                                if (insertedId != -1L) {
                                    mergedCount++
                                    entity.copy(id = insertedId)
                                } else {
                                    // Conflict on (commonName, scientificName) or id; update existing row in place
                                    val conflict = speciesDao.getByCommonAndScientificName(commonName, scientificName)
                                        ?: speciesDao.getById(targetId)
                                    if (conflict != null) {
                                        val updated = entity.copy(id = conflict.id)
                                        speciesIdRemap[speciesId] = conflict.id
                                        if (updated != conflict) {
                                            speciesDao.update(updated)
                                            mergedCount++
                                        }
                                        updated
                                    } else {
                                        entity
                                    }
                                }
                            } else if (entity != existing) {
                                val oldNameKey = existing.commonName.trim().lowercase() to existing.scientificName.trim().lowercase()
                                speciesDao.update(entity)
                                if (oldNameKey != nameKey && existingSpeciesByNameKey[oldNameKey]?.id == existing.id) {
                                    existingSpeciesByNameKey.remove(oldNameKey)
                                }
                                mergedCount++
                                entity
                            } else {
                                existing
                            }
                            speciesIdRemap[speciesId] = savedSpecies.id
                            existingSpeciesById[savedSpecies.id] = savedSpecies
                            existingSpeciesByNameKey[savedSpecies.commonName.trim().lowercase() to savedSpecies.scientificName.trim().lowercase()] = savedSpecies
                            if (incomingSyncId != null) {
                                existingSpeciesBySyncId[incomingSyncId] = savedSpecies
                            }
                        }

                        TYPE_TANK_STOCK -> {
                            val stockId = obj.longOrNull("id") ?: continue
                            val tankId = obj.longOrNull("tankId") ?: record.tankId.toLongOrNull() ?: continue
                            val rawSpeciesId = obj.longOrNull("speciesId") ?: continue
                            val speciesId = speciesIdRemap[rawSpeciesId] ?: rawSpeciesId
                            if (!existingTanksById.containsKey(tankId)) continue
                            if (!existingSpeciesById.containsKey(speciesId)) continue

                            val sizeStage = obj.stringOrNull("sizeStage")
                                ?.let { name -> runCatching { SizeStage.valueOf(name) }.getOrNull() }
                                ?: existingStockById[stockId]?.sizeStage
                                ?: SizeStage.ADULT
                            val compositeKey = Triple(tankId, speciesId, sizeStage)

                            val existingStockByIdMatch = existingStockById[stockId]
                            val existingStockByCompositeMatch = existingStockByCompositeKey[compositeKey]
                                ?: stockDao.findMatchingStock(tankId, speciesId, sizeStage)
                            val existing = when {
                                existingStockByIdMatch != null &&
                                    existingStockByCompositeMatch != null &&
                                    existingStockByIdMatch.id != existingStockByCompositeMatch.id -> existingStockByCompositeMatch
                                else -> existingStockByIdMatch ?: existingStockByCompositeMatch
                            }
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
                                val insertedId = stockDao.insertIgnore(entity)
                                if (insertedId != -1L) {
                                    val inserted = entity.copy(id = insertedId)
                                    existingStockById[inserted.id] = inserted
                                    existingStockByCompositeKey[compositeKey] = inserted
                                    mergedCount++
                                } else {
                                    val conflict = stockDao.findMatchingStock(tankId, speciesId, sizeStage)
                                        ?: stockDao.getById(targetId)
                                    if (conflict != null) {
                                        val updated = entity.copy(id = conflict.id)
                                        if (updated != conflict) {
                                            stockDao.update(updated)
                                            mergedCount++
                                        }
                                        existingStockById[updated.id] = updated
                                        existingStockByCompositeKey[compositeKey] = updated
                                    }
                                }
                            } else if (entity != existing) {
                                val oldCompositeKey = Triple(existing.tankId, existing.speciesId, existing.sizeStage)
                                stockDao.update(entity)
                                if (oldCompositeKey != compositeKey && existingStockByCompositeKey[oldCompositeKey]?.id == existing.id) {
                                    existingStockByCompositeKey.remove(oldCompositeKey)
                                }
                                existingStockById[targetId] = entity
                                existingStockByCompositeKey[compositeKey] = entity
                                mergedCount++
                            } else {
                                existingStockById[targetId] = existing
                                existingStockByCompositeKey[compositeKey] = existing
                            }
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
                            if (existing == null) {
                                careCacheDao.upsert(entity)
                                existingCareCacheBySlug[slug] = entity
                                mergedCount++
                            } else if (entity.copy(fetchedAtMillis = existing.fetchedAtMillis) != existing) {
                                careCacheDao.upsert(entity)
                                existingCareCacheBySlug[slug] = entity
                                mergedCount++
                            } else {
                                existingCareCacheBySlug[slug] = existing
                            }
                        }
                    }
                }
            }
            } finally {
                lastRemoteMergeEndMs = System.currentTimeMillis()
                isMergingRemote = false
            }

            mergedCount
        }

    private fun jsonObjectsEquivalent(
        a: JsonObject,
        b: JsonObject,
        ignoreKeys: Set<String> = emptySet()
    ): Boolean {
        val keys = (a.keys + b.keys) - ignoreKeys
        for (key in keys) {
            val va = a[key]
            val vb = b[key]
            if (va == null || va is kotlinx.serialization.json.JsonNull) {
                if (vb == null || vb is kotlinx.serialization.json.JsonNull) continue
                return false
            }
            if (vb == null || vb is kotlinx.serialization.json.JsonNull) return false
            if (va is JsonPrimitive && vb is JsonPrimitive) {
                if (va.isString != vb.isString) return false
                if (va.isString) {
                    if (va.content != vb.content) return false
                } else {
                    val da = va.doubleOrNull
                    val db = vb.doubleOrNull
                    if (da != null && db != null) {
                        if (da != db) return false
                    } else if (va.content != vb.content) {
                        return false
                    }
                }
            } else if (va != vb) {
                return false
            }
        }
        return true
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
        const val TYPE_WATER_CHANGE = "water_change"
        const val TYPE_MAINTENANCE_REMINDER = "maintenance_reminder"
        const val TYPE_MAINTENANCE_LOG = "maintenance_log"
        const val CATEGORY_TANK = "tank"
        const val CATEGORY_SPECIES = "species"
        const val AUTO_SYNC_INTERVAL_MS = 5_000L
        const val REMOTE_MERGE_SUPPRESSION_MS = 350L

        val SYNCED_TABLE_NAMES = arrayOf(
            "tanks",
            "tank_filtrations",
            "species",
            "tank_stock",
            "water_logs",
            "water_changes",
            "maintenance_reminders",
            "maintenance_logs",
            "species_care_cache",
            "sync_tombstones"
        )

        fun formatActiveSourceLabel(source: ActiveEndpointSource): String = when (source) {
            ActiveEndpointSource.LOCAL_HOME_WIFI -> "Local (Home Wi-Fi)"
            ActiveEndpointSource.LOCAL_ONLY -> "Local"
            ActiveEndpointSource.REMOTE_CELLULAR -> "Remote (Mobile Data)"
            ActiveEndpointSource.REMOTE_AWAY_WIFI -> "Remote (Away Wi-Fi)"
            ActiveEndpointSource.REMOTE_OTHER -> "Remote"
            ActiveEndpointSource.REMOTE_ONLY -> "Remote"
            ActiveEndpointSource.OFFLINE -> "Offline"
        }
    }
}
