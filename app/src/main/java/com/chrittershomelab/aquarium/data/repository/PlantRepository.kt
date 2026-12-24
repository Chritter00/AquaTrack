package com.chrittershomelab.aquarium.data.repository

import android.content.Context
import com.chrittershomelab.aquarium.domain.model.PlantAliasEntry
import com.chrittershomelab.aquarium.domain.model.PlantCareOverrides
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
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Offline AquariumPlantDB index backed by app/src/main/assets/aquarium_plants.json,
 * layered with hobby-first aliases and standalone overrides from app/src/main/assets/plant_aliases.json.
 * Both JSON catalogs are parsed lazily once on Dispatchers.IO and cached in memory for fast searches.
 */
class PlantRepository(
    private val assetOpener: () -> InputStream,
    private val aliasAssetOpener: (() -> InputStream)? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    constructor(
        context: Context,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ) : this(
        assetOpener = { context.applicationContext.assets.open(ASSET_FILE_NAME) },
        aliasAssetOpener = { context.applicationContext.assets.open(ALIASES_ASSET_FILE_NAME) },
        ioDispatcher = ioDispatcher
    )

    private val loadMutex = Mutex()

    @Volatile
    private var cachedPlants: List<PlantCatalogItem>? = null

    @Volatile
    private var cachedAliases: List<PlantAliasEntry>? = null

    @Volatile
    private var cachedSearchIndex: List<IndexedPlant>? = null

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun ensureLoaded(): List<IndexedPlant> {
        cachedSearchIndex?.let { return it }
        return withContext(ioDispatcher) {
            loadMutex.withLock {
                cachedSearchIndex?.let { return@withLock it }
                val basePlants = assetOpener().use { stream ->
                    json.decodeFromStream<List<PlantCatalogItem>>(stream)
                }
                val aliases = aliasAssetOpener?.invoke()?.use { stream ->
                    json.decodeFromStream<List<PlantAliasEntry>>(stream)
                }.orEmpty()

                val indexed = buildSearchIndex(basePlants, aliases)
                cachedPlants = indexed.map { it.plant }
                cachedAliases = aliases
                cachedSearchIndex = indexed
                indexed
            }
        }
    }

    suspend fun getAll(): List<PlantCatalogItem> {
        ensureLoaded()
        return cachedPlants.orEmpty()
    }

    suspend fun getAliases(): List<PlantAliasEntry> {
        ensureLoaded()
        return cachedAliases.orEmpty()
    }

    suspend fun search(query: String, limit: Int = DEFAULT_SEARCH_LIMIT): List<PlantCatalogItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || limit <= 0) return emptyList()
        val normalizedQuery = normalizeForSearch(trimmed)
        if (normalizedQuery.isEmpty()) return emptyList()
        val tokens = normalizedQuery.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }

        val index = ensureLoaded()
        return withContext(ioDispatcher) {
            val matches = ArrayList<ScoredPlantMatch>(minOf(limit * 2, 128))
            for (entry in index) {
                val scored = computeMatchRank(entry, normalizedQuery, tokens) ?: continue
                matches.add(scored)
            }
            matches.sortWith(MATCH_COMPARATOR)
            if (matches.size <= limit) {
                matches.map { it.plant }
            } else {
                matches.subList(0, limit).map { it.plant }
            }
        }
    }

    internal data class IndexedPlant(
        val plant: PlantCatalogItem,
        val aliasEntry: PlantAliasEntry?,
        val hobbyCommonLower: String?,
        val aliasLowers: List<String>,
        val commonLowers: List<String>,
        val synonymLowers: List<String>,
        val sciLower: String,
        val fullSciLower: String,
        val haystack: String,
        val fuzzyCandidates: List<String>
    )

    private data class ScoredPlantMatch(
        val plant: PlantCatalogItem,
        val rank: Int,
        val editDistance: Int = 0
    )

    companion object {
        const val ASSET_FILE_NAME = "aquarium_plants.json"
        const val ALIASES_ASSET_FILE_NAME = "plant_aliases.json"
        const val DEFAULT_SEARCH_LIMIT = 25

        private const val MIN_FUZZY_QUERY_LENGTH = 4
        private const val MAX_FUZZY_DISTANCE = 2

        private val WHITESPACE_REGEX = Regex("\\s+")
        private val PUNCTUATION_REGEX = Regex("[^\\p{L}\\p{N}\\s]+")
        private val NUMBER_REGEX = Regex("\\d+(?:\\.\\d+)?")

        private val json = Json {
            ignoreUnknownKeys = true
        }

        private val MATCH_COMPARATOR = Comparator<ScoredPlantMatch> { a, b ->
            val rankCmp = a.rank.compareTo(b.rank)
            if (rankCmp != 0) return@Comparator rankCmp
            val distCmp = a.editDistance.compareTo(b.editDistance)
            if (distCmp != 0) return@Comparator distCmp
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

        internal fun normalizeForSearch(raw: String): String {
            return raw.trim()
                .lowercase(Locale.ROOT)
                .replace(PUNCTUATION_REGEX, " ")
                .replace(WHITESPACE_REGEX, " ")
                .trim()
        }

        internal fun buildSearchIndex(
            basePlants: List<PlantCatalogItem>,
            aliases: List<PlantAliasEntry>
        ): List<IndexedPlant> {
            val aliasesById = aliases.associateBy { it.id.trim().lowercase(Locale.ROOT) }
            val consumedAliasIds = HashSet<String>()
            val result = ArrayList<IndexedPlant>(basePlants.size + aliases.size)

            for (base in basePlants) {
                val slugKey = base.slug.trim().lowercase(Locale.ROOT)
                val aliasEntry = aliasesById[slugKey]
                if (aliasEntry != null) {
                    consumedAliasIds.add(slugKey)
                    val merged = if (aliasEntry.isStandalone) {
                        buildStandalonePlant(aliasEntry, base)
                    } else {
                        applyAliasOverride(base, aliasEntry)
                    }
                    result.add(toIndexedPlant(merged, aliasEntry))
                } else {
                    result.add(toIndexedPlant(base, null))
                }
            }

            for (aliasEntry in aliases) {
                val key = aliasEntry.id.trim().lowercase(Locale.ROOT)
                if (aliasEntry.isStandalone && key !in consumedAliasIds) {
                    consumedAliasIds.add(key)
                    result.add(toIndexedPlant(buildStandalonePlant(aliasEntry, null), aliasEntry))
                }
            }

            return result
        }

        private fun applyAliasOverride(
            base: PlantCatalogItem,
            alias: PlantAliasEntry
        ): PlantCatalogItem {
            val mergedCommonNames = buildList {
                val primary = alias.commonName.trim()
                if (primary.isNotEmpty()) {
                    add(primary)
                }
                for (existing in base.commonNames) {
                    if (existing.isNotBlank() && none { it.equals(existing, ignoreCase = true) }) {
                        add(existing)
                    }
                }
            }

            val mergedSynonyms = buildList {
                addAll(base.synonyms)
                for (candidate in alias.aliases) {
                    val trimmed = candidate.trim()
                    if (trimmed.isNotEmpty() && none { it.equals(trimmed, ignoreCase = true) }) {
                        add(trimmed)
                    }
                }
            }

            val overrides = alias.careOverrides
            return base.copy(
                commonNames = mergedCommonNames,
                synonyms = mergedSynonyms,
                light = overrides?.lightDemand?.takeIf { it.isNotBlank() } ?: base.light,
                co2Added = overrides?.co2Demand?.takeIf { it.isNotBlank() } ?: base.co2Added,
                growthRate = overrides?.growthRate?.takeIf { it.isNotBlank() } ?: base.growthRate,
                habit = resolveHabitOverride(overrides, base.habit),
                ph = overrides?.phRange?.takeIf { it.isNotBlank() } ?: base.ph,
                tempC = overrides?.tempRangeF?.let(::tempRangeFToTempC) ?: base.tempC,
                usage = mergeUsage(base.usage, overrides?.placement)
            )
        }

        private fun buildStandalonePlant(
            alias: PlantAliasEntry,
            baseFallback: PlantCatalogItem?
        ): PlantCatalogItem {
            val overrides = alias.careOverrides
            val mergedSynonyms = buildList<String> {
                for (candidate in alias.aliases) {
                    val trimmed = candidate.trim()
                    if (trimmed.isNotEmpty() && none { it.equals(trimmed, ignoreCase = true) }) {
                        add(trimmed)
                    }
                }
                baseFallback?.synonyms?.forEach { existing ->
                    if (existing.isNotBlank() && none { it.equals(existing, ignoreCase = true) }) {
                        add(existing)
                    }
                }
            }
            val usage = mergeUsage(baseFallback?.usage.orEmpty(), overrides?.placement)
            val tempC = overrides?.tempRangeF?.let(::tempRangeFToTempC) ?: baseFallback?.tempC

            return PlantCatalogItem(
                slug = alias.id,
                scientificName = alias.scientificName,
                commonNames = listOfNotNull(alias.commonName.trim().takeIf { it.isNotEmpty() }),
                synonyms = mergedSynonyms,
                rank = baseFallback?.rank ?: "species",
                cultivar = baseFallback?.cultivar,
                description = baseFallback?.description,
                aquariumSuitable = true,
                url = baseFallback?.url,
                difficulty = baseFallback?.difficulty,
                growthRate = overrides?.growthRate?.takeIf { it.isNotBlank() } ?: baseFallback?.growthRate,
                habit = resolveHabitOverride(overrides, baseFallback?.habit),
                light = overrides?.lightDemand?.takeIf { it.isNotBlank() } ?: baseFallback?.light,
                co2Added = overrides?.co2Demand?.takeIf { it.isNotBlank() } ?: baseFallback?.co2Added,
                heightCm = baseFallback?.heightCm,
                widthCm = baseFallback?.widthCm,
                tempC = tempC,
                ph = overrides?.phRange?.takeIf { it.isNotBlank() } ?: baseFallback?.ph,
                kh = baseFallback?.kh,
                gh = baseFallback?.gh,
                usage = usage,
                nutrients = baseFallback?.nutrients,
                tipTrimming = baseFallback?.tipTrimming,
                tipPropagation = baseFallback?.tipPropagation,
                tipProblems = baseFallback?.tipProblems
            )
        }

        private fun resolveHabitOverride(
            overrides: PlantCareOverrides?,
            existingHabit: String?
        ): String? {
            if (overrides == null) return existingHabit
            return when {
                overrides.isFloater == true -> "Floating"
                overrides.isEpiphyte == true -> "Epiphyte"
                !overrides.placement.isNullOrBlank() && existingHabit.isNullOrBlank() -> overrides.placement
                else -> existingHabit
            }
        }

        private fun mergeUsage(existing: List<String>, placement: String?): List<String> {
            val trimmed = placement?.trim()?.takeIf { it.isNotEmpty() } ?: return existing
            return buildList {
                add(trimmed)
                for (item in existing) {
                    if (item.isNotBlank() && !item.equals(trimmed, ignoreCase = true)) {
                        add(item)
                    }
                }
            }
        }

        private fun tempRangeFToTempC(tempRangeF: String): String? {
            val nums = NUMBER_REGEX.findAll(tempRangeF)
                .mapNotNull { it.value.toDoubleOrNull() }
                .toList()
            if (nums.isEmpty()) return null
            val minF = nums.minOrNull() ?: return null
            val maxF = nums.maxOrNull() ?: return null
            val minC = ((minF - 32.0) * 5.0 / 9.0).roundToInt()
            val maxC = ((maxF - 32.0) * 5.0 / 9.0).roundToInt()
            return if (minC == maxC) "$minC" else "$minC–$maxC"
        }

        private fun toIndexedPlant(
            plant: PlantCatalogItem,
            aliasEntry: PlantAliasEntry?
        ): IndexedPlant {
            val hobbyCommonLower = aliasEntry?.commonName?.let(::normalizeForSearch)?.takeIf { it.isNotEmpty() }
            val aliasLowers = aliasEntry?.aliases
                ?.map(::normalizeForSearch)
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            val sciLower = normalizeForSearch(plant.scientificName)
            val fullSciLower = normalizeForSearch(plant.fullScientificName)
            val commonLowers = plant.commonNames.map(::normalizeForSearch).filter { it.isNotEmpty() }
            val synonymLowers = plant.synonyms.map(::normalizeForSearch).filter { it.isNotEmpty() }

            val haystack = buildString {
                append(fullSciLower)
                if (hobbyCommonLower != null) {
                    append(' ')
                    append(hobbyCommonLower)
                }
                for (a in aliasLowers) {
                    append(' ')
                    append(a)
                }
                for (c in commonLowers) {
                    append(' ')
                    append(c)
                }
                for (s in synonymLowers) {
                    append(' ')
                    append(s)
                }
            }

            val fuzzySet = LinkedHashSet<String>()
            if (hobbyCommonLower != null) fuzzySet.add(hobbyCommonLower)
            fuzzySet.addAll(aliasLowers)
            fuzzySet.addAll(commonLowers)
            fuzzySet.add(sciLower)
            if (fullSciLower != sciLower) fuzzySet.add(fullSciLower)
            // Also index individual words of 4+ characters for single-word typo tolerance (e.g. "cardinial" -> "cardinal")
            val wordSources = buildList {
                if (hobbyCommonLower != null) add(hobbyCommonLower)
                addAll(aliasLowers)
                addAll(commonLowers)
                add(sciLower)
            }
            for (phrase in wordSources) {
                for (word in phrase.split(WHITESPACE_REGEX)) {
                    if (word.length >= MIN_FUZZY_QUERY_LENGTH) {
                        fuzzySet.add(word)
                    }
                }
            }

            return IndexedPlant(
                plant = plant,
                aliasEntry = aliasEntry,
                hobbyCommonLower = hobbyCommonLower,
                aliasLowers = aliasLowers,
                commonLowers = commonLowers,
                synonymLowers = synonymLowers,
                sciLower = sciLower,
                fullSciLower = fullSciLower,
                haystack = haystack,
                fuzzyCandidates = fuzzySet.toList()
            )
        }

        private fun computeMatchRank(
            entry: IndexedPlant,
            normalizedQuery: String,
            tokens: List<String>
        ): ScoredPlantMatch? {
            if (tokens.isEmpty()) return null

            val allTokensPresent = tokens.all { entry.haystack.contains(it) }
            if (allTokensPresent) {
                // Rank exact hobbyist commonName or alias matches ahead of base scientific-name matches.
                if (entry.hobbyCommonLower == normalizedQuery ||
                    entry.aliasLowers.any { it == normalizedQuery }
                ) {
                    return ScoredPlantMatch(entry.plant, 0)
                }

                if (entry.commonLowers.any { it == normalizedQuery } ||
                    entry.sciLower == normalizedQuery ||
                    entry.fullSciLower == normalizedQuery
                ) {
                    return ScoredPlantMatch(entry.plant, 1)
                }

                if ((entry.hobbyCommonLower != null && entry.hobbyCommonLower.startsWith(normalizedQuery)) ||
                    entry.aliasLowers.any { it.startsWith(normalizedQuery) }
                ) {
                    return ScoredPlantMatch(entry.plant, 2)
                }

                if (entry.commonLowers.any { it.startsWith(normalizedQuery) } ||
                    entry.fullSciLower.startsWith(normalizedQuery) ||
                    entry.sciLower.startsWith(normalizedQuery)
                ) {
                    return ScoredPlantMatch(entry.plant, 3)
                }

                if (entry.synonymLowers.any { it == normalizedQuery } ||
                    entry.aliasLowers.any { containsWordPrefix(it, normalizedQuery) } ||
                    entry.commonLowers.any { containsWordPrefix(it, normalizedQuery) } ||
                    containsWordPrefix(entry.fullSciLower, normalizedQuery)
                ) {
                    return ScoredPlantMatch(entry.plant, 4)
                }

                if (entry.aliasLowers.any { it.contains(normalizedQuery) } ||
                    entry.commonLowers.any { it.contains(normalizedQuery) } ||
                    entry.fullSciLower.contains(normalizedQuery)
                ) {
                    return ScoredPlantMatch(entry.plant, 5)
                }

                if (entry.synonymLowers.any { it.contains(normalizedQuery) }) {
                    return ScoredPlantMatch(entry.plant, 6)
                }

                if (tokens.all { token ->
                        entry.fullSciLower.contains(token) ||
                            entry.commonLowers.any { it.contains(token) } ||
                            entry.aliasLowers.any { it.contains(token) }
                    }
                ) {
                    return ScoredPlantMatch(entry.plant, 7)
                }

                return ScoredPlantMatch(entry.plant, 8)
            }

            // Lightweight typo tolerance for queries of 4+ characters (Levenshtein distance <= 2)
            if (normalizedQuery.length >= MIN_FUZZY_QUERY_LENGTH) {
                var bestDistance = MAX_FUZZY_DISTANCE + 1
                for (candidate in entry.fuzzyCandidates) {
                    if (abs(candidate.length - normalizedQuery.length) > MAX_FUZZY_DISTANCE) continue
                    val dist = levenshteinDistance(normalizedQuery, candidate, MAX_FUZZY_DISTANCE)
                    if (dist < bestDistance) {
                        bestDistance = dist
                        if (bestDistance == 0) break
                    }
                }
                if (bestDistance <= MAX_FUZZY_DISTANCE) {
                    return ScoredPlantMatch(entry.plant, 9, editDistance = bestDistance)
                }
            }

            return null
        }

        internal fun computeMatchRank(
            plant: PlantCatalogItem,
            normalizedQuery: String,
            tokens: List<String>
        ): Int? = computeMatchRank(toIndexedPlant(plant, null), normalizedQuery, tokens)?.rank

        internal fun levenshteinDistance(a: String, b: String, maxDistance: Int): Int {
            if (a == b) return 0
            val aLen = a.length
            val bLen = b.length
            if (abs(aLen - bLen) > maxDistance) return maxDistance + 1
            if (aLen == 0) return bLen
            if (bLen == 0) return aLen

            var prev = IntArray(bLen + 1) { it }
            var curr = IntArray(bLen + 1)

            for (i in 1..aLen) {
                curr[0] = i
                var rowMin = curr[0]
                val ca = a[i - 1]
                for (j in 1..bLen) {
                    val cost = if (ca == b[j - 1]) 0 else 1
                    val del = prev[j] + 1
                    val ins = curr[j - 1] + 1
                    val sub = prev[j - 1] + cost
                    val v = minOf(del, ins, sub)
                    curr[j] = v
                    if (v < rowMin) rowMin = v
                }
                if (rowMin > maxDistance) return maxDistance + 1
                val tmp = prev
                prev = curr
                curr = tmp
            }
            return prev[bLen]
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
