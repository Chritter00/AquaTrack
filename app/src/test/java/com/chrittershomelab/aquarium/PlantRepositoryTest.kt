package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.repository.PlantRepository
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.PlantCatalogItem
import com.chrittershomelab.aquarium.domain.model.PlantNutrients
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

class PlantRepositoryTest {

    private fun resolveAssetFile(assetFileName: String = PlantRepository.ASSET_FILE_NAME): File {
        val candidates = listOf(
            File("src/main/assets/$assetFileName"),
            File("app/src/main/assets/$assetFileName")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate $assetFileName from ${File(".").absolutePath}")
    }

    @Test
    fun lazyLoadOnlyParsesOnceOnFirstNonBlankQuery() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val openCount = AtomicInteger(0)
        val sampleJson = """
            [
              {
                "slug": "alternanthera-reineckii-mini",
                "scientificName": "Alternanthera reineckii",
                "commonNames": ["AR Mini"],
                "synonyms": ["Alternanthera reineckii 'rosaefolia minor'"],
                "rank": "cultivar",
                "cultivar": "Mini",
                "difficulty": "Medium",
                "growthRate": "Medium",
                "heightCm": "5–20",
                "nutrients": {
                  "macros": { "no3": "10–50 mg/L", "po4": "0.1–3 mg/L", "k": "5–30 mg/L" },
                  "micros": { "fe": "0–0.5 mg/L" }
                }
              },
              {
                "slug": "rotala-rotundifolia",
                "scientificName": "Rotala rotundifolia",
                "synonyms": ["Ameletia rotundifolia", "Rotala indica"],
                "rank": "species"
              }
            ]
        """.trimIndent()

        val repo = PlantRepository(
            assetOpener = {
                openCount.incrementAndGet()
                ByteArrayInputStream(sampleJson.toByteArray(StandardCharsets.UTF_8))
            },
            ioDispatcher = dispatcher
        )

        assertEquals(0, openCount.get())
        assertTrue(repo.search("   ").isEmpty())
        assertEquals(0, openCount.get())

        val byCommon = repo.search("ar mini")
        assertEquals(1, openCount.get())
        assertEquals(1, byCommon.size)
        assertEquals("alternanthera-reineckii-mini", byCommon.first().slug)
        assertEquals("Alternanthera reineckii 'Mini'", byCommon.first().fullScientificName)
        assertEquals("10–50 mg/L", byCommon.first().nutrients?.macros?.get("no3"))
        assertEquals("0–0.5 mg/L", byCommon.first().nutrients?.micros?.get("fe"))

        val bySynonym = repo.search("AMELETIA ROTUNDIFOLIA")
        assertEquals(1, openCount.get())
        assertEquals(1, bySynonym.size)
        assertEquals("rotala-rotundifolia", bySynonym.first().slug)
        assertNull(bySynonym.first().nutrients)
    }

    @Test
    fun realGeneratedJsonLoadsAndSupportsSearchAcrossAllFields() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val assetFile = resolveAssetFile()
        val raw = assetFile.readText(StandardCharsets.UTF_8)
        assertFalse(raw.contains("\"citations\""))
        assertFalse(raw.contains("\"synonym_details\""))
        assertFalse(raw.contains("\"lineage\""))
        assertFalse(raw.contains("\"updated_at\""))

        val repo = PlantRepository(
            assetOpener = { assetFile.inputStream() },
            ioDispatcher = dispatcher
        )

        val javaFern = repo.search("java fern")
        assertTrue(javaFern.any { it.commonNames.any { n -> n.equals("Java fern", ignoreCase = true) } })

        val bySci = repo.search("alternanthera reineckii mini")
        assertTrue(bySci.isNotEmpty())
        val arMini = bySci.first { it.slug == "alternanthera-reineckii-mini" }
        val nutrients = requireNotNull(arMini.nutrients)
        assertTrue(nutrients.hasAnyContent)
        assertEquals("10–50 mg/L", nutrients.nonEmptyMacros["no3"])
        assertEquals("0.1–3 mg/L", nutrients.nonEmptyMacros["po4"])
        assertEquals("5–30 mg/L", nutrients.nonEmptyMacros["k"])
        assertEquals("0–0.5 mg/L", nutrients.nonEmptyMicros["fe"])

        val bySyn = repo.search("ameletia rotundifolia")
        assertTrue(bySyn.any { it.slug == "rotala-rotundifolia" })

        val limited = repo.search("a", limit = 10)
        assertEquals(10, limited.size)
    }

    @Test
    fun plantCatalogItemHelpersParseHeightGrowthRateAndEmptyNutrients() {
        val item = PlantCatalogItem(
            slug = "test-plant",
            scientificName = "Hygrophila polysperma",
            heightCm = "20–40",
            growthRate = "Fast",
            nutrients = PlantNutrients(macros = emptyMap(), micros = mapOf("fe" to "  "), fertilization = " ")
        )
        assertEquals(40.0, item.maxHeightCm(), 0.01)
        assertEquals(15.7, item.maxHeightInches(), 0.01)
        assertEquals(GrowthRate.FAST, item.estimatedGrowthRate())
        assertEquals(5.5, item.estimatedFiltrationOffsetScore(), 0.01)
        assertFalse(item.nutrients!!.hasAnyContent)
        assertEquals("Hygrophila polysperma", item.displayCommonName)

        val slow = item.copy(heightCm = null, growthRate = "Slow", cultivar = "Sunset")
        assertEquals(0.0, slow.maxHeightInches(), 0.01)
        assertEquals(GrowthRate.SLOW, slow.estimatedGrowthRate())
        assertEquals("Hygrophila polysperma 'Sunset'", slow.fullScientificName)
    }

    @Test
    fun plantAliasesLoadOnceCacheAndResolvePriorityQueries() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val plantsFile = resolveAssetFile(PlantRepository.ASSET_FILE_NAME)
        val aliasesFile = resolveAssetFile(PlantRepository.ALIASES_ASSET_FILE_NAME)
        val aliasOpenCount = AtomicInteger(0)

        val repo = PlantRepository(
            assetOpener = { plantsFile.inputStream() },
            aliasAssetOpener = {
                aliasOpenCount.incrementAndGet()
                aliasesFile.inputStream()
            },
            ioDispatcher = dispatcher
        )

        // Not parsed until first query
        assertEquals(0, aliasOpenCount.get())

        // Water Sprite -> Ceratopteris thalictroides
        val waterSprite = repo.search("water sprite")
        assertEquals(1, aliasOpenCount.get())
        assertTrue(waterSprite.isNotEmpty())
        assertEquals("Ceratopteris thalictroides", waterSprite.first().scientificName)
        assertEquals("Water Sprite", waterSprite.first().displayCommonName)

        // Cardinal / Cardinal Plant -> Lobelia cardinalis (standalone with care overrides)
        val cardinal = repo.search("cardinal")
        assertEquals(1, aliasOpenCount.get())
        assertTrue(cardinal.isNotEmpty())
        assertEquals("Lobelia cardinalis", cardinal.first().scientificName)
        assertEquals("Cardinal Plant", cardinal.first().displayCommonName)
        assertEquals("Medium", cardinal.first().light)
        assertEquals("Optional", cardinal.first().co2Added)
        assertEquals("Slow", cardinal.first().growthRate)
        assertEquals("6.0–7.5", cardinal.first().ph)

        val cardinalPlant = repo.search("cardinal plant")
        assertTrue(cardinalPlant.isNotEmpty())
        assertEquals("Lobelia cardinalis", cardinalPlant.first().scientificName)

        // Buce / Bruce / Buce Plant -> Bucephalandra sp. (standalone)
        for (query in listOf("buce", "bruce", "buce plant", "bruce plant")) {
            val results = repo.search(query)
            assertTrue("Expected results for '$query'", results.isNotEmpty())
            assertEquals("Bucephalandra sp.", results.first().scientificName)
            assertEquals("Bucephalandra", results.first().displayCommonName)
            assertEquals("Epiphyte", results.first().habit)
        }

        // Typo tolerance via Levenshtein distance <= 2 (query not present as literal alias)
        val typoCardinal = repo.search("cardnall")
        assertTrue(typoCardinal.any { it.scientificName == "Lobelia cardinalis" })

        val typoBuce = repo.search("buce plan")
        assertTrue(typoBuce.any { it.scientificName == "Bucephalandra sp." })

        // Verify standalone entries are included in full catalog browsing
        val allPlants = repo.getAll()
        assertTrue(allPlants.any { it.slug == "bucephalandra-sp" })
        assertTrue(allPlants.any { it.slug == "lobelia-cardinalis" })

        // Verify non-standalone alias IDs map to real entries in aquarium_plants.json
        val allSlugs = allPlants.map { it.slug }.toSet()
        for (alias in repo.getAliases()) {
            assertTrue(
                "Expected alias id '${alias.id}' to exist in catalog",
                alias.id in allSlugs
            )
        }
    }

    @Test
    fun exactAliasMatchRanksAheadOfScientificNameMatch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val baseJson = """
            [
              {
                "slug": "alpha-beta",
                "scientificName": "Alpha beta",
                "commonNames": ["Base Alpha"]
              },
              {
                "slug": "gamma-delta",
                "scientificName": "Gamma delta",
                "commonNames": ["Base Gamma"]
              }
            ]
        """.trimIndent()
        val aliasJson = """
            [
              {
                "id": "gamma-delta",
                "commonName": "Alpha Beta",
                "scientificName": "Gamma delta",
                "aliases": ["alpha beta"],
                "isStandalone": false
              }
            ]
        """.trimIndent()

        val repo = PlantRepository(
            assetOpener = { ByteArrayInputStream(baseJson.toByteArray(StandardCharsets.UTF_8)) },
            aliasAssetOpener = { ByteArrayInputStream(aliasJson.toByteArray(StandardCharsets.UTF_8)) },
            ioDispatcher = dispatcher
        )

        val results = repo.search("alpha beta")
        assertEquals(2, results.size)
        assertEquals("gamma-delta", results.first().slug)
        assertEquals("Alpha Beta", results.first().displayCommonName)
    }

    @Test
    fun dwarfAquariumLilyAliasesResolveWithoutDuplicatingCatalogEntry() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val plantsFile = resolveAssetFile(PlantRepository.ASSET_FILE_NAME)
        val aliasesFile = resolveAssetFile(PlantRepository.ALIASES_ASSET_FILE_NAME)

        val repo = PlantRepository(
            assetOpener = { plantsFile.inputStream() },
            aliasAssetOpener = { aliasesFile.inputStream() },
            ioDispatcher = dispatcher
        )

        val queries = listOf(
            "Dwarf Aquarium Lily",
            "Dwarf Lily",
            "Dwarf Water Lily",
            "Nymphaea stellata",
            "Nymphaea nouchali"
        )
        for (query in queries) {
            val results = repo.search(query)
            assertTrue("Expected results for '$query'", results.isNotEmpty())
            val first = results.first()
            assertEquals("Expected nymphaea-nouchali-sri-lanka for '$query'", "nymphaea-nouchali-sri-lanka", first.slug)
            assertEquals("Nymphaea nouchali", first.scientificName)
            assertEquals("Dwarf Aquarium Lily", first.displayCommonName)
        }

        val matchingEntries = repo.getAll().filter { it.slug == "nymphaea-nouchali-sri-lanka" }
        assertEquals(1, matchingEntries.size)

        val lily = matchingEntries.single()
        assertEquals("Easy", lily.difficulty)
        assertEquals("Fast", lily.growthRate)
        assertEquals("Rosette", lily.habit)
        assertEquals("Medium", lily.light)
        assertEquals("Helps", lily.co2Added)
        assertEquals("0–10", lily.heightCm)
        assertEquals("18–30", lily.tempC)
        assertEquals("5–8", lily.ph)
        assertEquals("2–14", lily.kh)
    }
}
