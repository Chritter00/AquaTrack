package com.chrittershomelab.aquarium.data.repository

import android.content.Context
import com.chrittershomelab.aquarium.domain.model.FishBaseSpecies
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
 * Offline FishBase freshwater species index backed by app/src/main/assets/fishbase_freshwater.json.
 * The JSON catalog is parsed lazily once on Dispatchers.IO and cached in memory for fast searches.
 */
class FishBaseRepository(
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
    private var cachedSpecies: List<FishBaseSpecies>? = null

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun ensureLoaded(): List<FishBaseSpecies> {
        cachedSpecies?.let { return it }
        return withContext(ioDispatcher) {
            loadMutex.withLock {
                cachedSpecies?.let { return@withLock it }
                val parsed = assetOpener().use { stream ->
                    json.decodeFromStream<List<FishBaseSpecies>>(stream)
                }
                cachedSpecies = parsed
                parsed
            }
        }
    }

    suspend fun search(query: String, limit: Int = DEFAULT_SEARCH_LIMIT): List<FishBaseSpecies> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || limit <= 0) return emptyList()
        val normalizedQuery = trimmed.lowercase(Locale.ROOT)
        val tokens = normalizedQuery.split(WHITESPACE_REGEX)

        val catalog = ensureLoaded()
        return withContext(ioDispatcher) {
            val matches = ArrayList<ScoredFishBaseMatch>(minOf(limit * 2, 128))
            for (species in catalog) {
                val rank = computeMatchRank(species, normalizedQuery, tokens) ?: continue
                matches.add(ScoredFishBaseMatch(species, rank))
            }
            matches.sortWith(MATCH_COMPARATOR)
            if (matches.size <= limit) {
                matches.map { it.species }
            } else {
                matches.subList(0, limit).map { it.species }
            }
        }
    }

    private data class ScoredFishBaseMatch(
        val species: FishBaseSpecies,
        val rank: Int
    )

    companion object {
        const val ASSET_FILE_NAME = "fishbase_freshwater.json"
        const val DEFAULT_SEARCH_LIMIT = 25

        private val WHITESPACE_REGEX = Regex("\\s+")

        private val json = Json {
            ignoreUnknownKeys = true
        }

        private val MATCH_COMPARATOR = Comparator<ScoredFishBaseMatch> { a, b ->
            val rankCmp = a.rank.compareTo(b.rank)
            if (rankCmp != 0) return@Comparator rankCmp
            val aHasCommon = a.species.commonName.isNotBlank()
            val bHasCommon = b.species.commonName.isNotBlank()
            if (aHasCommon != bHasCommon) return@Comparator if (aHasCommon) -1 else 1
            val nameCmp = a.species.displayCommonName.compareTo(b.species.displayCommonName, ignoreCase = true)
            if (nameCmp != 0) return@Comparator nameCmp
            a.species.scientificName.compareTo(b.species.scientificName, ignoreCase = true)
        }

        internal fun computeMatchRank(
            species: FishBaseSpecies,
            normalizedQuery: String,
            tokens: List<String>
        ): Int? {
            if (tokens.isEmpty()) return null

            val sciLower = species.scientificName.lowercase(Locale.ROOT)
            val commonLower = species.commonName.lowercase(Locale.ROOT)
            val altLower = species.altNames.lowercase(Locale.ROOT)
            val synLower = species.synonyms.lowercase(Locale.ROOT)
            val haystack = "$sciLower $commonLower $altLower $synLower"

            if (!tokens.all { haystack.contains(it) }) {
                return null
            }

            val hasCommonMatch = commonLower.contains(normalizedQuery)
            val hasSciMatch = sciLower.contains(normalizedQuery)
            val hasAltMatch = altLower.contains(normalizedQuery)
            val hasSynMatch = synLower.contains(normalizedQuery)

            if ((hasCommonMatch && commonLower == normalizedQuery) ||
                (hasSciMatch && sciLower == normalizedQuery)
            ) {
                return 0
            }

            if ((hasCommonMatch && commonLower.startsWith(normalizedQuery)) ||
                (hasSciMatch && sciLower.startsWith(normalizedQuery))
            ) {
                return 1
            }

            if ((hasAltMatch && containsExactCommaToken(altLower, normalizedQuery)) ||
                (hasSynMatch && containsExactCommaToken(synLower, normalizedQuery)) ||
                (hasCommonMatch && containsWordPrefix(commonLower, normalizedQuery))
            ) {
                return 2
            }

            if (hasCommonMatch || hasSciMatch) {
                return 3
            }

            if (hasAltMatch) {
                return 4
            }

            if (hasSynMatch) {
                return 5
            }

            if (tokens.all { commonLower.contains(it) || sciLower.contains(it) }) {
                return 6
            }

            if (tokens.all { commonLower.contains(it) || sciLower.contains(it) || altLower.contains(it) }) {
                return 7
            }

            return 8
        }

        private fun containsExactCommaToken(csv: String, query: String): Boolean {
            var start = 0
            val len = csv.length
            while (start <= len) {
                val commaIdx = csv.indexOf(',', start)
                val end = if (commaIdx == -1) len else commaIdx
                var tokenStart = start
                var tokenEnd = end
                while (tokenStart < tokenEnd && csv[tokenStart].isWhitespace()) tokenStart++
                while (tokenEnd > tokenStart && csv[tokenEnd - 1].isWhitespace()) tokenEnd--
                if (tokenEnd - tokenStart == query.length &&
                    csv.regionMatches(tokenStart, query, 0, query.length, ignoreCase = true)
                ) {
                    return true
                }
                if (commaIdx == -1) break
                start = commaIdx + 1
            }
            return false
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
