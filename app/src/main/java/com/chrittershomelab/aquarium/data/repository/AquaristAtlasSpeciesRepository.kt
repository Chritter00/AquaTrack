package com.chrittershomelab.aquarium.data.repository

import android.util.Log
import com.chrittershomelab.aquarium.data.local.dao.SpeciesCareCacheDao
import com.chrittershomelab.aquarium.data.local.entity.SpeciesCareCacheEntity
import com.chrittershomelab.aquarium.domain.model.AquaristAtlasSpeciesCare
import com.chrittershomelab.aquarium.domain.model.HobbyVariant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Fetches full species care sheets on demand from Aquarist Atlas:
 *   https://www.aquaristatlas.com/api/v1/species/{slug}.json
 *
 * Results are cached locally in Room (`species_care_cache`) so subsequent views work offline.
 * When a [HobbyVariant] is provided, its `parameterOverrides` and `notes` are merged on top.
 */
class AquaristAtlasSpeciesRepository(
    private val careCacheDao: SpeciesCareCacheDao,
    private val okHttpClient: OkHttpClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val apiBaseUrl: String = API_BASE_URL
) {
    suspend fun getSpeciesCare(
        slug: String,
        variant: HobbyVariant? = null
    ): Result<AquaristAtlasSpeciesCare> = withContext(ioDispatcher) {
        val cleanSlug = slug.trim().trim('/').lowercase()
        if (cleanSlug.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Missing species slug."))
        }

        // 1. Check local Room cache first.
        val cached = runCatching { careCacheDao.getBySlug(cleanSlug) }.getOrNull()
        if (cached != null) {
            val parsedCached = parseCareJson(
                slug = cleanSlug,
                rawJson = cached.rawJson,
                fetchedAtMillis = cached.fetchedAtMillis,
                fromCache = true
            )
            if (parsedCached != null) {
                return@withContext Result.success(parsedCached.withVariantOverlay(variant))
            }
        }

        // 2. Not cached: fetch on demand from Aquarist Atlas static JSON API.
        val url = "$apiBaseUrl/$cleanSlug.json"
        try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "AquaTrack-Android")
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val message = if (response.code == 404) {
                        "No Aquarist Atlas care sheet available for $cleanSlug."
                    } else {
                        "Aquarist Atlas returned HTTP ${response.code}."
                    }
                    return@withContext Result.failure(IOException(message))
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext Result.failure(IOException("Empty response from Aquarist Atlas."))
                }
                val now = System.currentTimeMillis()
                val parsed = parseCareJson(
                    slug = cleanSlug,
                    rawJson = body,
                    fetchedAtMillis = now,
                    fromCache = false
                ) ?: return@withContext Result.failure(IOException("Could not parse Aquarist Atlas JSON."))

                // 3. Persist in Room for offline reuse.
                val entity = SpeciesCareCacheEntity(
                    slug = cleanSlug,
                    scientificName = parsed.scientificName,
                    commonNames = parsed.commonNames.joinToString(", "),
                    rawJson = body,
                    sourceUrl = parsed.effectiveAttributionUrl,
                    maxLengthCm = parsed.maxLengthCm,
                    tempMinC = parsed.tempMinC,
                    tempMaxC = parsed.tempMaxC,
                    phMin = parsed.phMin,
                    phMax = parsed.phMax,
                    diet = parsed.diet,
                    breedingSummary = parsed.breedingSummary,
                    tankGallons = parsed.tankGallons,
                    groupOf = parsed.groupOf,
                    iucnStatus = parsed.iucnStatus,
                    lede = parsed.lede,
                    fetchedAtMillis = now
                )
                runCatching { careCacheDao.upsert(entity) }
                    .onFailure { Log.w(TAG, "Failed to cache care sheet for $cleanSlug", it) }

                Result.success(parsed.withVariantOverlay(variant))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching Aquarist Atlas care sheet for $cleanSlug", e)
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "AquaristAtlasRepo"
        const val API_BASE_URL = "https://www.aquaristatlas.com/api/v1/species"

        private val json = Json {
            ignoreUnknownKeys = true
        }

        internal fun parseCareJson(
            slug: String,
            rawJson: String,
            fetchedAtMillis: Long,
            fromCache: Boolean
        ): AquaristAtlasSpeciesCare? {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return null

            val facts = root["facts"] as? JsonObject
            val sizeObj = facts?.get("size") as? JsonObject
            val waterObj = facts?.get("water") as? JsonObject
            val breedingElement = facts?.get("breeding")
            val iucnObj = facts?.get("iucn") as? JsonObject
            val tankObj = root["tank"] as? JsonObject
            val approxSizeObj = root["approximateSize"] as? JsonObject

            val commonNames = (root["commonNames"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                ?.distinct()
                .orEmpty()

            val countries = (facts?.get("countries") as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()

            val breedingMode: String?
            val breedingParentalCare: String?
            when (breedingElement) {
                is JsonObject -> {
                    breedingMode = breedingElement.stringOrNull("mode")
                    breedingParentalCare = breedingElement.stringOrNull("parentalCare")
                }
                is JsonPrimitive -> {
                    breedingMode = breedingElement.contentOrNull?.trim()?.takeIf(String::isNotEmpty)
                    breedingParentalCare = null
                }
                else -> {
                    breedingMode = null
                    breedingParentalCare = null
                }
            }

            val parsedSlug = root.stringOrNull("slug") ?: slug
            val sourceUrl = root.stringOrNull("url")
                ?: "https://www.aquaristatlas.com/species/$parsedSlug/"
            val attribution = root.stringOrNull("attribution")
                ?: "Source: Aquarist Atlas — $sourceUrl"

            return AquaristAtlasSpeciesCare(
                slug = parsedSlug,
                scientificName = root.stringOrNull("scientificName").orEmpty(),
                commonNames = commonNames,
                authority = root.stringOrNull("authority"),
                family = root.stringOrNull("family"),
                genus = root.stringOrNull("genus"),
                lede = root.stringOrNull("lede"),
                maxLengthCm = sizeObj?.doubleOrNull("maxLengthCm"),
                approximateSizeText = approxSizeObj?.stringOrNull("text")
                    ?: root.stringOrNull("aquariumSize"),
                tempMinC = waterObj?.doubleOrNull("tempMinC"),
                tempMaxC = waterObj?.doubleOrNull("tempMaxC"),
                phMin = waterObj?.doubleOrNull("phMin"),
                phMax = waterObj?.doubleOrNull("phMax"),
                diet = facts?.stringOrNull("diet"),
                breedingMode = breedingMode,
                breedingParentalCare = breedingParentalCare,
                tankSizeLabel = tankObj?.stringOrNull("size"),
                tankGallons = tankObj?.stringOrNull("gallons"),
                groupOf = tankObj?.intOrNull("groupOf"),
                iucnStatus = iucnObj?.stringOrNull("status"),
                iucnStatusLabel = iucnObj?.stringOrNull("statusLabel"),
                countries = countries,
                sourceUrl = sourceUrl,
                attribution = attribution,
                fromCache = fromCache,
                fetchedAtMillis = fetchedAtMillis
            )
        }

        private fun JsonObject.stringOrNull(key: String): String? {
            return (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }

        private fun JsonObject.doubleOrNull(key: String): Double? {
            val primitive = this[key] as? JsonPrimitive ?: return null
            return primitive.doubleOrNull
        }

        private fun JsonObject.intOrNull(key: String): Int? {
            val primitive = this[key] as? JsonPrimitive ?: return null
            return primitive.intOrNull
        }
    }
}
