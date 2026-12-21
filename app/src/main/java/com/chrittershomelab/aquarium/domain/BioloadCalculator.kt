package com.chrittershomelab.aquarium.domain

import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.BioloadStatus
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.FiltrationStatus
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.WaterType
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Computes tank bioload capacity using tank footprint surface area, effective displaced volume,
 * species-specific metabolic load, conservative plant nutrient uptake, and capped spec-based
 * filtration adjustments (real loaded GPH turnover, rated capacity, and active media stages).
 */
object BioloadCalculator {

    private const val CUBIC_INCHES_PER_GALLON = 231.0
    private const val BASELINE_SURFACE_SQ_IN_PER_GALLON = 17.0
    private const val SUBSTRATE_HARDSCAPE_DISPLACEMENT = 0.90
    private const val CAPACITY_POINTS_PER_EFFECTIVE_GALLON = 3.0
    private const val PLANT_OFFSET_CONVERSION_SCALE = 35.0
    private const val MAX_PLANT_OFFSET_SHARE_OF_FISH_LOAD = 0.35
    private const val MAX_PLANT_OFFSET_PERCENT = 25.0

    private const val MAX_FILTRATION_OFFSET_SHARE_OF_FISH_LOAD = 0.30
    private const val MAX_FILTRATION_OFFSET_PERCENT = 25.0
    private const val MAX_COMBINED_OFFSET_SHARE_OF_FISH_LOAD = 0.55
    private const val MAX_COMBINED_OFFSET_PERCENT = 42.0

    private const val STAGE_WEIGHT_BIOLOGICAL = 0.55
    private const val STAGE_WEIGHT_MECHANICAL = 0.30
    private const val STAGE_WEIGHT_CHEMICAL = 0.15
    private const val ALL_THREE_STAGES_SYNERGY_BONUS = 0.05

    const val MIN_TURNOVER_TARGET = 3.0
    const val OPTIMAL_TURNOVER_MIN = 4.0
    const val OPTIMAL_TURNOVER_MAX = 6.0
    private const val DEFAULT_FLOW_RATIO_BASELINE = 4.0

    private val STACK_WEIGHTS = doubleArrayOf(1.0, 0.55, 0.30, 0.15)

    fun calculate(
        tank: TankEntity,
        stockItems: List<TankStockWithSpecies>,
        filtrations: List<TankFiltrationEntity> = emptyList()
    ): BioloadBreakdown {
        val length = tank.lengthIn.coerceAtLeast(1.0)
        val width = tank.widthIn.coerceAtLeast(1.0)
        val height = tank.heightIn.coerceAtLeast(1.0)

        val footprintAreaSqIn = length * width
        val geometricGallons = (length * width * height) / CUBIC_INCHES_PER_GALLON
        val nominalGallons = if (tank.gallons > 0.0) tank.gallons else geometricGallons
        val tankEffectiveVolumeGallons = (nominalGallons * SUBSTRATE_HARDSCAPE_DISPLACEMENT).coerceAtLeast(1.0)
        val enabledFilters = filtrations.filter { it.enabled }
        val externalFilterWaterGallons = enabledFilters
            .sumOf { resolvedExternalWaterVolumeGal(it) }
            .coerceAtLeast(0.0)
        val effectiveVolumeGallons = (tankEffectiveVolumeGallons + externalFilterWaterGallons).coerceAtLeast(1.0)

        val areaPerGallon = footprintAreaSqIn / nominalGallons.coerceAtLeast(1.0)
        val footprintFactor = (areaPerGallon / BASELINE_SURFACE_SQ_IN_PER_GALLON)
            .pow(0.45)
            .coerceIn(0.75, 1.25)

        val waterTypeFactor = when (tank.waterType) {
            WaterType.SALTWATER -> 0.85
            WaterType.BRACKISH -> 0.92
            WaterType.FRESHWATER,
            WaterType.PLANTED_FRESHWATER -> 1.0
        }

        // External filter water adds system dilution/turnover volume without increasing fish swim space.
        val capacityScore = (
            tankEffectiveVolumeGallons *
                CAPACITY_POINTS_PER_EFFECTIVE_GALLON *
                footprintFactor *
                waterTypeFactor
            ).coerceAtLeast(1.0)

        var rawAnimalLoadPoints = 0.0
        var rawPlantOffsetPoints = 0.0
        val advisories = mutableListOf<String>()

        if (footprintFactor < 0.90) {
            advisories += "Tall/narrow footprint (${footprintAreaSqIn.roundToInt()} sq in) limits surface gas exchange."
        }

        val co2Multiplier = if (tank.hasCo2) 1.30 else 1.0

        for (item in stockItems) {
            val qty = item.stock.quantity.coerceAtLeast(0)
            if (qty == 0) continue

            val species = item.species
            when (species.category) {
                SpeciesCategory.FISH,
                SpeciesCategory.INVERTEBRATE -> {
                    rawAnimalLoadPoints += animalBioloadPoints(
                        species = species,
                        quantity = qty,
                        sizeStage = item.stock.sizeStage
                    )
                    if (species.category == SpeciesCategory.FISH &&
                        species.adultSizeIn * 5.0 > length
                    ) {
                        advisories += "${species.commonName} reaches ${species.adultSizeIn}\" and may feel cramped in ${length.roundToInt()}\" tank length."
                    }
                }

                SpeciesCategory.PLANT -> {
                    rawPlantOffsetPoints += plantOffsetPoints(
                        species = species,
                        quantity = qty,
                        hasCo2 = tank.hasCo2,
                        co2Multiplier = co2Multiplier
                    )
                }
            }
        }

        val fishLoadPercent = ((rawAnimalLoadPoints / capacityScore) * 100.0).toFloat()
        val uncappedPlantPercent = (rawPlantOffsetPoints / capacityScore) * PLANT_OFFSET_CONVERSION_SCALE

        // Conservative ceiling & floor: plants buffer at most 35% of animal waste (capped at 25 pts)
        // and never drive tank waste negative or erase the need for water changes.
        val maxAllowedPlantOffset = minOf(
            fishLoadPercent.toDouble() * MAX_PLANT_OFFSET_SHARE_OF_FISH_LOAD,
            MAX_PLANT_OFFSET_PERCENT
        )
        val appliedPlantOffsetPercent = minOf(uncappedPlantPercent, maxAllowedPlantOffset)
            .coerceAtLeast(0.0)

        // Real equipment-spec filtration evaluation
        val totalLoadedGph = enabledFilters.sumOf { resolvedLoadedGph(it) }
        val turnoverRate = if (enabledFilters.isEmpty()) 0.0 else totalLoadedGph / effectiveVolumeGallons
        val roundedTurnoverRate = roundOneDecimalDouble(turnoverRate)
        val targetTurnoverRate = computeTargetTurnoverRate(tank.waterType, fishLoadPercent)
        val combinedRatedMaxGal = enabledFilters.sumOf { (it.maxGal ?: 0.0).coerceAtLeast(0.0) }
        val hasMechanicalCoverage = enabledFilters.any { it.hasMechanical }
        val hasBiologicalCoverage = enabledFilters.any { it.hasBiological }
        val hasChemicalCoverage = enabledFilters.any { it.hasChemical }

        val isUnderRatedVolume = combinedRatedMaxGal > 0.0 && nominalGallons > combinedRatedMaxGal
        val isLowTurnover = enabledFilters.isNotEmpty() && roundedTurnoverRate < targetTurnoverRate
        val isMissingBioMedia = enabledFilters.isNotEmpty() && !hasBiologicalCoverage

        val filtrationStatus = when {
            enabledFilters.isEmpty() -> FiltrationStatus.NONE
            isUnderRatedVolume || isLowTurnover || isMissingBioMedia -> FiltrationStatus.UNDER_FILTERED
            roundedTurnoverRate < OPTIMAL_TURNOVER_MIN -> FiltrationStatus.ADEQUATE
            roundedTurnoverRate <= OPTIMAL_TURNOVER_MAX -> FiltrationStatus.OPTIMAL
            else -> FiltrationStatus.HIGH_FLOW
        }

        val filtrationWarningSummary = buildFiltrationWarningSummary(
            status = filtrationStatus,
            fishLoadPercent = fishLoadPercent,
            isUnderRatedVolume = isUnderRatedVolume,
            combinedRatedMaxGal = combinedRatedMaxGal,
            isLowTurnover = isLowTurnover,
            turnoverRate = roundedTurnoverRate,
            targetTurnoverRate = targetTurnoverRate,
            isMissingBioMedia = isMissingBioMedia
        )

        // Filtration offset: diminishing returns across stacked filters, strictly capped so
        // over-filtration cannot zero out waste or justify physical overcrowding.
        val rawFiltrationShare = computeRawFiltrationShare(
            enabledFilters = enabledFilters,
            nominalGallons = nominalGallons,
            effectiveVolumeGallons = effectiveVolumeGallons,
            targetTurnoverRate = DEFAULT_FLOW_RATIO_BASELINE
        )
        val uncappedFiltrationPercent = fishLoadPercent.toDouble() * rawFiltrationShare
        val maxAllowedFiltrationOffset = minOf(
            fishLoadPercent.toDouble() * MAX_FILTRATION_OFFSET_SHARE_OF_FISH_LOAD,
            MAX_FILTRATION_OFFSET_PERCENT
        )
        val maxRemainingForCombinedCap = minOf(
            fishLoadPercent.toDouble() * MAX_COMBINED_OFFSET_SHARE_OF_FISH_LOAD - appliedPlantOffsetPercent,
            MAX_COMBINED_OFFSET_PERCENT - appliedPlantOffsetPercent
        ).coerceAtLeast(0.0)

        val appliedFiltrationOffsetPercent = minOf(
            uncappedFiltrationPercent,
            maxAllowedFiltrationOffset,
            maxRemainingForCombinedCap
        ).coerceAtLeast(0.0)

        if (fishLoadPercent > 0.01f && enabledFilters.isEmpty()) {
            advisories += "No filtration configured yet; add a filter from the catalog or custom specs to track turnover."
        } else {
            if (isMissingBioMedia) {
                advisories += "No active biological media stage — nitrifying capacity is severely reduced."
            }
            if (enabledFilters.isNotEmpty() && !hasMechanicalCoverage) {
                advisories += "No active mechanical media stage — particulates can foul biological media faster."
            }
            if (uncappedFiltrationPercent > appliedFiltrationOffsetPercent + 0.5) {
                advisories += "Filtration offset is capped conservatively (${roundOneDecimal(appliedFiltrationOffsetPercent.toFloat())}%) — filters cannot replace swim space or water changes."
            }
        }

        val netBioloadPercent = (
            fishLoadPercent.toDouble() - appliedPlantOffsetPercent - appliedFiltrationOffsetPercent
            ).coerceAtLeast(0.0).toFloat()
        val remainingBufferPercent = (100f - netBioloadPercent).coerceAtLeast(0f)

        val status = when {
            fishLoadPercent <= 0.01f -> BioloadStatus.UNSTOCKED
            netBioloadPercent <= 60f -> BioloadStatus.OPTIMAL
            netBioloadPercent <= 85f -> BioloadStatus.MODERATE
            netBioloadPercent <= 100f -> BioloadStatus.ELEVATED
            else -> BioloadStatus.OVERSTOCKED
        }

        return BioloadBreakdown(
            fishLoadPercent = roundOneDecimal(fishLoadPercent),
            plantOffsetPercent = roundOneDecimal(appliedPlantOffsetPercent.toFloat()),
            filtrationOffsetPercent = roundOneDecimal(appliedFiltrationOffsetPercent.toFloat()),
            netBioloadPercent = roundOneDecimal(netBioloadPercent),
            statusLabel = status.label,
            remainingBufferPercent = roundOneDecimal(remainingBufferPercent),
            footprintAreaSqIn = roundOneDecimalDouble(footprintAreaSqIn),
            effectiveVolumeGallons = roundTwoDecimalsDouble(effectiveVolumeGallons),
            externalFilterWaterGallons = roundTwoDecimalsDouble(externalFilterWaterGallons),
            status = status,
            advisories = advisories.distinct(),
            totalLoadedGph = roundOneDecimalDouble(totalLoadedGph),
            turnoverRate = roundedTurnoverRate,
            targetTurnoverRate = roundOneDecimalDouble(targetTurnoverRate),
            combinedRatedMaxGal = roundOneDecimalDouble(combinedRatedMaxGal),
            hasMechanicalCoverage = hasMechanicalCoverage,
            hasBiologicalCoverage = hasBiologicalCoverage,
            hasChemicalCoverage = hasChemicalCoverage,
            filtrationStatus = filtrationStatus,
            filtrationWarningSummary = filtrationWarningSummary
        )
    }

    @Suppress("UNUSED_PARAMETER")
    fun computeTargetTurnoverRate(waterType: WaterType, fishLoadPercent: Float): Double {
        return MIN_TURNOVER_TARGET
    }

    fun resolvedExternalWaterVolumeGal(filter: TankFiltrationEntity): Double {
        return filter.externalWaterVolumeGal.coerceAtLeast(0.0)
    }

    fun resolvedLoadedGph(filter: TankFiltrationEntity): Double {
        val explicit = filter.loadedGph
        if (explicit != null && explicit > 0.0) return explicit
        val fallbackBase = when (filter.filterType) {
            FilterType.SPONGE -> 35.0
            FilterType.UNDERGRAVEL -> 55.0
            FilterType.HOB -> 110.0
            FilterType.CANISTER -> 190.0
            FilterType.SUMP -> 320.0
            FilterType.MULTI_STACKED -> 220.0
        }
        return (fallbackBase * filter.mediaRating.multiplier).coerceAtLeast(1.0)
    }

    fun resolvedBioScore(filter: TankFiltrationEntity): Double {
        val explicit = filter.bioScore
        if (explicit != null && explicit > 0.0) return explicit
        val fallbackBase = when (filter.filterType) {
            FilterType.SPONGE -> 2.5
            FilterType.UNDERGRAVEL -> 3.2
            FilterType.HOB -> 4.0
            FilterType.CANISTER -> 6.5
            FilterType.SUMP -> 8.5
            FilterType.MULTI_STACKED -> 6.0
        }
        return (fallbackBase * filter.mediaRating.multiplier).coerceIn(1.0, 10.0)
    }

    fun computeStageModifier(filter: TankFiltrationEntity): Double {
        var mod = 0.0
        if (filter.hasBiological) mod += STAGE_WEIGHT_BIOLOGICAL
        if (filter.hasMechanical) mod += STAGE_WEIGHT_MECHANICAL
        if (filter.hasChemical) mod += STAGE_WEIGHT_CHEMICAL
        if (filter.hasBiological && filter.hasMechanical && filter.hasChemical) {
            mod += ALL_THREE_STAGES_SYNERGY_BONUS
        }
        return mod
    }

    fun computeRawFiltrationShare(
        enabledFilters: List<TankFiltrationEntity>,
        nominalGallons: Double = 40.0,
        effectiveVolumeGallons: Double = 36.0,
        targetTurnoverRate: Double = 4.0
    ): Double {
        if (enabledFilters.isEmpty()) return 0.0
        val safeEffVol = effectiveVolumeGallons.coerceAtLeast(1.0)
        val safeNomGal = nominalGallons.coerceAtLeast(1.0)
        val safeTarget = targetTurnoverRate.coerceAtLeast(1.0)

        val sortedContributions = enabledFilters
            .map { filter ->
                val stageMod = computeStageModifier(filter)
                if (stageMod <= 0.0) {
                    0.0
                } else {
                    val loadedGph = resolvedLoadedGph(filter)
                    val filterTurnover = loadedGph / safeEffVol
                    val flowRatio = (filterTurnover / safeTarget).coerceIn(0.0, 1.8)
                    val maxGal = filter.maxGal
                    val capRatio = if (maxGal != null && maxGal > 0.0) {
                        (maxGal / safeNomGal).coerceIn(0.25, 1.8)
                    } else {
                        flowRatio
                    }
                    val bioBonus = (resolvedBioScore(filter) / 6.0).coerceIn(0.5, 1.35)
                    (filter.filterType.baseOffsetShare * ((0.55 * flowRatio) + (0.45 * capRatio)) * bioBonus * stageMod)
                        .coerceAtLeast(0.0)
                }
            }
            .sortedDescending()

        var share = 0.0
        sortedContributions.forEachIndexed { index, baseShare ->
            val stackWeight = STACK_WEIGHTS.getOrElse(index) { STACK_WEIGHTS.last() }
            share += baseShare * stackWeight
        }
        return share
    }

    private fun buildFiltrationWarningSummary(
        status: FiltrationStatus,
        fishLoadPercent: Float,
        isUnderRatedVolume: Boolean,
        combinedRatedMaxGal: Double,
        isLowTurnover: Boolean,
        turnoverRate: Double,
        targetTurnoverRate: Double,
        isMissingBioMedia: Boolean
    ): String? {
        return when (status) {
            FiltrationStatus.NONE -> {
                if (fishLoadPercent > 0.01f) "No active filtration configured" else null
            }

            FiltrationStatus.UNDER_FILTERED -> {
                val parts = mutableListOf<String>()
                if (isUnderRatedVolume) {
                    parts += "Rated up to ${formatWholeOrOne(combinedRatedMaxGal)} gal"
                }
                if (isMissingBioMedia) {
                    parts += "No biological media active"
                }
                val turnoverStr = "${roundOneDecimalDouble(turnoverRate)}x real turnover"
                parts += if (isLowTurnover) {
                    "$turnoverStr (target ${roundOneDecimalDouble(targetTurnoverRate)}x+)"
                } else {
                    turnoverStr
                }
                parts.joinToString(" • ")
            }

            FiltrationStatus.ADEQUATE,
            FiltrationStatus.OPTIMAL,
            FiltrationStatus.HIGH_FLOW -> null
        }
    }

    fun animalBioloadPoints(
        species: SpeciesEntity,
        quantity: Int,
        sizeStage: SizeStage
    ): Double {
        val sizeAdjustment = (0.85 + 0.15 * (species.adultSizeIn / 2.0)).coerceIn(0.80, 1.45)
        return species.baseBioloadScore * sizeAdjustment * sizeStage.bioloadFactor * quantity.coerceAtLeast(0)
    }

    fun plantOffsetPoints(
        species: SpeciesEntity,
        quantity: Int,
        hasCo2: Boolean,
        co2Multiplier: Double = if (hasCo2) 1.30 else 1.0
    ): Double {
        return species.filtrationOffsetScore *
            species.growthRate.offsetMultiplier *
            co2Multiplier *
            quantity.coerceAtLeast(0)
    }

    fun formatVolumeGal(value: Double): String {
        val rounded = roundTwoDecimalsDouble(value)
        return when {
            rounded % 1.0 == 0.0 -> rounded.toInt().toString()
            (rounded * 10.0) % 1.0 == 0.0 -> "%.1f".format(rounded)
            else -> "%.2f".format(rounded)
        }
    }

    private fun formatWholeOrOne(value: Double): String {
        val rounded = roundOneDecimalDouble(value)
        return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else "%.1f".format(rounded)
    }

    private fun roundOneDecimal(value: Float): Float = (value * 10f).roundToInt() / 10f
    private fun roundOneDecimalDouble(value: Double): Double = (value * 10.0).roundToInt() / 10.0
    private fun roundTwoDecimalsDouble(value: Double): Double = (value * 100.0).roundToInt() / 100.0
}
