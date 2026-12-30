package com.chrittershomelab.aquarium.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.TankPhotoStorage
import com.chrittershomelab.aquarium.data.local.TankPhotoTransform
import com.chrittershomelab.aquarium.data.local.dao.SpeciesDao
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.domain.model.HobbyVariant
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.SpeciesPhotoCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class PhotoPrefetchProgress(
    val isRunning: Boolean = false,
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val cachedCount: Int = 0,
    val failedCount: Int = 0,
    val currentSpeciesName: String? = null,
    val statusMessage: String? = null
)

/**
 * Fetches candidate species imagery from iNaturalist & Wikimedia Commons with a descriptive
 * User-Agent header, polite concurrency/throttling, scientificName -> commonName fallback queries,
 * and persistent storage in filesDir/species_photos/.
 */
class SpeciesPhotoRepository(
    private val context: Context,
    private val speciesDao: SpeciesDao,
    private val okHttpClient: OkHttpClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val appPreferences: AppPreferences? = null
) {

    private val photoDir: File
        get() = File(context.filesDir, SPECIES_PHOTOS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private val remoteSemaphore = Semaphore(MAX_CONCURRENT_REQUESTS)
    private val prefetchMutex = Mutex()
    private val candidateCache = ConcurrentHashMap<String, List<SpeciesPhotoCandidate>>()
    private var activePrefetchJob: Job? = null

    private val _prefetchProgress = MutableStateFlow(PhotoPrefetchProgress())
    val prefetchProgress: StateFlow<PhotoPrefetchProgress> = _prefetchProgress.asStateFlow()

    suspend fun fetchCandidates(
        scientificName: String,
        commonName: String = "",
        isPlant: Boolean = false,
        isFloater: Boolean = false,
        variant: HobbyVariant? = null,
        forceRefresh: Boolean = false
    ): Result<List<SpeciesPhotoCandidate>> = withContext(ioDispatcher) {
        val trimmedScientific = scientificName.trim()
        val trimmedCommon = commonName.trim().ifBlank { variant?.displayName.orEmpty() }
        if (trimmedScientific.isEmpty() && trimmedCommon.isEmpty() && variant == null) {
            return@withContext Result.failure(
                IllegalArgumentException("Scientific or common name is required for lookup.")
            )
        }

        val cacheKey = buildPhotoCacheKey(trimmedScientific, variant)
        if (!forceRefresh && cacheKey.isNotEmpty()) {
            candidateCache[cacheKey]?.takeIf { it.isNotEmpty() }?.let { cached ->
                return@withContext Result.success(cached)
            }
        }

        if (isPlant) {
            val plantResult = fetchPlantCandidates(
                trimmedScientific = trimmedScientific,
                trimmedCommon = trimmedCommon,
                isFloater = isFloater
            )
            plantResult.getOrNull()?.takeIf { it.isNotEmpty() && cacheKey.isNotEmpty() }?.let {
                candidateCache[cacheKey] = it
            }
            return@withContext plantResult
        }

        if (variant != null) {
            val variantResult = fetchVariantCandidates(
                variant = variant,
                trimmedScientific = trimmedScientific
            )
            variantResult.getOrNull()?.takeIf { it.isNotEmpty() && cacheKey.isNotEmpty() }?.let {
                candidateCache[cacheKey] = it
            }
            return@withContext variantResult
        }

        val baseResult = fetchBaseSpeciesCandidates(
            trimmedScientific = trimmedScientific,
            trimmedCommon = trimmedCommon,
            isBaseSpeciesFallback = false
        )
        baseResult.getOrNull()?.takeIf { it.isNotEmpty() && cacheKey.isNotEmpty() }?.let {
            candidateCache[cacheKey] = it
        }
        return@withContext baseResult
    }

    private suspend fun fetchVariantCandidates(
        variant: HobbyVariant,
        trimmedScientific: String
    ): Result<List<SpeciesPhotoCandidate>> {
        val variantQueries = buildVariantQueryFallbacks(variant, trimmedScientific)
        val variantKeywords = extractVariantKeywords(variant, trimmedScientific)
        val collected = mutableListOf<SpeciesPhotoCandidate>()
        var lastError: Throwable? = null

        // 1. Search Wikimedia Commons first using variant-specific queries (skipping iNaturalist,
        //    which mostly contains wild-type observations without captive-bred morph tags).
        for ((index, queryText) in variantQueries.withIndex()) {
            if (index > 0) {
                delay(POLITE_QUERY_DELAY_MS)
            }
            val encodedQuery = URLEncoder.encode(queryText, StandardCharsets.UTF_8.name())
            val commonsResult = remoteSemaphore.withPermit {
                fetchFromWikimediaCommons(
                    encodedQuery = encodedQuery,
                    scientificName = variant.displayName.ifBlank { trimmedScientific },
                    isPlant = false,
                    isFloater = false,
                    applyRankLimit = false,
                    variantKeywords = variantKeywords
                )
            }
            commonsResult.getOrNull()?.let { collected.addAll(it) }
            if (commonsResult.isFailure) {
                lastError = commonsResult.exceptionOrNull()
            }

            val rankedMatches = collected
                .distinctBy { it.imageUrl }
                .filter { it.score > 0 }
                .sortedByDescending { it.score }
            if (rankedMatches.size >= 3 || (index == 0 && rankedMatches.isNotEmpty())) {
                return Result.success(rankedMatches.take(MAX_RETURNED_CANDIDATES))
            }
        }

        val allVariantMatches = collected
            .distinctBy { it.imageUrl }
            .filter { it.score > 0 }
            .sortedByDescending { it.score }
            .take(MAX_RETURNED_CANDIDATES)
        if (allVariantMatches.isNotEmpty()) {
            return Result.success(allVariantMatches)
        }

        // 2. Fall back to base species search (including legacy Corydoras genus name when applicable)
        //    and tag results so the UI clearly notifies the user.
        if (trimmedScientific.isNotBlank()) {
            delay(POLITE_QUERY_DELAY_MS)
            val fallbackResult = fetchBaseSpeciesCandidates(
                trimmedScientific = trimmedScientific,
                trimmedCommon = "",
                isBaseSpeciesFallback = true
            )
            val fallbackCandidates = fallbackResult.getOrNull().orEmpty()
            if (fallbackCandidates.isNotEmpty()) {
                return Result.success(fallbackCandidates)
            }
            if (fallbackResult.isFailure) {
                lastError = fallbackResult.exceptionOrNull()
            }
        }

        return if (lastError != null) {
            Result.failure(
                IOException(
                    "Unable to reach Wikimedia Commons or iNaturalist (${lastError.localizedMessage ?: "offline"}).",
                    lastError
                )
            )
        } else {
            Result.success(emptyList())
        }
    }

    private suspend fun fetchBaseSpeciesCandidates(
        trimmedScientific: String,
        trimmedCommon: String,
        isBaseSpeciesFallback: Boolean
    ): Result<List<SpeciesPhotoCandidate>> {
        val queryAttempts = buildQueryFallbacks(trimmedScientific, trimmedCommon)
        val collected = mutableListOf<SpeciesPhotoCandidate>()
        var lastError: Throwable? = null

        for ((index, queryText) in queryAttempts.withIndex()) {
            if (index > 0) {
                delay(POLITE_QUERY_DELAY_MS)
            }
            val encodedQuery = URLEncoder.encode(queryText, StandardCharsets.UTF_8.name())
            val (inatResult, commonsResult) = coroutineScope {
                val inatDeferred = async {
                    remoteSemaphore.withPermit {
                        fetchFromINaturalist(encodedQuery, trimmedScientific.ifBlank { queryText })
                    }
                }
                val commonsDeferred = async {
                    remoteSemaphore.withPermit {
                        fetchFromWikimediaCommons(encodedQuery, trimmedScientific.ifBlank { queryText })
                    }
                }
                inatDeferred.await() to commonsDeferred.await()
            }

            inatResult.getOrNull()?.let { collected.addAll(it) }
            commonsResult.getOrNull()?.let { collected.addAll(it) }

            if (inatResult.isFailure && commonsResult.isFailure) {
                lastError = inatResult.exceptionOrNull() ?: commonsResult.exceptionOrNull()
            }

            val deduped = collected.distinctBy { it.imageUrl }
            if (deduped.size >= 3 || (index == 0 && deduped.isNotEmpty() && trimmedCommon.isEmpty())) {
                return Result.success(
                    deduped.map { it.copy(isBaseSpeciesFallback = isBaseSpeciesFallback) }
                )
            }
            if (deduped.isNotEmpty() && index >= 1) {
                return Result.success(
                    deduped.map { it.copy(isBaseSpeciesFallback = isBaseSpeciesFallback) }
                )
            }
        }

        val finalResults = collected.distinctBy { it.imageUrl }
        return if (finalResults.isNotEmpty()) {
            Result.success(
                finalResults.map { it.copy(isBaseSpeciesFallback = isBaseSpeciesFallback) }
            )
        } else if (lastError != null) {
            Result.failure(
                IOException(
                    "Unable to reach iNaturalist or Wikimedia Commons (${lastError.localizedMessage ?: "offline"}).",
                    lastError
                )
            )
        } else {
            Result.success(emptyList())
        }
    }

    private suspend fun fetchPlantCandidates(
        trimmedScientific: String,
        trimmedCommon: String,
        isFloater: Boolean = false
    ): Result<List<SpeciesPhotoCandidate>> {
        val sanitizedScientific = sanitizeScientificName(trimmedScientific)
        val baseScientific = stripInfraspecificRank(sanitizedScientific).ifBlank {
            sanitizedScientific
        }
        val genus = extractGenus(sanitizedScientific)
        val commonFallbacks = extractCommonNameFallbacks(trimmedCommon)
        val effectiveFloater = isLikelyFloaterPlant(
            scientificName = sanitizedScientific.ifBlank { trimmedScientific },
            commonName = trimmedCommon,
            isFloaterFlag = isFloater
        )
        val referenceTaxon = sanitizedScientific.ifBlank { trimmedScientific }.ifBlank { trimmedCommon }
        var lastError: Throwable? = null

        // 1. Cleaned full scientific name (preferring submerged/aquarium queries first).
        val commonsQueries = buildPlantQueryFallbacks(sanitizedScientific, trimmedCommon)
        val commonsRawCollected = mutableListOf<SpeciesPhotoCandidate>()

        for ((index, queryText) in commonsQueries.withIndex()) {
            if (index > 0) {
                delay(POLITE_QUERY_DELAY_MS)
            }
            val encoded = URLEncoder.encode(queryText, StandardCharsets.UTF_8.name())
            val commonsResult = remoteSemaphore.withPermit {
                fetchFromWikimediaCommons(
                    encodedQuery = encoded,
                    scientificName = referenceTaxon,
                    isPlant = true,
                    isFloater = effectiveFloater,
                    applyRankLimit = false
                )
            }
            commonsResult.getOrNull()?.let { commonsRawCollected.addAll(it) }
            if (commonsResult.isFailure) {
                lastError = commonsResult.exceptionOrNull()
            }
        }

        val rankedCommons = filterAndRankCommonsPlantCandidates(commonsRawCollected)
        if (rankedCommons.isNotEmpty()) {
            return Result.success(rankedCommons)
        }

        val inatQueryTarget = baseScientific.ifBlank { sanitizedScientific }
        if (inatQueryTarget.isNotEmpty()) {
            val encodedInatQuery = URLEncoder.encode(inatQueryTarget, StandardCharsets.UTF_8.name())
            val inatCollected = mutableListOf<SpeciesPhotoCandidate>()

            if (effectiveFloater) {
                delay(POLITE_QUERY_DELAY_MS)
                val obsResult = remoteSemaphore.withPermit {
                    fetchPlantFromINaturalistObservations(
                        encodedTaxonName = encodedInatQuery,
                        scientificName = referenceTaxon,
                        queryFilter = null,
                        isFloater = true
                    )
                }
                obsResult.getOrNull()?.let { inatCollected.addAll(it) }
                if (obsResult.isFailure) {
                    lastError = obsResult.exceptionOrNull()
                }
            } else {
                for (keyword in listOf("aquarium", "submerged")) {
                    delay(POLITE_QUERY_DELAY_MS)
                    val obsResult = remoteSemaphore.withPermit {
                        fetchPlantFromINaturalistObservations(
                            encodedTaxonName = encodedInatQuery,
                            scientificName = referenceTaxon,
                            queryFilter = keyword,
                            isFloater = false
                        )
                    }
                    val obsCandidates = obsResult.getOrNull().orEmpty()
                    if (obsCandidates.isNotEmpty()) {
                        inatCollected.addAll(obsCandidates)
                        break
                    }
                    if (obsResult.isFailure) {
                        lastError = obsResult.exceptionOrNull()
                    }
                }
            }

            if (inatCollected.isEmpty()) {
                delay(POLITE_QUERY_DELAY_MS)
                val taxaResult = remoteSemaphore.withPermit {
                    fetchFromINaturalist(encodedInatQuery, referenceTaxon)
                }
                taxaResult.getOrNull()?.let { inatCollected.addAll(it) }
                if (taxaResult.isFailure) {
                    lastError = taxaResult.exceptionOrNull()
                }
            }

            val rankedInat = rankPlantCandidates(inatCollected)
            if (rankedInat.isNotEmpty()) {
                return Result.success(rankedInat)
            }
        }

        // 2. Genus-only fallback (e.g., "Bucephalandra") using iNaturalist rank=genus & Commons file search.
        if (genus.isNotEmpty()) {
            val encodedGenus = URLEncoder.encode(genus, StandardCharsets.UTF_8.name())
            val genusRawCollected = mutableListOf<SpeciesPhotoCandidate>()

            delay(POLITE_QUERY_DELAY_MS)
            val genusCommonsResult = remoteSemaphore.withPermit {
                fetchFromWikimediaCommons(
                    encodedQuery = encodedGenus,
                    scientificName = genus,
                    isPlant = true,
                    isFloater = effectiveFloater,
                    applyRankLimit = false
                )
            }
            genusCommonsResult.getOrNull()?.let { genusRawCollected.addAll(it) }
            if (genusCommonsResult.isFailure) {
                lastError = genusCommonsResult.exceptionOrNull()
            }

            val rankedGenusCommons = filterAndRankCommonsPlantCandidates(genusRawCollected)
            if (rankedGenusCommons.isNotEmpty()) {
                return Result.success(rankedGenusCommons)
            }

            delay(POLITE_QUERY_DELAY_MS)
            val genusInatResult = remoteSemaphore.withPermit {
                fetchGenusFromINaturalistAutocomplete(encodedGenus, genus)
            }
            val rankedGenusInat = rankPlantCandidates(genusInatResult.getOrNull().orEmpty())
            if (genusInatResult.isFailure) {
                lastError = genusInatResult.exceptionOrNull()
            }
            if (rankedGenusInat.isNotEmpty()) {
                return Result.success(rankedGenusInat)
            }
        }

        // 3. Common name fallback (e.g., "Bucephalandra" / "Buce").
        val alreadyTriedLower = buildSet {
            if (sanitizedScientific.isNotEmpty()) add(sanitizedScientific.lowercase())
            if (baseScientific.isNotEmpty()) add(baseScientific.lowercase())
            if (genus.isNotEmpty()) add(genus.lowercase())
        }
        val commonCollected = mutableListOf<SpeciesPhotoCandidate>()
        for (commonCandidate in commonFallbacks) {
            if (commonCandidate.lowercase() in alreadyTriedLower) continue
            val encodedCommon = URLEncoder.encode(commonCandidate, StandardCharsets.UTF_8.name())

            delay(POLITE_QUERY_DELAY_MS)
            val commonCommonsResult = remoteSemaphore.withPermit {
                fetchFromWikimediaCommons(
                    encodedQuery = encodedCommon,
                    scientificName = referenceTaxon.ifBlank { commonCandidate },
                    isPlant = true,
                    isFloater = effectiveFloater,
                    applyRankLimit = false
                )
            }
            commonCommonsResult.getOrNull()?.let { commonCollected.addAll(it) }
            if (commonCommonsResult.isFailure) {
                lastError = commonCommonsResult.exceptionOrNull()
            }

            if (commonCollected.isEmpty()) {
                delay(POLITE_QUERY_DELAY_MS)
                val commonInatResult = remoteSemaphore.withPermit {
                    fetchFromINaturalist(encodedCommon, referenceTaxon.ifBlank { commonCandidate })
                }
                commonInatResult.getOrNull()?.let { commonCollected.addAll(it) }
                if (commonInatResult.isFailure) {
                    lastError = commonInatResult.exceptionOrNull()
                }
            }

            val rankedCommon = filterAndRankCommonsPlantCandidates(commonCollected)
            if (rankedCommon.isNotEmpty()) {
                return Result.success(rankedCommon)
            }
        }

        return if (lastError != null) {
            Result.failure(
                IOException(
                    "Unable to reach Wikimedia Commons or iNaturalist (${lastError.localizedMessage ?: "offline"}).",
                    lastError
                )
            )
        } else {
            Result.success(emptyList())
        }
    }

    private fun filterAndRankCommonsPlantCandidates(
        rawCandidates: List<SpeciesPhotoCandidate>
    ): List<SpeciesPhotoCandidate> {
        if (rawCandidates.isEmpty()) return emptyList()
        val deduped = rawCandidates.distinctBy { it.imageUrl }
        val filtered = deduped.filter { candidate ->
            val lowerText = "${candidate.imageUrl} ${candidate.attribution}".lowercase()
            NON_PHOTO_TITLE_KEYWORDS.none { lowerText.contains(it) }
        }
        return rankPlantCandidates(filtered.ifEmpty { deduped })
    }

    suspend fun downloadAndCacheCandidate(
        species: SpeciesEntity,
        candidate: SpeciesPhotoCandidate,
        verified: Boolean,
        userAgent: String = USER_AGENT,
        referer: String? = null
    ): Result<SpeciesEntity> = withContext(ioDispatcher) {
        runCatching {
            val requestBuilder = Request.Builder()
                .url(candidate.imageUrl)
                .header("User-Agent", userAgent)
            if (!referer.isNullOrBlank()) {
                requestBuilder.header("Referer", referer)
            }
            val request = requestBuilder.build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Image download failed with HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty image response body")
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.isNotBlank() && !contentType.startsWith("image/")) {
                    throw IOException("Unexpected non-image content type: $contentType")
                }
                val extension = when {
                    contentType.contains("png") -> "png"
                    contentType.contains("webp") -> "webp"
                    else -> "jpg"
                }

                val now = System.currentTimeMillis()
                val outFile = File(photoDir, "species_${species.id}_$now.$extension")
                body.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (!outFile.exists() || outFile.length() == 0L) {
                    outFile.delete()
                    throw IOException("Downloaded image file was empty")
                }

                deletePreviousPhotosForSpecies(species.id, keepFile = outFile)
                val localUri = Uri.fromFile(outFile).toString()
                appPreferences?.setSpeciesPhotoUpdatedAt(species.id, now)
                speciesDao.updatePhotoMetadata(
                    speciesId = species.id,
                    cachedImageUri = localUri,
                    photoSource = candidate.sourceName,
                    photoVerified = verified
                )
                species.copy(
                    cachedImageUri = localUri,
                    photoSource = candidate.sourceName,
                    photoVerified = verified
                )
            }
        }
    }

    suspend fun downloadAndVerifyCandidate(
        species: SpeciesEntity,
        candidate: SpeciesPhotoCandidate,
        overrideCacheKey: String? = null
    ): Result<SpeciesEntity> {
        val result = downloadAndCacheCandidate(species, candidate, verified = true)
        if (result.isSuccess) {
            appPreferences?.setSelectedPhotoUrlOverride(species.id, candidate.imageUrl)
            overrideCacheKey?.takeIf { it.isNotBlank() }?.let { key ->
                appPreferences?.setSelectedPhotoUrlOverrideByKey(key, candidate.imageUrl)
            }
        }
        return result
    }

    suspend fun importLocalPhoto(
        species: SpeciesEntity,
        sourceUri: Uri
    ): Result<SpeciesEntity> = withContext(ioDispatcher) {
        runCatching {
            val mime = context.contentResolver.getType(sourceUri).orEmpty().lowercase()
            val extension = when {
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                else -> "jpg"
            }

            val now = System.currentTimeMillis()
            val outFile = File(photoDir, "species_${species.id}_$now.$extension")
            val openedStream = context.contentResolver.openInputStream(sourceUri)
                ?: throw IOException("Could not open selected image.")
            openedStream.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (!outFile.exists() || outFile.length() == 0L) {
                outFile.delete()
                throw IOException("Selected image could not be copied.")
            }

            deletePreviousPhotosForSpecies(species.id, keepFile = outFile)
            val localUri = Uri.fromFile(outFile).toString()
            appPreferences?.setSelectedPhotoUrlOverride(species.id, null)
            appPreferences?.setSpeciesPhotoUpdatedAt(species.id, now)
            speciesDao.updatePhotoMetadata(
                speciesId = species.id,
                cachedImageUri = localUri,
                photoSource = "Local Photo",
                photoVerified = true
            )
            species.copy(
                cachedImageUri = localUri,
                photoSource = "Local Photo",
                photoVerified = true
            )
        }
    }

    /**
     * Copies and EXIF-normalizes a picked image URI into a temporary staging file
     * so the user can crop, zoom, and rotate before committing it to internal storage.
     */
    suspend fun stageLocalPhotoForCrop(sourceUri: Uri): Result<File> = withContext(ioDispatcher) {
        runCatching {
            val stagingDir = File(context.cacheDir, "species_photo_crop_staging").apply {
                if (!exists()) mkdirs()
            }
            val stagedFile = File(stagingDir, "crop_source_${System.currentTimeMillis()}.jpg")
            TankPhotoStorage.importNormalizedSourceToFile(context, sourceUri, stagedFile)
                ?: throw IOException("Could not decode selected image.")
        }
    }

    /**
     * Renders and saves the cropped, zoomed, straightened, and rotated square bitmap
     * into app-internal storage as the authoritative offline override for [species].
     */
    suspend fun saveCroppedLocalPhoto(
        species: SpeciesEntity,
        sourceFile: File,
        transform: TankPhotoTransform
    ): Result<SpeciesEntity> = withContext(ioDispatcher) {
        runCatching {
            val now = System.currentTimeMillis()
            val outFile = File(photoDir, "species_${species.id}_$now.jpg")
            val baked = TankPhotoStorage.bakeCroppedPhotoToFile(
                sourceFile = sourceFile,
                destination = outFile,
                transform = transform,
                aspectRatio = 1f,
                maxDimension = 1024,
                minDimension = 512,
                quality = 90
            ) ?: throw IOException("Could not render cropped image.")

            if (!baked.exists() || baked.length() == 0L) {
                baked.delete()
                throw IOException("Cropped image file was empty.")
            }

            deletePreviousPhotosForSpecies(species.id, keepFile = baked)
            val localUri = Uri.fromFile(baked).toString()
            appPreferences?.setSelectedPhotoUrlOverride(species.id, null)
            appPreferences?.setSpeciesPhotoUpdatedAt(species.id, now)
            speciesDao.updatePhotoMetadata(
                speciesId = species.id,
                cachedImageUri = localUri,
                photoSource = "Local Photo",
                photoVerified = true
            )
            species.copy(
                cachedImageUri = localUri,
                photoSource = "Local Photo",
                photoVerified = true
            )
        }
    }

    suspend fun importPhotoFromUrl(
        species: SpeciesEntity,
        rawUrl: String
    ): Result<SpeciesEntity> {
        val trimmedUrl = rawUrl.trim()
        val parsedUrl = trimmedUrl.toHttpUrlOrNull()
        if (parsedUrl == null || (parsedUrl.scheme != "http" && parsedUrl.scheme != "https")) {
            return Result.failure(
                IllegalArgumentException("Enter a valid http:// or https:// image URL.")
            )
        }
        val candidate = SpeciesPhotoCandidate(
            id = "manual_url_${trimmedUrl.hashCode()}",
            imageUrl = trimmedUrl,
            previewUrl = trimmedUrl,
            sourceName = "Direct URL",
            attribution = "User-provided URL",
            license = "",
            matchedTaxon = species.scientificName
        )
        return downloadAndVerifyCandidate(species, candidate)
    }

    suspend fun setPhotoVerified(speciesId: Long, verified: Boolean) = withContext(ioDispatcher) {
        appPreferences?.setSpeciesPhotoUpdatedAt(speciesId, System.currentTimeMillis())
        speciesDao.setPhotoVerified(speciesId, verified)
    }

    suspend fun clearPhoto(species: SpeciesEntity) = withContext(ioDispatcher) {
        deletePreviousPhotosForSpecies(species.id)
        appPreferences?.setSelectedPhotoUrlOverride(species.id, null)
        appPreferences?.setSpeciesPhotoUpdatedAt(species.id, System.currentTimeMillis())
        speciesDao.updatePhotoMetadata(
            speciesId = species.id,
            cachedImageUri = null,
            photoSource = null,
            photoVerified = false
        )
    }

    /**
     * Repairs moved filesDir paths after backup restore and clears dangling URIs whose files
     * no longer exist on disk so missing species photos can be cleanly re-fetched.
     */
    suspend fun reconcileStoredPhotoUris() = withContext(ioDispatcher) {
        val allSpecies = speciesDao.getAllSpecies()
        for (species in allSpecies) {
            val rawUri = species.cachedImageUri
            if (rawUri.isNullOrBlank()) continue
            val resolvedFile = resolveLocalPhotoFile(context, rawUri)
            if (resolvedFile == null) {
                speciesDao.updatePhotoMetadata(
                    speciesId = species.id,
                    cachedImageUri = null,
                    photoSource = null,
                    photoVerified = false
                )
            } else {
                val canonicalUri = Uri.fromFile(resolvedFile).toString()
                if (canonicalUri != rawUri) {
                    speciesDao.updatePhotoMetadata(
                        speciesId = species.id,
                        cachedImageUri = canonicalUri,
                        photoSource = species.photoSource,
                        photoVerified = species.photoVerified
                    )
                }
            }
        }
    }

    fun launchPrefetchMissingPhotos(scope: CoroutineScope, userInitiated: Boolean = true): Job {
        val existingJob = activePrefetchJob
        if (existingJob != null && existingJob.isActive) {
            return existingJob
        }
        val job = scope.launch(ioDispatcher) {
            prefetchMissingPhotos(userInitiated = userInitiated)
        }
        activePrefetchJob = job
        return job
    }

    fun cancelPrefetch() {
        activePrefetchJob?.cancel()
        activePrefetchJob = null
        _prefetchProgress.value = _prefetchProgress.value.copy(
            isRunning = false,
            currentSpeciesName = null,
            statusMessage = "Photo prefetch paused."
        )
    }

    suspend fun prefetchMissingPhotos(userInitiated: Boolean = true): PhotoPrefetchProgress =
        withContext(ioDispatcher) {
            prefetchMutex.withLock {
                if (!isNetworkConnected()) {
                    val offlineMsg = if (userInitiated) {
                        "Device is offline — cached photos remain available; connect to prefetch missing species."
                    } else {
                        null
                    }
                    val offlineState = PhotoPrefetchProgress(
                        isRunning = false,
                        statusMessage = offlineMsg
                    )
                    if (userInitiated) {
                        _prefetchProgress.value = offlineState
                    }
                    return@withLock offlineState
                }

                reconcileStoredPhotoUris()
                val missing = speciesDao.getAllSpecies().filter { species ->
                    resolveLocalPhotoFile(context, species.cachedImageUri) == null
                }
                if (missing.isEmpty()) {
                    val done = PhotoPrefetchProgress(
                        isRunning = false,
                        completedCount = 0,
                        totalCount = 0,
                        cachedCount = 0,
                        failedCount = 0,
                        statusMessage = if (userInitiated) "All species already have cached photos." else null
                    )
                    _prefetchProgress.value = done
                    return@withLock done
                }

                val total = missing.size
                val completed = AtomicInteger(0)
                val cached = AtomicInteger(0)
                val failed = AtomicInteger(0)
                val throttleMutex = Mutex()
                val prefetchWorkerLimiter = Semaphore(MAX_CONCURRENT_PREFETCH_SPECIES)

                _prefetchProgress.value = PhotoPrefetchProgress(
                    isRunning = true,
                    completedCount = 0,
                    totalCount = total,
                    cachedCount = 0,
                    failedCount = 0,
                    currentSpeciesName = missing.first().commonName,
                    statusMessage = "Fetching missing photos (0/$total)..."
                )

                try {
                    coroutineScope {
                        missing.map { species ->
                            async {
                                prefetchWorkerLimiter.withPermit {
                                    throttleMutex.withLock {
                                        delay(POLITE_PREFETCH_DELAY_MS)
                                    }

                                    // Re-check right before network fetch so verified/manually cached items are never overwritten
                                    val latest = speciesDao.getById(species.id) ?: species
                                    if (resolveLocalPhotoFile(context, latest.cachedImageUri) == null) {
                                        val overrideUrl = appPreferences?.getSelectedPhotoUrlOverride(latest.id)
                                        if (!overrideUrl.isNullOrBlank()) {
                                            val overrideCandidate = SpeciesPhotoCandidate(
                                                id = "override_${latest.id}",
                                                imageUrl = overrideUrl,
                                                previewUrl = overrideUrl,
                                                sourceName = latest.photoSource ?: "Selected Photo",
                                                attribution = "User-selected photo",
                                                license = "",
                                                matchedTaxon = latest.scientificName
                                            )
                                            val saveResult = downloadAndCacheCandidate(
                                                species = latest,
                                                candidate = overrideCandidate,
                                                verified = true
                                            )
                                            if (saveResult.isSuccess) {
                                                cached.incrementAndGet()
                                            } else {
                                                failed.incrementAndGet()
                                            }
                                        } else if (!latest.photoVerified && latest.photoSource != "Local Photo") {
                                            val candidatesResult = fetchCandidates(
                                                scientificName = latest.scientificName,
                                                commonName = latest.commonName,
                                                isPlant = latest.category == SpeciesCategory.PLANT,
                                                isFloater = latest.isFloater
                                            )
                                            val topCandidate = candidatesResult.getOrNull()?.firstOrNull()
                                            if (topCandidate != null) {
                                                val saveResult = downloadAndCacheCandidate(
                                                    species = latest,
                                                    candidate = topCandidate,
                                                    verified = false
                                                )
                                                if (saveResult.isSuccess) {
                                                    cached.incrementAndGet()
                                                } else {
                                                    failed.incrementAndGet()
                                                }
                                            } else {
                                                failed.incrementAndGet()
                                            }
                                        }
                                    }

                                    val doneCount = completed.incrementAndGet()
                                    _prefetchProgress.value = PhotoPrefetchProgress(
                                        isRunning = true,
                                        completedCount = doneCount,
                                        totalCount = total,
                                        cachedCount = cached.get(),
                                        failedCount = failed.get(),
                                        currentSpeciesName = latest.commonName,
                                        statusMessage = "Caching species photos ($doneCount/$total)..."
                                    )
                                }
                            }
                        }.forEach { it.await() }
                    }

                    val finalState = PhotoPrefetchProgress(
                        isRunning = false,
                        completedCount = completed.get(),
                        totalCount = total,
                        cachedCount = cached.get(),
                        failedCount = failed.get(),
                        currentSpeciesName = null,
                        statusMessage = "Cached ${cached.get()} photo(s)" +
                            if (failed.get() > 0) " (${failed.get()} unavailable offline/unmatched)." else "."
                    )
                    _prefetchProgress.value = finalState
                    finalState
                } catch (ce: CancellationException) {
                    _prefetchProgress.value = _prefetchProgress.value.copy(
                        isRunning = false,
                        currentSpeciesName = null,
                        statusMessage = "Photo prefetch stopped (${cached.get()} cached)."
                    )
                    throw ce
                }
            }
        }

    private fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun deletePreviousPhotosForSpecies(speciesId: Long, keepFile: File? = null) {
        val prefix = "species_${speciesId}_"
        val keepPath = keepFile?.absolutePath
        photoDir.listFiles()?.forEach { file ->
            if (file.name.startsWith(prefix) && file.absolutePath != keepPath) {
                file.delete()
            }
        }
    }

    private suspend fun executeGetWithRateLimitRetry(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (response.code == 429) {
                val retryAfterSec = response.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 5L) ?: 2L
                response.close()
                delay(retryAfterSec * 1000L)
                okHttpClient.newCall(request).execute().use { retryResponse ->
                    if (!retryResponse.isSuccessful) {
                        throw IOException("HTTP ${retryResponse.code} after rate-limit retry")
                    }
                    return retryResponse.body?.string().orEmpty()
                }
            }
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            return response.body?.string().orEmpty()
        }
    }

    private suspend fun fetchFromINaturalist(
        encodedQuery: String,
        scientificName: String
    ): Result<List<SpeciesPhotoCandidate>> = runCatching {
        val url = "https://api.inaturalist.org/v1/taxa?q=$encodedQuery&per_page=6&locale=en"
        val body = executeGetWithRateLimitRetry(url)
        parseINaturalistResponse(body, scientificName)
    }

    private suspend fun fetchGenusFromINaturalistAutocomplete(
        encodedGenus: String,
        genusName: String
    ): Result<List<SpeciesPhotoCandidate>> = runCatching {
        val url = "https://api.inaturalist.org/v1/taxa/autocomplete?q=$encodedGenus&rank=genus&per_page=6&locale=en"
        val body = executeGetWithRateLimitRetry(url)
        parseINaturalistResponse(body, genusName)
    }

    private suspend fun fetchPlantFromINaturalistObservations(
        encodedTaxonName: String,
        scientificName: String,
        queryFilter: String? = null,
        isFloater: Boolean = false
    ): Result<List<SpeciesPhotoCandidate>> = runCatching {
        val qParam = queryFilter?.trim()?.takeIf { it.isNotEmpty() }?.let {
            "&q=${URLEncoder.encode(it, StandardCharsets.UTF_8.name())}"
        }.orEmpty()
        val url = "https://api.inaturalist.org/v1/observations?taxon_name=$encodedTaxonName" +
            qParam +
            "&photos=true&quality_grade=research,needs_id&per_page=20&order_by=votes" +
            "&without_term_value_id=13,14,15"
        val body = executeGetWithRateLimitRetry(url)
        parseINaturalistObservationsResponse(body, scientificName, isFloater = isFloater)
    }

    private suspend fun fetchFromWikimediaCommons(
        encodedQuery: String,
        scientificName: String,
        isPlant: Boolean = false,
        isFloater: Boolean = false,
        applyRankLimit: Boolean = true,
        variantKeywords: Set<String> = emptySet()
    ): Result<List<SpeciesPhotoCandidate>> = runCatching {
        val needsFullMetadata = isPlant || variantKeywords.isNotEmpty()
        val url = if (needsFullMetadata) {
            "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6" +
                "&gsrsearch=$encodedQuery&gsrlimit=15&prop=imageinfo|categories&iiprop=url|mime|extmetadata" +
                "&cllimit=20&iiurlwidth=640&format=json"
        } else {
            "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6" +
                "&gsrsearch=$encodedQuery&gsrlimit=8&prop=imageinfo&iiprop=url|mime|extmetadata" +
                "&iiurlwidth=640&format=json"
        }
        val body = executeGetWithRateLimitRetry(url)
        parseWikimediaCommonsResponse(
            jsonString = body,
            queriedScientificName = scientificName,
            isPlant = isPlant,
            isFloater = isFloater,
            applyRankLimit = applyRankLimit,
            variantKeywords = variantKeywords
        )
    }

    companion object {
        const val SPECIES_PHOTOS_DIR_NAME = "species_photos"
        const val USER_AGENT =
            "AquaTrack/1.0 (Android; offline-first aquarium manager; com.chrittershomelab.aquarium)"

        private const val MAX_CONCURRENT_REQUESTS = 4
        private const val MAX_CONCURRENT_PREFETCH_SPECIES = 2
        private const val POLITE_PREFETCH_DELAY_MS = 350L
        private const val POLITE_QUERY_DELAY_MS = 250L
        private const val MAX_RETURNED_CANDIDATES = 8

        private val ALLOWED_MIMES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
        private val HTML_TAG_REGEX = Regex("<[^>]*>")
        private val NORMALIZE_SEPARATORS_REGEX = Regex("[_\\-/]+")
        private val NON_PHOTO_TITLE_KEYWORDS = listOf(
            "distribution",
            "range_map",
            "range map",
            "cladogram",
            "diagram",
            "chart",
            "logo",
            "icon"
        )

        private const val INAT_PHENOLOGY_ATTRIBUTE_ID = 12
        private val INAT_FLOWERING_PHENOLOGY_VALUE_IDS = setOf(13, 14, 15)

        internal val PLANT_BOOST_KEYWORDS = listOf(
            "aquarium",
            "submerged",
            "submersed",
            "underwater",
            "planted",
            "aquascape",
            "tank",
            "immersed",
            "freshwater"
        )
        internal val PLANT_EMERSED_SURFACE_KEYWORDS = listOf(
            "emersed",
            "emerged",
            "bank",
            "marsh",
            "mud",
            "pond edge",
            "shore",
            "riverbank",
            "pond"
        )
        internal val PLANT_PENALTY_KEYWORDS = listOf(
            "flower",
            "bloom",
            "blooming",
            "petal",
            "inflorescence",
            "herbarium",
            "specimen",
            "seed",
            "fruit",
            "illustration",
            "drawing",
            "diagram",
            "botanical"
        ) + PLANT_EMERSED_SURFACE_KEYWORDS
        private val PLANT_NON_SURFACE_PENALTY_KEYWORDS = PLANT_PENALTY_KEYWORDS - PLANT_EMERSED_SURFACE_KEYWORDS.toSet()
        private val PLANT_BOOST_REGEXES = PLANT_BOOST_KEYWORDS.map { kw ->
            Regex("\\b${Regex.escape(kw)}")
        }
        private val PLANT_NON_SURFACE_PENALTY_REGEXES = PLANT_NON_SURFACE_PENALTY_KEYWORDS.map { kw ->
            Regex("\\b${Regex.escape(kw)}")
        }
        private val PLANT_EMERSED_SURFACE_REGEXES = PLANT_EMERSED_SURFACE_KEYWORDS.map { kw ->
            Regex("\\b${Regex.escape(kw)}")
        }
        private val PLANT_SURFACE_ONLY_REGEXES = listOf(
            Regex("\\bfloating\\s+on\\s+surface"),
            Regex("\\bsurface\\s+only\\b"),
            Regex("\\bout\\s+of\\s+water\\b")
        )
        private val FLOATER_COMMON_NAME_MARKERS = listOf(
            "water lettuce",
            "duckweed",
            "frogbit",
            "salvinia",
            "red root floater",
            "water spangles",
            "water hyacinth",
            "azolla",
            "floater",
            "floating"
        )
        private val FLOATER_SCIENTIFIC_MARKERS = listOf(
            "pistia",
            "lemna",
            "spirodela",
            "wolffia",
            "limnobium",
            "salvinia",
            "phyllanthus fluitans",
            "azolla",
            "eichhornia",
            "hydrocharis"
        )

        internal fun isLikelyFloaterPlant(
            scientificName: String,
            commonName: String,
            isFloaterFlag: Boolean = false
        ): Boolean {
            if (isFloaterFlag) return true
            val sciLower = scientificName.lowercase()
            val commonLower = commonName.lowercase()
            return FLOATER_COMMON_NAME_MARKERS.any { commonLower.contains(it) } ||
                FLOATER_SCIENTIFIC_MARKERS.any { sciLower.contains(it) }
        }

        fun resolveLocalPhotoFile(context: Context, cachedImageUri: String?): File? {
            if (cachedImageUri.isNullOrBlank()) return null
            val parsed = runCatching { Uri.parse(cachedImageUri) }.getOrNull()
            val directFile = when {
                parsed?.scheme == "file" -> parsed.path?.let { File(it) }
                cachedImageUri.startsWith("/") -> File(cachedImageUri)
                else -> null
            }
            if (directFile != null && directFile.exists() && directFile.isFile && directFile.length() > 0L) {
                return directFile
            }
            val fileName = parsed?.lastPathSegment ?: File(cachedImageUri).name
            if (fileName.isNullOrBlank()) return null
            val fallbackFile = File(File(context.filesDir, SPECIES_PHOTOS_DIR_NAME), fileName)
            return fallbackFile.takeIf { it.exists() && it.isFile && it.length() > 0L }
        }

        private val CULTIVAR_QUOTES_REGEX = Regex("""['"“”‘’][^'"“”‘’]*['"“”‘’]""")
        private val TRAILING_TAXON_PLACEHOLDER_REGEX =
            Regex("""(?:\s+|\b)(sp|spp|cf|aff)\.?$""", RegexOption.IGNORE_CASE)
        private val MULTI_WHITESPACE_REGEX = Regex("""\s+""")

        internal fun sanitizeScientificName(scientificName: String): String {
            var cleaned = scientificName
                .replace(CULTIVAR_QUOTES_REGEX, " ")
                .replace(MULTI_WHITESPACE_REGEX, " ")
                .trim()
            while (true) {
                val next = cleaned.replace(TRAILING_TAXON_PLACEHOLDER_REGEX, "").trim()
                if (next == cleaned) break
                cleaned = next
            }
            return cleaned
        }

        internal fun extractGenus(scientificName: String): String {
            val cleaned = sanitizeScientificName(stripInfraspecificRank(scientificName))
            return cleaned.split(MULTI_WHITESPACE_REGEX)
                .firstOrNull { it.isNotBlank() }
                .orEmpty()
        }

        internal fun extractCommonNameFallbacks(commonName: String): List<String> {
            val fallbacks = linkedSetOf<String>()
            val trimmed = commonName.trim()
            if (trimmed.isEmpty()) return emptyList()
            for (part in trimmed.split('/')) {
                val cleanedPart = part.replace(MULTI_WHITESPACE_REGEX, " ").trim()
                if (cleanedPart.isNotEmpty()) {
                    fallbacks += cleanedPart
                }
            }
            return fallbacks.toList()
        }

        internal fun stripInfraspecificRank(scientificName: String): String =
            scientificName.trim()
                .replace(Regex("\\s+(var\\.|subsp\\.|ssp\\.)\\s+.*$", RegexOption.IGNORE_CASE), "")
                .trim()

        internal fun buildPhotoCacheKey(
            scientificName: String,
            variant: HobbyVariant? = null
        ): String {
            if (variant != null) {
                return variant.photoCacheKey
            }
            return HobbyVariant.slugifyKeyPart(sanitizeScientificName(scientificName))
        }

        private val LEGACY_GENUS_NAME_OVERRIDES = mapOf(
            "osteogaster aenea" to "Corydoras aeneus"
        )

        private val VARIANT_STOP_WORDS = setOf(
            "cory", "corydoras", "osteogaster", "bronze", "fish", "catfish",
            "tetra", "pleco", "shrimp", "snail", "barbs", "barb", "danio",
            "rasbora", "gourami", "cichlid", "betta", "loach", "platy",
            "molly", "guppy", "swordtail", "the", "and", "for", "with", "sp",
            "of", "aeneus", "aenea"
        )

        private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9]+")

        internal fun legacyScientificNameFor(scientificName: String): String? {
            val cleaned = sanitizeScientificName(scientificName)
            if (cleaned.isEmpty()) return null
            val lower = cleaned.lowercase()
            LEGACY_GENUS_NAME_OVERRIDES[lower]?.let { return it }
            if (lower.startsWith("osteogaster ")) {
                return "Corydoras " + cleaned.substring("osteogaster ".length).trim()
            }
            return null
        }

        internal fun buildVariantQueryFallbacks(
            variant: HobbyVariant,
            scientificName: String
        ): List<String> {
            val queries = linkedSetOf<String>()
            val sci = sanitizeScientificName(scientificName.ifBlank { variant.parentScientificName })
            val legacySci = legacyScientificNameFor(sci)
            val tradeCode = variant.normalizedTradeCode
            val displayName = variant.displayName.trim()

            // 1. Explicit photoQuery override comes first.
            variant.normalizedPhotoQuery?.let { queries += it }

            // 2. Display name (e.g. "Venezuelan Orange Cory", "Albino Bronze Cory").
            if (displayName.isNotEmpty()) {
                queries += displayName
            }

            // 3. Trade code (CW/L-number) combined with genus/group name.
            if (tradeCode != null) {
                val isCory = sci.lowercase().startsWith("osteogaster") ||
                    sci.lowercase().startsWith("corydoras") ||
                    displayName.lowercase().contains("cory")
                if (isCory) {
                    queries += "$tradeCode corydoras"
                } else {
                    val genus = extractGenus(sci)
                    if (genus.isNotEmpty()) {
                        queries += "$tradeCode $genus"
                    }
                }
                queries += tradeCode
            }

            // 4. Legacy Corydoras genus name combined with distinctive variant keywords.
            if (legacySci != null) {
                val keywords = extractVariantKeywords(variant, sci)
                val topKeyword = keywords.firstOrNull { !it.equals(tradeCode, ignoreCase = true) }
                if (topKeyword != null) {
                    queries += "$legacySci $topKeyword"
                }
            }

            // 5. Helpful search aliases from the catalog entry.
            variant.searchAliases
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(2)
                .forEach { queries += it }

            return queries.toList()
        }

        internal fun extractVariantKeywords(
            variant: HobbyVariant,
            scientificName: String
        ): Set<String> {
            val keywords = linkedSetOf<String>()
            val sciTokens = sanitizeScientificName(scientificName.ifBlank { variant.parentScientificName })
                .lowercase()
                .split(TOKEN_SPLIT_REGEX)
                .filter { it.isNotEmpty() }
                .toSet()

            val sources = listOfNotNull(
                variant.normalizedPhotoQuery,
                variant.displayName,
                variant.normalizedTradeCode
            )
            for (source in sources) {
                val tokens = source.lowercase().split(TOKEN_SPLIT_REGEX)
                for (token in tokens) {
                    if (token.length < 3) continue
                    if (token in VARIANT_STOP_WORDS || token in sciTokens) continue
                    keywords += token
                }
            }
            return keywords
        }

        internal fun scoreVariantCandidateMetadata(
            metadataText: String,
            variantKeywords: Set<String>
        ): Int {
            if (variantKeywords.isEmpty() || metadataText.isBlank()) return 0
            val normalized = metadataText
                .replace(NORMALIZE_SEPARATORS_REGEX, " ")
                .lowercase()
            var matches = 0
            for (keyword in variantKeywords) {
                val matchTerm = if (keyword.length >= 7 && keyword.endsWith("an")) {
                    keyword.dropLast(2)
                } else {
                    keyword
                }
                if (normalized.contains(matchTerm)) {
                    matches++
                }
            }
            return if (matches > 0) matches * 5 else -6
        }

        internal fun buildQueryFallbacks(scientificName: String, commonName: String): List<String> {
            val queries = linkedSetOf<String>()
            val sci = sanitizeScientificName(scientificName)
            if (sci.isNotEmpty()) {
                queries += sci
                // Handle varieties/subspecies like "Anubias barteri var. nana" -> "Anubias barteri"
                val baseBinomial = stripInfraspecificRank(sci)
                if (baseBinomial.isNotEmpty() && !baseBinomial.equals(sci, ignoreCase = true)) {
                    queries += baseBinomial
                }
                // Include legacy Corydoras genus name since Wikimedia Commons files are mostly tagged under it.
                legacyScientificNameFor(baseBinomial.ifBlank { sci })?.let { legacy ->
                    queries += legacy
                }
            }

            val common = commonName.trim()
            if (common.isNotEmpty()) {
                val primaryCommon = common.substringBefore('/').trim()
                if (primaryCommon.isNotEmpty()) {
                    queries += primaryCommon
                }
                if (common != primaryCommon) {
                    queries += common.replace("/", " ").trim()
                }
            }
            return queries.toList()
        }

        internal fun buildPlantQueryFallbacks(scientificName: String, commonName: String): List<String> {
            val queries = linkedSetOf<String>()
            val sci = sanitizeScientificName(scientificName)
            val primaryCommon = commonName.trim().substringBefore('/').trim()
            if (sci.isNotEmpty()) {
                queries += "\"$sci\" aquarium"
            }
            if (primaryCommon.isNotEmpty()) {
                queries += "\"$primaryCommon\" aquarium"
            }
            if (sci.isNotEmpty()) {
                queries += "\"$sci\" submerged"
                queries += "\"$sci\""
            }
            return queries.toList()
        }

        internal fun scorePlantCandidateMetadata(
            metadataText: String,
            isFloater: Boolean = false
        ): Int {
            if (metadataText.isBlank()) return 0
            val normalized = metadataText
                .replace(NORMALIZE_SEPARATORS_REGEX, " ")
                .lowercase()
            var score = 0
            for (regex in PLANT_BOOST_REGEXES) {
                if (regex.containsMatchIn(normalized)) {
                    score += 4
                }
            }
            for (regex in PLANT_NON_SURFACE_PENALTY_REGEXES) {
                if (regex.containsMatchIn(normalized)) {
                    score -= 10
                }
            }
            if (!isFloater) {
                for (regex in PLANT_EMERSED_SURFACE_REGEXES) {
                    if (regex.containsMatchIn(normalized)) {
                        score -= 10
                    }
                }
                for (regex in PLANT_SURFACE_ONLY_REGEXES) {
                    if (regex.containsMatchIn(normalized)) {
                        score -= 8
                    }
                }
            }
            return score
        }

        internal fun countPreferredPlantCandidates(candidates: List<SpeciesPhotoCandidate>): Int =
            candidates.distinctBy { it.imageUrl }.count { it.score >= 0 }

        internal fun rankPlantCandidates(candidates: List<SpeciesPhotoCandidate>): List<SpeciesPhotoCandidate> {
            val deduped = candidates.distinctBy { it.imageUrl }
            val nonPenalized = deduped.filter { it.score >= 0 }
            val pool = nonPenalized.ifEmpty { deduped }
            return pool
                .sortedByDescending { it.score }
                .take(MAX_RETURNED_CANDIDATES)
        }

        fun createSharedOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val requestWithUa = if (req.header("User-Agent") == null) {
                    req.newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .build()
                } else {
                    req
                }
                chain.proceed(requestWithUa)
            }
            .build()

        internal fun parseINaturalistResponse(
            jsonString: String,
            queriedScientificName: String
        ): List<SpeciesPhotoCandidate> {
            if (jsonString.isBlank()) return emptyList()
            val root = runCatching { Json.parseToJsonElement(jsonString).jsonObject }.getOrNull()
                ?: return emptyList()
            val results = root["results"] as? JsonArray ?: return emptyList()

            val normalizedQuery = queriedScientificName.lowercase().trim()
            val candidates = mutableListOf<SpeciesPhotoCandidate>()

            for (element in results) {
                val taxon = element as? JsonObject ?: continue
                val taxonName = taxon.stringOrNull("name").orEmpty()
                val matchedTerm = taxon.stringOrNull("matched_term").orEmpty()
                val taxonPhotos = taxon["taxon_photos"] as? JsonArray
                val defaultPhoto = taxon["default_photo"] as? JsonObject

                val photoObjects = buildList {
                    if (defaultPhoto != null) add(defaultPhoto)
                    taxonPhotos?.forEach { tp ->
                        val photo = (tp as? JsonObject)?.get("photo") as? JsonObject
                        if (photo != null) add(photo)
                    }
                }

                for ((index, photo) in photoObjects.withIndex()) {
                    val rawMedium = photo.stringOrNull("medium_url")
                    val rawUrl = photo.stringOrNull("url")
                    val mediumUrl = rawMedium
                        ?: rawUrl?.replace("/square.", "/medium.")
                        ?: continue
                    val previewUrl = photo.stringOrNull("square_url")
                        ?: photo.stringOrNull("small_url")
                        ?: mediumUrl
                    val attribution = photo.stringOrNull("attribution").orEmpty()
                    val license = photo.stringOrNull("license_code")?.uppercase().orEmpty()
                    val id = "inat_${taxon.stringOrNull("id") ?: taxonName}_$index"

                    val isExact = taxonName.equals(normalizedQuery, ignoreCase = true) ||
                        matchedTerm.equals(normalizedQuery, ignoreCase = true)

                    candidates += SpeciesPhotoCandidate(
                        id = id,
                        imageUrl = mediumUrl,
                        previewUrl = previewUrl,
                        sourceName = "iNaturalist",
                        attribution = attribution.ifBlank { "iNaturalist observation" },
                        license = license.ifBlank { "CC" },
                        matchedTaxon = if (isExact) taxonName else taxonName.ifBlank { queriedScientificName }
                    )
                }
            }

            return candidates
                .sortedByDescending { it.matchedTaxon.equals(queriedScientificName, ignoreCase = true) }
                .distinctBy { it.imageUrl }
                .take(MAX_RETURNED_CANDIDATES)
        }

        internal fun parseINaturalistObservationsResponse(
            jsonString: String,
            queriedScientificName: String,
            isFloater: Boolean = false
        ): List<SpeciesPhotoCandidate> {
            if (jsonString.isBlank()) return emptyList()
            val root = runCatching { Json.parseToJsonElement(jsonString).jsonObject }.getOrNull()
                ?: return emptyList()
            val results = root["results"] as? JsonArray ?: return emptyList()

            val candidates = mutableListOf<SpeciesPhotoCandidate>()
            for (element in results) {
                val obs = element as? JsonObject ?: continue
                val annotations = obs["annotations"] as? JsonArray
                val hasFloweringPhenology = annotations?.any { annElem ->
                    val ann = annElem as? JsonObject ?: return@any false
                    val attrId = ann.stringOrNull("controlled_attribute_id")?.toIntOrNull()
                    val valueId = ann.stringOrNull("controlled_value_id")?.toIntOrNull()
                    attrId == INAT_PHENOLOGY_ATTRIBUTE_ID && valueId in INAT_FLOWERING_PHENOLOGY_VALUE_IDS
                } == true

                val description = obs.stringOrNull("description").orEmpty()
                val placeGuess = obs.stringOrNull("place_guess").orEmpty()
                val tags = (obs["tags"] as? JsonArray)
                    ?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
                    .orEmpty()
                val taxonObj = obs["taxon"] as? JsonObject
                val taxonName = taxonObj?.stringOrNull("name").orEmpty()
                val obsId = obs.stringOrNull("id").orEmpty()

                val metadataText = buildString {
                    append(description).append(' ')
                    append(tags.joinToString(" ")).append(' ')
                    append(placeGuess)
                }
                var score = scorePlantCandidateMetadata(metadataText, isFloater = isFloater)
                if (hasFloweringPhenology) {
                    score -= 15
                }

                val photos = obs["photos"] as? JsonArray ?: continue
                for ((index, photoElem) in photos.withIndex()) {
                    val photo = photoElem as? JsonObject ?: continue
                    val rawMedium = photo.stringOrNull("medium_url")
                    val rawUrl = photo.stringOrNull("url")
                    val mediumUrl = rawMedium
                        ?: rawUrl?.replace("/square.", "/medium.")
                        ?: continue
                    val previewUrl = photo.stringOrNull("square_url")
                        ?: photo.stringOrNull("small_url")
                        ?: rawUrl
                        ?: mediumUrl
                    val attribution = photo.stringOrNull("attribution").orEmpty()
                    val license = photo.stringOrNull("license_code")?.uppercase().orEmpty()

                    candidates += SpeciesPhotoCandidate(
                        id = "inat_obs_${obsId}_$index",
                        imageUrl = mediumUrl,
                        previewUrl = previewUrl,
                        sourceName = "iNaturalist",
                        attribution = attribution.ifBlank { "iNaturalist observation" },
                        license = license.ifBlank { "CC" },
                        matchedTaxon = taxonName.ifBlank { queriedScientificName },
                        score = score
                    )
                }
            }

            return rankPlantCandidates(candidates)
        }

        internal fun parseWikimediaCommonsResponse(
            jsonString: String,
            queriedScientificName: String,
            isPlant: Boolean = false,
            isFloater: Boolean = false,
            applyRankLimit: Boolean = true,
            variantKeywords: Set<String> = emptySet()
        ): List<SpeciesPhotoCandidate> {
            if (jsonString.isBlank()) return emptyList()
            val root = runCatching { Json.parseToJsonElement(jsonString).jsonObject }.getOrNull()
                ?: return emptyList()
            val queryObj = root["query"] as? JsonObject ?: return emptyList()
            val pagesObj = queryObj["pages"] as? JsonObject ?: return emptyList()

            val allPhotoCandidates = mutableListOf<SpeciesPhotoCandidate>()
            val preferredPhotoCandidates = mutableListOf<SpeciesPhotoCandidate>()

            for ((pageKey, pageElem) in pagesObj) {
                val page = pageElem as? JsonObject ?: continue
                val title = page.stringOrNull("title").orEmpty()
                val imageInfoArr = page["imageinfo"] as? JsonArray ?: continue
                val info = imageInfoArr.firstOrNull() as? JsonObject ?: continue

                val mime = info.stringOrNull("mime")?.lowercase().orEmpty()
                if (mime !in ALLOWED_MIMES) continue

                val fullUrl = info.stringOrNull("url") ?: continue
                val thumbUrl = info.stringOrNull("thumburl") ?: fullUrl
                val extMetadata = info["extmetadata"] as? JsonObject

                val rawArtist = extMetadata?.nestedMetaValue("Artist").orEmpty()
                val rawLicense = extMetadata?.nestedMetaValue("LicenseShortName").orEmpty()
                val cleanArtist = rawArtist.replace(HTML_TAG_REGEX, "").trim()
                val cleanLicense = rawLicense.replace(HTML_TAG_REGEX, "").trim()

                val score = if (isPlant || variantKeywords.isNotEmpty()) {
                    val description = extMetadata?.nestedMetaValue("ImageDescription")
                        ?.replace(HTML_TAG_REGEX, " ").orEmpty()
                    val objectName = extMetadata?.nestedMetaValue("ObjectName")
                        ?.replace(HTML_TAG_REGEX, " ").orEmpty()
                    val metaCategories = extMetadata?.nestedMetaValue("Categories")
                        ?.replace(HTML_TAG_REGEX, " ").orEmpty()
                    val keywords = extMetadata?.nestedMetaValue("Keywords")
                        ?.replace(HTML_TAG_REGEX, " ").orEmpty()
                    val pageCategories = (page["categories"] as? JsonArray)
                        ?.mapNotNull { catElem ->
                            (catElem as? JsonObject)?.stringOrNull("title")?.removePrefix("Category:")
                        }
                        .orEmpty()
                        .joinToString(" ")
                    val metadataText = "$title $objectName $description $metaCategories $keywords $pageCategories"
                    if (isPlant) {
                        scorePlantCandidateMetadata(metadataText, isFloater = isFloater)
                    } else {
                        scoreVariantCandidateMetadata(metadataText, variantKeywords = variantKeywords)
                    }
                } else {
                    0
                }

                val candidate = SpeciesPhotoCandidate(
                    id = "commons_$pageKey",
                    imageUrl = thumbUrl,
                    previewUrl = thumbUrl,
                    sourceName = "Wikimedia Commons",
                    attribution = cleanArtist.ifBlank { title.removePrefix("File:") },
                    license = cleanLicense.ifBlank { "Commons" },
                    matchedTaxon = queriedScientificName,
                    score = score
                )
                allPhotoCandidates += candidate

                val lowerTitle = title.lowercase()
                if (NON_PHOTO_TITLE_KEYWORDS.none { lowerTitle.contains(it) }) {
                    preferredPhotoCandidates += candidate
                }
            }

            if (isPlant) {
                return if (applyRankLimit) {
                    rankPlantCandidates(preferredPhotoCandidates.ifEmpty { allPhotoCandidates })
                } else {
                    allPhotoCandidates
                }
            }
            if (variantKeywords.isNotEmpty()) {
                val ranked = (preferredPhotoCandidates.ifEmpty { allPhotoCandidates })
                    .distinctBy { it.imageUrl }
                    .sortedByDescending { it.score }
                return if (applyRankLimit) ranked.take(MAX_RETURNED_CANDIDATES) else ranked
            }
            return (preferredPhotoCandidates.ifEmpty { allPhotoCandidates }).take(MAX_RETURNED_CANDIDATES)
        }

        private fun JsonObject.stringOrNull(key: String): String? {
            val element: JsonElement = this[key] ?: return null
            return runCatching { element.jsonPrimitive.contentOrNull }.getOrNull()
        }

        private fun JsonObject.nestedMetaValue(key: String): String? {
            val entry = this[key] as? JsonObject ?: return null
            return entry.stringOrNull("value")
        }
    }
}
