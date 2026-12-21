package com.chrittershomelab.aquarium.data.repository

import android.content.Context
import com.chrittershomelab.aquarium.domain.model.PlantCatalogItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.InputStream
import java.util.Locale

/**
 * Offline AquariumPlantDB index backed by app/src/main/assets/aquarium_plants.json.
 * The JSON catalog is parsed lazily once on Dispatchers.IO and cached in memory for fast searches.
 */
class PlantRepository(
    private val assetOpener: () -> InputStream,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    constructor(
        context: Context,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ) : this(
        assetOpener = { context.applicationContext.assets.open(ASSET_FILE_NAME) },
        ioDispatcher = ioDispatcher
    )

    private val loadMutex = Mutex()

    @Volatile
    private var cachedPlants: List<PlantCatalogItem>? = null

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun ensureLoaded(): List<PlantCatalogItem> {
        cachedPlants?.let { return it }
        return withContext(ioDispatcher) {
            loadMutex.withLock {
                cachedPlants?.let { return@withLock it }
                val parsed = assetOpener().use { stream ->
                    json.decodeFromStream<List<PlantCatalogItem>>(stream)
                }
                cachedPlants = parsed
                parsed
            }
        }
    }

    suspend fun search(query: String, limit: Int = DEFAULT_SEARCH_LIMIT): List<PlantCatalogItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || limit <= 0) return emptyList()
        val normalizedQuery = trimmed.lowercase(Locale.ROOT)
        val tokens = normalizedQuery.split(WHITESPACE_REGEX)

        val catalog = ensureLoaded()
        return withContext(ioDispatcher) {
            val matches = ArrayList<ScoredPlantMatch>(minOf(limit * 2, 128))
            for (plant in catalog) {
                val rank = computeMatchRank(plant, normalizedQuery, tokens) ?: continue
                matches.add(ScoredPlantMatch(plant, rank))
            }
            matches.sortWith(MATCH_COMPARATOR)
            if (matches.size <= limit) {
                matches.map { it.plant }
            } else {
                matches.subList(0, limit).map { it.plant }
            }
        }
    }

    private data class ScoredPlantMatch(
        val plant: PlantCatalogItem,
        val rank: Int
    )

    companion object {
        const val ASSET_FILE_NAME = "aquarium_plants.json"
        const val DEFAULT_SEARCH_LIMIT = 25

        private val WHITESPACE_REGEX = Regex("\\s+")

        private val json = Json {
            ignoreUnknownKeys = true
        }

        private val MATCH_COMPARATOR = Comparator<ScoredPlantMatch> { a, b ->
            val rankCmp = a.rank.compareTo(b.rank)
            if (rankCmp != 0) return@Comparator rankCmp
            val aHasCommon = a.plant.commonNames.isNotEmpty()
            val bHasCommon = b.plant.commonNames.isNotEmpty()
            if (aHasCommon != bHasCommon) return@Comparator if (aHasCommon) -1 else 1
            val aSuitable = a.plant.aquariumSuitable == true
            val bSuitable = b.plant.aquariumSuitable == true
            if (aSuitable != bSuitable) return@Comparator if (aSuitable) -1 else 1
            val nameCmp = a.plant.displayCommonName.compareTo(b.plant.displayCommonName, ignoreCase = true)
            if (nameCmp != 0) return@Comparator nameCmp
            a.plant.fullScientificName.compareTo(b.plant.fullScientificName, ignoreCase = true)
        }

        internal fun computeMatchRank(
            plant: PlantCatalogItem,
            normalizedQuery: String,
            tokens: List<String>
        ): Int? {
            if (tokens.isEmpty()) return null

            val sciLower = plant.scientificName.lowercase(Locale.ROOT)
            val fullSciLower = plant.fullScientificName.lowercase(Locale.ROOT)
            val commonLowers = plant.commonNames.map { it.lowercase(Locale.ROOT) }
            val synonymLowers = plant.synonyms.map { it.lowercase(Locale.ROOT) }

            val haystack = buildString {
                append(fullSciLower)
                for (c in commonLowers) {
                    append(' ')
                    append(c)
                }
                for (s in synonymLowers) {
                    append(' ')
                    append(s)
                }
            }

            if (!tokens.all { haystack.contains(it) }) {
                return null
            }

            if (commonLowers.any { it == normalizedQuery } ||
                sciLower == normalizedQuery ||
                fullSciLower == normalizedQuery
            ) {
                return 0
            }

            if (commonLowers.any { it.startsWith(normalizedQuery) } ||
                fullSciLower.startsWith(normalizedQuery) ||
                sciLower.startsWith(normalizedQuery)
            ) {
                return 1
            }

            if (synonymLowers.any { it == normalizedQuery } ||
                commonLowers.any { containsWordPrefix(it, normalizedQuery) } ||
                containsWordPrefix(fullSciLower, normalizedQuery)
            ) {
                return 2
            }

            if (commonLowers.any { it.contains(normalizedQuery) } ||
                fullSciLower.contains(normalizedQuery)
            ) {
                return 3
            }

            if (synonymLowers.any { it.contains(normalizedQuery) }) {
                return 4
            }

            if (tokens.all { token ->
                    fullSciLower.contains(token) || commonLowers.any { it.contains(token) }
                }
            ) {
                return 5
            }

            return 6
        }

        private fun containsWordPrefix(text: String, query: String): Boolean {
            if (text.length < query.length) return false
            for (i in 0..(text.length - query.length)) {
                val atBoundary = i == 0 || !text[i - 1].isLetterOrDigit()
                if (atBoundary && text.regionMatches(i, query, 0, query.length, ignoreCase = true)) {
                    return true
                }
            }
            return false
        }
    }
}
