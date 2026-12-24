package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.model.BioloadStatus
import com.chrittershomelab.aquarium.domain.model.FilterMediaRating
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.FiltrationStatus
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.TankSizePreset
import com.chrittershomelab.aquarium.domain.model.WaterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BioloadCalculatorTest {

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

    private val pleco = SpeciesEntity(
        id = 2L,
        commonName = "Bristlenose Pleco",
        scientificName = "Ancistrus cirrhosus",
        category = SpeciesCategory.FISH,
        adultSizeIn = 5.0,
        baseBioloadScore = 14.0,
        filtrationOffsetScore = 0.0,
        growthRate = GrowthRate.SLOW
    )

    private val danio = SpeciesEntity(
        id = 3L,
        commonName = "Celestial Pearl Danio",
        scientificName = "Danio margaritatus",
        category = SpeciesCategory.FISH,
        adultSizeIn = 1.0,
        baseBioloadScore = 1.6,
        filtrationOffsetScore = 0.0,
        growthRate = GrowthRate.MEDIUM
    )

    private val hornwort = SpeciesEntity(
        id = 4L,
        commonName = "Hornwort",
        scientificName = "Ceratophyllum demersum",
        category = SpeciesCategory.PLANT,
        adultSizeIn = 16.0,
        baseBioloadScore = 0.0,
        filtrationOffsetScore = 6.0,
        growthRate = GrowthRate.FAST
    )

    private fun stock(species: SpeciesEntity, qty: Int, stage: SizeStage = SizeStage.ADULT) =
        TankStockWithSpecies(
            stock = TankStockEntity(tankId = 1L, speciesId = species.id, quantity = qty, sizeStage = stage),
            species = species
        )

    @Test
    fun footprintChangesEffectiveBioloadEvenAtSameGallonage() {
        val long20 = TankEntity(
            id = 1L,
            name = "20G Long",
            lengthIn = 30.0,
            widthIn = 12.0,
            heightIn = 12.0,
            gallons = 20.0,
            hasCo2 = false,
            waterType = WaterType.FRESHWATER
        )
        val column20 = long20.copy(
            name = "20G Column",
            lengthIn = 14.0,
            widthIn = 14.0,
            heightIn = 24.0
        )

        val longBreakdown = BioloadCalculator.calculate(long20, listOf(stock(neonTetra, 10)))
        val columnBreakdown = BioloadCalculator.calculate(column20, listOf(stock(neonTetra, 10)))

        assertEquals(360.0, longBreakdown.footprintAreaSqIn, 0.1)
        assertEquals(196.0, columnBreakdown.footprintAreaSqIn, 0.1)
        assertTrue(
            "Column tank with smaller footprint should report higher bioload percentage",
            columnBreakdown.netBioloadPercent > longBreakdown.netBioloadPercent
        )
    }

    @Test
    fun rejectsOneInchPerGallonForHeavyBodiedFish() {
        val tank = TankEntity(
            id = 1L,
            name = "20G Long",
            lengthIn = 30.0,
            widthIn = 12.0,
            heightIn = 12.0,
            gallons = 20.0,
            hasCo2 = false,
            waterType = WaterType.FRESHWATER
        )
        val plecoLoad = BioloadCalculator.calculate(tank, listOf(stock(pleco, 1)))
        val danioLoad = BioloadCalculator.calculate(tank, listOf(stock(danio, 5)))

        assertTrue(
            "5-inch pleco (${plecoLoad.fishLoadPercent}%) should outweigh five 1-inch danios (${danioLoad.fishLoadPercent}%)",
            plecoLoad.fishLoadPercent > danioLoad.fishLoadPercent * 1.5f
        )
    }

    @Test
    fun plantsNeverProduceNegativeTankWasteAndAreConservativelyCapped() {
        val lowTech = TankEntity(
            id = 1L,
            name = "Planted 20G",
            lengthIn = 30.0,
            widthIn = 12.0,
            heightIn = 12.0,
            gallons = 20.0,
            hasCo2 = false,
            waterType = WaterType.FRESHWATER,
            isPlanted = true
        )

        val plantsOnly = BioloadCalculator.calculate(lowTech, listOf(stock(hornwort, 20)))
        assertEquals(0.0f, plantsOnly.netBioloadPercent, 0.01f)
        assertTrue(plantsOnly.plantOffsetPercent <= 25.0f)
        assertEquals(0.0f, plantsOnly.filtrationOffsetPercent, 0.01f)
        assertEquals(BioloadStatus.UNSTOCKED, plantsOnly.status)

        val heavyPlantsWithFish = BioloadCalculator.calculate(
            lowTech,
            listOf(stock(neonTetra, 10), stock(hornwort, 30))
        )
        assertTrue(heavyPlantsWithFish.plantOffsetPercent <= 25.0f)
        assertTrue(heavyPlantsWithFish.netBioloadPercent > 0f)
    }

    @Test
    fun co2IncreasesPlantFiltrationOffsetUpToCap() {
        val baseTank = TankEntity(
            id = 1L,
            name = "20G Long",
            lengthIn = 30.0,
            widthIn = 12.0,
            heightIn = 12.0,
            gallons = 20.0,
            hasCo2 = false,
            waterType = WaterType.FRESHWATER,
            isPlanted = true
        )
        val co2Tank = baseTank.copy(hasCo2 = true)

        val stockList = listOf(stock(neonTetra, 12), stock(hornwort, 2))
        val withoutCo2 = BioloadCalculator.calculate(baseTank, stockList)
        val withCo2 = BioloadCalculator.calculate(co2Tank, stockList)

        assertTrue(withCo2.plantOffsetPercent > withoutCo2.plantOffsetPercent)
        assertTrue(withCo2.netBioloadPercent < withoutCo2.netBioloadPercent)
    }

    @Test
    fun co2OffsetDoesNotApplyWhenTankIsNotPlanted() {
        val nonPlantedNoCo2 = TankEntity(
            id = 1L,
            name = "20G Long",
            lengthIn = 30.0,
            widthIn = 12.0,
            heightIn = 12.0,
            gallons = 20.0,
            hasCo2 = false,
            waterType = WaterType.FRESHWATER,
            isPlanted = false
        )
        val nonPlantedWithStaleCo2 = nonPlantedNoCo2.copy(hasCo2 = true)

        val stockList = listOf(stock(neonTetra, 12), stock(hornwort, 2))
        val withoutCo2 = BioloadCalculator.calculate(nonPlantedNoCo2, stockList)
        val withStaleCo2 = BioloadCalculator.calculate(nonPlantedWithStaleCo2, stockList)

        assertEquals(withoutCo2.plantOffsetPercent, withStaleCo2.plantOffsetPercent, 0.001f)
        assertEquals(withoutCo2.netBioloadPercent, withStaleCo2.netBioloadPercent, 0.001f)
    }

    @Test
    fun filtrationTypesAndRatingsAdjustNetBioloadAndCapStackedFilters() {
        val tank = TankEntity(
            id = 1L,
            name = "40B",
            lengthIn = 36.0,
            widthIn = 18.0,
            heightIn = 16.0,
            gallons = 40.0,
            hasCo2 = false,
            waterType = WaterType.FRESHWATER,
            isPlanted = true
        )
        val stockList = listOf(stock(neonTetra, 20), stock(pleco, 2), stock(hornwort, 20))

        val noFilter = BioloadCalculator.calculate(tank, stockList, emptyList())
        val spongeLight = BioloadCalculator.calculate(
            tank,
            stockList,
            listOf(TankFiltrationEntity(tankId = 1L, filterType = FilterType.SPONGE, mediaRating = FilterMediaRating.LIGHT))
        )
        val canisterHeavy = BioloadCalculator.calculate(
            tank,
            stockList,
            listOf(TankFiltrationEntity(tankId = 1L, filterType = FilterType.CANISTER, mediaRating = FilterMediaRating.HEAVY))
        )
        val stackedExtreme = BioloadCalculator.calculate(
            tank,
            stockList,
            listOf(
                TankFiltrationEntity(tankId = 1L, filterType = FilterType.SUMP, mediaRating = FilterMediaRating.VERY_HEAVY),
                TankFiltrationEntity(tankId = 1L, filterType = FilterType.CANISTER, mediaRating = FilterMediaRating.VERY_HEAVY),
                TankFiltrationEntity(tankId = 1L, filterType = FilterType.MULTI_STACKED, mediaRating = FilterMediaRating.VERY_HEAVY),
                TankFiltrationEntity(tankId = 1L, filterType = FilterType.HOB, mediaRating = FilterMediaRating.VERY_HEAVY),
                TankFiltrationEntity(tankId = 1L, filterType = FilterType.UNDERGRAVEL, mediaRating = FilterMediaRating.VERY_HEAVY)
            )
        )

        assertEquals(0f, noFilter.filtrationOffsetPercent, 0.01f)
        assertTrue(spongeLight.filtrationOffsetPercent > 0f)
        assertTrue(canisterHeavy.filtrationOffsetPercent > spongeLight.filtrationOffsetPercent)
        assertTrue(stackedExtreme.filtrationOffsetPercent <= 25.0f)
        assertTrue(stackedExtreme.filtrationOffsetPercent <= stackedExtreme.fishLoadPercent * 0.30f + 0.1f)
        assertTrue(
            stackedExtreme.plantOffsetPercent + stackedExtreme.filtrationOffsetPercent <=
                stackedExtreme.fishLoadPercent * 0.55f + 0.2f
        )
        assertTrue("Stacked filters must never zero out fish waste", stackedExtreme.netBioloadPercent > 0f)
        val expectedBuffer = if (stackedExtreme.fishLoadPercent > 100f || stackedExtreme.netBioloadPercent > 100f) {
            0f
        } else {
            (100f - stackedExtreme.netBioloadPercent).coerceAtLeast(0f)
        }
        assertEquals(
            expectedBuffer,
            stackedExtreme.remainingBufferPercent,
            0.2f
        )
    }

    @Test
    fun tankSizePresetsMatchExpectedDimensionsAndSyncCalculations() {
        assertEquals(10, TankSizePreset.standardPresets.size)
        val preset75 = TankSizePreset.GALLON_75
        assertEquals(48.0, preset75.lengthIn!!, 0.01)
        assertEquals(18.0, preset75.widthIn!!, 0.01)
        assertEquals(21.0, preset75.heightIn!!, 0.01)
        assertEquals(75.0, preset75.gallons!!, 0.01)
        assertEquals(864.0, TankSizePreset.calculateFootprintAreaSqIn(48.0, 18.0), 0.1)

        assertEquals(
            TankSizePreset.GALLON_75,
            TankSizePreset.inferFromDimensions(48.0, 18.0, 21.0, 75.0)
        )
        assertEquals(
            TankSizePreset.RIMLESS_OVERRIDE,
            TankSizePreset.inferFromDimensions(36.0, 18.0, 16.0, 32.0)
        )
        assertEquals(
            TankSizePreset.CUSTOM,
            TankSizePreset.inferFromDimensions(24.0, 14.0, 14.0, TankSizePreset.calculateGallons(24.0, 14.0, 14.0))
        )
    }

    @Test
    fun standardTankWithNoFiltersDefaultsToZeroFiltrationAndReportsWarningWhenStocked() {
        val standardTank = TankEntity(
            id = 10L,
            name = "New 20G Standard",
            lengthIn = 30.0,
            widthIn = 12.0,
            heightIn = 12.0,
            gallons = 20.0,
            hasCo2 = false,
            waterType = WaterType.FRESHWATER,
            isWalstadMethod = false
        )
        val stock = listOf(
            TankStockWithSpecies(
                stock = TankStockEntity(id = 1L, tankId = 10L, speciesId = neonTetra.id, quantity = 6),
                species = neonTetra
            )
        )

        val breakdown = BioloadCalculator.calculate(standardTank, stock)

        assertEquals(FiltrationStatus.NONE, breakdown.filtrationStatus)
        assertEquals(0.0, breakdown.turnoverRate, 0.001)
        assertEquals(0f, breakdown.filtrationOffsetPercent, 0.001f)
        assertEquals("No active filtration configured", breakdown.filtrationWarningSummary)
    }

    @Test
    fun enablingWalstadStripsLegacyPlaceholderFilterAndSuppressesWarnings() {
        val legacyPlaceholder = TankFiltrationEntity(
            id = -1L,
            tankId = 0L,
            filterType = FilterType.HOB,
            mediaRating = FilterMediaRating.STANDARD,
            label = FilterType.HOB.displayName,
            enabled = true
        )
        assertTrue(BioloadCalculator.isLegacyPlaceholderFilter(legacyPlaceholder))

        val stripped = BioloadCalculator.stripLegacyPlaceholderFiltersForWalstad(
            isWalstadMethod = true,
            filtrations = listOf(legacyPlaceholder)
        )
        assertTrue(stripped.isEmpty())

        val walstadTank = TankEntity(
            id = 11L,
            name = "Walstad Bowl",
            lengthIn = 20.0,
            widthIn = 10.0,
            heightIn = 12.0,
            gallons = 10.0,
            hasCo2 = false,
            waterType = WaterType.FRESHWATER,
            isWalstadMethod = true,
            isPlanted = true
        )
        val stock = listOf(
            TankStockWithSpecies(
                stock = TankStockEntity(id = 2L, tankId = 11L, speciesId = neonTetra.id, quantity = 4),
                species = neonTetra
            )
        )

        val breakdown = BioloadCalculator.calculate(walstadTank, stock, stripped)
        assertEquals(FiltrationStatus.NONE, breakdown.filtrationStatus)
        assertEquals(0.0, breakdown.turnoverRate, 0.001)
        assertNull(breakdown.filtrationWarningSummary)
    }

    @Test
    fun userConfiguredFiltersPreservedAcrossWalstadToggle() {
        val catalogHob = TankFiltrationEntity(
            id = 5L,
            tankId = 1L,
            filterType = FilterType.HOB,
            mediaRating = FilterMediaRating.STANDARD,
            label = "AquaClear 50",
            enabled = true,
            catalogId = "aquaclear_50",
            loadedGph = 140.0,
            emptyGph = 200.0,
            maxGal = 50.0,
            bioScore = 4.4,
            mediaBaskets = 1,
            wattage = 6.0,
            hasMechanical = true,
            hasBiological = true,
            hasChemical = false,
            externalWaterVolumeGal = 0.5
        )
        val customFilter = TankFiltrationEntity(
            id = 6L,
            tankId = 1L,
            filterType = FilterType.HOB,
            mediaRating = FilterMediaRating.STANDARD,
            label = "Custom HOB",
            enabled = true,
            catalogId = null,
            loadedGph = 110.0
        )

        assertFalse(BioloadCalculator.isLegacyPlaceholderFilter(catalogHob))
        assertFalse(BioloadCalculator.isLegacyPlaceholderFilter(customFilter))

        val preservedWhenWalstadOn = BioloadCalculator.stripLegacyPlaceholderFiltersForWalstad(
            isWalstadMethod = true,
            filtrations = listOf(catalogHob)
        )
        assertEquals(listOf(catalogHob), preservedWhenWalstadOn)

        val preservedWhenWalstadOff = BioloadCalculator.stripLegacyPlaceholderFiltersForWalstad(
            isWalstadMethod = false,
            filtrations = listOf(catalogHob, customFilter)
        )
        assertEquals(listOf(catalogHob, customFilter), preservedWhenWalstadOff)
    }
}
