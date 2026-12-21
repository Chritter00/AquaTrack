package com.chrittershomelab.aquarium.data.repository

import android.content.Context
import com.chrittershomelab.aquarium.domain.model.PlantCareProfile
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
 * Offline curated plant nutrient & chemical care catalog backed by app/src/main/assets/plant_catalog.json.
 */
class PlantCareCatalogRepository(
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

    private val mutex = Mutex()

    @Volatile
    private var cachedProfiles: Map<String, PlantCareProfile>? = null

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun loadByScientificName(): Map<String, PlantCareProfile> {
        cachedProfiles?.let { return it }
        return withContext(ioDispatcher) {
            mutex.withLock {
                cachedProfiles?.let { return@withLock it }
                val list = assetOpener().use { stream ->
                    json.decodeFromStream<List<PlantCareProfile>>(stream)
                }
                val indexed = list.associateBy { normalizeKey(it.scientificName) }
                cachedProfiles = indexed
                indexed
            }
        }
    }

    suspend fun findByScientificName(scientificName: String): PlantCareProfile? {
        val key = normalizeKey(scientificName)
        if (key.isEmpty()) return null
        return loadByScientificName()[key]
    }

    companion object {
        const val ASSET_FILE_NAME = "plant_catalog.json"

        private val json = Json {
            ignoreUnknownKeys = true
        }

        internal fun normalizeKey(scientificName: String): String =
            scientificName.trim().lowercase(Locale.ROOT)
    }
}
