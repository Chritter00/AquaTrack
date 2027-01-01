package com.chrittershomelab.aquarium.admin

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Strictly read-only HTTP client (GET only) for the Admin Tank Explorer endpoints.
 * Authenticates via the existing `x-api-key` header and never performs write operations.
 */
class AdminTankApiClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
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

        val request = Request.Builder()
            .url("$normalizedUrl/api/admin/tanks")
            .header(HEADER_API_KEY, trimmedKey)
            .get()
            .build()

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

            val request = Request.Builder()
                .url("$normalizedUrl/api/admin/tanks")
                .header(HEADER_API_KEY, trimmedKey)
                .get()
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("HTTP ${response.code}: unable to load admin tank list.")
                        )
                    }
                    val parsed = json.decodeFromString(AdminTankListResponse.serializer(), body)
                    Result.success(parsed.tanks)
                }
            } catch (e: Exception) {
                Result.failure(e)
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
        val request = Request.Builder()
            .url("$normalizedUrl/api/admin/tanks/$encodedId")
            .header(HEADER_API_KEY, trimmedKey)
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("HTTP ${response.code}: unable to load tank details.")
                    )
                }
                val parsed = json.decodeFromString(AdminTankDetailResponse.serializer(), body)
                Result.success(parsed.tank)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun normalizeBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    companion object {
        private const val HEADER_API_KEY = "x-api-key"
    }
}
