package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
import com.chrittershomelab.aquarium.domain.model.HobbyVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeciesPhotoParserTest {

    @Test
    fun parsesINaturalistTaxaPhotosWithAttribution() {
        val json = """
            {
              "results": [
                {
                  "id": 49123,
                  "name": "Paracheirodon innesi",
                  "matched_term": "Paracheirodon innesi",
                  "default_photo": {
                    "medium_url": "https://static.inaturalist.org/photos/123/medium.jpg",
                    "square_url": "https://static.inaturalist.org/photos/123/square.jpg",
                    "attribution": "(c) Jane Observer, some rights reserved (CC BY)",
                    "license_code": "cc-by"
                  }
                }
              ]
            }
        """.trimIndent()

        val candidates = SpeciesPhotoRepository.parseINaturalistResponse(json, "Paracheirodon innesi")
        assertEquals(1, candidates.size)
        val first = candidates.first()
        assertEquals("iNaturalist", first.sourceName)
        assertEquals("CC-BY", first.license)
        assertEquals("https://static.inaturalist.org/photos/123/medium.jpg", first.imageUrl)
        assertEquals("Paracheirodon innesi", first.matchedTaxon)
    }

    @Test
    fun parsesWikimediaCommonsAndFiltersNonRasterAndMapFiles() {
        val json = """
            {
              "query": {
                "pages": {
                  "100": {
                    "title": "File:Paracheirodon_innesi.jpg",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/a/ab/Neon.jpg",
                        "thumburl": "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/Neon.jpg/640px-Neon.jpg",
                        "mime": "image/jpeg",
                        "extmetadata": {
                          "Artist": { "value": "<a href=\"#\">Aquarist</a>" },
                          "LicenseShortName": { "value": "CC BY-SA 4.0" }
                        }
                      }
                    ]
                  },
                  "101": {
                    "title": "File:Diagram.svg",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/diagram.svg",
                        "mime": "image/svg+xml"
                      }
                    ]
                  },
                  "102": {
                    "title": "File:Paracheirodon_innesi_distribution_map.png",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/map.png",
                        "thumburl": "https://upload.wikimedia.org/wikipedia/commons/thumb/map.png",
                        "mime": "image/png"
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val candidates = SpeciesPhotoRepository.parseWikimediaCommonsResponse(json, "Paracheirodon innesi")
        assertEquals(1, candidates.size)
        val candidate = candidates.first()
        assertEquals("Wikimedia Commons", candidate.sourceName)
        assertEquals("Aquarist", candidate.attribution)
        assertEquals("CC BY-SA 4.0", candidate.license)
        assertTrue(candidate.imageUrl.endsWith("640px-Neon.jpg"))
    }

    @Test
    fun buildQueryFallbacksOrdersScientificBinomialAndCommonName() {
        val varietyQueries = SpeciesPhotoRepository.buildQueryFallbacks(
            scientificName = "Anubias barteri var. nana",
            commonName = "Anubias Nana"
        )
        assertEquals(
            listOf("Anubias barteri var. nana", "Anubias barteri", "Anubias Nana"),
            varietyQueries
        )

        val slashCommonQueries = SpeciesPhotoRepository.buildQueryFallbacks(
            scientificName = "Corydoras trilineatus",
            commonName = "Julii/False Julii Cory"
        )
        assertEquals(
            listOf("Corydoras trilineatus", "Julii", "Julii False Julii Cory"),
            slashCommonQueries
        )
    }

    @Test
    fun buildPlantQueryFallbacksUsesFourStepAquariumOrder() {
        val queries = SpeciesPhotoRepository.buildPlantQueryFallbacks(
            scientificName = "Sagittaria subulata",
            commonName = "Dwarf Sagittaria/Awl-leaf Arrowhead"
        )
        assertEquals(
            listOf(
                "\"Sagittaria subulata\" aquarium",
                "\"Dwarf Sagittaria\" aquarium",
                "\"Sagittaria subulata\" submerged",
                "\"Sagittaria subulata\""
            ),
            queries
        )
    }

    @Test
    fun sanitizeScientificNameStripsPlaceholdersQuotesAndExtraWhitespace() {
        assertEquals("Bucephalandra", SpeciesPhotoRepository.sanitizeScientificName("Bucephalandra sp."))
        assertEquals("Bucephalandra", SpeciesPhotoRepository.sanitizeScientificName("Bucephalandra   SPP "))
        assertEquals("Cryptocoryne", SpeciesPhotoRepository.sanitizeScientificName("Cryptocoryne cf."))
        assertEquals("Anubias barteri", SpeciesPhotoRepository.sanitizeScientificName("Anubias barteri aff"))
        assertEquals(
            "Bucephalandra",
            SpeciesPhotoRepository.sanitizeScientificName("Bucephalandra sp. 'Kleine Form'")
        )
        assertEquals(
            "Ludwigia repens",
            SpeciesPhotoRepository.sanitizeScientificName("Ludwigia  repens \"Red\"  sp.")
        )
        assertEquals("Bucephalandra", SpeciesPhotoRepository.extractGenus("Bucephalandra sp. 'Kleine Form'"))
        assertEquals(
            listOf("Bucephalandra", "Buce"),
            SpeciesPhotoRepository.extractCommonNameFallbacks("Bucephalandra / Buce")
        )
    }

    @Test
    fun buildPlantQueryFallbacksSanitizesScientificName() {
        val queries = SpeciesPhotoRepository.buildPlantQueryFallbacks(
            scientificName = "Bucephalandra sp. 'Kleine Form'",
            commonName = "Bucephalandra/Buce"
        )
        assertEquals(
            listOf(
                "\"Bucephalandra\" aquarium",
                "\"Bucephalandra\" submerged",
                "\"Bucephalandra\""
            ),
            queries
        )
    }

    @Test
    fun scorePlantCandidateMetadataBoostsAquariumAndPenalizesEmersedOrHerbarium() {
        val submergedScore = SpeciesPhotoRepository.scorePlantCandidateMetadata(
            "File:Anubias_barteri_submerged_aquarium_aquascape.jpg freshwater planted tank immersed"
        )
        val flowerScore = SpeciesPhotoRepository.scorePlantCandidateMetadata(
            "File:Anubias_barteri_inflorescence_flower_bloom.jpg emersed riverbank"
        )
        val herbariumScore = SpeciesPhotoRepository.scorePlantCandidateMetadata(
            "Botanical illustration herbarium specimen drawing diagram"
        )
        val emersedNonFloater = SpeciesPhotoRepository.scorePlantCandidateMetadata(
            "emersed pond edge marsh bank",
            isFloater = false
        )
        val emersedFloater = SpeciesPhotoRepository.scorePlantCandidateMetadata(
            "emersed pond edge marsh bank",
            isFloater = true
        )

        assertTrue("Expected positive submerged score, got $submergedScore", submergedScore > 0)
        assertTrue("Expected negative flower score, got $flowerScore", flowerScore < 0)
        assertTrue("Expected negative herbarium score, got $herbariumScore", herbariumScore < 0)
        assertTrue("Expected negative emersed score for non-floater, got $emersedNonFloater", emersedNonFloater < 0)
        assertEquals("Expected no surface/emersed penalty for floater", 0, emersedFloater)
        assertTrue(SpeciesPhotoRepository.isLikelyFloaterPlant("Pistia stratiotes", "Water Lettuce"))
        assertTrue(SpeciesPhotoRepository.isLikelyFloaterPlant("Phyllanthus fluitans", "Red Root Floater"))
    }

    @Test
    fun parsesWikimediaPlantResponseAndPrioritizesSubmergedOverFloweringAndHerbarium() {
        val json = """
            {
              "query": {
                "pages": {
                  "1": {
                    "title": "File:Cryptocoryne_wendtii_flower.jpg",
                    "categories": [
                      { "title": "Category:Inflorescence" }
                    ],
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/flower.jpg",
                        "thumburl": "https://upload.wikimedia.org/wikipedia/commons/thumb/flower.jpg",
                        "mime": "image/jpeg",
                        "extmetadata": {
                          "ImageDescription": { "value": "Emersed flower bloom near riverbank" }
                        }
                      }
                    ]
                  },
                  "2": {
                    "title": "File:Cryptocoryne_wendtii_herbarium_specimen.jpg",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/herbarium.jpg",
                        "thumburl": "https://upload.wikimedia.org/wikipedia/commons/thumb/herbarium.jpg",
                        "mime": "image/jpeg",
                        "extmetadata": {
                          "ImageDescription": { "value": "Pressed botanical specimen" }
                        }
                      }
                    ]
                  },
                  "3": {
                    "title": "File:Cryptocoryne_wendtii_tank.jpg",
                    "categories": [
                      { "title": "Category:Aquarium_plants" },
                      { "title": "Category:Freshwater_aquariums" }
                    ],
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/submerged.jpg",
                        "thumburl": "https://upload.wikimedia.org/wikipedia/commons/thumb/submerged.jpg",
                        "mime": "image/jpeg",
                        "extmetadata": {
                          "ImageDescription": { "value": "Submerged in a planted aquascape aquarium" },
                          "Artist": { "value": "PlantedTankKeeper" },
                          "LicenseShortName": { "value": "CC BY-SA 4.0" }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val candidates = SpeciesPhotoRepository.parseWikimediaCommonsResponse(
            jsonString = json,
            queriedScientificName = "Cryptocoryne wendtii",
            isPlant = true
        )
        assertEquals(1, candidates.size)
        assertTrue(candidates.first().imageUrl.endsWith("submerged.jpg"))
        assertTrue(candidates.first().score > 0)
    }

    @Test
    fun parsesINaturalistPlantObservationsAndExcludesFloweringPhenology() {
        val json = """
            {
              "results": [
                {
                  "id": 1001,
                  "description": "Nice specimen by the marsh",
                  "tags": ["emersed", "flower"],
                  "annotations": [
                    { "controlled_attribute_id": 12, "controlled_value_id": 13 }
                  ],
                  "taxon": { "name": "Hygrophila polysperma" },
                  "photos": [
                    {
                      "medium_url": "https://static.inaturalist.org/photos/1001/medium.jpg",
                      "square_url": "https://static.inaturalist.org/photos/1001/square.jpg",
                      "attribution": "(c) Observer A",
                      "license_code": "cc-by"
                    }
                  ]
                },
                {
                  "id": 1002,
                  "description": "Fully submerged in freshwater aquarium tank",
                  "tags": ["aquarium", "underwater"],
                  "annotations": [
                    { "controlled_attribute_id": 12, "controlled_value_id": 21 }
                  ],
                  "taxon": { "name": "Hygrophila polysperma" },
                  "photos": [
                    {
                      "medium_url": "https://static.inaturalist.org/photos/1002/medium.jpg",
                      "square_url": "https://static.inaturalist.org/photos/1002/square.jpg",
                      "attribution": "(c) Observer B",
                      "license_code": "cc0"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val candidates = SpeciesPhotoRepository.parseINaturalistObservationsResponse(
            jsonString = json,
            queriedScientificName = "Hygrophila polysperma"
        )
        assertEquals(1, candidates.size)
        assertEquals("https://static.inaturalist.org/photos/1002/medium.jpg", candidates.first().imageUrl)
        assertTrue(candidates.first().score > 0)
    }

    @Test
    fun buildsDistinctPhotoCacheKeysForVariantsAndBaseSpecies() {
        val baseKey = SpeciesPhotoRepository.buildPhotoCacheKey("Osteogaster aenea")
        val albino = HobbyVariant(
            id = "osteogaster-aenea-albino-bronze-cory",
            parentSlug = "osteogaster-aenea",
            parentScientificName = "Osteogaster aenea",
            displayName = "Albino Bronze Cory",
            variantType = "color_strain",
            photoQuery = "Corydoras aeneus albino"
        )
        val venezuelan = HobbyVariant(
            id = "osteogaster-aenea-venezuelan-orange-cory",
            parentSlug = "osteogaster-aenea",
            parentScientificName = "Osteogaster aenea",
            displayName = "Venezuelan Orange Cory",
            variantType = "regional_morph",
            tradeCode = "CW010",
            photoQuery = "Venezuelan orange corydoras"
        )

        val albinoKey = SpeciesPhotoRepository.buildPhotoCacheKey("Osteogaster aenea", albino)
        val cw010Key = SpeciesPhotoRepository.buildPhotoCacheKey("Osteogaster aenea", venezuelan)

        assertEquals("osteogaster_aenea", baseKey)
        assertEquals("osteogaster_aenea_albino_bronze_cory", albinoKey)
        assertEquals("osteogaster_aenea_cw010", cw010Key)
        assertNotEquals(baseKey, albinoKey)
        assertNotEquals(baseKey, cw010Key)
        assertNotEquals(albinoKey, cw010Key)
    }

    @Test
    fun buildsVariantQueriesPrioritizingOverrideTradeCodeAndLegacyCorydoras() {
        val venezuelan = HobbyVariant(
            id = "osteogaster-aenea-venezuelan-orange-cory",
            parentSlug = "osteogaster-aenea",
            parentScientificName = "Osteogaster aenea",
            displayName = "Venezuelan Orange Cory",
            variantType = "regional_morph",
            tradeCode = "CW010",
            photoQuery = "Venezuelan orange corydoras",
            searchAliases = listOf("venezuelan cory", "orange cory")
        )

        val queries = SpeciesPhotoRepository.buildVariantQueryFallbacks(venezuelan, "Osteogaster aenea")
        assertEquals("Venezuelan orange corydoras", queries.first())
        assertTrue(queries.contains("CW010 corydoras"))
        assertTrue(queries.any { it.startsWith("Corydoras aeneus ") })

        val baseQueries = SpeciesPhotoRepository.buildQueryFallbacks("Osteogaster aenea", "")
        assertEquals(listOf("Osteogaster aenea", "Corydoras aeneus"), baseQueries)
    }

    @Test
    fun scoresAndRanksWikimediaVariantCandidatesByKeywords() {
        val albino = HobbyVariant(
            id = "osteogaster-aenea-albino-bronze-cory",
            parentSlug = "osteogaster-aenea",
            parentScientificName = "Osteogaster aenea",
            displayName = "Albino Bronze Cory",
            variantType = "color_strain",
            photoQuery = "Corydoras aeneus albino"
        )
        val keywords = SpeciesPhotoRepository.extractVariantKeywords(albino, "Osteogaster aenea")
        assertTrue(keywords.contains("albino"))

        val json = """
            {
              "query": {
                "pages": {
                  "1": {
                    "title": "File:Corydoras_aeneus_wild.jpg",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wild.jpg",
                        "thumburl": "https://upload.wikimedia.org/thumb_wild.jpg",
                        "mime": "image/jpeg",
                        "extmetadata": {
                          "ImageDescription": { "value": "Wild type bronze corydoras in aquarium" },
                          "Artist": { "value": "Photographer A" },
                          "LicenseShortName": { "value": "CC BY-SA 4.0" }
                        }
                      }
                    ]
                  },
                  "2": {
                    "title": "File:Corydoras_aeneus_albino_01.jpg",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/albino.jpg",
                        "thumburl": "https://upload.wikimedia.org/thumb_albino.jpg",
                        "mime": "image/jpeg",
                        "extmetadata": {
                          "ImageDescription": { "value": "Captive-bred albino strain of Corydoras aeneus" },
                          "Artist": { "value": "Photographer B" },
                          "LicenseShortName": { "value": "CC0" }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = SpeciesPhotoRepository.parseWikimediaCommonsResponse(
            jsonString = json,
            queriedScientificName = "Albino Bronze Cory",
            variantKeywords = keywords
        )
        assertEquals(2, parsed.size)
        assertTrue(parsed.first().imageUrl.endsWith("thumb_albino.jpg"))
        assertTrue(parsed.first().score > 0)
        assertTrue(parsed.last().score < 0)
    }
}
