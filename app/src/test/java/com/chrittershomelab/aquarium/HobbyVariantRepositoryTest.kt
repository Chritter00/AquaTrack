package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.repository.FishBaseRepository
import com.chrittershomelab.aquarium.data.repository.HobbyVariantRepository
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

class HobbyVariantRepositoryTest {

    private fun resolveAssetFile(assetFileName: String): File {
        val candidates = listOf(
            File("src/main/assets/$assetFileName"),
            File("app/src/main/assets/$assetFileName")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate $assetFileName from ${File(".").absolutePath}")
    }

    @Test
    fun lazyLoadParsesOnlyOnceAndHandlesParameterOverrides() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val openCount = AtomicInteger(0)
        val sampleJson = """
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
                "parameterOverrides": {
                  "tempMinF": 74.0,
                  "tempMaxF": 82.0,
                  "adultSizeIn": 2.4
                }
              }
            ]
        """.trimIndent()

        val repo = HobbyVariantRepository(
            assetOpener = {
                openCount.incrementAndGet()
                ByteArrayInputStream(sampleJson.toByteArray(StandardCharsets.UTF_8))
            },
            ioDispatcher = dispatcher
        )

        assertEquals(0, openCount.get())
        assertTrue(repo.search("   ").isEmpty())
        assertEquals(0, openCount.get())

        val byCode = repo.search("cw010")
        assertEquals(1, openCount.get())
        assertEquals(1, byCode.size)
        val overrides = byCode.first().parameterOverrides
        assertNotNull(overrides)
        assertEquals(74.0, overrides!!.tempMinF!!, 0.01)
        assertEquals(82.0, overrides.tempMaxF!!, 0.01)
        assertEquals(2.4, overrides.adultSizeIn!!, 0.01)

        val byAlias = repo.search("orange cory")
        assertEquals(1, openCount.get())
        assertEquals(1, byAlias.size)
    }

    @Test
    fun realHobbyVariantsAssetMatchesAllSearchFieldsAndParentsExistInFishBase() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val variantFile = resolveAssetFile(HobbyVariantRepository.ASSET_FILE_NAME)
        val fishBaseFile = resolveAssetFile(FishBaseRepository.ASSET_FILE_NAME)

        val variantRepo = HobbyVariantRepository(
            assetOpener = { variantFile.inputStream() },
            ioDispatcher = dispatcher
        )
        val fishBaseRepo = FishBaseRepository(
            assetOpener = { fishBaseFile.inputStream() },
            ioDispatcher = dispatcher
        )

        val byDisplayName = variantRepo.search("Venezuelan Orange Cory")
        assertEquals("osteogaster-aenea-venezuelan-orange-cory", byDisplayName.first().id)

        val byVenezuelanAlias = variantRepo.search("venezuelan cory")
        assertEquals("osteogaster-aenea-venezuelan-orange-cory", byVenezuelanAlias.first().id)

        val byAlbinoAlias = variantRepo.search("albino cory")
        assertEquals("osteogaster-aenea-albino-bronze-cory", byAlbinoAlias.first().id)
        assertEquals("Albino Cory", byAlbinoAlias.first().displayName)

        val byTradeCode = variantRepo.search("L046")
        assertEquals("hypancistrus-zebra-zebra-pleco", byTradeCode.first().id)

        val byAlias = variantRepo.search("white platy")
        assertEquals("xiphophorus-maculatus-platinum-platy", byAlias.first().id)

        val byParentSci = variantRepo.search("Osteogaster aenea")
        assertTrue(byParentSci.size >= 2)

        for (variant in variantRepo.getAll()) {
            val parent = fishBaseRepo.findBySlug(variant.parentSlug)
                ?: fishBaseRepo.findByScientificName(variant.parentScientificName)
            assertNotNull(
                "Expected parent ${variant.parentSlug} / ${variant.parentScientificName} in catalog",
                parent
            )
        }
    }
}
