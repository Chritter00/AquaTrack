package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.local.StarterCatalogSeed
import com.chrittershomelab.aquarium.data.local.dao.SpeciesDao
import com.chrittershomelab.aquarium.data.local.dao.SpeciesNameKey
import com.chrittershomelab.aquarium.data.local.dao.TankStockDao
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.domain.SpeciesNameNormalizer
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.ui.viewmodel.SpeciesCatalogViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StarterCatalogSeedTest {

    @Test
    fun starterCatalogIncludesAllRequiredFreshwaterSpeciesAndUniqueKeys() {
        val catalog = StarterCatalogSeed.starterSpecies

        // Ensure no duplicate (commonName, scientificName) entries
        val keys = catalog.map {
            it.commonName.trim().lowercase() to it.scientificName.trim().lowercase()
        }
        assertEquals("Duplicate (commonName, scientificName) found in starterSpecies", keys.size, keys.toSet().size)

        val requiredPairs = listOf(
            // Tetras & Characins
            "Congo Tetra" to "Phenacogrammus interruptus",
            "Black Skirt Tetra" to "Gymnocorymbus ternetzi",
            "Neon Tetra" to "Paracheirodon innesi",
            "Cardinal Tetra" to "Paracheirodon axelrodi",
            "Rummy Nose Tetra" to "Hemigrammus rhodostomus",
            "Ember Tetra" to "Hyphessobrycon amandae",
            "Serpae Tetra" to "Hyphessobrycon eques",
            "Diamond Tetra" to "Moenkhausia pittieri",
            "Emperor Tetra" to "Nematobrycon palmeri",
            "Silvertip Tetra" to "Hasemania nana",
            // Corydoras & Catfish
            "Albino Cory" to "Corydoras aeneus",
            "Peppered Cory" to "Corydoras paleatus",
            "Bronze Cory" to "Corydoras aeneus",
            "Panda Cory" to "Corydoras panda",
            "Sterbai Cory" to "Corydoras sterbai",
            "Julii/False Julii Cory" to "Corydoras trilineatus",
            "Pygmy Cory" to "Corydoras pygmaeus",
            "Otocinclus" to "Otocinclus vittatus",
            "Bristlenose Pleco" to "Ancistrus cirrhosus",
            "Clown Pleco" to "Panaqolus maccus",
            "Kuhli Loach" to "Pangio kuhlii",
            // Rasboras, Danios & Barbs
            "Harlequin Rasbora" to "Trigonostigma heteromorpha",
            "Chili Rasbora" to "Boraras brigittae",
            "Celestial Pearl Danio" to "Danio margaritatus",
            "Zebra Danio" to "Danio rerio",
            "Cherry Barb" to "Puntius titteya",
            "Tiger Barb" to "Puntius tetrazona",
            "Odessa Barb" to "Pethia padamya",
            // Livebearers
            "Guppy" to "Poecilia reticulata",
            "Endler's Livebearer" to "Poecilia wingei",
            "Platy" to "Xiphophorus maculatus",
            "Swordtail" to "Xiphophorus hellerii",
            "Molly" to "Poecilia sphenops",
            // Centerpiece Fish
            "Angelfish" to "Pterophyllum scalare",
            "German Blue Ram" to "Mikrogeophagus ramirezi",
            "Bolivian Ram" to "Mikrogeophagus altispinosus",
            "Kribensis" to "Pelvicachromis pulcher",
            "Apistogramma Cacatuoides" to "Apistogramma cacatuoides",
            "Betta" to "Betta splendens",
            "Pearl Gourami" to "Trichopodus leerii",
            "Honey Gourami" to "Trichogaster chuna",
            "Dwarf Gourami" to "Trichogaster lalius",
            "Boesemani Rainbowfish" to "Melanotaenia boesemani",
            "Dwarf Neon Rainbowfish" to "Melanotaenia praecox",
            // Invertebrates
            "Amano Shrimp" to "Caridina multidentata",
            "Red Cherry Shrimp" to "Neocaridina davidi",
            "Nerite Snail" to "Neritina natalensis",
            "Mystery Snail" to "Pomacea diffusa",
            "Assassin Snail" to "Anentome helena",
            "Bamboo Shrimp" to "Atyopsis moluccensis",
            // Plants
            "Amazon Sword" to "Echinodorus grisebachii",
            "Bolbitis Long-Tail / African Water Fern" to "Bolbitis heudelotii",
            "Dwarf Hairgrass" to "Eleocharis parvula",
            "Water Lettuce" to "Pistia stratiotes",
            "Dwarf Sagittaria" to "Sagittaria subulata",
            "Java Fern" to "Microsorum pteropus",
            "Anubias Nana" to "Anubias barteri var. nana",
            "Anubias Barteri" to "Anubias barteri",
            "Cryptocoryne Wendtii" to "Cryptocoryne wendtii",
            "Cryptocoryne Spiralis" to "Cryptocoryne spiralis",
            "Hornwort" to "Ceratophyllum demersum",
            "Italian Vallisneria" to "Vallisneria spiralis",
            "Jungle Val" to "Vallisneria americana",
            "Red Root Floater" to "Phyllanthus fluitans",
            "Amazon Frogbit" to "Limnobium laevigatum",
            "Java Moss" to "Taxiphyllum barbieri",
            "Scarlet Temple" to "Alternanthera reineckii",
            "Rotala Rotundifolia" to "Rotala rotundifolia",
            "Ludwigia Repens" to "Ludwigia repens",
            "Monte Carlo" to "Micranthemum tweediei",
            "Bacopa Caroliniana" to "Bacopa caroliniana",
            "Water Wisteria" to "Hygrophila difformis",
            "Elodea / Anacharis" to "Egeria densa"
        )

        val actualSet = catalog.map { it.commonName to it.scientificName }.toSet()
        requiredPairs.forEach { expected ->
            assertTrue("Missing required species $expected", expected in actualSet)
        }
        assertEquals(73, catalog.size)

        catalog.forEach { species ->
            assertEquals(
                "Common name not normalized for ${species.commonName}",
                SpeciesNameNormalizer.normalizeCommonName(species.commonName),
                species.commonName
            )
            assertEquals(
                "Scientific name not normalized for ${species.scientificName}",
                SpeciesNameNormalizer.normalizeScientificName(species.scientificName),
                species.scientificName
            )
            assertTrue("${species.commonName} size must be > 0", species.adultSizeIn > 0.0)
            if (species.category == SpeciesCategory.PLANT) {
                assertEquals("${species.commonName} plant bioload must be 0", 0.0, species.baseBioloadScore, 0.0001)
                assertTrue("${species.commonName} plant offset must be > 0", species.filtrationOffsetScore > 0.0)
            } else {
                assertTrue("${species.commonName} bioload must be > 0", species.baseBioloadScore > 0.0)
                assertEquals("${species.commonName} animal offset must be 0", 0.0, species.filtrationOffsetScore, 0.0001)
                assertNotNull("${species.commonName} tempMinF must be seeded", species.tempMinF)
                assertNotNull("${species.commonName} tempMaxF must be seeded", species.tempMaxF)
                assertNotNull("${species.commonName} phMin must be seeded", species.phMin)
                assertNotNull("${species.commonName} phMax must be seeded", species.phMax)
                assertNotNull("${species.commonName} ghMin must be seeded", species.ghMin)
                assertNotNull("${species.commonName} khMin must be seeded", species.khMin)
            }
        }
    }

    @Test
    fun speciesNameNormalizerStandardizesCommonAndScientificNamesAndFixesTypos() {
        assertEquals("Cockatoo Cichlid", SpeciesNameNormalizer.normalizeCommonName("Cockatoo cichlid"))
        assertEquals("Dwarf Botia", SpeciesNameNormalizer.normalizeCommonName("Dwarf botia"))
        assertEquals("Kuhli Loach", SpeciesNameNormalizer.normalizeCommonName("Khuli Loach"))
        assertEquals("Endler's Livebearer", SpeciesNameNormalizer.normalizeCommonName("endler's livebearer"))
        assertEquals("Julii/False Julii Cory", SpeciesNameNormalizer.normalizeCommonName("julii/false julii cory"))
        assertEquals("AR Mini", SpeciesNameNormalizer.normalizeCommonName("AR Mini"))
        assertEquals("Dragon of the Sea", SpeciesNameNormalizer.normalizeCommonName("dragon of the sea"))
        assertEquals("Neon Tetra", SpeciesNameNormalizer.normalizeCommonName("  NEON   TETRA "))

        assertEquals(
            "Apistogramma cacatuoides",
            SpeciesNameNormalizer.normalizeScientificName("Apistogramma Cacatouides")
        )
        assertEquals(
            "Otocinclus vittatus",
            SpeciesNameNormalizer.normalizeScientificName("Otocinclus Vittatus")
        )
        assertEquals(
            "Anubias barteri var. nana",
            SpeciesNameNormalizer.normalizeScientificName("anubias barteri VAR. NANA")
        )
        assertEquals(
            "Alternanthera reineckii 'Mini'",
            SpeciesNameNormalizer.normalizeScientificName("Alternanthera Reineckii 'Mini'")
        )
    }

    @Test
    fun normalizeExistingSpeciesUpdatesInPlaceAndAvoidsDuplicates() = runTest {
        val dao = FakeSpeciesDao(
            initial = listOf(
                SpeciesEntity(
                    id = 1L,
                    commonName = "Cockatoo cichlid",
                    scientificName = "Apistogramma Cacatouides",
                    category = SpeciesCategory.FISH,
                    adultSizeIn = 3.0,
                    baseBioloadScore = 5.6,
                    filtrationOffsetScore = 0.0,
                    growthRate = GrowthRate.MEDIUM,
                    cachedImageUri = "file:///cache/cockatoo.jpg",
                    photoSource = "iNaturalist",
                    photoVerified = true
                ),
                SpeciesEntity(
                    id = 2L,
                    commonName = "Otocinclus",
                    scientificName = "Otocinclus Vittatus",
                    category = SpeciesCategory.FISH,
                    adultSizeIn = 1.8,
                    baseBioloadScore = 2.4,
                    filtrationOffsetScore = 0.0,
                    growthRate = GrowthRate.SLOW
                ),
                // Already-normalized duplicate target for id = 4L
                SpeciesEntity(
                    id = 3L,
                    commonName = "Dwarf Botia",
                    scientificName = "Ambastaia sidthimunki",
                    category = SpeciesCategory.FISH,
                    adultSizeIn = 2.2,
                    baseBioloadScore = 3.2,
                    filtrationOffsetScore = 0.0,
                    growthRate = GrowthRate.MEDIUM
                ),
                SpeciesEntity(
                    id = 4L,
                    commonName = "Dwarf botia",
                    scientificName = "Ambastaia sidthimunki",
                    category = SpeciesCategory.FISH,
                    adultSizeIn = 2.2,
                    baseBioloadScore = 3.2,
                    filtrationOffsetScore = 0.0,
                    growthRate = GrowthRate.MEDIUM
                ),
                SpeciesEntity(
                    id = 5L,
                    commonName = "Khuli Loach",
                    scientificName = "Pangio kuhlii",
                    category = SpeciesCategory.FISH,
                    adultSizeIn = 3.5,
                    baseBioloadScore = 3.2,
                    filtrationOffsetScore = 0.0,
                    growthRate = GrowthRate.SLOW
                )
            )
        )

        val updated = StarterCatalogSeed.normalizeExistingSpecies(dao)
        assertEquals(3, updated)

        val cockatoo = dao.getById(1L)!!
        assertEquals("Cockatoo Cichlid", cockatoo.commonName)
        assertEquals("Apistogramma cacatuoides", cockatoo.scientificName)
        assertEquals("file:///cache/cockatoo.jpg", cockatoo.cachedImageUri)
        assertTrue(cockatoo.photoVerified)

        val oto = dao.getById(2L)!!
        assertEquals("Otocinclus vittatus", oto.scientificName)

        // Colliding row (id=4) was safely skipped, leaving row count unchanged and no constraint error
        assertEquals("Dwarf botia", dao.getById(4L)!!.commonName)
        assertEquals(5, dao.count())

        // Old Khuli Loach normalized in place so seedMissingSpecies does not duplicate it
        assertEquals("Kuhli Loach", dao.getById(5L)!!.commonName)
        StarterCatalogSeed.seedMissingSpecies(dao)
        val kuhliMatches = dao.getAllSpecies().filter { it.scientificName == "Pangio kuhlii" }
        assertEquals(1, kuhliMatches.size)
        assertEquals(5L, kuhliMatches.first().id)

        // Second normalization pass is idempotent
        assertEquals(0, StarterCatalogSeed.normalizeExistingSpecies(dao))
    }

    @Test
    fun seedMissingSpeciesIsIdempotentAndPreservesExistingPhotos() = runTest {
        val dao = FakeSpeciesDao(
            initial = listOf(
                SpeciesEntity(
                    id = 10L,
                    commonName = "Neon Tetra",
                    scientificName = "Paracheirodon innesi",
                    category = SpeciesCategory.FISH,
                    adultSizeIn = 1.5,
                    baseBioloadScore = 2.2,
                    filtrationOffsetScore = 0.0,
                    growthRate = GrowthRate.MEDIUM,
                    cachedImageUri = "file:///cache/neon.jpg",
                    photoSource = "iNaturalist",
                    photoVerified = true
                )
            )
        )

        val firstInserted = StarterCatalogSeed.seedMissingSpecies(dao)
        assertEquals(StarterCatalogSeed.starterSpecies.size - 1, firstInserted)
        assertEquals(StarterCatalogSeed.starterSpecies.size, dao.count())

        // Existing row must keep its id, cachedImageUri, photoSource, and photoVerified
        val neon = dao.getByCommonAndScientificName("Neon Tetra", "Paracheirodon innesi")
        assertNotNull(neon)
        assertEquals(10L, neon!!.id)
        assertEquals("file:///cache/neon.jpg", neon.cachedImageUri)
        assertEquals("iNaturalist", neon.photoSource)
        assertTrue(neon.photoVerified)

        // Both Albino Cory and Bronze Cory share Corydoras aeneus and must both exist
        assertNotNull(dao.getByCommonAndScientificName("Albino Cory", "Corydoras aeneus"))
        assertNotNull(dao.getByCommonAndScientificName("Bronze Cory", "Corydoras aeneus"))

        // Second run must insert 0 rows
        val secondInserted = StarterCatalogSeed.seedMissingSpecies(dao)
        assertEquals(0, secondInserted)
        assertEquals(StarterCatalogSeed.starterSpecies.size, dao.count())
    }

    @Test
    fun searchFilterMatchesCommonAndScientificNameCaseInsensitively() {
        val catalog = StarterCatalogSeed.starterSpecies.mapIndexed { index, entity ->
            entity.copy(id = index + 1L)
        }

        // Common name search (case-insensitive)
        val congoByCommon = SpeciesCatalogViewModel.filterSpecies(catalog, "  cOnGo tEtRa ", null)
        assertEquals(1, congoByCommon.size)
        assertEquals("Phenacogrammus interruptus", congoByCommon.first().scientificName)

        // Scientific name search (case-insensitive)
        val congoBySci = SpeciesCatalogViewModel.filterSpecies(catalog, "PHENACOGRAMMUS", null)
        assertEquals(1, congoBySci.size)
        assertEquals("Congo Tetra", congoBySci.first().commonName)

        // Shared scientific name returns both Albino Cory & Bronze Cory
        val aeneus = SpeciesCatalogViewModel.filterSpecies(catalog, "corydoras aeneus", SpeciesCategory.FISH)
        assertEquals(2, aeneus.size)
        assertTrue(aeneus.any { it.commonName == "Albino Cory" })
        assertTrue(aeneus.any { it.commonName == "Bronze Cory" })

        // Synonym/alias search keeps "Albino Bronze Cory" and "Osteogaster aenea" discoverable
        val byAliasCommon = SpeciesCatalogViewModel.filterSpecies(catalog, "Albino Bronze Cory", SpeciesCategory.FISH)
        assertEquals(1, byAliasCommon.size)
        assertEquals("Albino Cory", byAliasCommon.first().commonName)

        val byAliasSci = SpeciesCatalogViewModel.filterSpecies(catalog, "Osteogaster aenea", SpeciesCategory.FISH)
        assertEquals(1, byAliasSci.size)
        assertEquals("Albino Cory", byAliasSci.first().commonName)

        // Category filter restricts matches
        val plantSearchWithFishFilter = SpeciesCatalogViewModel.filterSpecies(catalog, "microsorum", SpeciesCategory.FISH)
        assertTrue(plantSearchWithFishFilter.isEmpty())

        val plantSearch = SpeciesCatalogViewModel.filterSpecies(catalog, "microsorum", SpeciesCategory.PLANT)
        assertEquals(1, plantSearch.size)
        assertEquals("Java Fern", plantSearch.first().commonName)

        // Unmatched search returns empty list
        val noMatch = SpeciesCatalogViewModel.filterSpecies(catalog, "nonexistent-fish-xyz", null)
        assertFalse(noMatch.isNotEmpty())
    }

    private class FakeSpeciesDao(initial: List<SpeciesEntity> = emptyList()) : SpeciesDao {
        private val items = MutableStateFlow(initial)
        private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

        override fun observeAllSpecies(): Flow<List<SpeciesEntity>> =
            items.map { list -> list.sortedWith(compareBy({ it.category.name }, { it.commonName.lowercase() })) }

        override suspend fun getById(speciesId: Long): SpeciesEntity? =
            items.value.firstOrNull { it.id == speciesId }

        override suspend fun getByIds(ids: List<Long>): List<SpeciesEntity> {
            val idSet = ids.toHashSet()
            return items.value.filter { it.id in idSet }
        }

        override suspend fun getAllSpecies(): List<SpeciesEntity> = items.value

        override suspend fun getSpeciesMissingPhotos(): List<SpeciesEntity> =
            items.value.filter { it.cachedImageUri.isNullOrBlank() }

        override suspend fun getByScientificName(scientificName: String): SpeciesEntity? =
            items.value.firstOrNull { it.scientificName == scientificName }

        override suspend fun getByCommonAndScientificName(
            commonName: String,
            scientificName: String
        ): SpeciesEntity? = items.value.firstOrNull {
            it.commonName.trim().equals(commonName.trim(), ignoreCase = true) &&
                it.scientificName.trim().equals(scientificName.trim(), ignoreCase = true)
        }

        override suspend fun getAllNameKeys(): List<SpeciesNameKey> =
            items.value.map { SpeciesNameKey(it.commonName, it.scientificName) }

        override suspend fun count(): Int = items.value.size

        override suspend fun insertAll(species: List<SpeciesEntity>): List<Long> {
            val current = items.value.toMutableList()
            val existingKeys = current.map { it.commonName to it.scientificName }.toMutableSet()
            val resultIds = mutableListOf<Long>()
            for (item in species) {
                val key = item.commonName to item.scientificName
                if (key in existingKeys) {
                    resultIds += -1L
                } else {
                    val assignedId = if (item.id > 0L) item.id else nextId++
                    current += item.copy(id = assignedId)
                    existingKeys += key
                    resultIds += assignedId
                }
            }
            items.value = current
            return resultIds
        }

        override suspend fun insertIgnore(species: SpeciesEntity): Long {
            val current = items.value.toMutableList()
            val exists = current.any {
                (species.id > 0L && it.id == species.id) ||
                    (it.commonName == species.commonName && it.scientificName == species.scientificName)
            }
            if (exists) return -1L
            val assignedId = if (species.id > 0L) species.id else nextId++
            current += species.copy(id = assignedId)
            items.value = current
            return assignedId
        }

        override suspend fun insert(species: SpeciesEntity): Long {
            val current = items.value.toMutableList()
            val existingIndex = current.indexOfFirst {
                it.commonName == species.commonName && it.scientificName == species.scientificName
            }
            if (existingIndex >= 0) {
                current.removeAt(existingIndex)
            }
            val assignedId = if (species.id > 0L) species.id else nextId++
            current += species.copy(id = assignedId)
            items.value = current
            return assignedId
        }

        override suspend fun update(species: SpeciesEntity) {
            items.value = items.value.map { if (it.id == species.id) species else it }
        }

        override suspend fun deleteByIds(ids: List<Long>): Int {
            val idSet = ids.toHashSet()
            val before = items.value.size
            items.value = items.value.filterNot { it.id in idSet }
            return before - items.value.size
        }

        override suspend fun deleteAll() {
            items.value = emptyList()
        }

        override suspend fun updatePhotoMetadata(
            speciesId: Long,
            cachedImageUri: String?,
            photoSource: String?,
            photoVerified: Boolean
        ) {
            items.value = items.value.map {
                if (it.id == speciesId) {
                    it.copy(
                        cachedImageUri = cachedImageUri,
                        photoSource = photoSource,
                        photoVerified = photoVerified
                    )
                } else {
                    it
                }
            }
        }

        override suspend fun setPhotoVerified(speciesId: Long, verified: Boolean) {
            items.value = items.value.map {
                if (it.id == speciesId) it.copy(photoVerified = verified) else it
            }
        }

        override suspend fun updateCommonName(id: Long, newName: String): Int {
            var updated = 0
            items.value = items.value.map {
                if (it.id == id) {
                    updated++
                    it.copy(commonName = newName)
                } else {
                    it
                }
            }
            return updated
        }
    }

    @Test
    fun deduplicateSpeciesMergesAlbinoBronzeCoryAndRemapsStock() = runTest {
        val canonical = SpeciesEntity(
            id = 1L,
            commonName = "Albino Cory",
            scientificName = "Corydoras aeneus",
            category = SpeciesCategory.FISH,
            adultSizeIn = 2.5,
            baseBioloadScore = 4.6,
            filtrationOffsetScore = 0.0,
            growthRate = GrowthRate.MEDIUM,
            cachedImageUri = null
        )
        val duplicate = SpeciesEntity(
            id = 2L,
            commonName = "Albino Bronze Cory",
            scientificName = "Osteogaster aenea",
            category = SpeciesCategory.FISH,
            adultSizeIn = 2.0,
            baseBioloadScore = 3.0,
            filtrationOffsetScore = 0.0,
            growthRate = GrowthRate.MEDIUM,
            cachedImageUri = "file:///cache/albino_cory.jpg",
            photoSource = "Wikimedia",
            photoVerified = true
        )
        val speciesDao = FakeSpeciesDao(listOf(canonical, duplicate))
        val stockDao = FakeTankStockDao(
            listOf(
                TankStockEntity(id = 10L, tankId = 100L, speciesId = 1L, quantity = 3, sizeStage = SizeStage.ADULT),
                TankStockEntity(id = 11L, tankId = 100L, speciesId = 2L, quantity = 2, sizeStage = SizeStage.ADULT),
                TankStockEntity(id = 12L, tankId = 200L, speciesId = 2L, quantity = 4, sizeStage = SizeStage.JUVENILE)
            )
        )

        val changed = StarterCatalogSeed.deduplicateSpecies(speciesDao, stockDao)
        assertEquals(1, changed)
        assertEquals(1, speciesDao.count())

        val remaining = speciesDao.getById(1L)
        assertNotNull(remaining)
        assertEquals("Albino Cory", remaining!!.commonName)
        assertEquals("Corydoras aeneus", remaining.scientificName)
        assertEquals("file:///cache/albino_cory.jpg", remaining.cachedImageUri)
        assertEquals("Wikimedia", remaining.photoSource)
        assertTrue(remaining.photoVerified)

        val stock = stockDao.getAllStock()
        assertEquals(2, stock.size)
        val tank100 = stock.first { it.tankId == 100L }
        assertEquals(1L, tank100.speciesId)
        assertEquals(5, tank100.quantity)
        val tank200 = stock.first { it.tankId == 200L }
        assertEquals(1L, tank200.speciesId)
        assertEquals(4, tank200.quantity)
        assertEquals(SizeStage.JUVENILE, tank200.sizeStage)

        // Second pass is idempotent
        assertEquals(0, StarterCatalogSeed.deduplicateSpecies(speciesDao, stockDao))
    }

    @Test
    fun deduplicateSpeciesRenamesAlbinoBronzeCoryInPlaceWhenCanonicalMissing() = runTest {
        val duplicate = SpeciesEntity(
            id = 42L,
            commonName = "Albino Bronze Cory",
            scientificName = "Osteogaster aenea",
            category = SpeciesCategory.FISH,
            adultSizeIn = 2.0,
            baseBioloadScore = 3.0,
            filtrationOffsetScore = 0.0,
            growthRate = GrowthRate.MEDIUM
        )
        val speciesDao = FakeSpeciesDao(listOf(duplicate))
        val stockDao = FakeTankStockDao(
            listOf(TankStockEntity(id = 7L, tankId = 100L, speciesId = 42L, quantity = 6, sizeStage = SizeStage.ADULT))
        )

        val changed = StarterCatalogSeed.deduplicateSpecies(speciesDao, stockDao)
        assertEquals(1, changed)
        val updated = speciesDao.getById(42L)
        assertNotNull(updated)
        assertEquals("Albino Cory", updated!!.commonName)
        assertEquals("Corydoras aeneus", updated.scientificName)
        assertEquals(42L, stockDao.getAllStock().single().speciesId)
    }

    private class FakeTankStockDao(initial: List<TankStockEntity> = emptyList()) : TankStockDao {
        private val items = MutableStateFlow(initial)
        private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

        override fun observeStockForTank(tankId: Long): Flow<List<TankStockWithSpecies>> =
            MutableStateFlow(emptyList())

        override fun observeAllStock(): Flow<List<TankStockEntity>> = items

        override suspend fun getAllStock(): List<TankStockEntity> =
            items.value.sortedWith(compareBy({ it.tankId }, { it.id }))

        override suspend fun getById(stockId: Long): TankStockEntity? =
            items.value.firstOrNull { it.id == stockId }

        override suspend fun findMatchingStock(
            tankId: Long,
            speciesId: Long,
            sizeStage: SizeStage
        ): TankStockEntity? = items.value.firstOrNull {
            it.tankId == tankId && it.speciesId == speciesId && it.sizeStage == sizeStage
        }

        override suspend fun insertIgnore(stock: TankStockEntity): Long {
            val exists = items.value.any {
                (stock.id > 0L && it.id == stock.id) ||
                    (it.tankId == stock.tankId && it.speciesId == stock.speciesId && it.sizeStage == stock.sizeStage)
            }
            if (exists) return -1L
            return insert(stock)
        }

        override suspend fun insert(stock: TankStockEntity): Long {
            val id = if (stock.id == 0L) nextId++ else stock.id
            items.value = items.value + stock.copy(id = id)
            return id
        }

        override suspend fun insertAll(stockList: List<TankStockEntity>): List<Long> =
            stockList.map { insert(it) }

        override suspend fun update(stock: TankStockEntity) {
            items.value = items.value.map { if (it.id == stock.id) stock else it }
        }

        override suspend fun delete(stock: TankStockEntity) {
            items.value = items.value.filterNot { it.id == stock.id }
        }

        override suspend fun deleteById(stockId: Long) {
            items.value = items.value.filterNot { it.id == stockId }
        }

        override suspend fun deleteAll() {
            items.value = emptyList()
        }
    }
}
