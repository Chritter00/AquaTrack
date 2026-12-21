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

    private fun resolveAssetFile(): File {
        val candidates = listOf(
            File("src/main/assets/${PlantRepository.ASSET_FILE_NAME}"),
            File("app/src/main/assets/${PlantRepository.ASSET_FILE_NAME}")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate ${PlantRepository.ASSET_FILE_NAME} from ${File(".").absolutePath}")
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
}
