package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.domain.BioloadMathConfig
import com.chrittershomelab.aquarium.domain.BioloadMathEngine
import com.chrittershomelab.aquarium.domain.BioloadResult
import com.chrittershomelab.aquarium.domain.ChemicalMediaInput
import com.chrittershomelab.aquarium.domain.ChemicalMediaType
import com.chrittershomelab.aquarium.domain.FilterCategory
import com.chrittershomelab.aquarium.domain.FilterInput
import com.chrittershomelab.aquarium.domain.BioloadColorTier
import com.chrittershomelab.aquarium.domain.PlantDensityPreset
import com.chrittershomelab.aquarium.domain.PlantInput
import com.chrittershomelab.aquarium.domain.WalstadBalanceStatus
import com.chrittershomelab.aquarium.domain.resolveBioloadVisualState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BioloadMathEngineTest {

    private val tol = 0.15

    private fun assertBarSumInvariant(result: BioloadResult) {
        val barSum = result.effectiveNitrogenLoadPct + result.filterBarWidthPct + result.plantBarWidthPct
        assertEquals(
            "Bar sum ($barSum) must equal grossStockingPct (${result.grossStockingPct})",
            result.grossStockingPct,
            barSum,
            0.01
        )
        assertFalse(result.effectiveNitrogenLoadPct.isNaN())
        assertFalse(result.effectiveNitrogenLoadPct.isInfinite())
        assertFalse(result.turnoverTank.isNaN())
        assertFalse(result.turnoverTank.isInfinite())
    }

    @Test
    fun fixture1_fluval307Warning() {
        val result = BioloadMathEngine.calculate(
            tankVolumeGal = 75.0,
            grossStockingPct = 104.0,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.CANISTER,
                    loadedCirculationGph = 206.0,
                    canisterVolumeLiters = 4.92,
                    bioMediaVolumeLiters = 3.1
                )
            ),
            hasCo2Injection = false,
            plantDensityPreset = PlantDensityPreset.NONE
        )

        assertEquals(2.75, result.turnoverTank, tol)
        assertTrue(result.isUnderFiltered)
        assertEquals(17.1, result.totalFilterOffsetPct, tol)
        assertEquals(0.0, result.plantOffsetPct, tol)
        assertEquals(86.3, result.effectiveNitrogenLoadPct, tol)
        assertEquals("Overstocked · High Load", result.statusBadge)
        assertEquals("Under-Filtered (<3x)", result.underFilteredWarning)
        assertBarSumInvariant(result)
    }

    @Test
    fun fixture2_fluval407PlusJungle() {
        val result = BioloadMathEngine.calculate(
            tankVolumeGal = 75.0,
            grossStockingPct = 104.0,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.CANISTER,
                    loadedCirculationGph = 245.0,
                    canisterVolumeLiters = 6.44,
                    bioMediaVolumeLiters = 4.2
                )
            ),
            hasCo2Injection = false,
            plantDensityPreset = PlantDensityPreset.JUNGLE
        )

        assertEquals(3.27, result.turnoverTank, tol)
        assertFalse(result.isUnderFiltered)
        assertEquals(21.5, result.totalFilterOffsetPct, tol)
        assertEquals(22.0, result.plantOffsetPct, tol)
        assertEquals(63.7, result.effectiveNitrogenLoadPct, tol)
        assertEquals(63.67, result.effectiveNitrogenLoadPct, tol)
        assertEquals(19.94, result.filterBarWidthPct, tol)
        assertEquals(20.39, result.plantBarWidthPct, tol)
        assertEquals("Overstocked · Buffered", result.statusBadge)
        assertEquals(110.0, result.trackMaxPct, 0.01)
        assertBarSumInvariant(result)
    }

    @Test
    fun fixture3_fluval407PlusPurigen() {
        val result = BioloadMathEngine.calculate(
            tankVolumeGal = 75.0,
            grossStockingPct = 104.0,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.CANISTER,
                    loadedCirculationGph = 245.0,
                    canisterVolumeLiters = 6.44,
                    bioMediaVolumeLiters = 4.2,
                    chemicalMedia = listOf(
                        ChemicalMediaInput(ChemicalMediaType.PURIGEN, isActive = true, isRechargeOverdue = false)
                    )
                )
            ),
            hasCo2Injection = false,
            plants = listOf(
                // Raw points giving ~12.6% low-tech Mode A offset:
                // 25 * (1 - exp(-d/2)) = 12.6 => d ≈ 1.402 => rawPoints ≈ 10.52 for 75g
                PlantInput(exportWeight = 1.0, quantity = 10, healthMultiplier = 1.052)
            )
        )

        assertEquals(3.27, result.turnoverTank, tol)
        assertFalse(result.isUnderFiltered)
        assertEquals(25.0, result.totalFilterOffsetPct, tol)
        assertEquals(3.5, result.chemicalBonusPct, 0.01)
        assertEquals(12.6, result.plantOffsetPct, tol)
        assertEquals(68.2, result.effectiveNitrogenLoadPct, tol)
        assertEquals("Overstocked · Buffered", result.statusBadge)
        assertBarSumInvariant(result)
    }

    @Test
    fun fixture4_fluvalFx2PlusModerate() {
        val result = BioloadMathEngine.calculate(
            tankVolumeGal = 75.0,
            grossStockingPct = 104.0,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.CANISTER,
                    loadedCirculationGph = 343.0,
                    canisterVolumeLiters = 7.57,
                    bioMediaVolumeLiters = 3.9
                )
            ),
            hasCo2Injection = false,
            plantDensityPreset = PlantDensityPreset.MODERATE
        )

        assertEquals(4.57, result.turnoverTank, tol)
        assertFalse(result.isUnderFiltered)
        assertEquals(25.4, result.totalFilterOffsetPct, tol)
        assertEquals(10.0, result.plantOffsetPct, tol)
        assertEquals(69.9, result.effectiveNitrogenLoadPct, tol)
        assertEquals("Overstocked · Buffered", result.statusBadge)
        assertBarSumInvariant(result)
    }

    @Test
    fun fixture5_fluvalFx6On250g() {
        val result = BioloadMathEngine.calculate(
            tankVolumeGal = 250.0,
            grossStockingPct = 100.0,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.CANISTER,
                    loadedCirculationGph = 563.0,
                    canisterVolumeLiters = 18.93,
                    bioMediaVolumeLiters = 5.9
                )
            ),
            hasCo2Injection = false,
            plantDensityPreset = PlantDensityPreset.NONE
        )

        assertEquals(2.25, result.turnoverTank, tol)
        assertTrue(result.isUnderFiltered)
        assertEquals(12.1, result.totalFilterOffsetPct, tol)
        assertEquals(0.0, result.plantOffsetPct, tol)
        assertEquals(87.9, result.effectiveNitrogenLoadPct, tol)
        assertEquals("Under-Filtered (<3x)", result.underFilteredWarning)
        assertBarSumInvariant(result)
    }

    @Test
    fun fixture6_sump40gStressTest() {
        val result = BioloadMathEngine.calculate(
            tankVolumeGal = 75.0,
            grossStockingPct = 104.0,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.SUMP,
                    loadedCirculationGph = 600.0,
                    canisterVolumeLiters = 40.0 * BioloadMathConfig.LITERS_PER_US_GAL,
                    bioMediaVolumeLiters = 10.0
                )
            ),
            hasCo2Injection = false,
            plants = listOf(
                // Very high plant density should cap at 25.0% low-tech
                PlantInput(exportWeight = 5.0, quantity = 50, healthMultiplier = 1.0)
            )
        )

        assertEquals(8.00, result.turnoverTank, tol)
        assertFalse(result.isUnderFiltered)
        assertEquals(30.0, result.totalFilterOffsetPct, tol)
        assertEquals(25.0, result.plantOffsetPct, tol)
        assertEquals(54.6, result.effectiveNitrogenLoadPct, tol)
        assertEquals("Overstocked · Buffered", result.statusBadge)
        assertBarSumInvariant(result)
    }

    @Test
    fun zeroOrInvalidTankVolumeReturnsZeroedDefaults() {
        for (vol in listOf(0.0, -10.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            val result = BioloadMathEngine.calculate(
                tankVolumeGal = vol,
                grossStockingPct = 104.0,
                filters = listOf(
                    FilterInput(FilterCategory.CANISTER, loadedCirculationGph = 245.0, bioMediaVolumeLiters = 4.2)
                )
            )
            assertEquals(0.0, result.effectiveNitrogenLoadPct, 0.001)
            assertEquals(0.0, result.turnoverTank, 0.001)
            assertEquals(0.0, result.totalFilterOffsetPct, 0.001)
            assertFalse(result.isUnderFiltered)
            assertBarSumInvariant(result)
        }
    }

    @Test
    fun overdueChemicalMediaGatesBonusToZero() {
        val result = BioloadMathEngine.calculate(
            tankVolumeGal = 75.0,
            grossStockingPct = 100.0,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.CANISTER,
                    loadedCirculationGph = 245.0,
                    bioMediaVolumeLiters = 4.2,
                    chemicalMedia = listOf(
                        ChemicalMediaInput(ChemicalMediaType.PURIGEN, isActive = true, isRechargeOverdue = true),
                        ChemicalMediaInput(ChemicalMediaType.NITRATE_RESIN, isActive = true, isRechargeOverdue = true)
                    )
                )
            )
        )
        assertEquals(0.0, result.chemicalBonusPct, 0.001)
        assertTrue(result.hasOverdueChemicalMedia)
        assertBarSumInvariant(result)
    }

    @Test
    fun chemicalMediaBonusIsCappedAtFivePercent() {
        val result = BioloadMathEngine.calculate(
            tankVolumeGal = 75.0,
            grossStockingPct = 100.0,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.CANISTER,
                    loadedCirculationGph = 245.0,
                    bioMediaVolumeLiters = 4.2,
                    chemicalMedia = listOf(
                        ChemicalMediaInput(ChemicalMediaType.PURIGEN, isActive = true),
                        ChemicalMediaInput(ChemicalMediaType.NITRATE_RESIN, isActive = true),
                        ChemicalMediaInput(ChemicalMediaType.ACTIVATED_CARBON, isActive = true)
                    )
                )
            )
        )
        assertEquals(BioloadMathConfig.CHEMICAL_MEDIA_BONUS_CAP, result.chemicalBonusPct, 0.001)
        assertBarSumInvariant(result)
    }

    @Test
    fun combinedReductionCapsApplyForLowTechAndHighTech() {
        val lowTech = BioloadMathEngine.calculate(
            tankVolumeGal = 75.0,
            grossStockingPct = 100.0,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.SUMP,
                    loadedCirculationGph = 700.0,
                    bioMediaVolumeLiters = 20.0,
                    chemicalMedia = listOf(
                        ChemicalMediaInput(ChemicalMediaType.PURIGEN, isActive = true),
                        ChemicalMediaInput(ChemicalMediaType.NITRATE_RESIN, isActive = true)
                    )
                )
            ),
            hasCo2Injection = false,
            plants = listOf(PlantInput(exportWeight = 10.0, quantity = 50))
        )
        // raw = 1 - (1 - 0.35)*(1 - 0.25) = 51.25% -> capped at 50.0%
        assertEquals(50.0, lowTech.effectiveReductionPct, 0.01)
        assertEquals(50.0, lowTech.effectiveNitrogenLoadPct, 0.01)
        assertBarSumInvariant(lowTech)

        val highTech = BioloadMathEngine.calculate(
            tankVolumeGal = 75.0,
            grossStockingPct = 100.0,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.SUMP,
                    loadedCirculationGph = 700.0,
                    bioMediaVolumeLiters = 20.0,
                    chemicalMedia = listOf(
                        ChemicalMediaInput(ChemicalMediaType.PURIGEN, isActive = true),
                        ChemicalMediaInput(ChemicalMediaType.NITRATE_RESIN, isActive = true)
                    )
                )
            ),
            hasCo2Injection = true,
            plants = listOf(PlantInput(exportWeight = 10.0, quantity = 50))
        )
        // raw = 1 - (1 - 0.35)*(1 - 0.40) = 61.0% -> capped at 60.0%
        assertEquals(60.0, highTech.effectiveReductionPct, 0.01)
        assertEquals(40.0, highTech.effectiveNitrogenLoadPct, 0.01)
        assertBarSumInvariant(highTech)
    }

    @Test
    fun unloadedPumpGphUsesEstimateFactor() {
        val result = BioloadMathEngine.calculate(
            tankVolumeGal = 50.0,
            grossStockingPct = 80.0,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.HOB,
                    loadedCirculationGph = null,
                    unloadedPumpGph = 300.0,
                    bioMediaVolumeLiters = 1.0
                )
            )
        )
        assertTrue(result.isFlowEstimated)
        assertEquals(210.0, result.totalLoadedGph, 0.01)
        assertEquals(4.2, result.turnoverTank, 0.01)
        assertBarSumInvariant(result)
    }

    @Test
    fun walstadMethodSuppressesUnder3xWarningAndRaisesPlantCap() {
        val heavyPlants = listOf(PlantInput(exportWeight = 5.0, quantity = 20))
        val standard = BioloadMathEngine.calculate(
            tankVolumeGal = 20.0,
            grossStockingPct = 100.0,
            filters = emptyList(),
            hasCo2Injection = false,
            plants = heavyPlants,
            isWalstadMethod = false
        )
        val walstad = BioloadMathEngine.calculate(
            tankVolumeGal = 20.0,
            grossStockingPct = 100.0,
            filters = emptyList(),
            hasCo2Injection = false,
            plants = heavyPlants,
            isWalstadMethod = true
        )

        assertTrue(standard.isUnderFiltered)
        assertEquals("Under-Filtered (<3x)", standard.underFilteredWarning)
        assertEquals(BioloadMathConfig.PLANT_CAP_LOW_TECH, standard.plantOffsetPct, 0.01)

        assertFalse(walstad.isUnderFiltered)
        assertNull(walstad.underFilteredWarning)
        assertEquals(BioloadMathConfig.PLANT_CAP_WALSTAD, walstad.plantOffsetPct, 0.01)
        assertEquals(BioloadMathConfig.COMBINED_REDUCTION_CAP_WALSTAD, walstad.combinedCapPct, 0.01)
        assertTrue(walstad.effectiveNitrogenLoadPct < standard.effectiveNitrogenLoadPct)
        assertBarSumInvariant(walstad)
    }

    @Test
    fun walstadMethodWithNoPlantsStillFlagsFullBioload() {
        val walstadNoPlants = BioloadMathEngine.calculate(
            tankVolumeGal = 20.0,
            grossStockingPct = 120.0,
            filters = emptyList(),
            hasCo2Injection = false,
            plants = emptyList(),
            isWalstadMethod = true
        )
        assertFalse(walstadNoPlants.isUnderFiltered)
        assertNull(walstadNoPlants.underFilteredWarning)
        assertEquals(0.0, walstadNoPlants.plantOffsetPct, 0.001)
        assertEquals(120.0, walstadNoPlants.effectiveNitrogenLoadPct, 0.001)
        assertEquals("Overstocked · High Load", walstadNoPlants.statusBadge)
        assertEquals(WalstadBalanceStatus.OUT_OF_SYNC_OVERSTOCKED, walstadNoPlants.walstadBalanceStatus)
        assertNotNull(walstadNoPlants.walstadBalanceMessage)
        assertBarSumInvariant(walstadNoPlants)
    }

    @Test
    fun walstadBalanceCheck_evaluatesAllFourStates() {
        // 51.9% gross, -50.0% plant offset, 0% filter -> BALANCED
        assertEquals(
            WalstadBalanceStatus.BALANCED,
            BioloadMathEngine.evaluateWalstadBalance(
                grossStockingPct = 51.9,
                plantOffsetPct = 50.0,
                hasFilter = false
            )
        )

        // 85% gross, -50% plant offset -> OUT_OF_SYNC_OVERSTOCKED (regardless of plant offset or filter)
        assertEquals(
            WalstadBalanceStatus.OUT_OF_SYNC_OVERSTOCKED,
            BioloadMathEngine.evaluateWalstadBalance(
                grossStockingPct = 85.0,
                plantOffsetPct = 50.0,
                hasFilter = false
            )
        )
        assertEquals(
            WalstadBalanceStatus.OUT_OF_SYNC_OVERSTOCKED,
            BioloadMathEngine.evaluateWalstadBalance(
                grossStockingPct = 85.0,
                plantOffsetPct = 50.0,
                hasFilter = true
            )
        )

        // 45% gross, -20% plant offset -> OUT_OF_SYNC_UNDERPLANTED
        assertEquals(
            WalstadBalanceStatus.OUT_OF_SYNC_UNDERPLANTED,
            BioloadMathEngine.evaluateWalstadBalance(
                grossStockingPct = 45.0,
                plantOffsetPct = 20.0,
                hasFilter = false
            )
        )

        // 65% gross, -50% plant offset, no filter -> WATCH_OXYGEN
        assertEquals(
            WalstadBalanceStatus.WATCH_OXYGEN,
            BioloadMathEngine.evaluateWalstadBalance(
                grossStockingPct = 65.0,
                plantOffsetPct = 50.0,
                hasFilter = false
            )
        )
        // Same stocking & plant offset with a filter -> BALANCED
        assertEquals(
            WalstadBalanceStatus.BALANCED,
            BioloadMathEngine.evaluateWalstadBalance(
                grossStockingPct = 65.0,
                plantOffsetPct = 50.0,
                hasFilter = true
            )
        )
    }

    @Test
    fun walstadBalanceCheck_endToEndCalculateAndNonWalstadNull() {
        val heavyPlants = listOf(PlantInput(exportWeight = 5.0, quantity = 20))
        val lightPlants = listOf(PlantInput(exportWeight = 1.0, quantity = 1))

        val balanced = BioloadMathEngine.calculate(
            tankVolumeGal = 20.0,
            grossStockingPct = 51.9,
            filters = emptyList(),
            plants = heavyPlants,
            isWalstadMethod = true
        )
        assertEquals(50.0, balanced.plantOffsetPct, 0.01)
        assertEquals(WalstadBalanceStatus.BALANCED, balanced.walstadBalanceStatus)
        assertEquals("Walstad Mode: Balanced", balanced.walstadBalanceMessage)

        val watchOxygen = BioloadMathEngine.calculate(
            tankVolumeGal = 20.0,
            grossStockingPct = 65.0,
            filters = emptyList(),
            plants = heavyPlants,
            isWalstadMethod = true
        )
        assertEquals(WalstadBalanceStatus.WATCH_OXYGEN, watchOxygen.walstadBalanceStatus)
        assertTrue(watchOxygen.walstadBalanceMessage!!.contains("oxygen", ignoreCase = true))

        val underplanted = BioloadMathEngine.calculate(
            tankVolumeGal = 20.0,
            grossStockingPct = 45.0,
            filters = emptyList(),
            plants = lightPlants,
            isWalstadMethod = true
        )
        assertTrue(underplanted.plantOffsetPct < 35.0)
        assertEquals(WalstadBalanceStatus.OUT_OF_SYNC_UNDERPLANTED, underplanted.walstadBalanceStatus)

        val overstocked = BioloadMathEngine.calculate(
            tankVolumeGal = 20.0,
            grossStockingPct = 85.0,
            filters = emptyList(),
            plants = heavyPlants,
            isWalstadMethod = true
        )
        assertEquals(WalstadBalanceStatus.OUT_OF_SYNC_OVERSTOCKED, overstocked.walstadBalanceStatus)

        val nonWalstad = BioloadMathEngine.calculate(
            tankVolumeGal = 20.0,
            grossStockingPct = 85.0,
            filters = emptyList(),
            plants = heavyPlants,
            isWalstadMethod = false
        )
        assertNull(nonWalstad.walstadBalanceStatus)
        assertNull(nonWalstad.walstadBalanceMessage)
    }

    @Test
    fun resolveBioloadVisualState_doesNotDisplayBalancedWhenWalstadOutOfSync() {
        val overstockedVisual = resolveBioloadVisualState(
            netPct = 42.5,
            grossPct = 85.0,
            effectiveReductionPct = 50.0,
            isExperiencedAcknowledged = false,
            walstadBalanceStatus = WalstadBalanceStatus.OUT_OF_SYNC_OVERSTOCKED
        )
        assertNotEquals("Balanced", overstockedVisual.statusLabel)
        assertEquals("Out of Sync", overstockedVisual.statusLabel)
        assertEquals(BioloadColorTier.DANGER, overstockedVisual.colorTier)

        val underplantedVisual = resolveBioloadVisualState(
            netPct = 36.0,
            grossPct = 45.0,
            effectiveReductionPct = 20.0,
            isExperiencedAcknowledged = false,
            walstadBalanceStatus = WalstadBalanceStatus.OUT_OF_SYNC_UNDERPLANTED
        )
        assertNotEquals("Balanced", underplantedVisual.statusLabel)
        assertEquals("Out of Sync", underplantedVisual.statusLabel)
        assertEquals(BioloadColorTier.DANGER, underplantedVisual.colorTier)

        val balancedVisual = resolveBioloadVisualState(
            netPct = 25.95,
            grossPct = 51.9,
            effectiveReductionPct = 50.0,
            isExperiencedAcknowledged = false,
            walstadBalanceStatus = WalstadBalanceStatus.BALANCED
        )
        assertEquals("Balanced", balancedVisual.statusLabel)
        assertEquals(BioloadColorTier.OPTIMAL, balancedVisual.colorTier)
    }
}
