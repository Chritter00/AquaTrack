package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.repository.AquaristAtlasSpeciesRepository
import com.chrittershomelab.aquarium.data.repository.FishBaseRepository
import com.chrittershomelab.aquarium.data.repository.HobbyVariantRepository
import com.chrittershomelab.aquarium.domain.model.FishBaseSpecies
import com.chrittershomelab.aquarium.domain.model.HobbyVariant
import com.chrittershomelab.aquarium.domain.model.HobbyVariantParameterOverrides
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

class FishBaseRepositoryTest {

    private fun resolveAssetFile(name: String): File {
        val candidates = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate $name from ${File(".").absolutePath}")
    }

    @Test
    fun lazyLoadParsesNamesJsonOnceAndSkipsGenusRows() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val openCount = AtomicInteger(0)
        val sampleJson = """
            {
              "generatedAt": "2026-12-22T18:15:43.980Z",
              "count": 5,
              "names": [
                {"n":"Paracheirodon","c":"Tetras genus","h":"/genus/paracheirodon","s":"Genera","k":"genus"},
                {"n":"Paracheirodon innesi","c":"Neon Tetra","h":"/tetras/paracheirodon-innesi","s":"Tetras","k":"scientific"},
                {"n":"Hyphessobrycon innesi","c":"Neon Tetra","h":"/tetras/paracheirodon-innesi","s":"Tetras","k":"synonym","canon":"Paracheirodon innesi"},
                {"n":"Osteogaster aenea","c":"Bronze Corydoras","h":"/catfish/osteogaster-aenea","s":"Catfish","k":"scientific"},
                {"n":"Ancistomus feldbergae","c":"L012","h":"/plecos/ancistomus-feldbergae","s":"Plecos","k":"code"}
              ]
            }
        """.trimIndent()

        val repo = FishBaseRepository(
            assetOpener = {
                openCount.incrementAndGet()
                ByteArrayInputStream(sampleJson.toByteArray(StandardCharsets.UTF_8))
            },
            ioDispatcher = dispatcher
        )

        assertEquals(0, openCount.get())
        assertTrue(repo.search("   ").isEmpty())
        assertEquals(0, openCount.get())

        val bySyn = repo.search("hyphessobrycon")
        assertEquals(1, openCount.get())
        assertEquals(1, bySyn.size)
        assertEquals("paracheirodon-innesi", bySyn.first().slug)
        assertEquals("Paracheirodon innesi", bySyn.first().scientificName)

        val byCode = repo.search("L012")
        assertEquals(1, openCount.get())
        assertEquals(1, byCode.size)
        assertEquals("ancistomus-feldbergae", byCode.first().slug)

        val summary = repo.preloadAndLogSummary()
        assertEquals(3, summary.baseSpeciesCount)
        assertEquals(4, summary.rawNameRows)
    }

    @Test
    fun variantExactAndPrefixMatchesRankAboveGenericBaseEntries() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val namesJson = """
            {
              "count": 2,
              "names": [
                {"n":"Osteogaster aenea","c":"Bronze Corydoras","h":"/catfish/osteogaster-aenea","s":"Catfish","k":"scientific"},
                {"n":"Osteogaster aenea","c":"Venezuelan Cory","h":"/catfish/osteogaster-aenea","s":"Catfish","k":"common"}
              ]
            }
        """.trimIndent()
        val variantsJson = """
            [
              {
                "id": "osteogaster-aenea-venezuelan-orange-cory",
                "parentSlug": "osteogaster-aenea",
                "parentScientificName": "Osteogaster aenea",
                "displayName": "Venezuelan Orange Cory",
                "variantType": "regional_morph",
                "tradeCode": "CW010",
                "searchAliases": ["venezuelan cory", "orange cory"],
                "notes": "Warm-water morph.",
                "parameterOverrides": null
              }
            ]
        """.trimIndent()

        val variantRepo = HobbyVariantRepository(
            assetOpener = { ByteArrayInputStream(variantsJson.toByteArray(StandardCharsets.UTF_8)) },
            ioDispatcher = dispatcher
        )
        val repo = FishBaseRepository(
            assetOpener = { ByteArrayInputStream(namesJson.toByteArray(StandardCharsets.UTF_8)) },
            hobbyVariantRepository = variantRepo,
            ioDispatcher = dispatcher
        )

        val results = repo.search("venezuelan cory")
        assertTrue(results.size >= 2)
        assertTrue("Expected variant entry to rank first", results.first().isVariant)
        assertEquals("Venezuelan Orange Cory", results.first().displayCommonName)
        assertFalse(results.last().isVariant)
    }

    @Test
    fun realNamesJsonAndHobbyVariantsLoadAndMatchAllVariants() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val namesFile = resolveAssetFile(FishBaseRepository.ASSET_FILE_NAME)
        val variantsFile = resolveAssetFile(HobbyVariantRepository.ASSET_FILE_NAME)

        val variantRepo = HobbyVariantRepository(
            assetOpener = { variantsFile.inputStream() },
            ioDispatcher = dispatcher
        )
        val repo = FishBaseRepository(
            assetOpener = { namesFile.inputStream() },
            hobbyVariantRepository = variantRepo,
            ioDispatcher = dispatcher
        )

        val summary = repo.preloadAndLogSummary()
        assertTrue("Expected >15000 base species, got ${summary.baseSpeciesCount}", summary.baseSpeciesCount > 15_000)
        assertTrue("Expected hobby variants, got ${summary.variantCount}", summary.variantCount > 0)
        assertTrue("Expected all variants to match names.json, unmatched: ${summary.unmatchedVariants}", summary.unmatchedVariants.isEmpty())

        val neon = repo.search("neon tetra")
        assertTrue(neon.any { it.slug == "paracheirodon-innesi" && it.scientificName == "Paracheirodon innesi" })

        val l046 = repo.search("L046")
        assertTrue(l046.isNotEmpty())
        assertTrue(l046.first().isVariant)
        assertEquals("hypancistrus-zebra", l046.first().slug)

        val albino = repo.search("albino cory")
        assertTrue("Expected albino cory to return matches", albino.isNotEmpty())
        assertTrue("Expected Albino Cory variant to rank first", albino.first().isVariant)
        assertEquals("Albino Cory", albino.first().displayCommonName)
        assertEquals("osteogaster-aenea-albino-bronze-cory", albino.first().variantId)
        assertEquals("osteogaster-aenea", albino.first().slug)
        val baseBronzeIndex = albino.indexOfFirst { !it.isVariant && it.slug == "osteogaster-aenea" }
        if (baseBronzeIndex != -1) {
            assertTrue("Expected Albino Cory to rank above base Osteogaster aenea", 0 < baseBronzeIndex)
        }

        val venezuelan = repo.search("venezuelan cory")
        assertTrue("Expected venezuelan cory to return matches", venezuelan.isNotEmpty())
        assertTrue("Expected Venezuelan Orange Cory variant to rank first", venezuelan.first().isVariant)
        assertEquals("Venezuelan Orange Cory", venezuelan.first().displayCommonName)
        assertEquals("osteogaster-aenea-venezuelan-orange-cory", venezuelan.first().variantId)

        val defaultLimited = repo.search("a")
        assertEquals(25, defaultLimited.size)
    }

    @Test
    fun careJsonParserAndVariantOverlayMergeOverrides() {
        val sampleApiJson = """
            {
              "slug": "osteogaster-aenea",
              "scientificName": "Osteogaster aenea",
              "commonNames": ["Bronze Corydoras"],
              "lede": "Hardy bottom-dwelling catfish.",
              "facts": {
                "size": { "maxLengthCm": 6.5 },
                "water": { "tempMinC": 20, "tempMaxC": 26, "phMin": 6.0, "phMax": 7.5 },
                "diet": "Omnivore; sinking pellets and worms",
                "breeding": { "mode": "Adhesive egg scatterer", "parentalCare": "None" },
                "iucn": { "status": "LC", "statusLabel": "Least Concern" }
              },
              "tank": { "gallons": "20 gal", "groupOf": 6 },
              "url": "https://www.aquaristatlas.com/catfish/osteogaster-aenea/",
              "attribution": "Source: Aquarist Atlas"
            }
        """.trimIndent()

        val parsed = AquaristAtlasSpeciesRepository.parseCareJson(
            slug = "osteogaster-aenea",
            rawJson = sampleApiJson,
            fetchedAtMillis = 12345L,
            fromCache = false
        )
        assertNotNull(parsed)
        assertEquals(6.5, parsed!!.maxLengthCm!!, 0.01)
        assertEquals(68.0, parsed.tempMinF!!, 0.1)
        assertEquals(78.8, parsed.tempMaxF!!, 0.1)
        assertEquals(6.0, parsed.phMin!!, 0.01)
        assertEquals(7.5, parsed.phMax!!, 0.01)
        assertEquals(6, parsed.groupOf)

        val variant = HobbyVariant(
            id = "test-var",
            parentSlug = "osteogaster-aenea",
            parentScientificName = "Osteogaster aenea",
            displayName = "Venezuelan Orange Cory",
            notes = "Prefers slightly warmer water.",
            parameterOverrides = HobbyVariantParameterOverrides(tempMinF = 74.0, tempMaxF = 82.0)
        )
        val merged = parsed.withVariantOverlay(variant)
        assertEquals(74.0, merged.tempMinF!!, 0.01)
        assertEquals(82.0, merged.tempMaxF!!, 0.01)
        assertEquals("Prefers slightly warmer water.", merged.hobbyNote)
    }

    @Test
    fun fishBaseSpeciesHelpersConvertInchesAndFallbackCommonName() {
        val noCommon = FishBaseSpecies(
            specCode = 123,
            scientificName = "Apistogramma panduro",
            commonName = "",
            maxLengthCm = 45.7,
            isBrackish = 0
        )
        assertEquals("Apistogramma panduro", noCommon.displayCommonName)
        assertEquals(18.0, noCommon.maxLengthInches(), 0.01)

        val zeroLength = noCommon.copy(maxLengthCm = 0.0)
        assertEquals(0.0, zeroLength.maxLengthInches(), 0.01)
    }
}
