package com.chrittershomelab.aquarium.data.repository

import android.content.Context
import android.util.Log
import com.chrittershomelab.aquarium.domain.model.FishBaseSpecies
import com.chrittershomelab.aquarium.domain.model.HobbyVariant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.InputStream
import java.util.Locale

data class CatalogLoadSummary(
    val rawNameRows: Int,
    val baseSpeciesCount: Int,
    val variantCount: Int,
    val unmatchedVariants: List<String>
)

/**
 * Offline species catalog index backed by Aquarist Atlas's bundled `names.json`
 * with our curated `hobby_variants.json` layered on top as first-class searchable entries.
 *
 * Both assets are parsed lazily once on [Dispatchers.IO] and cached in memory.
 */
class FishBaseRepository(
    private val assetOpener: () -> InputStream,
    private val hobbyVariantRepository: HobbyVariantRepository? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    constructor(
        context: Context,
        hobbyVariantRepository: HobbyVariantRepository? = null,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ) : this(
        assetOpener = { context.applicationContext.assets.open(ASSET_FILE_NAME) },
        hobbyVariantRepository = hobbyVariantRepository,
        ioDispatcher = ioDispatcher
    )

    private val loadMutex = Mutex()

    @Volatile
    private var cachedIndex: LoadedCatalog? = null

    private data class LoadedCatalog(
        val allEntries: List<FishBaseSpecies>,
        val baseBySlug: Map<String, FishBaseSpecies>,
        val baseByScientificLower: Map<String, FishBaseSpecies>,
        val summary: CatalogLoadSummary
    )

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun ensureLoaded(): LoadedCatalog {
        cachedIndex?.let { return it }
        return withContext(ioDispatcher) {
            loadMutex.withLock {
                cachedIndex?.let { return@withLock it }

                val namesFile = assetOpener().use { stream ->
                    json.decodeFromStream<AtlasNamesEnvelope>(stream)
                }

                val buildersBySlug = LinkedHashMap<String, SlugAccumulator>(namesFile.names.size / 2)
                var rawSpeciesRows = 0
                for (row in namesFile.names) {
                    val kind = row.k?.trim()?.lowercase(Locale.ROOT).orEmpty()
                    if (kind == KIND_GENUS) continue
                    val slug = extractSlug(row.h)
                    if (slug.isEmpty()) continue
                    rawSpeciesRows++

                    val acc = buildersBySlug.getOrPut(slug) {
                        SlugAccumulator(
                            slug = slug,
                            pagePath = row.h.trim(),
                            section = row.s.trim()
                        )
                    }
                    acc.absorb(row, kind)
                }

                val baseEntries = ArrayList<FishBaseSpecies>(buildersBySlug.size)
                val baseBySlug = HashMap<String, FishBaseSpecies>(buildersBySlug.size)
                val baseByScientificLower = HashMap<String, FishBaseSpecies>(buildersBySlug.size)
                for (acc in buildersBySlug.values) {
                    val species = acc.build() ?: continue
                    baseEntries.add(species)
                    baseBySlug[species.slug.lowercase(Locale.ROOT)] = species
                    baseByScientificLower.putIfAbsent(
                        species.scientificName.trim().lowercase(Locale.ROOT),
                        species
                    )
                    for (syn in species.synonyms.split(',')) {
                        val key = syn.trim().lowercase(Locale.ROOT)
                        if (key.isNotEmpty()) {
                            baseByScientificLower.putIfAbsent(key, species)
                        }
                    }
                }

                val variants = hobbyVariantRepository?.getAll().orEmpty()
                val variantEntries = ArrayList<FishBaseSpecies>(variants.size)
                val unmatched = ArrayList<String>()

                for (variant in variants) {
                    val parentSlugKey = variant.parentSlug.trim().lowercase(Locale.ROOT)
                    val parentSciKey = variant.parentScientificName.trim().lowercase(Locale.ROOT)
                    val matchedParent = baseBySlug[parentSlugKey] ?: baseByScientificLower[parentSciKey]
                    if (matchedParent == null) {
                        unmatched.add("${variant.id} (slug=${variant.parentSlug}, parent=${variant.parentScientificName})")
                    }
                    variantEntries.add(buildVariantEntry(variant, matchedParent))
                }

                val allEntries = ArrayList<FishBaseSpecies>(baseEntries.size + variantEntries.size).apply {
                    addAll(variantEntries)
                    addAll(baseEntries)
                }

                val summary = CatalogLoadSummary(
                    rawNameRows = rawSpeciesRows,
                    baseSpeciesCount = baseEntries.size,
                    variantCount = variantEntries.size,
                    unmatchedVariants = unmatched
                )

                val loaded = LoadedCatalog(
                    allEntries = allEntries,
                    baseBySlug = baseBySlug,
                    baseByScientificLower = baseByScientificLower,
                    summary = summary
                )
                cachedIndex = loaded
                logLoadSummary(summary)
                loaded
            }
        }
    }

    suspend fun preloadAndLogSummary(): CatalogLoadSummary {
        return ensureLoaded().summary
    }

    suspend fun search(query: String, limit: Int = DEFAULT_SEARCH_LIMIT): List<FishBaseSpecies> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || limit <= 0) return emptyList()
        val normalizedQuery = trimmed.lowercase(Locale.ROOT)
        val tokens = normalizedQuery.split(WHITESPACE_REGEX)

        val catalog = ensureLoaded().allEntries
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

    suspend fun findByScientificName(scientificName: String): FishBaseSpecies? {
        val normalized = scientificName.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return null
        val index = ensureLoaded()
        return withContext(ioDispatcher) {
            index.baseByScientificLower[normalized]
        }
    }

    suspend fun findBySlug(slug: String): FishBaseSpecies? {
        val normalized = slug.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return null
        val index = ensureLoaded()
        return withContext(ioDispatcher) {
            index.baseBySlug[normalized]
        }
    }

    private data class ScoredFishBaseMatch(
        val species: FishBaseSpecies,
        val rank: Int
    )

    @Serializable
    private data class AtlasNamesEnvelope(
        val count: Int = 0,
        val names: List<AtlasNameRow> = emptyList()
    )

    @Serializable
    private data class AtlasNameRow(
        val n: String = "",
        val c: String = "",
        val h: String = "",
        val s: String = "",
        val k: String? = null,
        val canon: String? = null,
        val cares: String? = null
    )

    private class SlugAccumulator(
        val slug: String,
        val pagePath: String,
        val section: String
    ) {
        private var canonicalSci: String = ""
        private var primaryCommon: String = ""
        private var caresStatus: String? = null
        private val altNames = LinkedHashSet<String>()
        private val synonyms = LinkedHashSet<String>()

        fun absorb(row: AtlasNameRow, kind: String) {
            if (caresStatus == null && !row.cares.isNullOrBlank()) {
                caresStatus = row.cares.trim()
            }
            val nTrimmed = row.n.trim()
            val cTrimmed = row.c.trim()
            val canonTrimmed = row.canon?.trim().orEmpty()

            if (canonTrimmed.isNotEmpty() && canonicalSci.isEmpty()) {
                canonicalSci = canonTrimmed
            }

            when (kind) {
                KIND_SCIENTIFIC -> {
                    if (nTrimmed.isNotEmpty()) {
                        canonicalSci = nTrimmed
                    }
                    if (cTrimmed.isNotEmpty()) {
                        if (primaryCommon.isEmpty()) {
                            primaryCommon = cTrimmed
                        } else if (!cTrimmed.equals(primaryCommon, ignoreCase = true)) {
                            altNames.add(cTrimmed)
                        }
                    }
                }
                KIND_COMMON -> {
                    if (cTrimmed.isNotEmpty()) {
                        if (primaryCommon.isEmpty()) {
                            primaryCommon = cTrimmed
                        } else if (!cTrimmed.equals(primaryCommon, ignoreCase = true)) {
                            altNames.add(cTrimmed)
                        }
                    }
                    if (canonicalSci.isEmpty() && nTrimmed.isNotEmpty()) {
                        canonicalSci = nTrimmed
                    }
                }
                KIND_CODE -> {
                    if (cTrimmed.isNotEmpty()) {
                        altNames.add(cTrimmed)
                    }
                    if (canonicalSci.isEmpty() && nTrimmed.isNotEmpty()) {
                        canonicalSci = nTrimmed
                    }
                }
                KIND_ALIAS -> {
                    if (nTrimmed.isNotEmpty()) {
                        altNames.add(nTrimmed)
                    }
                    if (cTrimmed.isNotEmpty() && !cTrimmed.equals(primaryCommon, ignoreCase = true)) {
                        altNames.add(cTrimmed)
                    }
                }
                KIND_SYNONYM, KIND_COF -> {
                    if (nTrimmed.isNotEmpty() && !nTrimmed.equals(canonicalSci, ignoreCase = true)) {
                        synonyms.add(nTrimmed)
                    }
                    if (cTrimmed.isNotEmpty() && !cTrimmed.equals(primaryCommon, ignoreCase = true)) {
                        altNames.add(cTrimmed)
                    }
                }
                else -> {
                    if (canonicalSci.isEmpty() && nTrimmed.isNotEmpty()) {
                        canonicalSci = nTrimmed
                    }
                    if (cTrimmed.isNotEmpty() && primaryCommon.isEmpty()) {
                        primaryCommon = cTrimmed
                    } else if (cTrimmed.isNotEmpty()) {
                        altNames.add(cTrimmed)
                    }
                }
            }
        }

        fun build(): FishBaseSpecies? {
            val sci = canonicalSci.ifBlank { primaryCommon }
            if (sci.isBlank()) return null
            altNames.removeIf { it.equals(primaryCommon, ignoreCase = true) || it.equals(sci, ignoreCase = true) }
            synonyms.removeIf { it.equals(sci, ignoreCase = true) }
            val stableId = (slug.hashCode() and 0x7FFFFFFF).takeIf { it > 0 } ?: 1
            return FishBaseSpecies(
                specCode = stableId,
                scientificName = sci,
                commonName = primaryCommon,
                altNames = altNames.joinToString(", "),
                synonyms = synonyms.joinToString(", "),
                maxLengthCm = 0.0,
                isBrackish = 0,
                slug = slug,
                pagePath = pagePath,
                section = section,
                nameKind = KIND_SCIENTIFIC,
                caresStatus = caresStatus,
                isVariant = false
            )
        }
    }

    companion object {
        private const val TAG = "FishBaseRepository"
        const val ASSET_FILE_NAME = "names.json"
        const val DEFAULT_SEARCH_LIMIT = 25

        private const val KIND_SCIENTIFIC = "scientific"
        private const val KIND_COMMON = "common"
        private const val KIND_SYNONYM = "synonym"
        private const val KIND_COF = "cof"
        private const val KIND_ALIAS = "alias"
        private const val KIND_CODE = "code"
        private const val KIND_GENUS = "genus"

        private val WHITESPACE_REGEX = Regex("\\s+")

        private val json = Json {
            ignoreUnknownKeys = true
        }

        internal fun extractSlug(pagePath: String): String {
            return pagePath.trim().trimEnd('/').substringAfterLast('/').trim()
        }

        private fun buildVariantEntry(
            variant: HobbyVariant,
            parent: FishBaseSpecies?
        ): FishBaseSpecies {
            val altParts = LinkedHashSet<String>()
            variant.normalizedTradeCode?.let { altParts.add(it) }
            for (alias in variant.searchAliases) {
                val trimmed = alias.trim()
                if (trimmed.isNotEmpty()) altParts.add(trimmed)
            }
            if (parent != null) {
                if (parent.commonName.isNotBlank()) altParts.add(parent.commonName)
            }
            val displaySci = parent?.scientificName?.takeIf { it.isNotBlank() }
                ?: variant.parentScientificName
            val stableId = (variant.id.hashCode() and 0x7FFFFFFF).takeIf { it > 0 } ?: 1
            return FishBaseSpecies(
                specCode = stableId,
                scientificName = displaySci,
                commonName = variant.displayName,
                altNames = altParts.joinToString(", "),
                synonyms = parent?.synonyms.orEmpty(),
                maxLengthCm = variant.parameterOverrides?.maxLengthCm ?: parent?.maxLengthCm ?: 0.0,
                isBrackish = parent?.isBrackish ?: 0,
                slug = variant.parentSlug.trim(),
                pagePath = parent?.pagePath.orEmpty(),
                section = parent?.section.orEmpty(),
                nameKind = "variant",
                caresStatus = parent?.caresStatus,
                isVariant = true,
                parentScientificName = displaySci,
                variantId = variant.id,
                variantTradeCode = variant.normalizedTradeCode,
                variantNotes = variant.notes,
                parameterOverrides = variant.parameterOverrides
            )
        }

        private fun logLoadSummary(summary: CatalogLoadSummary) {
            runCatching {
                Log.d(
                    TAG,
                    "Catalog ready: ${summary.baseSpeciesCount} base species " +
                        "(${summary.rawNameRows} name rows) + ${summary.variantCount} hobby variants " +
                        "from $ASSET_FILE_NAME + ${HobbyVariantRepository.ASSET_FILE_NAME}"
                )
                if (summary.unmatchedVariants.isNotEmpty()) {
                    Log.w(
                        TAG,
                        "${summary.unmatchedVariants.size} hobby variant(s) did not match $ASSET_FILE_NAME: " +
                            summary.unmatchedVariants.joinToString("; ")
                    )
                }
            }
        }

        /**
         * Ranking tiers (lower is better):
         * - 0: Exact match on variant commonName / tradeCode / altNames
         * - 1: Prefix match on variant commonName / tradeCode / altNames
         * - 2: Exact match on base commonName / scientificName
         * - 3: Prefix match on base commonName / scientificName
         * - 4: Exact alt/code/alias/synonym token or word prefix
         * - 5: Substring match on commonName / scientificName
         * - 6: Substring match on altNames (codes, aliases, secondary common names)
         * - 7: Substring match on synonyms (former names / CoF)
         * - 8..10: Multi-token matches spanning fields
         */
        private val MATCH_COMPARATOR = Comparator<ScoredFishBaseMatch> { a, b ->
            val rankCmp = a.rank.compareTo(b.rank)
            if (rankCmp != 0) return@Comparator rankCmp
            if (a.species.isVariant != b.species.isVariant) {
                return@Comparator if (a.species.isVariant) -1 else 1
            }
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
            val tradeCodeLower = species.variantTradeCode?.lowercase(Locale.ROOT).orEmpty()
            val haystack = buildString {
                append(sciLower)
                append(' ')
                append(commonLower)
                append(' ')
                append(altLower)
                append(' ')
                append(synLower)
                if (tradeCodeLower.isNotEmpty()) {
                    append(' ')
                    append(tradeCodeLower)
                }
            }

            if (!tokens.all { haystack.contains(it) }) {
                return null
            }

            val hasCommonMatch = commonLower.contains(normalizedQuery)
            val hasSciMatch = sciLower.contains(normalizedQuery)
            val hasAltMatch = altLower.contains(normalizedQuery)
            val hasSynMatch = synLower.contains(normalizedQuery)
            val hasCodeMatch = tradeCodeLower.isNotEmpty() && tradeCodeLower.contains(normalizedQuery)

            // Prioritize exact and prefix matches on hobby variants above generic base entries.
            if (species.isVariant) {
                if ((hasCommonMatch && commonLower == normalizedQuery) ||
                    (hasCodeMatch && tradeCodeLower == normalizedQuery) ||
                    (hasAltMatch && containsExactCommaToken(altLower, normalizedQuery))
                ) {
                    return 0
                }
                if ((hasCommonMatch && commonLower.startsWith(normalizedQuery)) ||
                    (hasCodeMatch && tradeCodeLower.startsWith(normalizedQuery)) ||
                    (hasAltMatch && containsPrefixCommaToken(altLower, normalizedQuery))
                ) {
                    return 1
                }
            }

            if ((hasCommonMatch && commonLower == normalizedQuery) ||
                (hasSciMatch && sciLower == normalizedQuery)
            ) {
                return 2
            }

            if ((hasCommonMatch && commonLower.startsWith(normalizedQuery)) ||
                (hasSciMatch && sciLower.startsWith(normalizedQuery))
            ) {
                return 3
            }

            if ((hasAltMatch && containsExactCommaToken(altLower, normalizedQuery)) ||
                (hasSynMatch && containsExactCommaToken(synLower, normalizedQuery)) ||
                (hasCommonMatch && containsWordPrefix(commonLower, normalizedQuery))
            ) {
                return 4
            }

            if (hasCommonMatch || hasSciMatch) {
                return 5
            }

            if (hasAltMatch || hasCodeMatch) {
                return 6
            }

            if (hasSynMatch) {
                return 7
            }

            if (tokens.all { commonLower.contains(it) || sciLower.contains(it) }) {
                return 8
            }

            if (tokens.all { commonLower.contains(it) || sciLower.contains(it) || altLower.contains(it) }) {
                return 9
            }

            return 10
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

        private fun containsPrefixCommaToken(csv: String, query: String): Boolean {
            var start = 0
            val len = csv.length
            while (start <= len) {
                val commaIdx = csv.indexOf(',', start)
                val end = if (commaIdx == -1) len else commaIdx
                var tokenStart = start
                var tokenEnd = end
                while (tokenStart < tokenEnd && csv[tokenStart].isWhitespace()) tokenStart++
                while (tokenEnd > tokenStart && csv[tokenEnd - 1].isWhitespace()) tokenEnd--
                if (tokenEnd - tokenStart >= query.length &&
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
