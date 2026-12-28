package com.chrittershomelab.aquarium.data.local

import androidx.room.withTransaction
import com.chrittershomelab.aquarium.data.local.dao.SpeciesDao
import com.chrittershomelab.aquarium.data.local.dao.TankStockDao
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.domain.SpeciesNameNormalizer
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.PlantCareProfile
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory

object StarterCatalogSeed {

    private fun fish(
        commonName: String,
        scientificName: String,
        adultSizeIn: Double,
        baseBioloadScore: Double,
        growthRate: GrowthRate = GrowthRate.MEDIUM
    ) = StarterCareProfiles.applyAnimalProfile(
        SpeciesEntity(
            commonName = commonName,
            scientificName = scientificName,
            category = SpeciesCategory.FISH,
            adultSizeIn = adultSizeIn,
            baseBioloadScore = baseBioloadScore,
            filtrationOffsetScore = 0.0,
            growthRate = growthRate
        ),
        StarterCareProfiles.animalProfileFor(scientificName)
    )

    private fun invert(
        commonName: String,
        scientificName: String,
        adultSizeIn: Double,
        baseBioloadScore: Double,
        growthRate: GrowthRate = GrowthRate.MEDIUM
    ) = StarterCareProfiles.applyAnimalProfile(
        SpeciesEntity(
            commonName = commonName,
            scientificName = scientificName,
            category = SpeciesCategory.INVERTEBRATE,
            adultSizeIn = adultSizeIn,
            baseBioloadScore = baseBioloadScore,
            filtrationOffsetScore = 0.0,
            growthRate = growthRate
        ),
        StarterCareProfiles.animalProfileFor(scientificName)
    )

    private fun plant(
        commonName: String,
        scientificName: String,
        adultSizeIn: Double,
        filtrationOffsetScore: Double,
        growthRate: GrowthRate
    ) = SpeciesEntity(
        commonName = commonName,
        scientificName = scientificName,
        category = SpeciesCategory.PLANT,
        adultSizeIn = adultSizeIn,
        baseBioloadScore = 0.0,
        filtrationOffsetScore = filtrationOffsetScore,
        growthRate = growthRate
    )

    val starterSpecies: List<SpeciesEntity> = listOf(
        // Tetras & Characins
        fish("Congo Tetra", "Phenacogrammus interruptus", 3.5, 6.2),
        fish("Black Skirt Tetra", "Gymnocorymbus ternetzi", 2.5, 3.8),
        fish("Neon Tetra", "Paracheirodon innesi", 1.5, 2.2),
        fish("Cardinal Tetra", "Paracheirodon axelrodi", 2.0, 2.6),
        fish("Rummy Nose Tetra", "Hemigrammus rhodostomus", 2.0, 2.8),
        fish("Ember Tetra", "Hyphessobrycon amandae", 0.8, 1.3),
        fish("Serpae Tetra", "Hyphessobrycon eques", 2.0, 3.2),
        fish("Diamond Tetra", "Moenkhausia pittieri", 2.4, 3.9),
        fish("Emperor Tetra", "Nematobrycon palmeri", 2.2, 3.4),
        fish("Silvertip Tetra", "Hasemania nana", 2.0, 2.7),

        // Corydoras & Catfish
        fish("Albino Cory", "Corydoras aeneus", 2.5, 4.6),
        fish("Peppered Cory", "Corydoras paleatus", 2.8, 5.0),
        fish("Bronze Cory", "Corydoras aeneus", 2.5, 4.6),
        fish("Panda Cory", "Corydoras panda", 2.0, 3.8),
        fish("Sterbai Cory", "Corydoras sterbai", 2.6, 4.8),
        fish("Julii/False Julii Cory", "Corydoras trilineatus", 2.4, 4.3),
        fish("Pygmy Cory", "Corydoras pygmaeus", 1.0, 1.5),
        fish("Otocinclus", "Otocinclus vittatus", 1.8, 2.4, GrowthRate.SLOW),
        fish("Bristlenose Pleco", "Ancistrus cirrhosus", 5.0, 14.0, GrowthRate.SLOW),
        fish("Clown Pleco", "Panaqolus maccus", 4.0, 10.5, GrowthRate.SLOW),
        fish("Kuhli Loach", "Pangio kuhlii", 3.5, 3.2, GrowthRate.SLOW),

        // Rasboras, Danios & Barbs
        fish("Harlequin Rasbora", "Trigonostigma heteromorpha", 1.8, 2.8),
        fish("Chili Rasbora", "Boraras brigittae", 0.7, 1.0),
        fish("Celestial Pearl Danio", "Danio margaritatus", 1.0, 1.6),
        fish("Zebra Danio", "Danio rerio", 2.0, 2.9, GrowthRate.FAST),
        fish("Cherry Barb", "Puntius titteya", 2.0, 3.0),
        fish("Tiger Barb", "Puntius tetrazona", 2.8, 5.4, GrowthRate.FAST),
        fish("Odessa Barb", "Pethia padamya", 2.8, 4.8),

        // Livebearers
        fish("Guppy", "Poecilia reticulata", 2.0, 3.1, GrowthRate.FAST),
        fish("Endler's Livebearer", "Poecilia wingei", 1.2, 1.8, GrowthRate.FAST),
        fish("Platy", "Xiphophorus maculatus", 2.5, 4.5, GrowthRate.FAST),
        fish("Swordtail", "Xiphophorus hellerii", 4.5, 7.8, GrowthRate.FAST),
        fish("Molly", "Poecilia sphenops", 3.5, 6.8, GrowthRate.FAST),

        // Centerpiece Fish (Cichlids, Gouramis, Rainbowfish, Bettas)
        fish("Angelfish", "Pterophyllum scalare", 6.0, 15.5),
        fish("German Blue Ram", "Mikrogeophagus ramirezi", 2.5, 4.8),
        fish("Bolivian Ram", "Mikrogeophagus altispinosus", 3.2, 6.0),
        fish("Kribensis", "Pelvicachromis pulcher", 3.8, 7.2),
        fish("Apistogramma Cacatuoides", "Apistogramma cacatuoides", 3.0, 5.6),
        fish("Betta", "Betta splendens", 2.8, 5.5),
        fish("Pearl Gourami", "Trichopodus leerii", 4.5, 8.5),
        fish("Honey Gourami", "Trichogaster chuna", 2.0, 4.2),
        fish("Dwarf Gourami", "Trichogaster lalius", 3.0, 6.0),
        fish("Boesemani Rainbowfish", "Melanotaenia boesemani", 4.5, 9.2),
        fish("Dwarf Neon Rainbowfish", "Melanotaenia praecox", 2.5, 4.2),

        // Freshwater Invertebrates
        invert("Amano Shrimp", "Caridina multidentata", 2.0, 0.8, GrowthRate.MEDIUM),
        invert("Red Cherry Shrimp", "Neocaridina davidi", 1.2, 0.35, GrowthRate.FAST),
        invert("Nerite Snail", "Neritina natalensis", 1.1, 1.1, GrowthRate.SLOW),
        invert("Mystery Snail", "Pomacea diffusa", 2.0, 3.6, GrowthRate.MEDIUM),
        invert("Assassin Snail", "Anentome helena", 0.8, 0.6, GrowthRate.SLOW),
        invert("Bamboo Shrimp", "Atyopsis moluccensis", 3.5, 2.2, GrowthRate.SLOW),

        // Freshwater Plants
        plant("Amazon Sword", "Echinodorus grisebachii", 14.0, 4.5, GrowthRate.MEDIUM),
        plant("Bolbitis Long-Tail / African Water Fern", "Bolbitis heudelotii", 12.0, 2.6, GrowthRate.SLOW),
        plant("Dwarf Hairgrass", "Eleocharis parvula", 3.0, 2.8, GrowthRate.MEDIUM),
        plant("Water Lettuce", "Pistia stratiotes", 6.0, 6.5, GrowthRate.FAST),
        plant("Dwarf Sagittaria", "Sagittaria subulata", 5.0, 3.5, GrowthRate.MEDIUM),
        plant("Java Fern", "Microsorum pteropus", 10.0, 2.2, GrowthRate.SLOW),
        plant("Anubias Nana", "Anubias barteri var. nana", 4.0, 1.6, GrowthRate.SLOW),
        plant("Anubias Barteri", "Anubias barteri", 10.0, 2.1, GrowthRate.SLOW),
        plant("Cryptocoryne Wendtii", "Cryptocoryne wendtii", 8.0, 3.2, GrowthRate.MEDIUM),
        plant("Cryptocoryne Spiralis", "Cryptocoryne spiralis", 14.0, 3.8, GrowthRate.MEDIUM),
        plant("Hornwort", "Ceratophyllum demersum", 16.0, 6.0, GrowthRate.FAST),
        plant("Italian Vallisneria", "Vallisneria spiralis", 18.0, 5.2, GrowthRate.FAST),
        plant("Jungle Val", "Vallisneria americana", 24.0, 5.8, GrowthRate.FAST),
        plant("Red Root Floater", "Phyllanthus fluitans", 2.5, 5.4, GrowthRate.FAST),
        plant("Amazon Frogbit", "Limnobium laevigatum", 4.0, 6.2, GrowthRate.FAST),
        plant("Java Moss", "Taxiphyllum barbieri", 4.0, 2.4, GrowthRate.SLOW),
        plant("Scarlet Temple", "Alternanthera reineckii", 10.0, 3.8, GrowthRate.MEDIUM),
        plant("Rotala Rotundifolia", "Rotala rotundifolia", 14.0, 5.0, GrowthRate.FAST),
        plant("Ludwigia Repens", "Ludwigia repens", 12.0, 4.2, GrowthRate.MEDIUM),
        plant("Monte Carlo", "Micranthemum tweediei", 2.0, 3.0, GrowthRate.MEDIUM),
        plant("Bacopa Caroliniana", "Bacopa caroliniana", 12.0, 3.4, GrowthRate.MEDIUM),
        plant("Water Wisteria", "Hygrophila difformis", 14.0, 5.8, GrowthRate.FAST),
        plant("Elodea / Anacharis", "Egeria densa", 18.0, 6.4, GrowthRate.FAST)
    )

    private fun normalizeKey(commonName: String, scientificName: String): Pair<String, String> =
        commonName.trim().lowercase() to scientificName.trim().lowercase()

    internal data class DuplicateSpeciesRule(
        val duplicateCommonName: String,
        val duplicateScientificName: String,
        val canonicalCommonName: String,
        val canonicalScientificName: String
    )

    internal val duplicateSpeciesRules: List<DuplicateSpeciesRule> = listOf(
        DuplicateSpeciesRule(
            duplicateCommonName = "Albino Bronze Cory",
            duplicateScientificName = "Osteogaster aenea",
            canonicalCommonName = "Albino Cory",
            canonicalScientificName = "Corydoras aeneus"
        ),
        DuplicateSpeciesRule(
            duplicateCommonName = "Albino Bronze Cory",
            duplicateScientificName = "Corydoras aeneus",
            canonicalCommonName = "Albino Cory",
            canonicalScientificName = "Corydoras aeneus"
        )
    )

    /**
     * Idempotent deduplication pass for persisted databases (including existing installs on
     * v17/v18 or databases restored from older backups). Merges or renames duplicate rows
     * into their canonical entry while remapping tank_stock foreign keys and preserving photos.
     */
    internal suspend fun deduplicateSpecies(
        speciesDao: SpeciesDao,
        stockDao: TankStockDao
    ): Int {
        val allSpecies = speciesDao.getAllSpecies()
        if (allSpecies.isEmpty()) return 0

        val speciesByKey = allSpecies.associateByTo(mutableMapOf()) {
            normalizeKey(it.commonName, it.scientificName)
        }
        var deduplicatedCount = 0

        for (rule in duplicateSpeciesRules) {
            val dupKey = normalizeKey(rule.duplicateCommonName, rule.duplicateScientificName)
            val canonKey = normalizeKey(rule.canonicalCommonName, rule.canonicalScientificName)
            val duplicate = speciesByKey[dupKey] ?: continue
            val canonical = speciesByKey[canonKey]

            if (canonical != null && canonical.id != duplicate.id) {
                val dupStockRows = stockDao.getAllStock().filter { it.speciesId == duplicate.id }
                for (stock in dupStockRows) {
                    val existingCanonicalStock = stockDao.findMatchingStock(
                        tankId = stock.tankId,
                        speciesId = canonical.id,
                        sizeStage = stock.sizeStage
                    )
                    if (existingCanonicalStock != null) {
                        stockDao.update(
                            existingCanonicalStock.copy(
                                quantity = existingCanonicalStock.quantity + stock.quantity
                            )
                        )
                        stockDao.deleteById(stock.id)
                    } else {
                        stockDao.update(stock.copy(speciesId = canonical.id))
                    }
                }

                if (canonical.cachedImageUri.isNullOrBlank() && !duplicate.cachedImageUri.isNullOrBlank()) {
                    speciesDao.updatePhotoMetadata(
                        speciesId = canonical.id,
                        cachedImageUri = duplicate.cachedImageUri,
                        photoSource = duplicate.photoSource,
                        photoVerified = duplicate.photoVerified
                    )
                    speciesByKey[canonKey] = canonical.copy(
                        cachedImageUri = duplicate.cachedImageUri,
                        photoSource = duplicate.photoSource,
                        photoVerified = duplicate.photoVerified
                    )
                }

                speciesDao.deleteByIds(listOf(duplicate.id))
                speciesByKey.remove(dupKey)
                deduplicatedCount++
            } else if (canonical == null) {
                val renamed = duplicate.copy(
                    commonName = rule.canonicalCommonName,
                    scientificName = rule.canonicalScientificName
                )
                speciesDao.update(renamed)
                speciesByKey.remove(dupKey)
                speciesByKey[canonKey] = renamed
                deduplicatedCount++
            }
        }
        return deduplicatedCount
    }

    /**
     * Normalizes casing and known spelling typos in existing species rows in place while
     * preserving row IDs, tank_stock foreign keys, and cached/verified photo metadata.
     * Skips any update that would collide with another existing species row so no
     * duplicates or constraint violations are introduced.
     */
    internal suspend fun normalizeExistingSpecies(speciesDao: SpeciesDao): Int {
        val allSpecies = speciesDao.getAllSpecies()
        if (allSpecies.isEmpty()) return 0

        val occupiedExactKeys = allSpecies.mapTo(HashSet()) { it.commonName to it.scientificName }
        val occupiedLowerKeys = allSpecies.mapTo(HashSet()) { normalizeKey(it.commonName, it.scientificName) }

        var updatedCount = 0
        for (species in allSpecies) {
            val normalizedCommon = SpeciesNameNormalizer.normalizeCommonName(species.commonName)
            val normalizedSci = SpeciesNameNormalizer.normalizeScientificName(species.scientificName)
            if (normalizedCommon == species.commonName && normalizedSci == species.scientificName) {
                continue
            }

            val currentExactKey = species.commonName to species.scientificName
            val currentLowerKey = normalizeKey(species.commonName, species.scientificName)
            val targetExactKey = normalizedCommon to normalizedSci
            val targetLowerKey = normalizeKey(normalizedCommon, normalizedSci)

            // Skip if another row already occupies the target exact key or (for typo renames)
            // the target case-insensitive key, avoiding constraint errors and duplicates.
            if (targetExactKey != currentExactKey && targetExactKey in occupiedExactKeys) {
                continue
            }
            if (targetLowerKey != currentLowerKey && targetLowerKey in occupiedLowerKeys) {
                continue
            }

            speciesDao.update(
                species.copy(
                    commonName = normalizedCommon,
                    scientificName = normalizedSci
                )
            )
            occupiedExactKeys.remove(currentExactKey)
            occupiedExactKeys.add(targetExactKey)
            occupiedLowerKeys.remove(currentLowerKey)
            occupiedLowerKeys.add(targetLowerKey)
            updatedCount++
        }
        return updatedCount
    }

    /**
     * Inserts any starter species missing from the database (keyed by commonName + scientificName),
     * leaving existing species rows and their cachedImageUri / photoVerified values untouched.
     */
    internal suspend fun seedMissingSpecies(
        speciesDao: SpeciesDao,
        plantProfilesBySci: Map<String, PlantCareProfile> = emptyMap()
    ): Int {
        val existingKeys = speciesDao.getAllNameKeys()
            .map { normalizeKey(it.commonName, it.scientificName) }
            .toHashSet()
        val missing = starterSpecies
            .filter { species ->
                normalizeKey(species.commonName, species.scientificName) !in existingKeys
            }
            .map { species ->
                StarterCareProfiles.applyDefaultProfile(species, plantProfilesBySci)
            }
        if (missing.isEmpty()) return 0
        return speciesDao.insertAll(missing).count { it != -1L }
    }

    /**
     * Non-destructively backfills null water chemistry & plant nutrient/care columns on
     * existing species rows matching curated starter/plant_catalog profiles, while preserving
     * row IDs, foreign keys, user overrides, and cached/verified photo metadata.
     */
    internal suspend fun backfillCareProfiles(
        speciesDao: SpeciesDao,
        plantProfilesBySci: Map<String, PlantCareProfile> = emptyMap()
    ): Int {
        val allSpecies = speciesDao.getAllSpecies()
        if (allSpecies.isEmpty()) return 0

        var updatedCount = 0
        for (species in allSpecies) {
            val enriched = StarterCareProfiles.applyDefaultProfile(species, plantProfilesBySci)
            if (enriched != species) {
                speciesDao.update(enriched)
                updatedCount++
            }
        }
        return updatedCount
    }

    suspend fun ensureSeeded(
        database: AquaTrackDatabase,
        plantProfilesBySci: Map<String, PlantCareProfile> = emptyMap()
    ) {
        val speciesDao = database.speciesDao()
        val stockDao = database.tankStockDao()

        database.withTransaction {
            deduplicateSpecies(speciesDao, stockDao)
            normalizeExistingSpecies(speciesDao)
            seedMissingSpecies(speciesDao, plantProfilesBySci)
            backfillCareProfiles(speciesDao, plantProfilesBySci)
        }
    }
}
