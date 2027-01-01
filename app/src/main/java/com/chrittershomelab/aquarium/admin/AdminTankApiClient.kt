package com.chrittershomelab.aquarium.admin

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.ProtocolException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Strictly read-only HTTP client (GET only) for the Admin Tank Explorer endpoints.
 * Authenticates via the existing `x-api-key` header and never performs write operations.
 */
class AdminTankApiClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val json: Json = Json {
        ignoreUnknownKeys = true
    }

    /**
     * Checks whether the current [baseUrl] + [apiKey] belongs to an admin account.
     * Fails silently to `false` if no URL/API key is configured, the server is unreachable,
     * or the server returns a non-200 response (such as 401/403).
     */
    suspend fun checkIsAdmin(baseUrl: String, apiKey: String): Boolean = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeBaseUrl(baseUrl)
        val trimmedKey = apiKey.trim()
        if (normalizedUrl.isEmpty() || trimmedKey.isEmpty() || !isHttpUrl(normalizedUrl)) {
            return@withContext false
        }

        val probeClient = client.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .build()

        val request = buildGetRequest("$normalizedUrl/api/admin/tanks", trimmedKey)

        try {
            probeClient.newCall(request).execute().use { response ->
                // Drain body before closing
                response.body?.string()
                response.code == 200
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Fetches the read-only summary directory of all users' tanks (public and private).
     */
    suspend fun fetchAllTanks(baseUrl: String, apiKey: String): Result<List<AdminTankSummary>> =
        withContext(Dispatchers.IO) {
            val normalizedUrl = normalizeBaseUrl(baseUrl)
            val trimmedKey = apiKey.trim()
            if (normalizedUrl.isEmpty() || trimmedKey.isEmpty() || !isHttpUrl(normalizedUrl)) {
                return@withContext Result.failure(IllegalStateException("Server URL or API key not configured."))
            }

            val request = buildGetRequest("$normalizedUrl/api/admin/tanks", trimmedKey)
            executeGetWithSingleRetry(request, "unable to load admin tank list.") { body ->
                json.decodeFromString(AdminTankListResponse.serializer(), body).tanks
            }
        }

    /**
     * Fetches the full read-only detail (species list + chronological water parameter logs)
     * for a specific tank identified by [compositeId] (e.g. `"1:42"`).
     */
    suspend fun fetchTankDetail(
        baseUrl: String,
        apiKey: String,
        compositeId: String
    ): Result<AdminTankDetail> = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeBaseUrl(baseUrl)
        val trimmedKey = apiKey.trim()
        val targetId = compositeId.trim()
        if (normalizedUrl.isEmpty() || trimmedKey.isEmpty() || !isHttpUrl(normalizedUrl)) {
            return@withContext Result.failure(IllegalStateException("Server URL or API key not configured."))
        }
        if (targetId.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Tank ID is missing."))
        }

        val encodedId = URLEncoder.encode(targetId, "UTF-8").replace("+", "%20")
        val request = buildGetRequest("$normalizedUrl/api/admin/tanks/$encodedId", trimmedKey)
        executeGetWithSingleRetry(request, "unable to load tank details.") { body ->
            json.decodeFromString(AdminTankDetailResponse.serializer(), body).tank
        }
    }

    private fun buildGetRequest(url: String, apiKey: String): Request =
        Request.Builder()
            .url(url)
            .header(HEADER_API_KEY, apiKey)
            .header("Connection", "close")
            .get()
            .build()

    private suspend fun <T> executeGetWithSingleRetry(
        request: Request,
        errorSuffix: String,
        parse: (String) -> T
    ): Result<T> {
        var lastError: Exception? = null
        for (attempt in 0..1) {
            try {
                return client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        Result.failure(
                            IllegalStateException("HTTP ${response.code}: $errorSuffix")
                        )
                    } else {
                        Result.success(parse(body))
                    }
                }
            } catch (e: ProtocolException) {
                lastError = e
                if (attempt == 0) {
                    delay(180L)
                    continue
                }
            } catch (e: IOException) {
                lastError = e
                if (attempt == 0) {
                    delay(180L)
                    continue
                }
            } catch (e: Exception) {
                return Result.failure(e)
            }
        }
        return Result.failure(lastError ?: IOException("Network error: $errorSuffix"))
    }

    private fun normalizeBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    companion object {
        private const val HEADER_API_KEY = "x-api-key"
    }
}
