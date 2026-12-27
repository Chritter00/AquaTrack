package com.chrittershomelab.aquarium.data.sync

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.chrittershomelab.aquarium.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Lightweight OkHttp client for the optional self-hosted Docker backup & sync backend.
 */
class SyncApiClient(
    context: Context
) {
    private val appContext: Context = context.applicationContext

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * `GET {baseUrl}/api/health` (no authentication required).
     */
    suspend fun checkHealth(baseUrl: String): Result<SyncHealthResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureLocalNetworkPermission()
                if (BuildConfig.DEBUG) {
                    logAllNetworksAndCapabilities()
                }

                val normalized = validateBaseUrl(baseUrl)
                val request = Request.Builder()
                    .url("$normalized/api/health")
                    .get()
                    .build()

                executeRequest(request) { body ->
                    if (body.isBlank()) {
                        SyncHealthResponse(status = "ok")
                    } else {
                        runCatching {
                            json.decodeFromString<SyncHealthResponse>(body)
                        }.getOrElse {
                            SyncHealthResponse(status = "ok")
                        }
                    }
                }
            }
        }

    /**
     * `POST {baseUrl}/api/sync/push` with header `x-api-key: <API_SECRET>`.
     */
    suspend fun pushLogs(
        baseUrl: String,
        apiKey: String,
        logs: List<SyncLogRecord>
    ): Result<SyncPushResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = validateBaseUrl(baseUrl)
            val resolvedKey = resolveApiKey(apiKey)
            val payload = json.encodeToString(SyncPushRequest(logs = logs))
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Preparing push: ${logs.size} record(s), payload=${payload.length} bytes")
            }
            val request = Request.Builder()
                .url("$normalized/api/sync/push")
                .header(HEADER_API_KEY, resolvedKey)
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            executeRequest(request) { body ->
                if (body.isBlank()) {
                    SyncPushResponse(status = "ok", pushed = logs.size)
                } else {
                    runCatching {
                        json.decodeFromString<SyncPushResponse>(body)
                    }.getOrElse {
                        SyncPushResponse(status = "ok", pushed = logs.size)
                    }
                }
            }
        }
    }

    /**
     * `GET {baseUrl}/api/sync/pull?since={since}` with header `x-api-key: <API_SECRET>`.
     */
    suspend fun pullLogs(
        baseUrl: String,
        apiKey: String,
        since: Long = 0L
    ): Result<SyncPullResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = validateBaseUrl(baseUrl)
            val resolvedKey = resolveApiKey(apiKey)
            val request = Request.Builder()
                .url("$normalized/api/sync/pull?since=$since")
                .header(HEADER_API_KEY, resolvedKey)
                .get()
                .build()

            executeRequest(request) { body ->
                json.decodeFromString<SyncPullResponse>(body)
            }
        }
    }

    /**
     * `GET {baseUrl}/api/export` with header `x-api-key: <API_SECRET>`.
     */
    suspend fun exportSnapshot(
        baseUrl: String,
        apiKey: String
    ): Result<SyncExportResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = validateBaseUrl(baseUrl)
            val resolvedKey = resolveApiKey(apiKey)
            val request = Request.Builder()
                .url("$normalized/api/export")
                .header(HEADER_API_KEY, resolvedKey)
                .get()
                .build()

            executeRequest(request) { body ->
                json.decodeFromString<SyncExportResponse>(body)
            }
        }
    }

    /**
     * `GET {baseUrl}/api/media/list` with header `x-api-key: <API_SECRET>`.
     * Returns filenames currently stored on the server so the device only uploads missing files.
     */
    suspend fun listServerMedia(
        baseUrl: String,
        apiKey: String
    ): Result<SyncMediaListResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = validateBaseUrl(baseUrl)
            val resolvedKey = resolveApiKey(apiKey)
            val request = Request.Builder()
                .url("$normalized/api/media/list")
                .header(HEADER_API_KEY, resolvedKey)
                .get()
                .build()

            executeRequest(request) { body ->
                json.decodeFromString<SyncMediaListResponse>(body)
            }
        }
    }

    /**
     * `POST {baseUrl}/api/media/upload` (multipart/form-data) with header `x-api-key: <API_SECRET>`.
     * Uploads raw image bytes with `category` ("tank" | "species") and stable `filename`.
     */
    suspend fun uploadMediaBytes(
        baseUrl: String,
        apiKey: String,
        category: String,
        filename: String,
        bytes: ByteArray,
        mimeType: String
    ): Result<SyncMediaUploadResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = validateBaseUrl(baseUrl)
            val resolvedKey = resolveApiKey(apiKey)
            require(bytes.isNotEmpty()) {
                "Photo bytes are empty for $filename"
            }

            val mediaType = mimeType.toMediaType()
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("category", category)
                .addFormDataPart("filename", filename)
                .addFormDataPart(
                    name = "file",
                    filename = filename,
                    body = bytes.toRequestBody(mediaType)
                )
                .build()

            if (BuildConfig.DEBUG) {
                Log.d(
                    TAG,
                    "Uploading missing photo: category=$category filename=$filename (${bytes.size} bytes, $mimeType)"
                )
            }
            val request = Request.Builder()
                .url("$normalized/api/media/upload")
                .header(HEADER_API_KEY, resolvedKey)
                .post(body)
                .build()

            executeRequestWithCode(request) { code, message, responseBody ->
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Uploaded missing photo: $filename -> $code $message".trim())
                }
                if (responseBody.isBlank()) {
                    SyncMediaUploadResponse(ok = true, category = category, filename = filename, bytes = bytes.size.toLong())
                } else {
                    runCatching {
                        json.decodeFromString<SyncMediaUploadResponse>(responseBody)
                    }.getOrElse {
                        SyncMediaUploadResponse(ok = true, category = category, filename = filename, bytes = bytes.size.toLong())
                    }
                }
            }
        }
    }

    /**
     * `POST {baseUrl}/api/media/tanks/{tankId}` (multipart/form-data) with header `x-api-key: <API_SECRET>`.
     */
    suspend fun uploadTankPhoto(
        baseUrl: String,
        apiKey: String,
        tankId: Long,
        photoFile: File
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = validateBaseUrl(baseUrl)
            val resolvedKey = resolveApiKey(apiKey)
            require(photoFile.exists() && photoFile.length() > 0L) {
                "Photo file does not exist or is empty: ${photoFile.name}"
            }
            val contentType = when (photoFile.extension.lowercase()) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }.toMediaType()

            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    name = "photo",
                    filename = photoFile.name,
                    body = photoFile.asRequestBody(contentType)
                )
                .build()

            if (BuildConfig.DEBUG) {
                Log.d(
                    TAG,
                    "Preparing tank photo upload: tankId=$tankId file=${photoFile.name} (${photoFile.length()} bytes)"
                )
            }
            val request = Request.Builder()
                .url("$normalized/api/media/tanks/$tankId")
                .header(HEADER_API_KEY, resolvedKey)
                .post(body)
                .build()

            executeRequest(request) { }
        }
    }

    private fun resolveApiKey(rawKey: String): String =
        rawKey.trim().ifEmpty { SyncPreferences.DEFAULT_API_KEY }

    private fun validateBaseUrl(rawUrl: String): String {
        val normalized = SyncPreferences.normalizeBaseUrl(rawUrl)
        require(normalized.isNotBlank()) { "Server URL cannot be empty." }
        require(normalized.startsWith("http://") || normalized.startsWith("https://")) {
            "Server URL must start with http:// or https://"
        }
        return normalized
    }

    private fun ensureLocalNetworkPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_LOCAL_NETWORK
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                throw IOException(
                    "Local network permission (ACCESS_LOCAL_NETWORK) not granted. Allow Nearby devices / Local network access to sync."
                )
            }
        }
    }

    private fun <T> executeRequest(request: Request, parser: (String) -> T): T =
        executeRequestWithCode(request) { _, _, body -> parser(body) }

    private fun <T> executeRequestWithCode(
        request: Request,
        parser: (code: Int, message: String, body: String) -> T
    ): T {
        ensureLocalNetworkPermission()
        val fullUrl = request.url.toString()
        val hasApiKey = request.header(HEADER_API_KEY) != null
        val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = connectivityManager?.activeNetwork
        val isVpn = activeNetwork?.let { network ->
            connectivityManager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }
        val startMs = System.currentTimeMillis()
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Active network VPN transport: $isVpn")
            Log.d(TAG, "-> ${request.method} $fullUrl (x-api-key=$hasApiKey)")
        }

        try {
            client.newCall(request).execute().use { response ->
                val elapsedMs = System.currentTimeMillis() - startMs
                val bodyString = response.body?.string().orEmpty()
                if (BuildConfig.DEBUG) {
                    Log.d(
                        TAG,
                        "<- ${response.code} ${response.message} for ${request.method} $fullUrl (${elapsedMs}ms, ${bodyString.length} bytes)"
                    )
                }

                if (!response.isSuccessful) {
                    val detail = when (response.code) {
                        401 -> "HTTP 401 Unauthorized — check your API key (API_SECRET)."
                        403 -> "HTTP 403 Forbidden — access denied by server."
                        404 -> "HTTP 404 Not Found — check server URL (${request.url.encodedPath})."
                        else -> {
                            val snippet = bodyString.trim().take(200)
                            if (snippet.isNotEmpty()) {
                                "HTTP ${response.code} ${response.message}: $snippet".trim()
                            } else {
                                "HTTP ${response.code} ${response.message}".trim()
                            }
                        }
                    }
                    Log.e(TAG, "Request failed: $detail (body=${bodyString.take(300)})")
                    throw IOException(detail)
                }

                return parser(response.code, response.message, bodyString)
            }
        } catch (e: IOException) {
            val elapsedMs = System.currentTimeMillis() - startMs
            Log.e(TAG, "IOException on ${request.method} $fullUrl after ${elapsedMs}ms: ${e.message}", e)
            throw IOException(formatExceptionMessage(e), e)
        } catch (e: Exception) {
            val elapsedMs = System.currentTimeMillis() - startMs
            Log.e(TAG, "Exception on ${request.method} $fullUrl after ${elapsedMs}ms: ${e.message}", e)
            throw IOException(formatExceptionMessage(e), e)
        }
    }

    private fun formatExceptionMessage(e: Throwable): String {
        val rawMessage = e.message?.takeIf { it.isNotBlank() }
        // Avoid double-prefixing our own formatted HTTP error messages.
        if (e is IOException && rawMessage?.startsWith("HTTP ") == true) {
            return rawMessage
        }
        val simpleName = e.javaClass.simpleName.ifEmpty { "Error" }
        return if (rawMessage != null) "$simpleName: $rawMessage" else simpleName
    }

    private fun logAllNetworksAndCapabilities() {
        try {
            val connectivityManager =
                appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (connectivityManager == null) {
                Log.w(TAG, "ConnectivityManager unavailable")
                return
            }
            val activeNetwork = connectivityManager.activeNetwork
            @Suppress("DEPRECATION")
            val allNetworks = connectivityManager.allNetworks
            Log.d(
                TAG,
                "All networks count=${allNetworks.size}, activeNetwork=$activeNetwork"
            )
            allNetworks.forEachIndexed { index, network ->
                val caps = connectivityManager.getNetworkCapabilities(network)
                val isActive = network == activeNetwork
                Log.d(TAG, "Network[$index] $network (active=$isActive) capabilities=$caps")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to log all networks: ${e.javaClass.simpleName}: ${e.message}", e)
        }
    }

    companion object {
        const val TAG = "AquaTrackSync"
        const val HEADER_API_KEY = "x-api-key"
    }
}
