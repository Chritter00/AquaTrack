package com.chrittershomelab.aquarium.data.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

// NOTE: Keep rules are required for all @Serializable DTOs in this package if R8/isMinifyEnabled is ever enabled.
@Serializable
data class SyncHealthResponse(
    val status: String = "ok",
    val timestamp: Long? = null
)

@Serializable
data class SyncLogRecord(
    val id: String,
    @SerialName("tank_id") val tankId: String,
    @SerialName("data_json") val dataJson: JsonElement,
    @SerialName("updated_at") val updatedAt: Long,
    @SerialName("sync_id") val syncId: String? = null
) {
    /**
     * Extracts [dataJson] as a [JsonObject] regardless of whether the server sent
     * it as a JSON-encoded string or as a nested JSON object.
     */
    fun dataJsonObject(json: Json): JsonObject? = when (val element = dataJson) {
        is JsonObject -> element
        is JsonPrimitive -> if (element.isString) {
            runCatching { json.parseToJsonElement(element.content).jsonObject }.getOrNull()
        } else {
            null
        }
        else -> null
    }
}

@Serializable
data class SyncPushRequest(
    val logs: List<SyncLogRecord>
)

@Serializable
data class SyncPushResponse(
    val status: String? = null,
    val pushed: Int? = null,
    val synced: Int? = null,
    val count: Int? = null,
    val serverTime: Long? = null
)

@Serializable
data class SyncPullResponse(
    val logs: List<SyncLogRecord> = emptyList(),
    val serverTime: Long = 0L,
    @SerialName("server_time") val serverTimeSnake: Long? = null
) {
    val resolvedServerTime: Long
        get() = serverTimeSnake?.takeIf { it > 0L } ?: serverTime
}

@Serializable
data class SyncExportResponse(
    @SerialName("exported_at") val exportedAt: Long = 0L,
    val count: Int = 0,
    val logs: List<SyncLogRecord> = emptyList()
)

@Serializable
data class SyncMediaListResponse(
    val files: List<String> = emptyList(),
    val tanks: List<String> = emptyList(),
    val species: List<String> = emptyList()
)

@Serializable
data class SyncMediaUploadResponse(
    val ok: Boolean = true,
    val url: String? = null,
    val apiUrl: String? = null,
    val mediaUrl: String? = null,
    val category: String? = null,
    val tankId: String? = null,
    val filename: String? = null,
    val photoFileName: String? = null,
    val photoUpdatedAt: Long? = null,
    val bytes: Long? = null
)

enum class EndpointPingStatus {
    IDLE,
    CHECKING,
    OK,
    FAILED,
    TIMEOUT,
    UNCONFIGURED
}

enum class AuthCheckStatus {
    IDLE,
    CHECKING,
    VALID,
    INVALID_KEY,
    MISSING_KEY,
    UNREACHABLE,
    ERROR
}

data class EndpointAuthResult(
    val url: String = "",
    val status: AuthCheckStatus = AuthCheckStatus.IDLE,
    val httpCode: Int? = null,
    val latencyMs: Long? = null,
    val errorMessage: String? = null
)

enum class ActiveEndpointSource {
    LOCAL_HOME_WIFI,
    LOCAL_ONLY,
    REMOTE_CELLULAR,
    REMOTE_AWAY_WIFI,
    REMOTE_OTHER,
    REMOTE_ONLY,
    OFFLINE
}

data class EndpointPingResult(
    val url: String = "",
    val status: EndpointPingStatus = EndpointPingStatus.IDLE,
    val httpCode: Int? = null,
    val latencyMs: Long? = null,
    val errorMessage: String? = null
)

data class EndpointResolutionResult(
    val activeUrl: String?,
    val fallbackUrl: String?,
    val source: ActiveEndpointSource,
    val connectionType: ConnectionType,
    val currentSsid: String?,
    val isOnHomeWifi: Boolean,
    val localPing: EndpointPingResult,
    val remotePing: EndpointPingResult
) {
    val effectiveUrl: String?
        get() = activeUrl ?: fallbackUrl

    val isOnline: Boolean
        get() = activeUrl != null
}

data class SyncResult(
    val success: Boolean,
    val pulledCount: Int = 0,
    val pushedCount: Int = 0,
    val photosUploaded: Int = 0,
    val activeUrl: String? = null,
    val serverTime: Long = 0L,
    val errorMessage: String? = null
) {
    /**
     * Concise user-facing notification message per sync direction.
     * Null when neither side had newer changes (already in sync).
     */
    val toastMessage: String?
        get() = when {
            pulledCount > 0 && pushedCount == 0 -> "Background Sync: Pulled from Web UI"
            pushedCount > 0 && pulledCount == 0 -> "Background Sync: Pushed from App"
            pulledCount > 0 && pushedCount > 0 ->
                if (pulledCount >= pushedCount) {
                    "Background Sync: Pulled from Web UI"
                } else {
                    "Background Sync: Pushed from App"
                }
            else -> null
        }
}

data class DevSyncUiState(
    val localServerUrl: String = SyncPreferences.DEFAULT_LOCAL_SERVER_URL,
    val remoteServerUrl: String = SyncPreferences.DEFAULT_REMOTE_SERVER_URL,
    val homeWifiSsid: String = "",
    val apiKey: String = SyncPreferences.DEFAULT_API_KEY,
    val activeServerUrl: String? = null,
    val activeEndpointSource: ActiveEndpointSource = ActiveEndpointSource.OFFLINE,
    val connectionType: ConnectionType = ConnectionType.OFFLINE,
    val currentWifiSsid: String? = null,
    val isOnHomeWifi: Boolean = false,
    val localPing: EndpointPingResult = EndpointPingResult(),
    val remotePing: EndpointPingResult = EndpointPingResult(),
    val authCheck: EndpointAuthResult = EndpointAuthResult(),
    val isCheckingEndpoints: Boolean = false,
    val lastSyncTimestamp: Long = 0L,
    val lastPullTimestamp: Long = 0L,
    val isBusy: Boolean = false,
    val activeActionLabel: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    /**
     * Convenience display accessor returning the currently active endpoint URL,
     * or the preferred configured URL when offline.
     */
    val serverUrl: String
        get() = activeServerUrl
            ?: if (isOnHomeWifi && localServerUrl.isNotBlank()) localServerUrl
            else remoteServerUrl.ifBlank { localServerUrl }

    /**
     * True when the user has entered and saved a non-blank API key.
     */
    val isApiKeyConfigured: Boolean
        get() = SyncPreferences.isApiKeyConfigured(apiKey)
}
