package com.chrittershomelab.aquarium.data.repository

import android.content.Context
import com.chrittershomelab.aquarium.domain.model.FilterCatalogItem
import com.chrittershomelab.aquarium.domain.model.FilterType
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
 * Offline commercial filter specs catalog backed by app/src/main/assets/filter_catalog.json.
 * Parsed lazily once on Dispatchers.IO and cached in memory.
 */
class FilterCatalogRepository(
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
    private var cachedFilters: List<FilterCatalogItem>? = null

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun getAll(): List<FilterCatalogItem> {
        cachedFilters?.let { return it }
        return withContext(ioDispatcher) {
            loadMutex.withLock {
                cachedFilters?.let { return@withLock it }
                val parsed = assetOpener().use { stream ->
                    json.decodeFromStream<List<FilterCatalogItem>>(stream)
                }
                cachedFilters = parsed
                parsed
            }
        }
    }

    suspend fun findById(id: String?): FilterCatalogItem? {
        if (id.isNullOrBlank()) return null
        return getAll().firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }
    }

    suspend fun search(query: String, typeFilter: FilterType? = null): List<FilterCatalogItem> {
        val all = getAll()
        return filterItems(all, query, typeFilter)
    }

    companion object {
        const val ASSET_FILE_NAME = "filter_catalog.json"

        private val json = Json {
            ignoreUnknownKeys = true
        }

        fun filterItems(
            allItems: List<FilterCatalogItem>,
            query: String,
            typeFilter: FilterType? = null
        ): List<FilterCatalogItem> {
            val trimmed = query.trim().lowercase(Locale.ROOT)
            val tokens = if (trimmed.isEmpty()) emptyList() else trimmed.split(Regex("\\s+"))
            return allItems.filter { item ->
                val matchesType = typeFilter == null || item.filterType == typeFilter
                if (!matchesType) return@filter false
                if (tokens.isEmpty()) return@filter true
                val haystack = "${item.brand} ${item.model} ${item.filterType.shortLabel} ${item.filterType.displayName}"
                    .lowercase(Locale.ROOT)
                tokens.all { haystack.contains(it) }
            }
        }
    }
}
