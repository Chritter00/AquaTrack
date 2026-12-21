package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
import org.junit.Assert.assertEquals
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
}
