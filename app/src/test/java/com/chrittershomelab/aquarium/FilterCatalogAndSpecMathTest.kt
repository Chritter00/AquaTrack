package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.repository.FilterCatalogRepository
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.model.FilterCatalogItem
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.FiltrationStatus
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.TankSizePreset
import com.chrittershomelab.aquarium.domain.model.WaterType
import com.chrittershomelab.aquarium.ui.viewmodel.TankLiveSnapshot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FilterCatalogAndSpecMathTest {

    private fun openCatalogAsset() = run {
        val candidates = listOf(
            File("src/main/assets/filter_catalog.json"),
            File("app/src/main/assets/filter_catalog.json")
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("Could not locate filter_catalog.json from ${File(".").absolutePath}")
        file.inputStream()
    }

    private val neonTetra = SpeciesEntity(
        id = 1L,
        commonName = "Neon Tetra",
        scientificName = "Paracheirodon innesi",
        category = SpeciesCategory.FISH,
        adultSizeIn = 1.5,
        baseBioloadScore = 2.2,
        filtrationOffsetScore = 0.0,
        growthRate = GrowthRate.MEDIUM
    )

    private val tank75 = TankEntity(
        id = 10L,
        name = "Living Room 75G",
        lengthIn = 48.0,
        widthIn = 18.0,
        heightIn = 21.0,
        gallons = 75.0,
        hasCo2 = false,
        waterType = WaterType.FRESHWATER,
        sizePreset = TankSizePreset.GALLON_75.name
    )

    private fun stock(qty: Int) = listOf(
        TankStockWithSpecies(
            stock = TankStockEntity(id = 1L, tankId = tank75.id, speciesId = neonTetra.id, quantity = qty),
            species = neonTetra
        )
    )

    @Test
    fun catalogAssetContainsKeyCommercialFiltersWithValidSpecs() = runTest {
        val repo = FilterCatalogRepository(assetOpener = ::openCatalogAsset)
        val all = repo.getAll()

        assertTrue("Expected at least 25 seeded filter models, got ${all.size}", all.size >= 25)
        assertEquals("IDs must be unique", all.size, all.map { it.id }.toSet().size)

        val requiredIds = listOf(
            "fluval_107", "fluval_207", "fluval_307", "fluval_407",
            "fluval_fx2", "fluval_fx4", "fluval_fx6",
            "eheim_classic_150", "eheim_classic_250", "eheim_classic_350", "eheim_classic_600",
            "oase_biomaster_250", "oase_biomaster_350", "oase_biomaster_600", "oase_biomaster_850",
            "aquaclear_20", "aquaclear_30", "aquaclear_50", "aquaclear_70", "aquaclear_110",
            "seachem_tidal_35", "seachem_tidal_55", "seachem_tidal_75", "seachem_tidal_110",
            "coop_sponge_small", "coop_sponge_medium", "coop_sponge_large"
        )
        val ids = all.map { it.id }.toSet()
        requiredIds.forEach { expectedId ->
            assertTrue("Missing expected filter id '$expectedId'", expectedId in ids)
        }

        all.forEach { item ->
            assertTrue("${item.id}: minGal must be > 0", item.minGal > 0.0)
            assertTrue("${item.id}: maxGal >= minGal", item.maxGal >= item.minGal)
            assertTrue("${item.id}: loadedGph > 0", item.loadedGph > 0.0)
            assertTrue("${item.id}: loadedGph <= emptyGph", item.loadedGph <= item.emptyGph)
            assertTrue("${item.id}: bioScore > 0", item.bioScore > 0.0)
        }

        val fluvalCanisters = repo.search("fluval", FilterType.CANISTER)
        assertTrue(fluvalCanisters.size >= 7)

        val fluval307 = repo.findById("fluval_307")
        assertNotNull(fluval307)
        assertEquals(70.0, fluval307!!.maxGal, 0.01)
        assertEquals(206.0, fluval307.loadedGph, 0.01)
        assertEquals(1.3, fluval307.externalWaterVolumeGal, 0.01)
        assertEquals(0.9, repo.findById("fluval_207")!!.externalWaterVolumeGal, 0.01)
        assertEquals(1.7, repo.findById("fluval_407")!!.externalWaterVolumeGal, 0.01)
        assertEquals(3.5, repo.findById("fluval_fx4")!!.externalWaterVolumeGal, 0.01)
        assertEquals(5.0, repo.findById("fluval_fx6")!!.externalWaterVolumeGal, 0.01)
        assertEquals(0.25, repo.findById("aquaclear_20")!!.externalWaterVolumeGal, 0.01)
        assertEquals(0.5, repo.findById("aquaclear_50")!!.externalWaterVolumeGal, 0.01)
        assertEquals(1.0, repo.findById("aquaclear_110")!!.externalWaterVolumeGal, 0.01)
        assertEquals(0.85, repo.findById("seachem_tidal_75")!!.externalWaterVolumeGal, 0.01)
        assertEquals(0.0, repo.findById("coop_sponge_medium")!!.externalWaterVolumeGal, 0.01)
        assertEquals(0.0, repo.findById("generic_ugf_55")!!.externalWaterVolumeGal, 0.01)
        all.filter { it.filterType == FilterType.SPONGE || it.filterType == FilterType.UNDERGRAVEL }
            .forEach { internal ->
                assertEquals("${internal.id} internal filter should add 0 gal", 0.0, internal.externalWaterVolumeGal, 0.001)
            }
    }

    @Test
    fun fluval307On75GallonTankFlagsUnderFilteredWithExactTurnoverAndWarning() {
        val fluval307 = TankFiltrationEntity(
            id = 1L,
            tankId = tank75.id,
            filterType = FilterType.CANISTER,
            label = "Fluval 307",
            enabled = true,
            catalogId = "fluval_307",
            loadedGph = 206.0,
            emptyGph = 303.0,
            maxGal = 70.0,
            bioScore = 6.5,
            mediaBaskets = 3,
            wattage = 16.0,
            hasMechanical = true,
            hasBiological = true,
            hasChemical = true,
            externalWaterVolumeGal = 1.3
        )

        val breakdown = BioloadCalculator.calculate(tank75, stock(20), listOf(fluval307))
        assertEquals(FiltrationStatus.UNDER_FILTERED, breakdown.filtrationStatus)
        assertEquals(206.0, breakdown.totalLoadedGph, 0.1)
        // Effective volume = (75 * 0.90) + 1.3 = 68.8 gal; 206 / 68.8 = 2.994 -> rounded 3.0x
        assertEquals(68.8, breakdown.effectiveVolumeGallons, 0.05)
        assertEquals(1.3, breakdown.externalFilterWaterGallons, 0.01)
        assertEquals(3.0, breakdown.turnoverRate, 0.05)
        assertEquals(3.0, breakdown.targetTurnoverRate, 0.01)
        assertEquals(70.0, breakdown.combinedRatedMaxGal, 0.1)
        assertNotNull(breakdown.filtrationWarningSummary)
        assertTrue(breakdown.filtrationWarningSummary!!.contains("70 gal"))
        assertTrue(breakdown.filtrationWarningSummary.contains("3.0x real turnover"))
        assertFalse(
            "3.0x meets the 3.0x+ turnover target and should not report low turnover",
            breakdown.filtrationWarningSummary.contains("target 3.0x+")
        )
    }

    @Test
    fun fluvalFx4On75GallonTankIsHighFlowWithExternalVolume() {
        val fx4 = TankFiltrationEntity(
            id = 2L,
            tankId = tank75.id,
            filterType = FilterType.CANISTER,
            label = "Fluval FX4",
            enabled = true,
            catalogId = "fluval_fx4",
            loadedGph = 450.0,
            emptyGph = 700.0,
            maxGal = 250.0,
            bioScore = 9.4,
            mediaBaskets = 2,
            wattage = 30.0,
            hasMechanical = true,
            hasBiological = true,
            hasChemical = true,
            externalWaterVolumeGal = 3.5
        )

        val breakdown = BioloadCalculator.calculate(tank75, stock(20), listOf(fx4))
        assertEquals(FiltrationStatus.HIGH_FLOW, breakdown.filtrationStatus)
        assertNull(breakdown.filtrationWarningSummary)
        // Effective volume = 67.5 + 3.5 = 71.0 gal; 450 / 71.0 = 6.338 -> 6.3x
        assertEquals(71.0, breakdown.effectiveVolumeGallons, 0.05)
        assertEquals(3.5, breakdown.externalFilterWaterGallons, 0.01)
        assertEquals(6.3, breakdown.turnoverRate, 0.05)
    }

    @Test
    fun externalFilterWaterVolumeAddsToEffectiveGallonsWithoutIncreasingSwimSpace() {
        val noFilter = BioloadCalculator.calculate(tank75, stock(20), emptyList())
        val fluval407 = TankFiltrationEntity(
            id = 10L,
            tankId = tank75.id,
            filterType = FilterType.CANISTER,
            label = "Fluval 407",
            enabled = true,
            catalogId = "fluval_407",
            loadedGph = 245.0,
            emptyGph = 383.0,
            maxGal = 100.0,
            bioScore = 7.6,
            mediaBaskets = 4,
            wattage = 23.0,
            hasMechanical = true,
            hasBiological = true,
            hasChemical = true,
            externalWaterVolumeGal = 1.7
        )
        val disabledFx6 = fluval407.copy(
            id = 11L,
            label = "Disabled FX6",
            enabled = false,
            loadedGph = 563.0,
            externalWaterVolumeGal = 5.0
        )
        val sponge = TankFiltrationEntity(
            id = 12L,
            tankId = tank75.id,
            filterType = FilterType.SPONGE,
            label = "Sponge",
            enabled = true,
            loadedGph = 52.0,
            maxGal = 40.0,
            externalWaterVolumeGal = 0.0
        )

        val with407 = BioloadCalculator.calculate(tank75, stock(20), listOf(fluval407, disabledFx6, sponge))
        assertEquals(69.2, with407.effectiveVolumeGallons, 0.05)
        assertEquals(1.7, with407.externalFilterWaterGallons, 0.01)
        assertEquals(noFilter.fishLoadPercent, with407.fishLoadPercent, 0.01f)
        // (245 + 52) / 69.2 = 4.29 -> 4.3x
        assertEquals(4.3, with407.turnoverRate, 0.05)
        assertEquals(FiltrationStatus.OPTIMAL, with407.filtrationStatus)
    }

    @Test
    fun turnoverThresholdsClassifyAllFourTiersAccurately() {
        fun calcForGph(loadedGph: Double) = BioloadCalculator.calculate(
            tank = tank75,
            stockItems = stock(15),
            filtrations = listOf(
                TankFiltrationEntity(
                    id = 99L,
                    tankId = tank75.id,
                    filterType = FilterType.CANISTER,
                    label = "Test Filter",
                    enabled = true,
                    loadedGph = loadedGph,
                    maxGal = 150.0,
                    bioScore = 7.0,
                    hasMechanical = true,
                    hasBiological = true,
                    hasChemical = false,
                    externalWaterVolumeGal = 0.0
                )
            )
        )

        // Effective volume = 67.5 gal
        val under = calcForGph(195.0) // 2.89 -> 2.9x (< 3.0x)
        assertEquals(FiltrationStatus.UNDER_FILTERED, under.filtrationStatus)
        assertEquals(2.9, under.turnoverRate, 0.05)
        assertNotNull(under.filtrationWarningSummary)
        assertTrue(under.filtrationWarningSummary!!.contains("2.9x real turnover (target 3.0x+)"))

        val adequateLow = calcForGph(203.0) // 3.01 -> 3.0x
        assertEquals(FiltrationStatus.ADEQUATE, adequateLow.filtrationStatus)
        assertEquals(3.0, adequateLow.turnoverRate, 0.05)
        assertNull(adequateLow.filtrationWarningSummary)

        val adequateHigh = calcForGph(263.0) // 3.90 -> 3.9x
        assertEquals(FiltrationStatus.ADEQUATE, adequateHigh.filtrationStatus)
        assertEquals(3.9, adequateHigh.turnoverRate, 0.05)
        assertNull(adequateHigh.filtrationWarningSummary)

        val optimalLow = calcForGph(270.0) // 4.00 -> 4.0x
        assertEquals(FiltrationStatus.OPTIMAL, optimalLow.filtrationStatus)
        assertEquals(4.0, optimalLow.turnoverRate, 0.05)
        assertNull(optimalLow.filtrationWarningSummary)

        val optimalHigh = calcForGph(405.0) // 6.00 -> 6.0x
        assertEquals(FiltrationStatus.OPTIMAL, optimalHigh.filtrationStatus)
        assertEquals(6.0, optimalHigh.turnoverRate, 0.05)
        assertNull(optimalHigh.filtrationWarningSummary)

        val highFlow = calcForGph(415.0) // 6.15 -> 6.1x
        assertEquals(FiltrationStatus.HIGH_FLOW, highFlow.filtrationStatus)
        assertEquals(6.1, highFlow.turnoverRate, 0.05)
        assertNull(highFlow.filtrationWarningSummary)
    }

    @Test
    fun mediaStageTogglesAffectFiltrationOffsetAndStatus() {
        val baseFilter = TankFiltrationEntity(
            id = 3L,
            tankId = tank75.id,
            filterType = FilterType.CANISTER,
            label = "Custom Canister",
            enabled = true,
            catalogId = FilterCatalogItem.CUSTOM_ID,
            loadedGph = 320.0,
            maxGal = 100.0,
            bioScore = 7.0,
            hasMechanical = true,
            hasBiological = true,
            hasChemical = true
        )

        val allStages = BioloadCalculator.calculate(tank75, stock(25), listOf(baseFilter))
        val noChem = BioloadCalculator.calculate(tank75, stock(25), listOf(baseFilter.copy(hasChemical = false)))
        val noBio = BioloadCalculator.calculate(tank75, stock(25), listOf(baseFilter.copy(hasBiological = false)))
        val noStages = BioloadCalculator.calculate(
            tank75,
            stock(25),
            listOf(baseFilter.copy(hasMechanical = false, hasBiological = false, hasChemical = false))
        )

        assertTrue(allStages.filtrationOffsetPercent > noChem.filtrationOffsetPercent)
        assertTrue(noChem.filtrationOffsetPercent > noBio.filtrationOffsetPercent)
        assertEquals(FiltrationStatus.UNDER_FILTERED, noBio.filtrationStatus)
        assertTrue(noBio.filtrationWarningSummary!!.contains("No biological media"))
        assertEquals(0.0f, noStages.filtrationOffsetPercent, 0.01f)
    }

    @Test
    fun liveSnapshotDetectsDifferencesAndClearsWhenReverted() {
        val initialFilters = listOf(
            TankFiltrationEntity(
                id = 1L,
                tankId = tank75.id,
                filterType = FilterType.CANISTER,
                label = "Fluval 307",
                enabled = true,
                catalogId = "fluval_307",
                loadedGph = 206.0,
                maxGal = 70.0,
                hasMechanical = true,
                hasBiological = true,
                hasChemical = false
            )
        )
        val initialStock = stock(10)
        val snapshot = TankLiveSnapshot.from(tank75, initialFilters, initialStock)

        assertFalse(snapshot.differsFrom(tank75, initialFilters, initialStock))
        assertTrue(snapshot.differsFrom(tank75.copy(hasCo2 = true), initialFilters, initialStock))
        assertFalse(snapshot.differsFrom(tank75.copy(hasCo2 = true).copy(hasCo2 = false), initialFilters, initialStock))

        val toggledChem = listOf(initialFilters.first().copy(hasChemical = true))
        assertTrue(snapshot.differsFrom(tank75, toggledChem, initialStock))
        assertFalse(snapshot.differsFrom(tank75, toggledChem.map { it.copy(hasChemical = false) }, initialStock))

        val changedStock = listOf(
            initialStock.first().copy(stock = initialStock.first().stock.copy(quantity = 12))
        )
        assertTrue(snapshot.differsFrom(tank75, initialFilters, changedStock))

        val extraTempFilter = initialFilters + TankFiltrationEntity(
            id = -1L,
            tankId = tank75.id,
            filterType = FilterType.SPONGE,
            label = "Temp Sponge",
            loadedGph = 34.0
        )
        assertTrue(snapshot.differsFrom(tank75, extraTempFilter, initialStock))
        assertFalse(snapshot.differsFrom(tank75, extraTempFilter.filterNot { it.id == -1L }, initialStock))

        val changedExternalVol = listOf(initialFilters.first().copy(externalWaterVolumeGal = 1.3))
        assertTrue(snapshot.differsFrom(tank75, changedExternalVol, initialStock))

        // Different DB id with identical specs counts as unchanged
        val sameSpecDifferentId = listOf(initialFilters.first().copy(id = 99L))
        assertFalse(snapshot.differsFrom(tank75, sameSpecDifferentId, initialStock))
    }
}
