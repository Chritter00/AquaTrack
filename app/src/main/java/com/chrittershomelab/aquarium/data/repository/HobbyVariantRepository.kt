package com.chrittershomelab.aquarium.data.repository

import android.content.Context
import com.chrittershomelab.aquarium.domain.model.HobbyVariant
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
 * Offline curated hobby variants overlay backed by app/src/main/assets/hobby_variants.json.
 * Parsed lazily once on Dispatchers.IO and cached in memory for fast searches.
 */
class HobbyVariantRepository(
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
    private var cachedVariants: List<HobbyVariant>? = null

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun getAll(): List<HobbyVariant> {
        cachedVariants?.let { return it }
        return withContext(ioDispatcher) {
            loadMutex.withLock {
                cachedVariants?.let { return@withLock it }
                val parsed = assetOpener().use { stream ->
                    json.decodeFromStream<List<HobbyVariant>>(stream)
                }
                cachedVariants = parsed
                parsed
            }
        }
    }

    suspend fun search(query: String, limit: Int = DEFAULT_SEARCH_LIMIT): List<HobbyVariant> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || limit <= 0) return emptyList()
        val normalizedQuery = trimmed.lowercase(Locale.ROOT)
        val tokens = normalizedQuery.split(WHITESPACE_REGEX)

        val variants = getAll()
        return withContext(ioDispatcher) {
            val matches = ArrayList<ScoredVariantMatch>()
            for (variant in variants) {
                val rank = computeMatchRank(variant, normalizedQuery, tokens) ?: continue
                matches.add(ScoredVariantMatch(variant, rank))
            }
            matches.sortWith(MATCH_COMPARATOR)
            if (matches.size <= limit) {
                matches.map { it.variant }
            } else {
                matches.subList(0, limit).map { it.variant }
            }
        }
    }

    private data class ScoredVariantMatch(
        val variant: HobbyVariant,
        val rank: Int
    )

    companion object {
        const val ASSET_FILE_NAME = "hobby_variants.json"
        const val DEFAULT_SEARCH_LIMIT = 25

        private val WHITESPACE_REGEX = Regex("\\s+")

        private val json = Json {
            ignoreUnknownKeys = true
        }

        private val MATCH_COMPARATOR = Comparator<ScoredVariantMatch> { a, b ->
            val rankCmp = a.rank.compareTo(b.rank)
            if (rankCmp != 0) return@Comparator rankCmp
            a.variant.displayName.compareTo(b.variant.displayName, ignoreCase = true)
        }

        internal fun computeMatchRank(
            variant: HobbyVariant,
            normalizedQuery: String,
            tokens: List<String>
        ): Int? {
            if (tokens.isEmpty()) return null

            val displayLower = variant.displayName.lowercase(Locale.ROOT)
            val codeLower = variant.tradeCode?.lowercase(Locale.ROOT).orEmpty()
            val aliasesLower = variant.searchAliases.map { it.lowercase(Locale.ROOT) }
            val parentSciLower = variant.parentScientificName.lowercase(Locale.ROOT)
            val haystack = buildString {
                append(displayLower)
                if (codeLower.isNotEmpty()) {
                    append(' ')
                    append(codeLower)
                }
                for (alias in aliasesLower) {
                    append(' ')
                    append(alias)
                }
                append(' ')
                append(parentSciLower)
            }

            if (!tokens.all { haystack.contains(it) }) {
                return null
            }

            return when {
                codeLower.isNotEmpty() && codeLower == normalizedQuery -> 0
                displayLower == normalizedQuery -> 0
                aliasesLower.any { it == normalizedQuery } -> 1
                parentSciLower == normalizedQuery -> 1
                codeLower.isNotEmpty() && codeLower.startsWith(normalizedQuery) -> 2
                displayLower.startsWith(normalizedQuery) -> 2
                aliasesLower.any { it.startsWith(normalizedQuery) } -> 3
                parentSciLower.startsWith(normalizedQuery) -> 3
                displayLower.contains(normalizedQuery) -> 4
                aliasesLower.any { it.contains(normalizedQuery) } -> 5
                codeLower.contains(normalizedQuery) -> 5
                parentSciLower.contains(normalizedQuery) -> 6
                else -> 7
            }
        }
    }
}
