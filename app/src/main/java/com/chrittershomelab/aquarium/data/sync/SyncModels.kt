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
    @SerialName("updated_at") val updatedAt: Long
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
    val serverTime: Long = 0L
)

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
    val category: String? = null,
    val filename: String? = null,
    val bytes: Long? = null
)

data class DevSyncUiState(
    val serverUrl: String = SyncPreferences.DEFAULT_SERVER_URL,
    val apiKey: String = SyncPreferences.DEFAULT_API_KEY,
    val lastSyncTimestamp: Long = 0L,
    val isBusy: Boolean = false,
    val activeActionLabel: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)
