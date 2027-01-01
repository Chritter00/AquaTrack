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
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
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
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header(HEADER_CLIENT, CLIENT_ANDROID)
                .build()
            chain.proceed(request)
        }
        .build()

    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Pings `GET {baseUrl}/api/health` with a short timeout and returns a structured
     * [EndpointPingResult] without throwing.
     */
    suspend fun pingHealth(
        baseUrl: String,
        timeoutMs: Long = REMOTE_PING_TIMEOUT_MS
    ): EndpointPingResult = withContext(Dispatchers.IO) {
        val normalized = SyncPreferences.normalizeBaseUrl(baseUrl)
        if (normalized.isBlank()) {
            return@withContext EndpointPingResult(
                url = "",
                status = EndpointPingStatus.UNCONFIGURED
            )
        }
        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
            return@withContext EndpointPingResult(
                url = normalized,
                status = EndpointPingStatus.FAILED,
                errorMessage = "URL must start with http:// or https://"
            )
        }

        if (SyncPreferences.isLikelyLocalUrl(normalized)) {
            val permissionResult = runCatching { ensureLocalNetworkPermission() }
            if (permissionResult.isFailure) {
                return@withContext EndpointPingResult(
                    url = normalized,
                    status = EndpointPingStatus.FAILED,
                    errorMessage = permissionResult.exceptionOrNull()?.message
                        ?: "Local network permission required."
                )
            }
        }

        val pingClient = client.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs + 500L, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()

        val request = Request.Builder()
            .url("$normalized/api/health")
            .header("Connection", "close")
            .get()
            .build()

        val startMs = System.currentTimeMillis()
        try {
            pingClient.newCall(request).execute().use { response ->
                val elapsedMs = System.currentTimeMillis() - startMs
                // Drain body before closing connection
                response.body?.string()
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Ping <- ${response.code} $normalized/api/health (${elapsedMs}ms)")
                }
                if (response.code == 200) {
                    EndpointPingResult(
                        url = normalized,
                        status = EndpointPingStatus.OK,
                        httpCode = 200,
                        latencyMs = elapsedMs
                    )
                } else {
                    EndpointPingResult(
                        url = normalized,
                        status = EndpointPingStatus.FAILED,
                        httpCode = response.code,
                        latencyMs = elapsedMs,
                        errorMessage = "HTTP ${response.code}"
                    )
                }
            }
        } catch (e: SocketTimeoutException) {
            val elapsedMs = System.currentTimeMillis() - startMs
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Ping TIMEOUT $normalized/api/health (${elapsedMs}ms): ${e.message}")
            }
            EndpointPingResult(
                url = normalized,
                status = EndpointPingStatus.TIMEOUT,
                latencyMs = elapsedMs,
                errorMessage = "Timeout"
            )
        } catch (e: InterruptedIOException) {
            val elapsedMs = System.currentTimeMillis() - startMs
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Ping TIMEOUT $normalized/api/health (${elapsedMs}ms): ${e.message}")
            }
            EndpointPingResult(
                url = normalized,
                status = EndpointPingStatus.TIMEOUT,
                latencyMs = elapsedMs,
                errorMessage = "Timeout"
            )
        } catch (e: Exception) {
            val elapsedMs = System.currentTimeMillis() - startMs
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Ping FAILED $normalized/api/health (${elapsedMs}ms): ${e.message}")
            }
            EndpointPingResult(
                url = normalized,
                status = EndpointPingStatus.FAILED,
                latencyMs = elapsedMs,
                errorMessage = formatExceptionMessage(e)
            )
        }
    }

    /**
     * Validates [apiKey] against the lightweight authenticated endpoint `GET {baseUrl}/api/media/list`
     * using the `x-api-key` header expected by push/pull/media endpoints.
     *
     * Does **not** fall back to [SyncPreferences.DEFAULT_API_KEY] when [apiKey] is blank so
     * connection tests strictly reflect the key currently entered in the UI.
     */
    suspend fun verifyApiKey(
        baseUrl: String,
        apiKey: String,
        timeoutMs: Long = REMOTE_PING_TIMEOUT_MS
    ): EndpointAuthResult = withContext(Dispatchers.IO) {
        val normalized = SyncPreferences.normalizeBaseUrl(baseUrl)
        if (normalized.isBlank()) {
            return@withContext EndpointAuthResult(
                url = "",
                status = AuthCheckStatus.UNREACHABLE,
                errorMessage = "Server URL cannot be empty."
            )
        }
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext EndpointAuthResult(
                url = normalized,
                status = AuthCheckStatus.MISSING_KEY,
                errorMessage = "API key is empty."
            )
        }
        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
            return@withContext EndpointAuthResult(
                url = normalized,
                status = AuthCheckStatus.ERROR,
                errorMessage = "URL must start with http:// or https://"
            )
        }
        if (SyncPreferences.isLikelyLocalUrl(normalized)) {
            val permissionResult = runCatching { ensureLocalNetworkPermission() }
            if (permissionResult.isFailure) {
                return@withContext EndpointAuthResult(
                    url = normalized,
                    status = AuthCheckStatus.ERROR,
                    errorMessage = permissionResult.exceptionOrNull()?.message
                        ?: "Local network permission required."
                )
            }
        }

        val authClient = client.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs + 500L, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()

        val request = Request.Builder()
            .url("$normalized/api/media/list")
            .header(HEADER_API_KEY, trimmedKey)
            .get()
            .build()

        val startMs = System.currentTimeMillis()
        try {
            authClient.newCall(request).execute().use { response ->
                val elapsedMs = System.currentTimeMillis() - startMs
                // Drain body to allow connection reuse
                response.body?.string()
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Auth check <- ${response.code} $normalized/api/media/list (${elapsedMs}ms)")
                }
                when {
                    response.isSuccessful -> EndpointAuthResult(
                        url = normalized,
                        status = AuthCheckStatus.VALID,
                        httpCode = response.code,
                        latencyMs = elapsedMs
                    )
                    response.code == 401 || response.code == 403 -> EndpointAuthResult(
                        url = normalized,
                        status = AuthCheckStatus.INVALID_KEY,
                        httpCode = response.code,
                        latencyMs = elapsedMs,
                        errorMessage = "HTTP ${response.code} ${response.message}".trim()
                    )
                    else -> EndpointAuthResult(
                        url = normalized,
                        status = AuthCheckStatus.ERROR,
                        httpCode = response.code,
                        latencyMs = elapsedMs,
                        errorMessage = "HTTP ${response.code} ${response.message}".trim()
                    )
                }
            }
        } catch (e: SocketTimeoutException) {
            val elapsedMs = System.currentTimeMillis() - startMs
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Auth check TIMEOUT $normalized/api/media/list (${elapsedMs}ms): ${e.message}")
            }
            EndpointAuthResult(
                url = normalized,
                status = AuthCheckStatus.UNREACHABLE,
                latencyMs = elapsedMs,
                errorMessage = "Timeout"
            )
        } catch (e: InterruptedIOException) {
            val elapsedMs = System.currentTimeMillis() - startMs
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Auth check TIMEOUT $normalized/api/media/list (${elapsedMs}ms): ${e.message}")
            }
            EndpointAuthResult(
                url = normalized,
                status = AuthCheckStatus.UNREACHABLE,
                latencyMs = elapsedMs,
                errorMessage = "Timeout"
            )
        } catch (e: Exception) {
            val elapsedMs = System.currentTimeMillis() - startMs
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Auth check FAILED $normalized/api/media/list (${elapsedMs}ms): ${e.message}")
            }
            EndpointAuthResult(
                url = normalized,
                status = AuthCheckStatus.UNREACHABLE,
                latencyMs = elapsedMs,
                errorMessage = formatExceptionMessage(e)
            )
        }
    }

    /**
     * `GET {baseUrl}/api/health` (no authentication required).
     */
    suspend fun checkHealth(baseUrl: String): Result<SyncHealthResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val normalized = validateBaseUrl(baseUrl)
                if (SyncPreferences.isLikelyLocalUrl(normalized)) {
                    ensureLocalNetworkPermission()
                }
                if (BuildConfig.DEBUG) {
                    logAllNetworksAndCapabilities()
                }

                val request = Request.Builder()
                    .url("$normalized/api/health")
                    .header("Connection", "close")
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
     * Alias for [pullLogs]: `GET {baseUrl}/api/sync/pull?since={since}` with `x-api-key`.
     */
    suspend fun pullChanges(
        baseUrl: String,
        apiKey: String,
        since: Long = 0L
    ): Result<SyncPullResponse> = pullLogs(baseUrl = baseUrl, apiKey = apiKey, since = since)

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
        mimeType: String,
        tankId: Long? = null
    ): Result<SyncMediaUploadResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = validateBaseUrl(baseUrl)
            val resolvedKey = resolveApiKey(apiKey)
            require(bytes.isNotEmpty()) {
                "Photo bytes are empty for $filename"
            }

            val mediaType = mimeType.toMediaType()
            val bodyBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("category", category)
                .addFormDataPart("filename", filename)
            if (tankId != null) {
                bodyBuilder.addFormDataPart("tankId", tankId.toString())
            }
            val body = bodyBuilder
                .addFormDataPart(
                    name = "file",
                    filename = filename,
                    body = bytes.toRequestBody(mediaType)
                )
                .build()

            if (BuildConfig.DEBUG) {
                Log.d(
                    TAG,
                    "Uploading missing photo: category=$category tankId=${tankId ?: "-"} filename=$filename (${bytes.size} bytes, $mimeType)"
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
                    SyncMediaUploadResponse(
                        ok = true,
                        category = category,
                        tankId = tankId?.toString(),
                        filename = filename,
                        bytes = bytes.size.toLong()
                    )
                } else {
                    runCatching {
                        json.decodeFromString<SyncMediaUploadResponse>(responseBody)
                    }.getOrElse {
                        SyncMediaUploadResponse(
                            ok = true,
                            category = category,
                            tankId = tankId?.toString(),
                            filename = filename,
                            bytes = bytes.size.toLong()
                        )
                    }
                }
            }
        }
    }

    /**
     * `POST {baseUrl}/api/media/tanks/{tankId}` (multipart/form-data) with header `x-api-key: <API_SECRET>`.
     * Returns the server-assigned unique filename/URL metadata in [SyncMediaUploadResponse].
     */
    suspend fun uploadTankPhoto(
        baseUrl: String,
        apiKey: String,
        tankId: Long,
        photoFile: File
    ): Result<SyncMediaUploadResponse> = withContext(Dispatchers.IO) {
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

            executeRequestWithCode(request) { _, _, responseBody ->
                if (responseBody.isBlank()) {
                    SyncMediaUploadResponse(
                        ok = true,
                        category = "tank",
                        tankId = tankId.toString(),
                        filename = photoFile.name,
                        bytes = photoFile.length()
                    )
                } else {
                    runCatching {
                        json.decodeFromString<SyncMediaUploadResponse>(responseBody)
                    }.getOrElse {
                        SyncMediaUploadResponse(
                            ok = true,
                            category = "tank",
                            tankId = tankId.toString(),
                            filename = photoFile.name,
                            bytes = photoFile.length()
                        )
                    }
                }
            }
        }
    }

    /**
     * `GET {baseUrl}/api/media/tanks/{tankId}` with header `x-api-key: <API_SECRET>`.
     * Validates HTTP 200 and a non-empty response body.
     */
    suspend fun downloadTankPhoto(
        baseUrl: String,
        apiKey: String,
        tankId: Long
    ): MediaDownloadResult = withContext(Dispatchers.IO) {
        val normalized = runCatching { validateBaseUrl(baseUrl) }.getOrElse {
            return@withContext MediaDownloadResult.Error(it.message ?: "Invalid server URL")
        }
        val resolvedKey = resolveApiKey(apiKey)
        val url = "$normalized/api/media/tanks/$tankId"
        val request = Request.Builder()
            .url(url)
            .header(HEADER_API_KEY, resolvedKey)
            .get()
            .build()
        executeMediaDownload(request)
    }

    /**
     * Downloads a custom species photo with header `x-api-key: <API_SECRET>`.
     * Tries `GET {baseUrl}/media/species/{filename}` first (matching `POST /api/media/upload`),
     * then falls back to `GET {baseUrl}/api/media/species/{speciesId}` (legacy endpoint) on 404.
     */
    suspend fun downloadSpeciesPhoto(
        baseUrl: String,
        apiKey: String,
        speciesId: Long,
        filename: String?
    ): MediaDownloadResult = withContext(Dispatchers.IO) {
        val normalized = runCatching { validateBaseUrl(baseUrl) }.getOrElse {
            return@withContext MediaDownloadResult.Error(it.message ?: "Invalid server URL")
        }
        val resolvedKey = resolveApiKey(apiKey)

        val cleanedFilename = filename?.trim()?.takeIf { it.isNotBlank() }
        if (cleanedFilename != null) {
            val encodedFilename = android.net.Uri.encode(cleanedFilename)
            val primaryRequest = Request.Builder()
                .url("$normalized/media/species/$encodedFilename")
                .header(HEADER_API_KEY, resolvedKey)
                .get()
                .build()
            val primaryResult = executeMediaDownload(primaryRequest)
            if (primaryResult !is MediaDownloadResult.NotFound) {
                return@withContext primaryResult
            }
        }

        val fallbackRequest = Request.Builder()
            .url("$normalized/api/media/species/$speciesId")
            .header(HEADER_API_KEY, resolvedKey)
            .get()
            .build()
        executeMediaDownload(fallbackRequest)
    }

    private fun executeMediaDownload(request: Request): MediaDownloadResult {
        val fullUrl = request.url.toString()
        if (SyncPreferences.isLikelyLocalUrl(fullUrl)) {
            runCatching { ensureLocalNetworkPermission() }.onFailure { err ->
                return MediaDownloadResult.Error(err.message ?: "Local network permission required.")
            }
        }
        val startMs = System.currentTimeMillis()
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "-> GET $fullUrl (media download, x-api-key=${request.header(HEADER_API_KEY) != null})")
        }
        return try {
            client.newCall(request).execute().use { response ->
                val elapsedMs = System.currentTimeMillis() - startMs
                when {
                    response.code == 404 -> {
                        if (BuildConfig.DEBUG) {
                            Log.d(TAG, "<- 404 $fullUrl (${elapsedMs}ms)")
                        }
                        MediaDownloadResult.NotFound(fullUrl)
                    }
                    response.code != 200 -> {
                        Log.w(TAG, "Media download failed: HTTP ${response.code} ${response.message} for $fullUrl (${elapsedMs}ms)")
                        MediaDownloadResult.Error(
                            message = "HTTP ${response.code} ${response.message} ($fullUrl)".trim(),
                            httpCode = response.code,
                            url = fullUrl
                        )
                    }
                    else -> {
                        val bytes = response.body?.bytes()
                        if (bytes == null || bytes.isEmpty()) {
                            Log.w(TAG, "Media download returned empty body for $fullUrl (${elapsedMs}ms)")
                            MediaDownloadResult.Error(
                                message = "Empty response body (HTTP ${response.code}, $fullUrl)",
                                httpCode = response.code,
                                url = fullUrl
                            )
                        } else {
                            val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()
                            if (BuildConfig.DEBUG) {
                                Log.d(TAG, "<- 200 $fullUrl (${elapsedMs}ms, ${bytes.size} bytes, $contentType)")
                            }
                            MediaDownloadResult.Success(bytes = bytes, contentType = contentType)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            val elapsedMs = System.currentTimeMillis() - startMs
            Log.w(TAG, "Media download exception for $fullUrl after ${elapsedMs}ms: ${e.javaClass.simpleName}: ${e.message}")
            MediaDownloadResult.Error(
                message = "${formatExceptionMessage(e)} ($fullUrl)",
                url = fullUrl
            )
        }
    }

    sealed class MediaDownloadResult {
        class Success(val bytes: ByteArray, val contentType: String?) : MediaDownloadResult()
        data class NotFound(val url: String) : MediaDownloadResult()
        data class Error(val message: String, val httpCode: Int? = null, val url: String? = null) : MediaDownloadResult()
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
        val fullUrl = request.url.toString()
        if (SyncPreferences.isLikelyLocalUrl(fullUrl)) {
            ensureLocalNetworkPermission()
        }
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
        const val HEADER_CLIENT = "X-AquaTrack-Client"
        const val CLIENT_ANDROID = "android"
        const val LOCAL_PING_TIMEOUT_MS = 3_000L
        const val REMOTE_PING_TIMEOUT_MS = 5_000L
    }
}
