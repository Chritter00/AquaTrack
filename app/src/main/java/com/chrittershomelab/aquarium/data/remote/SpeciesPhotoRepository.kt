package com.chrittershomelab.aquarium.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.chrittershomelab.aquarium.data.local.dao.SpeciesDao
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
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
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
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
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    private val photoDir: File
        get() = File(context.filesDir, SPECIES_PHOTOS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private val remoteSemaphore = Semaphore(MAX_CONCURRENT_REQUESTS)
    private val prefetchMutex = Mutex()
    private var activePrefetchJob: Job? = null

    private val _prefetchProgress = MutableStateFlow(PhotoPrefetchProgress())
    val prefetchProgress: StateFlow<PhotoPrefetchProgress> = _prefetchProgress.asStateFlow()

    suspend fun fetchCandidates(
        scientificName: String,
        commonName: String = ""
    ): Result<List<SpeciesPhotoCandidate>> = withContext(ioDispatcher) {
        val trimmedScientific = scientificName.trim()
        val trimmedCommon = commonName.trim()
        if (trimmedScientific.isEmpty() && trimmedCommon.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("Scientific or common name is required for lookup.")
            )
        }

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
                return@withContext Result.success(deduped)
            }
            if (deduped.isNotEmpty() && index >= 1) {
                return@withContext Result.success(deduped)
            }
        }

        val finalResults = collected.distinctBy { it.imageUrl }
        if (finalResults.isNotEmpty()) {
            Result.success(finalResults)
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

                deletePreviousPhotosForSpecies(species.id)
                val outFile = File(photoDir, "species_${species.id}_${System.currentTimeMillis()}.$extension")
                body.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (!outFile.exists() || outFile.length() == 0L) {
                    outFile.delete()
                    throw IOException("Downloaded image file was empty")
                }

                val localUri = Uri.fromFile(outFile).toString()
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
        candidate: SpeciesPhotoCandidate
    ): Result<SpeciesEntity> = downloadAndCacheCandidate(species, candidate, verified = true)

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

            deletePreviousPhotosForSpecies(species.id)
            val outFile = File(photoDir, "species_${species.id}_${System.currentTimeMillis()}.$extension")
            val openedStream = context.contentResolver.openInputStream(sourceUri)
                ?: throw IOException("Could not open selected image.")
            openedStream.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            val localUri = Uri.fromFile(outFile).toString()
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

    suspend fun setPhotoVerified(speciesId: Long, verified: Boolean) = withContext(ioDispatcher) {
        speciesDao.setPhotoVerified(speciesId, verified)
    }

    suspend fun clearPhoto(species: SpeciesEntity) = withContext(ioDispatcher) {
        deletePreviousPhotosForSpecies(species.id)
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
                                    if (resolveLocalPhotoFile(context, latest.cachedImageUri) == null && !latest.photoVerified) {
                                        val candidatesResult = fetchCandidates(
                                            scientificName = latest.scientificName,
                                            commonName = latest.commonName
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

    private fun deletePreviousPhotosForSpecies(speciesId: Long) {
        val prefix = "species_${speciesId}_"
        photoDir.listFiles()?.forEach { file ->
            if (file.name.startsWith(prefix)) {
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

    private suspend fun fetchFromWikimediaCommons(
        encodedQuery: String,
        scientificName: String
    ): Result<List<SpeciesPhotoCandidate>> = runCatching {
        val url =
            "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6" +
                "&gsrsearch=$encodedQuery&gsrlimit=8&prop=imageinfo&iiprop=url|mime|extmetadata" +
                "&iiurlwidth=640&format=json"
        val body = executeGetWithRateLimitRetry(url)
        parseWikimediaCommonsResponse(body, scientificName)
    }

    companion object {
        const val SPECIES_PHOTOS_DIR_NAME = "species_photos"
        const val USER_AGENT =
            "AquaTrack/1.0 (Android; offline-first aquarium manager; com.chrittershomelab.aquarium)"

        private const val MAX_CONCURRENT_REQUESTS = 4
        private const val MAX_CONCURRENT_PREFETCH_SPECIES = 2
        private const val POLITE_PREFETCH_DELAY_MS = 350L
        private const val POLITE_QUERY_DELAY_MS = 250L

        private val ALLOWED_MIMES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
        private val HTML_TAG_REGEX = Regex("<[^>]*>")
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

        internal fun buildQueryFallbacks(scientificName: String, commonName: String): List<String> {
            val queries = linkedSetOf<String>()
            val sci = scientificName.trim()
            if (sci.isNotEmpty()) {
                queries += sci
                // Handle varieties/subspecies like "Anubias barteri var. nana" -> "Anubias barteri"
                val baseBinomial = sci
                    .replace(Regex("\\s+(var\\.|subsp\\.|ssp\\.)\\s+.*$", RegexOption.IGNORE_CASE), "")
                    .trim()
                if (baseBinomial.isNotEmpty() && !baseBinomial.equals(sci, ignoreCase = true)) {
                    queries += baseBinomial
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
                .take(8)
        }

        internal fun parseWikimediaCommonsResponse(
            jsonString: String,
            queriedScientificName: String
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

                val candidate = SpeciesPhotoCandidate(
                    id = "commons_$pageKey",
                    imageUrl = thumbUrl,
                    previewUrl = thumbUrl,
                    sourceName = "Wikimedia Commons",
                    attribution = cleanArtist.ifBlank { title.removePrefix("File:") },
                    license = cleanLicense.ifBlank { "Commons" },
                    matchedTaxon = queriedScientificName
                )
                allPhotoCandidates += candidate

                val lowerTitle = title.lowercase()
                if (NON_PHOTO_TITLE_KEYWORDS.none { lowerTitle.contains(it) }) {
                    preferredPhotoCandidates += candidate
                }
            }

            return (preferredPhotoCandidates.ifEmpty { allPhotoCandidates }).take(8)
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
