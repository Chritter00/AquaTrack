package com.chrittershomelab.aquarium.domain

import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.BioloadStatus
import com.chrittershomelab.aquarium.domain.model.FilterMediaRating
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.FiltrationStatus
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.TankProfile
import com.chrittershomelab.aquarium.domain.model.WaterType
import com.chrittershomelab.aquarium.domain.model.classifyTankProfile
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Computes tank physical stocking (grossStockingPct / fishLoadPercent) using footprint surface area,
 * effective displaced volume, and species metabolic load, then delegates filtration, plant offset,
 * multiplicative compounding, and bar slicing to [BioloadMathEngine] (Math Spec v2).
 */
object BioloadCalculator {

    private const val CUBIC_INCHES_PER_GALLON = 231.0
    private const val BASELINE_SURFACE_SQ_IN_PER_GALLON = 17.0
    private const val SUBSTRATE_HARDSCAPE_DISPLACEMENT = 0.90
    private const val CAPACITY_POINTS_PER_EFFECTIVE_GALLON = 3.0

    private const val STAGE_WEIGHT_BIOLOGICAL = 0.55
    private const val STAGE_WEIGHT_MECHANICAL = 0.30
    private const val STAGE_WEIGHT_CHEMICAL = 0.15
    private const val ALL_THREE_STAGES_SYNERGY_BONUS = 0.05

    const val MIN_TURNOVER_TARGET = BioloadMathConfig.UNDER_FILTERED_THRESHOLD
    const val OPTIMAL_TURNOVER_MIN = 4.0
    const val OPTIMAL_TURNOVER_MAX = 6.0

    private val STACK_WEIGHTS = doubleArrayOf(1.0, 0.55, 0.30, 0.15)

    fun calculate(
        tank: TankEntity,
        stockItems: List<TankStockWithSpecies>,
        filtrations: List<TankFiltrationEntity> = emptyList(),
        chemicalMedia: List<ChemicalMediaInput> = emptyList(),
        plantDensityPreset: PlantDensityPreset? = null
    ): BioloadBreakdown {
        val length = tank.lengthIn.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val width = tank.widthIn.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val height = tank.heightIn.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val geometricGallons = if (length > 0.0 && width > 0.0 && height > 0.0) {
            (length * width * height) / CUBIC_INCHES_PER_GALLON
        } else {
            0.0
        }
        val nominalGallons = when {
            tank.gallons.isFinite() && tank.gallons > 0.0 -> tank.gallons
            geometricGallons > 0.0 -> geometricGallons
            else -> 0.0
        }

        // Fail-safe edge case: tankVolumeGal <= 0.0 or invalid returns zeroed defaults.
        if (nominalGallons <= 0.0) {
            return BioloadBreakdown(
                fishLoadPercent = 0f,
                plantOffsetPercent = 0f,
                filtrationOffsetPercent = 0f,
                netBioloadPercent = 0f,
                statusLabel = BioloadStatus.UNSTOCKED.label,
                remainingBufferPercent = 100f,
                footprintAreaSqIn = 0.0,
                effectiveVolumeGallons = 0.0,
                externalFilterWaterGallons = 0.0,
                status = BioloadStatus.UNSTOCKED,
                filtrationStatus = FiltrationStatus.NONE,
                effectiveNitrogenLoadPct = 0.0,
                turnoverTank = 0.0,
                turnoverEffectiveVol = 0.0,
                isUnderFiltered = false,
                trackMaxPct = 100.0
            )
        }

        val footprintAreaSqIn = length * width
        val tankEffectiveVolumeGallons = (nominalGallons * SUBSTRATE_HARDSCAPE_DISPLACEMENT).coerceAtLeast(1.0)
        val areaPerGallon = if (footprintAreaSqIn > 0.0) {
            footprintAreaSqIn / nominalGallons
        } else {
            BASELINE_SURFACE_SQ_IN_PER_GALLON
        }
        val footprintFactor = (areaPerGallon / BASELINE_SURFACE_SQ_IN_PER_GALLON)
            .pow(0.45)
            .coerceIn(0.75, 1.25)

        val waterTypeFactor = when (tank.waterType) {
            WaterType.SALTWATER -> 0.85
            WaterType.BRACKISH -> 0.92
            WaterType.FRESHWATER -> 1.0
        }

        // External filter water adds system dilution/turnover volume without increasing fish swim space.
        val capacityScore = (
            tankEffectiveVolumeGallons *
                CAPACITY_POINTS_PER_EFFECTIVE_GALLON *
                footprintFactor *
                waterTypeFactor
            ).coerceAtLeast(1.0)

        var rawAnimalLoadPoints = 0.0
        val plantInputs = mutableListOf<PlantInput>()
        val advisories = mutableListOf<String>()

        val tankProfile = classifyTankProfile(rawLength = length, rawWidth = width, height = height)
        if (footprintAreaSqIn > 0.0 && (tankProfile == TankProfile.TALL || tankProfile == TankProfile.COLUMN)) {
            advisories += "${tankProfile.displayName} tank profile (${footprintAreaSqIn.roundToInt()} sq in footprint) limits surface gas exchange."
        }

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
                        length > 0.0 &&
                        species.adultSizeIn * 5.0 > length
                    ) {
                        advisories += "${species.commonName} reaches ${species.adultSizeIn}\" and may feel cramped in ${length.roundToInt()}\" tank length."
                    }
                }

                SpeciesCategory.PLANT -> {
                    // Use species export weight based on growth rate and conservative filtrationOffsetScore scaling.
                    val exportWeight = (species.filtrationOffsetScore * 0.25)
                        .coerceAtLeast(0.25) * species.growthRate.offsetMultiplier
                    plantInputs += PlantInput(
                        exportWeight = exportWeight,
                        quantity = qty,
                        healthMultiplier = 1.0
                    )
                }
            }
        }

        // Physical gross stocking is the sole trigger for overstocking status and water-change overrides.
        val grossStockingPct = ((rawAnimalLoadPoints / capacityScore) * 100.0).coerceAtLeast(0.0)
        val fishLoadPercent = grossStockingPct.toFloat()

        val enabledFilters = filtrations.filter { it.enabled }
        val filterInputs = enabledFilters.map { toFilterInput(it) }

        val v2Result = BioloadMathEngine.calculate(
            tankVolumeGal = nominalGallons,
            grossStockingPct = grossStockingPct,
            filters = filterInputs,
            hasCo2Injection = tank.isPlanted && tank.hasCo2,
            plants = plantInputs,
            plantDensityPreset = plantDensityPreset,
            chemicalMedia = chemicalMedia,
            isWalstadMethod = tank.isWalstadMethod
        )

        val targetTurnoverRate = computeTargetTurnoverRate(tank.waterType, fishLoadPercent)
        val combinedRatedMaxGal = enabledFilters.sumOf { (it.maxGal ?: 0.0).coerceAtLeast(0.0) }
        val hasMechanicalCoverage = enabledFilters.any { it.hasMechanical }
        val hasBiologicalCoverage = enabledFilters.any { it.hasBiological }
        val hasChemicalCoverage = enabledFilters.any { it.hasChemical } ||
            chemicalMedia.any { it.isActive && !it.isRechargeOverdue && it.type != ChemicalMediaType.NONE }

        val isUnderRatedVolume = combinedRatedMaxGal > 0.0 && nominalGallons > combinedRatedMaxGal
        val isMissingBioMedia = enabledFilters.isNotEmpty() && !hasBiologicalCoverage
        val roundedTurnoverTank = roundOneDecimalDouble(v2Result.turnoverTank)

        val filtrationStatus = when {
            enabledFilters.isEmpty() -> FiltrationStatus.NONE
            v2Result.isUnderFiltered || isUnderRatedVolume || isMissingBioMedia -> FiltrationStatus.UNDER_FILTERED
            v2Result.turnoverTank < OPTIMAL_TURNOVER_MIN -> FiltrationStatus.ADEQUATE
            v2Result.turnoverTank <= OPTIMAL_TURNOVER_MAX -> FiltrationStatus.OPTIMAL
            else -> FiltrationStatus.HIGH_FLOW
        }

        val filtrationWarningSummary = buildFiltrationWarningSummary(
            status = filtrationStatus,
            fishLoadPercent = fishLoadPercent,
            isUnderRatedVolume = isUnderRatedVolume,
            combinedRatedMaxGal = combinedRatedMaxGal,
            isLowTurnover = v2Result.isUnderFiltered,
            turnoverRate = roundedTurnoverTank,
            targetTurnoverRate = targetTurnoverRate,
            isMissingBioMedia = isMissingBioMedia,
            isWalstadMethod = tank.isWalstadMethod
        )

        if (fishLoadPercent > 0.01f && enabledFilters.isEmpty()) {
            if (!tank.isWalstadMethod) {
                advisories += "No filtration configured yet; add a filter from the catalog or custom specs to track turnover."
            }
        } else {
            if (isMissingBioMedia) {
                advisories += "No active biological media stage — nitrifying capacity is severely reduced."
            }
            if (enabledFilters.isNotEmpty() && !hasMechanicalCoverage) {
                advisories += "No active mechanical media stage — particulates can foul biological media faster."
            }
            if (v2Result.hasOverdueChemicalMedia) {
                advisories += "Chemical media recharge is overdue — bonus offset is paused until replaced or recharged."
            }
        }

        // Physical stocking status (offsets never downgrade an overstocked tank out of OVERSTOCKED).
        val status = when {
            grossStockingPct <= 0.01 -> BioloadStatus.UNSTOCKED
            grossStockingPct > 100.0 -> BioloadStatus.OVERSTOCKED
            v2Result.effectiveNitrogenLoadPct <= 60.0 -> BioloadStatus.OPTIMAL
            v2Result.effectiveNitrogenLoadPct <= 85.0 -> BioloadStatus.MODERATE
            else -> BioloadStatus.ELEVATED
        }

        val remainingBufferPercent = if (grossStockingPct > 100.0 || v2Result.effectiveNitrogenLoadPct > 100.0) {
            0f
        } else {
            (100.0 - v2Result.effectiveNitrogenLoadPct).coerceAtLeast(0.0).toFloat()
        }

        return BioloadBreakdown(
            fishLoadPercent = roundOneDecimal(fishLoadPercent),
            plantOffsetPercent = roundOneDecimal(v2Result.plantOffsetPct.toFloat()),
            filtrationOffsetPercent = roundOneDecimal(v2Result.totalFilterOffsetPct.toFloat()),
            netBioloadPercent = roundOneDecimal(v2Result.effectiveNitrogenLoadPct.toFloat()),
            statusLabel = v2Result.statusBadge,
            remainingBufferPercent = roundOneDecimal(remainingBufferPercent),
            footprintAreaSqIn = roundOneDecimalDouble(footprintAreaSqIn),
            effectiveVolumeGallons = roundTwoDecimalsDouble(v2Result.effectiveVolumeGal),
            externalFilterWaterGallons = roundTwoDecimalsDouble(v2Result.totalCanisterGal),
            status = status,
            advisories = advisories.distinct(),
            totalLoadedGph = roundOneDecimalDouble(v2Result.totalLoadedGph),
            turnoverRate = roundedTurnoverTank,
            targetTurnoverRate = roundOneDecimalDouble(targetTurnoverRate),
            combinedRatedMaxGal = roundOneDecimalDouble(combinedRatedMaxGal),
            hasMechanicalCoverage = hasMechanicalCoverage,
            hasBiologicalCoverage = hasBiologicalCoverage,
            hasChemicalCoverage = hasChemicalCoverage,
            filtrationStatus = filtrationStatus,
            filtrationWarningSummary = filtrationWarningSummary,
            grossStockingPct = grossStockingPct,
            effectiveNitrogenLoadPct = v2Result.effectiveNitrogenLoadPct,
            turnoverTank = v2Result.turnoverTank,
            turnoverEffectiveVol = v2Result.turnoverEffectiveVol,
            isUnderFiltered = v2Result.isUnderFiltered,
            isFlowEstimated = v2Result.isFlowEstimated,
            turnoverCreditPct = v2Result.turnoverCreditPct,
            volumeCreditPct = v2Result.volumeCreditPct,
            baseFilterOffsetPct = v2Result.baseFilterOffsetPct,
            chemicalBonusPct = v2Result.chemicalBonusPct,
            hasOverdueChemicalMedia = v2Result.hasOverdueChemicalMedia,
            rawReductionPct = v2Result.rawReductionPct,
            effectiveReductionPct = v2Result.effectiveReductionPct,
            combinedCapPct = v2Result.combinedCapPct,
            trackMaxPct = v2Result.trackMaxPct,
            filterBarWidthPct = v2Result.filterBarWidthPct,
            plantBarWidthPct = v2Result.plantBarWidthPct,
            walstadBalanceStatus = v2Result.walstadBalanceStatus,
            walstadBalanceMessage = v2Result.walstadBalanceMessage
        )
    }

    /**
     * Bridges a Room [TankFiltrationEntity] to a pure v2 [FilterInput].
     * Uses distinct bio-media volume estimates instead of multiplying raw canister liters by 0.8.
     */
    fun toFilterInput(filter: TankFiltrationEntity): FilterInput {
        val category = FilterCategory.fromFilterTypeName(filter.filterType.name)
        val canisterLiters = if (category.countsExternalVolume) {
            filter.externalWaterVolumeGal.coerceAtLeast(0.0) * BioloadMathConfig.LITERS_PER_US_GAL
        } else {
            0.0
        }
        val bioMediaLiters = estimateBioMediaVolumeLiters(filter)
        val explicitLoaded = filter.loadedGph?.takeIf { it.isFinite() && it > 0.0 }
        val explicitEmpty = filter.emptyGph?.takeIf { it.isFinite() && it > 0.0 }

        return FilterInput(
            category = category,
            loadedCirculationGph = explicitLoaded,
            unloadedPumpGph = if (explicitLoaded == null) explicitEmpty else null,
            canisterVolumeLiters = canisterLiters,
            bioMediaVolumeLiters = bioMediaLiters
        )
    }

    /**
     * Estimates biological media volume in liters for legacy filter entities lacking an explicit
     * bioMediaVolumeLiters column, avoiding conflation with raw canister water volume.
     */
    fun estimateBioMediaVolumeLiters(filter: TankFiltrationEntity): Double {
        if (!filter.hasBiological) return 0.0
        return when (filter.catalogId?.lowercase()) {
            "fluval_107" -> 1.5
            "fluval_207" -> 2.1
            "fluval_307" -> 3.1
            "fluval_407" -> 4.2
            "fluval_fx2" -> 3.9
            "fluval_fx4" -> 3.9
            "fluval_fx6" -> 5.9
            else -> {
                val baseFromBaskets = when (filter.filterType) {
                    FilterType.SPONGE -> 0.5
                    FilterType.UNDERGRAVEL -> 1.0
                    FilterType.HOB -> 0.8 * filter.mediaBaskets.coerceAtLeast(1)
                    FilterType.CANISTER -> 1.05 * filter.mediaBaskets.coerceAtLeast(1)
                    FilterType.SUMP -> 4.0 * filter.mediaBaskets.coerceAtLeast(1)
                    FilterType.MULTI_STACKED -> 1.5 * filter.mediaBaskets.coerceAtLeast(1)
                }
                baseFromBaskets * filter.mediaRating.multiplier
            }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun computeTargetTurnoverRate(waterType: WaterType, fishLoadPercent: Float): Double {
        return MIN_TURNOVER_TARGET
    }

    fun resolvedExternalWaterVolumeGal(filter: TankFiltrationEntity): Double {
        val category = FilterCategory.fromFilterTypeName(filter.filterType.name)
        return if (category.countsExternalVolume) filter.externalWaterVolumeGal.coerceAtLeast(0.0) else 0.0
    }

    fun resolvedLoadedGph(filter: TankFiltrationEntity): Double {
        val explicit = filter.loadedGph
        if (explicit != null && explicit.isFinite() && explicit > 0.0) return explicit
        val empty = filter.emptyGph
        if (empty != null && empty.isFinite() && empty > 0.0) {
            return empty * BioloadMathConfig.UNLOADED_TO_LOADED_FACTOR
        }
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
        isMissingBioMedia: Boolean,
        isWalstadMethod: Boolean
    ): String? {
        return when (status) {
            FiltrationStatus.NONE -> {
                if (fishLoadPercent > 0.01f && !isWalstadMethod) "No active filtration configured" else null
            }

            FiltrationStatus.UNDER_FILTERED -> {
                val parts = mutableListOf<String>()
                if (isLowTurnover) {
                    parts += "Under-Filtered (<3x) • ${roundOneDecimalDouble(turnoverRate)}x turnover"
                } else {
                    parts += "${roundOneDecimalDouble(turnoverRate)}x turnover (target ${roundOneDecimalDouble(targetTurnoverRate)}x+)"
                }
                if (isUnderRatedVolume) {
                    parts += "Rated up to ${formatWholeOrOne(combinedRatedMaxGal)} gal"
                }
                if (isMissingBioMedia) {
                    parts += "No biological media active"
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

    fun formatVolume(gallons: Double, volumeUnit: VolumeUnit = VolumeUnit.GALLONS): String {
        return when (volumeUnit) {
            VolumeUnit.GALLONS -> "${formatVolumeGal(gallons)} gal"
            VolumeUnit.LITERS -> "${"%.1f".format(volumeUnit.fromGallons(gallons))} L"
        }
    }

    private fun formatWholeOrOne(value: Double): String {
        val rounded = roundOneDecimalDouble(value)
        return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else "%.1f".format(rounded)
    }

    /**
     * Identifies the legacy auto-seeded placeholder HOB filter (no catalog ID, no explicit GPH/specs)
     * that older builds injected when creating a new tank. User-picked catalog models and custom
     * filters with explicit specs always return false.
     */
    fun isLegacyPlaceholderFilter(filter: TankFiltrationEntity): Boolean {
        val label = filter.label.trim()
        val isPlaceholderLabel = label.isEmpty() ||
            label.equals(FilterType.HOB.displayName, ignoreCase = true) ||
            label.equals(FilterType.HOB.shortLabel, ignoreCase = true)
        return filter.catalogId.isNullOrBlank() &&
            filter.filterType == FilterType.HOB &&
            filter.mediaRating == FilterMediaRating.STANDARD &&
            filter.loadedGph == null &&
            filter.emptyGph == null &&
            filter.maxGal == null &&
            filter.bioScore == null &&
            filter.wattage == null &&
            filter.mediaBaskets == 1 &&
            filter.hasMechanical &&
            filter.hasBiological &&
            !filter.hasChemical &&
            filter.externalWaterVolumeGal == 0.0 &&
            isPlaceholderLabel
    }

    /**
     * When Walstad Method is enabled on a tank, removes filters if and only if the tank contains
     * exclusively legacy auto-seeded placeholder filters. User-configured filters and non-Walstad
     * tanks are always preserved intact.
     */
    fun stripLegacyPlaceholderFiltersForWalstad(
        isWalstadMethod: Boolean,
        filtrations: List<TankFiltrationEntity>
    ): List<TankFiltrationEntity> {
        if (!isWalstadMethod || filtrations.isEmpty()) return filtrations
        return if (filtrations.all(::isLegacyPlaceholderFilter)) emptyList() else filtrations
    }

    private fun roundOneDecimal(value: Float): Float = (value * 10f).roundToInt() / 10f
    private fun roundOneDecimalDouble(value: Double): Double = (value * 10.0).roundToInt() / 10.0
    private fun roundTwoDecimalsDouble(value: Double): Double = (value * 100.0).roundToInt() / 100.0
}
