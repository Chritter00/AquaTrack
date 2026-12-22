package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.domain.BioloadColorTier
import com.chrittershomelab.aquarium.domain.BioloadMathEngine
import com.chrittershomelab.aquarium.domain.FilterCategory
import com.chrittershomelab.aquarium.domain.FilterInput
import com.chrittershomelab.aquarium.domain.OverstockingCoverageEvaluator
import com.chrittershomelab.aquarium.domain.PlantDensityPreset
import com.chrittershomelab.aquarium.domain.TankBioloadBannerState
import com.chrittershomelab.aquarium.domain.dismissWaterChangeBanner
import com.chrittershomelab.aquarium.domain.resolveBioloadBannerVisibility
import com.chrittershomelab.aquarium.domain.resolveBioloadVisualState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BioloadVisualStateTest {

    @Test
    fun net74_99_gross80_ackFalse_isTealBalancedWithHeadroom() {
        val state = resolveBioloadVisualState(
            netPct = 74.99,
            grossPct = 80.0,
            effectiveReductionPct = 6.26,
            isExperiencedAcknowledged = false
        )
        assertEquals("#2DD4BF", state.accentHex)
        assertEquals(BioloadColorTier.OPTIMAL, state.colorTier)
        assertEquals("Balanced", state.statusLabel)
        assertFalse(state.isNetOverloaded)
        assertFalse(state.isPhysicallyOverstocked)
        assertEquals(25.01, state.remainingStockingHeadroomPct, 0.01)
        assertFalse(state.subtitleText.contains("filter buffer", ignoreCase = true))
        assertFalse(state.subtitleText.contains("headroom", ignoreCase = true))
        assertFalse(state.subtitleText.contains("left to go", ignoreCase = true))
    }

    @Test
    fun net75_0_gross90_ackFalse_isAmberModeratelyStocked() {
        val state = resolveBioloadVisualState(
            netPct = 75.0,
            grossPct = 90.0,
            effectiveReductionPct = 16.67,
            isExperiencedAcknowledged = false
        )
        assertEquals("#F59E0B", state.accentHex)
        assertEquals(BioloadColorTier.CAUTION, state.colorTier)
        assertEquals("Moderately Stocked", state.statusLabel)
        assertFalse(state.isNetOverloaded)
    }

    @Test
    fun net94_99_gross98_ackFalse_isAmberModeratelyStocked() {
        val state = resolveBioloadVisualState(
            netPct = 94.99,
            grossPct = 98.0,
            effectiveReductionPct = 3.07,
            isExperiencedAcknowledged = false
        )
        assertEquals("#F59E0B", state.accentHex)
        assertEquals(BioloadColorTier.CAUTION, state.colorTier)
        assertEquals("Moderately Stocked", state.statusLabel)
        assertFalse(state.isNetOverloaded)
    }

    @Test
    fun net95_0_gross99_ackFalse_isDeepOrangeNearCapacity() {
        val state = resolveBioloadVisualState(
            netPct = 95.0,
            grossPct = 99.0,
            effectiveReductionPct = 4.04,
            isExperiencedAcknowledged = false
        )
        assertEquals("#F5690B", state.accentHex)
        assertEquals(BioloadColorTier.HIGH, state.colorTier)
        assertEquals("Near Capacity", state.statusLabel)
        assertFalse(state.isNetOverloaded)
    }

    @Test
    fun net100_0_gross100_ackFalse_isDeepOrangeNearCapacityNotRed() {
        val state = resolveBioloadVisualState(
            netPct = 100.0,
            grossPct = 100.0,
            effectiveReductionPct = 0.0,
            isExperiencedAcknowledged = false
        )
        assertEquals("#F5690B", state.accentHex)
        assertEquals(BioloadColorTier.HIGH, state.colorTier)
        assertEquals("Near Capacity", state.statusLabel)
        assertFalse(state.isNetOverloaded)
    }

    @Test
    fun net100_1_gross130_ackFalse_isCriticalRedOverLimit() {
        val state = resolveBioloadVisualState(
            netPct = 100.1,
            grossPct = 130.0,
            effectiveReductionPct = 23.0,
            isExperiencedAcknowledged = false
        )
        assertEquals("#DC2626", state.accentHex)
        assertEquals(BioloadColorTier.DANGER, state.colorTier)
        assertEquals("Overstocked · Over Limit", state.statusLabel)
        assertTrue(state.isNetOverloaded)
        assertTrue(state.isPhysicallyOverstocked)
        assertEquals(0.0, state.remainingStockingHeadroomPct, 0.001)
    }

    @Test
    fun net100_1_gross130_ackTrue_isDeepOrangeAcknowledged() {
        val state = resolveBioloadVisualState(
            netPct = 100.1,
            grossPct = 130.0,
            effectiveReductionPct = 23.0,
            isExperiencedAcknowledged = true
        )
        assertEquals("#F5690B", state.accentHex)
        assertEquals(BioloadColorTier.HIGH, state.colorTier)
        assertEquals("Overstocked · Acknowledged", state.statusLabel)
        assertTrue(state.isNetOverloaded)
        assertTrue(state.isPhysicallyOverstocked)
        assertEquals(0.0, state.remainingStockingHeadroomPct, 0.001)
    }

    @Test
    fun myTankFixture_gross144_9_plant16_filter21_5() {
        val result = BioloadMathEngine.calculate(
            tankVolumeGal = 75.0,
            grossStockingPct = 144.9,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.CANISTER,
                    loadedCirculationGph = 245.0,
                    canisterVolumeLiters = 6.44,
                    bioMediaVolumeLiters = 4.2
                )
            ),
            hasCo2Injection = true,
            plantDensityPreset = PlantDensityPreset.MODERATE // 16.0% high-tech
        )
        assertEquals(21.5, result.totalFilterOffsetPct, 0.15)
        assertEquals(16.0, result.plantOffsetPct, 0.01)
        assertEquals(34.1, result.effectiveReductionPct, 0.15)
        assertEquals(95.5, result.effectiveNitrogenLoadPct, 0.15)

        val state = resolveBioloadVisualState(
            netPct = result.effectiveNitrogenLoadPct,
            grossPct = result.grossStockingPct,
            effectiveReductionPct = result.effectiveReductionPct,
            isExperiencedAcknowledged = false,
            plantBarWidthPct = result.plantBarWidthPct,
            filterBarWidthPct = result.filterBarWidthPct,
            trackMaxPct = result.trackMaxPct
        )
        assertEquals("#F5690B", state.accentHex)
        assertEquals("High Density · Near Limit", state.statusLabel)
        assertFalse(state.isNetOverloaded)
        assertTrue(state.isPhysicallyOverstocked)
        assertEquals(0.0, state.remainingStockingHeadroomPct, 0.001)
        assertEquals(150.0, state.barSegments.trackMaxPct, 0.01)
        assertFalse(state.subtitleText.contains("5% filter buffer", ignoreCase = true))
        assertFalse(state.subtitleText.contains("headroom", ignoreCase = true))
        assertFalse(state.subtitleText.contains("left to go", ignoreCase = true))
        assertTrue(state.secondaryClarityText?.contains("pts under 100% net waste limit") == true)
    }

    @Test
    fun video0022Fixture_gross100_9_plant16_filter21_5() {
        val result = BioloadMathEngine.calculate(
            tankVolumeGal = 75.0,
            grossStockingPct = 100.9,
            filters = listOf(
                FilterInput(
                    category = FilterCategory.CANISTER,
                    loadedCirculationGph = 245.0,
                    canisterVolumeLiters = 6.44,
                    bioMediaVolumeLiters = 4.2
                )
            ),
            hasCo2Injection = true,
            plantDensityPreset = PlantDensityPreset.MODERATE // 16.0% high-tech
        )
        assertEquals(66.6, result.effectiveNitrogenLoadPct, 0.15)

        val state = resolveBioloadVisualState(
            netPct = result.effectiveNitrogenLoadPct,
            grossPct = result.grossStockingPct,
            effectiveReductionPct = result.effectiveReductionPct,
            isExperiencedAcknowledged = false,
            plantBarWidthPct = result.plantBarWidthPct,
            filterBarWidthPct = result.filterBarWidthPct,
            trackMaxPct = result.trackMaxPct
        )
        assertEquals("#2DD4BF", state.accentHex)
        assertEquals("High Density · Buffered", state.statusLabel)
        assertFalse(state.isNetOverloaded)
        assertTrue(state.isPhysicallyOverstocked)
        assertEquals(0.0, state.remainingStockingHeadroomPct, 0.001)
        assertEquals(110.0, state.barSegments.trackMaxPct, 0.01)
        assertFalse(state.subtitleText.contains("33% filter buffer", ignoreCase = true))
        assertFalse(state.subtitleText.contains("headroom", ignoreCase = true))
        assertFalse(state.subtitleText.contains("left to go", ignoreCase = true))
    }

    @Test
    fun bannerDismissStoresTierIndependentlyOfSettingsExperiencedKeeperFlag() {
        val initial = TankBioloadBannerState(waterChangeBannerDismissedForTier = null)
        val afterDismiss = dismissWaterChangeBanner(initial, currentTier = "TIER_2")
        assertEquals("TIER_2", afterDismiss.waterChangeBannerDismissedForTier)

        // When Settings experienced-keeper flag is OFF, net > 100% stays critical red.
        val state = resolveBioloadVisualState(
            netPct = 108.5,
            grossPct = 135.0,
            effectiveReductionPct = 19.6,
            isExperiencedAcknowledged = false
        )
        assertEquals("#DC2626", state.accentHex)
        assertEquals("Overstocked · Over Limit", state.statusLabel)
    }

    @Test
    fun barSegmentsStayNonNegativeAndSumWithinUnitInterval() {
        val under = resolveBioloadVisualState(
            netPct = 60.0,
            grossPct = 85.0,
            effectiveReductionPct = 29.4,
            isExperiencedAcknowledged = false,
            plantBarWidthPct = 10.0,
            filterBarWidthPct = 15.0,
            trackMaxPct = 100.0
        ).barSegments
        assertTrue(under.netFraction >= 0f)
        assertTrue(under.plantFraction >= 0f)
        assertTrue(under.filterFraction >= 0f)
        assertTrue(under.netFraction + under.plantFraction + under.filterFraction <= 1.0001f)
        assertEquals(1.0f, under.capMarkerFraction, 0.001f)

        val overNet = resolveBioloadVisualState(
            netPct = 112.0,
            grossPct = 130.0,
            effectiveReductionPct = 13.8,
            isExperiencedAcknowledged = false,
            plantBarWidthPct = 8.0,
            filterBarWidthPct = 10.0,
            trackMaxPct = 100.0 // intentionally too low to confirm clamping safeguards
        ).barSegments
        assertTrue(overNet.trackMaxPct >= 130.0)
        assertTrue(overNet.netFraction >= 0f)
        assertTrue(overNet.plantFraction >= 0f)
        assertTrue(overNet.filterFraction >= 0f)
        assertTrue(overNet.netFraction + overNet.plantFraction + overNet.filterFraction <= 1.0001f)
        assertTrue("Net > 100% must extend past the 100% tick marker", overNet.netFraction > overNet.capMarkerFraction)
    }

    @Test
    fun net106_8_mirrorsSettingsToggleForColorAndBadge() {
        val settingsOff = resolveBioloadVisualState(
            netPct = 106.8,
            grossPct = 144.9,
            effectiveReductionPct = 26.3,
            isExperiencedAcknowledged = false
        )
        assertEquals("#DC2626", settingsOff.accentHex)
        assertEquals(BioloadColorTier.DANGER, settingsOff.colorTier)
        assertEquals("Overstocked · Over Limit", settingsOff.statusLabel)
        assertTrue(settingsOff.isNetOverloaded)

        val settingsOn = resolveBioloadVisualState(
            netPct = 106.8,
            grossPct = 144.9,
            effectiveReductionPct = 26.3,
            isExperiencedAcknowledged = true
        )
        assertEquals("#F5690B", settingsOn.accentHex)
        assertEquals(BioloadColorTier.HIGH, settingsOn.colorTier)
        assertEquals("Overstocked · Acknowledged", settingsOn.statusLabel)
        assertTrue(settingsOn.isNetOverloaded)
    }

    @Test
    fun bannerVisibility_balancedUnderLimits_hidesBanner() {
        val visualState = resolveBioloadVisualState(
            netPct = 72.0,
            grossPct = 85.0,
            effectiveReductionPct = 15.3,
            isExperiencedAcknowledged = false
        )
        val visOff = resolveBioloadBannerVisibility(
            visualState = visualState,
            hasTipMessage = true,
            isTipDismissed = false
        )
        assertFalse(visOff.showBanner)
        assertFalse(visOff.showTipRow)

        val ackState = resolveBioloadVisualState(
            netPct = 72.0,
            grossPct = 85.0,
            effectiveReductionPct = 15.3,
            isExperiencedAcknowledged = true
        )
        val visOn = resolveBioloadBannerVisibility(
            visualState = ackState,
            hasTipMessage = true,
            isTipDismissed = false
        )
        assertFalse(visOn.showBanner)
        assertFalse(visOn.showTipRow)
    }

    @Test
    fun bannerVisibility_myTank144_9Gross95_5Net_showsAdvisoryTipOnly() {
        val visualState = resolveBioloadVisualState(
            netPct = 95.5,
            grossPct = 144.9,
            effectiveReductionPct = 34.1,
            isExperiencedAcknowledged = false
        )
        val vis = resolveBioloadBannerVisibility(
            visualState = visualState,
            hasTipMessage = true,
            isTipDismissed = false
        )
        assertEquals("#F5690B", visualState.accentHex)
        assertTrue(vis.showBanner)
        assertTrue(vis.showTipRow)

        val visDismissed = resolveBioloadBannerVisibility(
            visualState = visualState,
            hasTipMessage = true,
            isTipDismissed = true
        )
        assertFalse(visDismissed.showBanner)
        assertFalse(visDismissed.showTipRow)
    }

    @Test
    fun bannerVisibility_net106_8_tipDismissCollapsesBannerWithoutChangingAccentOrBadge() {
        val visualStateOff = resolveBioloadVisualState(
            netPct = 106.8,
            grossPct = 144.9,
            effectiveReductionPct = 26.3,
            isExperiencedAcknowledged = false
        )
        val beforeDismissOff = resolveBioloadBannerVisibility(
            visualState = visualStateOff,
            hasTipMessage = true,
            isTipDismissed = false
        )
        assertTrue(beforeDismissOff.showBanner)
        assertTrue(beforeDismissOff.showTipRow)

        val afterDismissOff = resolveBioloadBannerVisibility(
            visualState = visualStateOff,
            hasTipMessage = true,
            isTipDismissed = true
        )
        assertFalse(afterDismissOff.showBanner)
        assertFalse(afterDismissOff.showTipRow)
        assertEquals("#DC2626", visualStateOff.accentHex)
        assertEquals("Overstocked · Over Limit", visualStateOff.statusLabel)

        val visualStateOn = resolveBioloadVisualState(
            netPct = 106.8,
            grossPct = 144.9,
            effectiveReductionPct = 26.3,
            isExperiencedAcknowledged = true
        )
        val beforeDismissOn = resolveBioloadBannerVisibility(
            visualState = visualStateOn,
            hasTipMessage = true,
            isTipDismissed = false
        )
        assertTrue(beforeDismissOn.showBanner)
        assertTrue(beforeDismissOn.showTipRow)
        assertEquals("#F5690B", visualStateOn.accentHex)
        assertEquals("Overstocked · Acknowledged", visualStateOn.statusLabel)
    }

    @Test
    fun bannerVisibility_exactNet100Boundary() {
        val at100 = resolveBioloadVisualState(
            netPct = 100.0,
            grossPct = 140.0,
            effectiveReductionPct = 28.6,
            isExperiencedAcknowledged = false
        )
        assertFalse(at100.isNetOverloaded)
        assertEquals("#F5690B", at100.accentHex)

        val over100 = resolveBioloadVisualState(
            netPct = 100.1,
            grossPct = 140.0,
            effectiveReductionPct = 28.5,
            isExperiencedAcknowledged = false
        )
        assertTrue(over100.isNetOverloaded)
        assertEquals("#DC2626", over100.accentHex)
    }

    @Test
    fun bannerVisibility_coverageIsOverstockedShowsTipWhenAvailable() {
        val coverage = OverstockingCoverageEvaluator.evaluate(
            bioloadPercent = 144.9f,
            reminders = emptyList(),
            latestNitratePpm = null,
            maxNitrateTargetPpm = null
        )
        assertTrue(coverage.isOverstocked)

        val visualState = resolveBioloadVisualState(
            netPct = 95.5,
            grossPct = 144.9,
            effectiveReductionPct = 34.1,
            isExperiencedAcknowledged = false
        )
        val vis = resolveBioloadBannerVisibility(
            visualState = visualState,
            hasTipMessage = coverage.standardRecommendationMessage != null,
            isTipDismissed = false
        )
        assertTrue(vis.showBanner)
        assertTrue(vis.showTipRow)
    }
}
