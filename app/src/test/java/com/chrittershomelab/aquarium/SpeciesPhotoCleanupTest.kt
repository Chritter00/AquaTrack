package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.repository.AquaTrackRepository
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SpeciesPhotoCleanupTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun cleanupDeletesOrphanedAndLegacyFilesWhilePreservingSharedAndUnrelated() {
        val photosDir = tempFolder.newFolder("species_photos")
        val orphanFile = File(photosDir, "species_1_100.jpg").apply { writeText("orphan") }
        val staleVersionFile = File(photosDir, "species_1_090.png").apply { writeText("stale") }
        val sharedFile = File(photosDir, "species_shared.jpg").apply { writeText("shared") }
        val keptFile = File(photosDir, "species_3_200.webp").apply { writeText("kept") }
        val outsideFile = File(tempFolder.root, "species_1_outside.jpg").apply { writeText("outside") }

        val deleted = listOf(
            species(id = 1L, cachedImageUri = orphanFile.toURI().toString()),
            species(id = 2L, cachedImageUri = sharedFile.toURI().toString()),
            species(id = 4L, cachedImageUri = outsideFile.toURI().toString())
        )
        val remaining = listOf(
            species(id = 3L, cachedImageUri = keptFile.toURI().toString()),
            species(id = 5L, cachedImageUri = "file:///old/restore/path/files/species_photos/species_shared.jpg")
        )

        val removedCount = AquaTrackRepository.cleanupOrphanedSpeciesPhotos(
            deletedSpecies = deleted,
            remainingSpecies = remaining,
            photosDir = photosDir
        )

        assertEquals(2, removedCount)
        assertFalse("Orphaned photo should be deleted", orphanFile.exists())
        assertFalse("Leftover versioned photo for deleted species should be deleted", staleVersionFile.exists())
        assertTrue("Shared photo referenced by remaining species must be kept", sharedFile.exists())
        assertTrue("Unrelated species photo must be kept", keptFile.exists())
        assertTrue("Files outside species_photos must never be touched", outsideFile.exists())
    }

    @Test
    fun extractPhotoFileNameHandlesFileUrisRawPathsAndBlanks() {
        assertNull(AquaTrackRepository.extractPhotoFileName(null))
        assertNull(AquaTrackRepository.extractPhotoFileName("   "))
        assertEquals(
            "species_1_123.jpg",
            AquaTrackRepository.extractPhotoFileName("file:///data/user/0/pkg/files/species_photos/species_1_123.jpg")
        )
        assertEquals(
            "species_2_456.webp",
            AquaTrackRepository.extractPhotoFileName("/data/user/0/pkg/files/species_photos/species_2_456.webp")
        )
        assertEquals(
            "photo.png",
            AquaTrackRepository.extractPhotoFileName("file:///cache/photo.png?v=2")
        )
    }

    private fun species(id: Long, cachedImageUri: String?): SpeciesEntity = SpeciesEntity(
        id = id,
        commonName = "Species $id",
        scientificName = "Testus species$id",
        category = SpeciesCategory.FISH,
        adultSizeIn = 2.0,
        baseBioloadScore = 1.0,
        filtrationOffsetScore = 0.0,
        growthRate = GrowthRate.MEDIUM,
        cachedImageUri = cachedImageUri
    )
}
