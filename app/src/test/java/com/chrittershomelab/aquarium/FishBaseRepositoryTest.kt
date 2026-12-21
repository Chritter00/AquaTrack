package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.repository.FishBaseRepository
import com.chrittershomelab.aquarium.domain.model.FishBaseSpecies
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

class FishBaseRepositoryTest {

    private fun resolveAssetFile(): File {
        val candidates = listOf(
            File("src/main/assets/${FishBaseRepository.ASSET_FILE_NAME}"),
            File("app/src/main/assets/${FishBaseRepository.ASSET_FILE_NAME}")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate ${FishBaseRepository.ASSET_FILE_NAME} from ${File(".").absolutePath}")
    }

    @Test
    fun lazyLoadOnlyParsesOnceOnFirstNonBlankQuery() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val openCount = AtomicInteger(0)
        val sampleJson = """
            [
              {
                "specCode": 10691,
                "scientificName": "Paracheirodon innesi",
                "commonName": "Neon tetra",
                "altNames": "Piaba",
                "synonyms": "Hyphessobrycon innesi",
                "maxLengthCm": 2.5,
                "isBrackish": 0
              },
              {
                "specCode": 99999,
                "scientificName": "Danio testus",
                "commonName": "",
                "altNames": "Test danio",
                "synonyms": "Brachydanio testus",
                "maxLengthCm": 10.16,
                "isBrackish": 1
              }
            ]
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

        val firstSearch = repo.search("hyphessobrycon")
        assertEquals(1, openCount.get())
        assertEquals(1, firstSearch.size)
        assertEquals(10691, firstSearch.first().specCode)

        val secondSearch = repo.search("TEST DANIO")
        assertEquals(1, openCount.get())
        assertEquals(1, secondSearch.size)
        assertEquals("Danio testus", secondSearch.first().displayCommonName)
        assertEquals(4.0, secondSearch.first().maxLengthInches(), 0.01)
    }

    @Test
    fun realGeneratedJsonSupportsAllSearchFieldsAndLimit() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val assetFile = resolveAssetFile()
        val repo = FishBaseRepository(
            assetOpener = { assetFile.inputStream() },
            ioDispatcher = dispatcher
        )

        val neonByCommon = repo.search("neon tetra")
        assertTrue(neonByCommon.any { it.scientificName == "Paracheirodon innesi" })
        val neon = neonByCommon.first { it.scientificName == "Paracheirodon innesi" }
        assertEquals(10691, neon.specCode)
        assertEquals(2.5, neon.maxLengthCm, 0.01)
        assertEquals(1.0, neon.maxLengthInches(), 0.01)

        val neonBySynonym = repo.search("HYPHESSOBRYCON INNESI")
        assertTrue(neonBySynonym.any { it.specCode == 10691 })

        val neonByAltName = repo.search("piaba")
        assertTrue(neonByAltName.any { it.specCode == 10691 })

        val guppyMatches = repo.search("guppy")
        assertTrue(guppyMatches.isNotEmpty())
        assertEquals("Poecilia reticulata", guppyMatches.first().scientificName)
        assertEquals(1, guppyMatches.first().isBrackish)

        val limited = repo.search("tetra", limit = 10)
        assertEquals(10, limited.size)

        val defaultLimited = repo.search("a")
        assertEquals(25, defaultLimited.size)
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

    @Test
    fun multiWordSearchMatchesAcrossFieldsForVenezuelaCory() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val assetFile = resolveAssetFile()
        val repo = FishBaseRepository(
            assetOpener = { assetFile.inputStream() },
            ioDispatcher = dispatcher
        )

        val matches = repo.search("venezuela cory")
        assertTrue(
            matches.any {
                it.scientificName == "Osteogaster aenea" && it.commonName == "Bronze corydoras"
            }
        )
    }
}
