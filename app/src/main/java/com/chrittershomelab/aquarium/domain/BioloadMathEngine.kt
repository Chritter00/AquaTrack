package com.chrittershomelab.aquarium.domain

import java.util.Locale
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin configuration constants for the Bioload, Filtration & Plant Offset Math Spec (v2).
 * Zero Android/Compose dependencies so JUnit tests can run directly on the JVM.
 */
object BioloadMathConfig {
    const val LITERS_PER_US_GAL = 3.785411784
    const val UNLOADED_TO_LOADED_FACTOR = 0.70
    const val UNDER_FILTERED_THRESHOLD = 3.0

    const val TURNOVER_CREDIT_MULT = 3.5
    const val TURNOVER_CREDIT_CAP = 18.0
    const val BIOMEDIA_RATIO_MULT = 180.0
    const val BIOMEDIA_CREDIT_CAP = 12.0
    const val BASE_FILTER_OFFSET_CAP = 30.0
    const val CHEMICAL_MEDIA_BONUS_CAP = 5.0
    const val TOTAL_FILTER_OFFSET_CAP = 35.0

    const val PLANT_CAP_LOW_TECH = 25.0
    const val PLANT_CAP_HIGH_TECH = 40.0
    const val PLANT_CAP_WALSTAD = 50.0
    const val PLANT_SATURATION_K = 2.0

    const val COMBINED_REDUCTION_CAP_LOW_TECH = 50.0
    const val COMBINED_REDUCTION_CAP_HIGH_TECH = 60.0
    const val COMBINED_REDUCTION_CAP_WALSTAD = 65.0

    const val BUFFERED_LOAD_THRESHOLD = 85.0
    const val PLANT_TRIM_DISCLAIMER_THRESHOLD = 10.0

    fun resolvePlantCapPct(
        hasCo2Injection: Boolean,
        isWalstadMethod: Boolean
    ): Double = when {
        isWalstadMethod && hasCo2Injection -> max(PLANT_CAP_WALSTAD, PLANT_CAP_HIGH_TECH)
        isWalstadMethod -> PLANT_CAP_WALSTAD
        hasCo2Injection -> PLANT_CAP_HIGH_TECH
        else -> PLANT_CAP_LOW_TECH
    }

    fun resolveCombinedReductionCapPct(
        hasCo2Injection: Boolean,
        isWalstadMethod: Boolean
    ): Double = when {
        isWalstadMethod && hasCo2Injection -> max(COMBINED_REDUCTION_CAP_WALSTAD, COMBINED_REDUCTION_CAP_HIGH_TECH)
        isWalstadMethod -> COMBINED_REDUCTION_CAP_WALSTAD
        hasCo2Injection -> COMBINED_REDUCTION_CAP_HIGH_TECH
        else -> COMBINED_REDUCTION_CAP_LOW_TECH
    }
}

/**
 * v2 filter categories. Legacy types (UNDERGRAVEL, MULTI_STACKED) bridge cleanly via [fromFilterTypeName].
 */
enum class FilterCategory(val countsExternalVolume: Boolean) {
    CANISTER(countsExternalVolume = true),
    SUMP(countsExternalVolume = true),
    HOB(countsExternalVolume = false),
    SPONGE(countsExternalVolume = false),
    INTERNAL(countsExternalVolume = false);

    companion object {
        fun fromFilterTypeName(name: String): FilterCategory = when (name.uppercase()) {
            "CANISTER" -> CANISTER
            "SUMP" -> SUMP
            "HOB" -> HOB
            "SPONGE" -> SPONGE
            "UNDERGRAVEL", "INTERNAL" -> INTERNAL
            "MULTI_STACKED" -> CANISTER
            else -> INTERNAL
        }
    }
}

enum class ChemicalMediaType(val displayName: String, val offsetBonusPct: Double) {
    PURIGEN("Purigen", 3.5),
    NITRATE_RESIN("Nitrate Resin", 4.0),
    ACTIVATED_CARBON("Activated Carbon", 1.0),
    NONE("None", 0.0)
}

data class ChemicalMediaInput(
    val type: ChemicalMediaType,
    val isActive: Boolean = true,
    val isRechargeOverdue: Boolean = false
)

data class FilterInput(
    val category: FilterCategory,
    val loadedCirculationGph: Double? = null,
    val unloadedPumpGph: Double? = null,
    val canisterVolumeLiters: Double = 0.0,
    val bioMediaVolumeLiters: Double = 0.0,
    val chemicalMedia: List<ChemicalMediaInput> = emptyList()
)

data class PlantInput(
    val exportWeight: Double,
    val quantity: Int,
    val healthMultiplier: Double = 1.0
)

/**
 * Mode B fallback preset when tracked plants are unquantified (legacy rows defaulting to qty = 1).
 */
enum class PlantDensityPreset(
    val displayName: String,
    val lowTechOffsetPct: Double,
    val highTechOffsetPct: Double
) {
    NONE("None", 0.0, 0.0),
    LIGHT("Light", 4.0, 7.0),
    MODERATE("Moderate", 10.0, 16.0),
    HEAVY("Heavy", 17.0, 28.0),
    JUNGLE("Jungle", 22.0, 36.0);

    fun offsetFor(hasCo2Injection: Boolean): Double =
        if (hasCo2Injection) highTechOffsetPct else lowTechOffsetPct
}

/**
 * Evaluates whether a Walstad-method tank's gross stocking and plant mass are in sync.
 */
enum class WalstadBalanceStatus(val isOutOfSync: Boolean) {
    BALANCED(isOutOfSync = false),
    WATCH_OXYGEN(isOutOfSync = false),
    OUT_OF_SYNC_UNDERPLANTED(isOutOfSync = true),
    OUT_OF_SYNC_OVERSTOCKED(isOutOfSync = true);

    val message: String
        get() = when (this) {
            BALANCED -> "Walstad Mode: Balanced"
            WATCH_OXYGEN -> "Walstad Watch: Add gentle surface agitation for nighttime oxygen."
            OUT_OF_SYNC_UNDERPLANTED -> "Out of Sync: Plant mass is too low for current gross stocking."
            OUT_OF_SYNC_OVERSTOCKED -> "Out of Sync: Gross stocking exceeds safe no-filter Walstad limits even with heavy planting."
        }
}

data class BioloadResult(
    val tankVolumeGal: Double,
    val effectiveVolumeGal: Double,
    val totalCanisterGal: Double,
    val grossStockingPct: Double,
    val totalLoadedGph: Double,
    val isFlowEstimated: Boolean,
    val turnoverTank: Double,
    val turnoverEffectiveVol: Double,
    val isUnderFiltered: Boolean,
    val turnoverCreditPct: Double,
    val volumeCreditPct: Double,
    val baseFilterOffsetPct: Double,
    val chemicalBonusPct: Double,
    val hasOverdueChemicalMedia: Boolean,
    val totalFilterOffsetPct: Double,
    val plantOffsetPct: Double,
    val rawReductionPct: Double,
    val effectiveReductionPct: Double,
    val combinedCapPct: Double,
    val effectiveNitrogenLoadPct: Double,
    val trackMaxPct: Double,
    val filterBarWidthPct: Double,
    val plantBarWidthPct: Double,
    val statusBadge: String,
    val underFilteredWarning: String?,
    val walstadBalanceStatus: WalstadBalanceStatus? = null,
    val walstadBalanceMessage: String? = null
) {
    companion object {
        fun zero(): BioloadResult = BioloadResult(
            tankVolumeGal = 0.0,
            effectiveVolumeGal = 0.0,
            totalCanisterGal = 0.0,
            grossStockingPct = 0.0,
            totalLoadedGph = 0.0,
            isFlowEstimated = false,
            turnoverTank = 0.0,
            turnoverEffectiveVol = 0.0,
            isUnderFiltered = false,
            turnoverCreditPct = 0.0,
            volumeCreditPct = 0.0,
            baseFilterOffsetPct = 0.0,
            chemicalBonusPct = 0.0,
            hasOverdueChemicalMedia = false,
            totalFilterOffsetPct = 0.0,
            plantOffsetPct = 0.0,
            rawReductionPct = 0.0,
            effectiveReductionPct = 0.0,
            combinedCapPct = BioloadMathConfig.COMBINED_REDUCTION_CAP_LOW_TECH,
            effectiveNitrogenLoadPct = 0.0,
            trackMaxPct = 100.0,
            filterBarWidthPct = 0.0,
            plantBarWidthPct = 0.0,
            statusBadge = "Unstocked",
            underFilteredWarning = null
        )
    }
}

/**
 * Stateless v2 bioload, filtration, and plant-offset calculation engine.
 * Zero Android/Compose dependencies.
 */
object BioloadMathEngine {

    /**
     * Resolves a single filter's loaded circulation GPH and whether it was estimated from unloaded rating.
     */
    fun resolveLoadedGph(filter: FilterInput): Pair<Double, Boolean> {
        val loaded = filter.loadedCirculationGph?.takeIf { it.isFinite() && it > 0.0 }
        if (loaded != null) return loaded to false

        val unloaded = filter.unloadedPumpGph?.takeIf { it.isFinite() && it > 0.0 }
        if (unloaded != null) return (unloaded * BioloadMathConfig.UNLOADED_TO_LOADED_FACTOR) to true

        return 0.0 to false
    }

    /**
     * Mode A plant offset calculation using tracked plant quantities, growth-rate export weights, and health.
     */
    fun calculatePlantOffsetModeA(
        tankVolumeGal: Double,
        plants: List<PlantInput>,
        hasCo2Injection: Boolean,
        isWalstadMethod: Boolean = false
    ): Double {
        if (!tankVolumeGal.isFinite() || tankVolumeGal <= 0.0 || plants.isEmpty()) return 0.0
        val plantCapPct = BioloadMathConfig.resolvePlantCapPct(
            hasCo2Injection = hasCo2Injection,
            isWalstadMethod = isWalstadMethod
        )
        val rawPoints = plants.sumOf { plant ->
            val weight = plant.exportWeight.safeNonNegative()
            val qty = max(0, plant.quantity)
            val health = plant.healthMultiplier.safeNonNegative()
            weight * qty * health
        }
        if (rawPoints <= 0.0) return 0.0
        val densityIndex = rawPoints / (tankVolumeGal / 10.0)
        val exponentialOffset = plantCapPct * (1.0 - exp(-densityIndex / BioloadMathConfig.PLANT_SATURATION_K))
        return min(plantCapPct, exponentialOffset).safeNonNegative()
    }

    /**
     * Calculates the full v2 [BioloadResult] using multiplicative compounding and proportional bar slicing.
     */
    fun calculate(
        tankVolumeGal: Double,
        grossStockingPct: Double,
        filters: List<FilterInput>,
        hasCo2Injection: Boolean = false,
        plants: List<PlantInput> = emptyList(),
        plantDensityPreset: PlantDensityPreset? = null,
        chemicalMedia: List<ChemicalMediaInput> = emptyList(),
        baseStockingLabel: String = defaultStockingLabel(grossStockingPct),
        isWalstadMethod: Boolean = false
    ): BioloadResult {
        if (!tankVolumeGal.isFinite() || tankVolumeGal <= 0.0) {
            return BioloadResult.zero()
        }
        val safeGross = grossStockingPct.safeNonNegative()

        var totalLoadedGph = 0.0
        var isFlowEstimated = false
        var totalCanisterGal = 0.0
        var totalBioMediaLiters = 0.0

        val allChemicalMedia = mutableListOf<ChemicalMediaInput>()
        allChemicalMedia.addAll(chemicalMedia)

        for (filter in filters) {
            val (gph, estimated) = resolveLoadedGph(filter)
            totalLoadedGph += gph.safeNonNegative()
            if (estimated) isFlowEstimated = true

            if (filter.category.countsExternalVolume) {
                totalCanisterGal += filter.canisterVolumeLiters.safeNonNegative() /
                    BioloadMathConfig.LITERS_PER_US_GAL
            }
            totalBioMediaLiters += filter.bioMediaVolumeLiters.safeNonNegative()
            allChemicalMedia.addAll(filter.chemicalMedia)
        }

        val effectiveVolumeGal = tankVolumeGal + totalCanisterGal
        val turnoverTank = (totalLoadedGph / tankVolumeGal).safeNonNegative()
        val turnoverEffectiveVol = if (effectiveVolumeGal > 0.0) {
            (totalLoadedGph / effectiveVolumeGal).safeNonNegative()
        } else {
            0.0
        }
        val isUnderFiltered = !isWalstadMethod && turnoverTank < BioloadMathConfig.UNDER_FILTERED_THRESHOLD

        val turnoverCreditPct = min(
            BioloadMathConfig.TURNOVER_CREDIT_CAP,
            turnoverTank * BioloadMathConfig.TURNOVER_CREDIT_MULT
        )
        val volumeCreditPct = min(
            BioloadMathConfig.BIOMEDIA_CREDIT_CAP,
            (totalBioMediaLiters / tankVolumeGal) * BioloadMathConfig.BIOMEDIA_RATIO_MULT
        )
        val baseFilterOffsetPct = min(
            BioloadMathConfig.BASE_FILTER_OFFSET_CAP,
            turnoverCreditPct + volumeCreditPct
        )

        val hasOverdueChemicalMedia = allChemicalMedia.any {
            it.isActive && it.isRechargeOverdue && it.type != ChemicalMediaType.NONE
        }
        val rawChemicalBonus = allChemicalMedia
            .filter { it.isActive && !it.isRechargeOverdue }
            .sumOf { it.type.offsetBonusPct.safeNonNegative() }
        val chemicalBonusPct = min(BioloadMathConfig.CHEMICAL_MEDIA_BONUS_CAP, rawChemicalBonus)

        val totalFilterOffsetPct = min(
            BioloadMathConfig.TOTAL_FILTER_OFFSET_CAP,
            baseFilterOffsetPct + chemicalBonusPct
        )

        val plantCapPct = BioloadMathConfig.resolvePlantCapPct(
            hasCo2Injection = hasCo2Injection,
            isWalstadMethod = isWalstadMethod
        )
        val plantOffsetPct = when {
            plantDensityPreset != null -> min(plantCapPct, plantDensityPreset.offsetFor(hasCo2Injection))
            else -> calculatePlantOffsetModeA(tankVolumeGal, plants, hasCo2Injection, isWalstadMethod)
        }.safeNonNegative()

        val f = (totalFilterOffsetPct / 100.0).coerceIn(0.0, 1.0)
        val p = (plantOffsetPct / 100.0).coerceIn(0.0, 1.0)
        val rawReductionPct = (1.0 - (1.0 - f) * (1.0 - p)) * 100.0
        val combinedCapPct = BioloadMathConfig.resolveCombinedReductionCapPct(
            hasCo2Injection = hasCo2Injection,
            isWalstadMethod = isWalstadMethod
        )
        val effectiveReductionPct = min(combinedCapPct, rawReductionPct)
        val effectiveNitrogenLoadPct = (safeGross * (1.0 - (effectiveReductionPct / 100.0))).safeNonNegative()

        // Proportional bar slicing so: effectiveNitrogenLoadPct + filterBarWidthPct + plantBarWidthPct == grossStockingPct
        val trackMaxPct = if (safeGross > 100.0) kotlin.math.round(safeGross) else 100.0
        val totalSaved = max(0.0, safeGross - effectiveNitrogenLoadPct)
        val rawSum = totalFilterOffsetPct + plantOffsetPct
        val (filterBarWidthPct, plantBarWidthPct) = if (totalSaved > 0.0 && rawSum > 0.0) {
            val fw = totalSaved * (totalFilterOffsetPct / rawSum)
            val pw = totalSaved * (plantOffsetPct / rawSum)
            fw to pw
        } else {
            0.0 to 0.0
        }

        val statusBadge = when {
            safeGross <= 0.01 -> "Unstocked"
            safeGross > 100.0 && effectiveNitrogenLoadPct <= BioloadMathConfig.BUFFERED_LOAD_THRESHOLD ->
                "Overstocked · Buffered"
            safeGross > 100.0 && effectiveNitrogenLoadPct > BioloadMathConfig.BUFFERED_LOAD_THRESHOLD ->
                "Overstocked · High Load"
            else -> baseStockingLabel
        }

        val underFilteredWarning = if (isUnderFiltered) "Under-Filtered (<3x)" else null
        val walstadBalanceStatus = if (isWalstadMethod) {
            evaluateWalstadBalance(
                grossStockingPct = safeGross,
                plantOffsetPct = plantOffsetPct,
                hasFilter = filters.isNotEmpty()
            )
        } else {
            null
        }
        val walstadBalanceMessage = walstadBalanceStatus?.message

        return BioloadResult(
            tankVolumeGal = tankVolumeGal,
            effectiveVolumeGal = effectiveVolumeGal,
            totalCanisterGal = totalCanisterGal,
            grossStockingPct = safeGross,
            totalLoadedGph = totalLoadedGph,
            isFlowEstimated = isFlowEstimated,
            turnoverTank = turnoverTank,
            turnoverEffectiveVol = turnoverEffectiveVol,
            isUnderFiltered = isUnderFiltered,
            turnoverCreditPct = turnoverCreditPct,
            volumeCreditPct = volumeCreditPct,
            baseFilterOffsetPct = baseFilterOffsetPct,
            chemicalBonusPct = chemicalBonusPct,
            hasOverdueChemicalMedia = hasOverdueChemicalMedia,
            totalFilterOffsetPct = totalFilterOffsetPct,
            plantOffsetPct = plantOffsetPct,
            rawReductionPct = rawReductionPct,
            effectiveReductionPct = effectiveReductionPct,
            combinedCapPct = combinedCapPct,
            effectiveNitrogenLoadPct = effectiveNitrogenLoadPct,
            trackMaxPct = trackMaxPct,
            filterBarWidthPct = filterBarWidthPct,
            plantBarWidthPct = plantBarWidthPct,
            statusBadge = statusBadge,
            underFilteredWarning = underFilteredWarning,
            walstadBalanceStatus = walstadBalanceStatus,
            walstadBalanceMessage = walstadBalanceMessage
        )
    }

    /**
     * Evaluates Walstad balance sync from gross stocking, plant offset, and presence of filtration.
     */
    fun evaluateWalstadBalance(
        grossStockingPct: Double,
        plantOffsetPct: Double,
        hasFilter: Boolean
    ): WalstadBalanceStatus = when {
        grossStockingPct > 80.0 -> WalstadBalanceStatus.OUT_OF_SYNC_OVERSTOCKED
        plantOffsetPct < 35.0 && grossStockingPct > 40.0 -> WalstadBalanceStatus.OUT_OF_SYNC_UNDERPLANTED
        grossStockingPct > 60.0 && !hasFilter -> WalstadBalanceStatus.WATCH_OXYGEN
        else -> WalstadBalanceStatus.BALANCED
    }

    fun defaultStockingLabel(grossStockingPct: Double): String = when {
        !grossStockingPct.isFinite() || grossStockingPct <= 0.01 -> "Unstocked"
        grossStockingPct <= 60.0 -> "Optimal"
        grossStockingPct <= 85.0 -> "Moderate"
        grossStockingPct <= 100.0 -> "Elevated"
        else -> "Overstocked"
    }

    private fun Double.safeNonNegative(): Double = if (this.isFinite() && this > 0.0) this else 0.0
}

/**
 * Single source-of-truth color tier for dynamic net-bioload UI accents.
 */
enum class BioloadColorTier(val hex: String, val argb: Long) {
    OPTIMAL("#2DD4BF", 0xFF2DD4BFL),   // Teal: net < 75.0%
    CAUTION("#F59E0B", 0xFFF59E0BL),   // Amber: 75.0% <= net < 95.0%
    HIGH("#F5690B", 0xFFF5690BL),      // Deep Orange: 95.0% <= net <= 100.0%, or net > 100.0% acknowledged
    DANGER("#DC2626", 0xFFDC2626L);    // Critical Red: net > 100.0%, unacknowledged

    companion object {
        const val PLANT_OFFSET_HEX = "#5CA904"
        const val PLANT_OFFSET_ARGB = 0xFF5CA904L
        const val FILTER_OFFSET_HEX = "#38BDF8"
        const val FILTER_OFFSET_ARGB = 0xFF38BDF8L
    }
}

/**
 * Clamped, normalized [0f..1f] horizontal bar geometry shared by Home and Bioload.
 */
data class BioloadBarSegments(
    val trackMaxPct: Double,
    val netFraction: Float,
    val plantFraction: Float,
    val filterFraction: Float,
    val capMarkerFraction: Float,
    val isOverCap: Boolean
)

/**
 * Per-tank water-change tip dismiss state, kept intentionally decoupled from the global
 * experienced-keeper preference stored in Settings.
 */
data class TankBioloadBannerState(
    val waterChangeBannerDismissedForTier: String? = null
)

fun dismissWaterChangeBanner(
    state: TankBioloadBannerState,
    currentTier: String?
): TankBioloadBannerState = state.copy(waterChangeBannerDismissedForTier = currentTier)

/**
 * Single-source-of-truth visibility state for the overstocking advisory banner,
 * shared by Home, Bioload, and unit tests. Experienced keeper mode is toggled solely in Settings.
 */
data class BioloadBannerVisibility(
    val showBanner: Boolean,
    val showTipRow: Boolean
)

/**
 * Resolves advisory banner visibility solely from [BioloadVisualState] and tip-dismiss state.
 */
fun resolveBioloadBannerVisibility(
    visualState: BioloadVisualState,
    hasTipMessage: Boolean,
    isTipDismissed: Boolean
): BioloadBannerVisibility {
    val applies = visualState.isNetOverloaded || visualState.isPhysicallyOverstocked
    val showTipRow = applies && hasTipMessage && !isTipDismissed
    return BioloadBannerVisibility(
        showBanner = showTipRow,
        showTipRow = showTipRow
    )
}

/**
 * Unified, single-source-of-truth visual state consumed identically by Home ("Tank Bioload")
 * and Bioload ("Net Tank Bioload") screens.
 */
data class BioloadVisualState(
    val colorTier: BioloadColorTier,
    val accentHex: String,
    val accentArgb: Long,
    val statusLabel: String,
    val isNetOverloaded: Boolean,
    val isPhysicallyOverstocked: Boolean,
    val isExperiencedAcknowledged: Boolean,
    val remainingStockingHeadroomPct: Double,
    val headlineLabel: String,
    val subtitleText: String,
    val secondaryClarityText: String?,
    val barSegments: BioloadBarSegments
)

/**
 * Resolves status label, accent color, truthful capacity copy, and bar segments from unrounded
 * Math Spec v2 values so Home and Bioload never contradict each other.
 */
fun resolveBioloadVisualState(
    netPct: Double,
    grossPct: Double,
    effectiveReductionPct: Double,
    isExperiencedAcknowledged: Boolean,
    plantBarWidthPct: Double = 0.0,
    filterBarWidthPct: Double = 0.0,
    trackMaxPct: Double = max(grossPct.safeNonNeg(), netPct.safeNonNeg()).let { peak ->
        if (peak > 100.0) kotlin.math.round(peak) else 100.0
    },
    walstadBalanceStatus: WalstadBalanceStatus? = null
): BioloadVisualState {
    val safeNet = netPct.safeNonNeg()
    val safeGross = grossPct.safeNonNeg()
    val safeReduction = effectiveReductionPct.safeNonNeg()
    val isUnstocked = safeGross <= 0.01 && safeNet <= 0.01

    val isNetOverloaded = safeNet > 100.0
    val isPhysicallyOverstocked = safeGross > 100.0
    val isWalstadOutOfSync = walstadBalanceStatus?.isOutOfSync == true

    val baseColorTier = when {
        safeNet > 100.0 && !isExperiencedAcknowledged -> BioloadColorTier.DANGER
        safeNet > 100.0 && isExperiencedAcknowledged -> BioloadColorTier.HIGH
        safeNet >= 95.0 -> BioloadColorTier.HIGH
        safeNet >= 75.0 -> BioloadColorTier.CAUTION
        else -> BioloadColorTier.OPTIMAL
    }
    val colorTier = if (baseColorTier == BioloadColorTier.OPTIMAL && isWalstadOutOfSync) {
        BioloadColorTier.DANGER
    } else {
        baseColorTier
    }

    val statusLabel = when {
        isUnstocked -> "Unstocked"
        safeNet > 100.0 && !isExperiencedAcknowledged -> "Overstocked · Over Limit"
        safeNet > 100.0 && isExperiencedAcknowledged -> "Overstocked · Acknowledged"
        safeGross > 100.0 && safeNet >= 95.0 -> "High Density · Near Limit"
        safeGross > 100.0 && safeNet >= 75.0 -> "High Density · Elevated"
        safeGross > 100.0 && safeNet < 75.0 -> "High Density · Buffered"
        safeGross <= 100.0 && safeNet >= 95.0 -> "Near Capacity"
        safeGross <= 100.0 && safeNet >= 75.0 -> "Moderately Stocked"
        isWalstadOutOfSync -> "Out of Sync"
        else -> "Balanced"
    }

    val remainingStockingHeadroomPct = if (safeGross <= 100.0 && safeNet <= 100.0) {
        max(0.0, 100.0 - safeNet)
    } else {
        0.0
    }

    val fmt = { value: Double -> "%.1f".format(Locale.US, value) }

    val (subtitleText, secondaryClarityText) = when {
        isUnstocked -> "No livestock added yet" to null
        safeGross <= 100.0 && safeNet <= 100.0 ->
            "${fmt(100.0 - safeNet)}% net capacity left · -${fmt(safeReduction)}% combined offset" to null
        safeGross > 100.0 && safeNet <= 100.0 ->
            "${fmt(safeGross - 100.0)}% over footprint baseline · -${fmt(safeReduction)}% combined offset" to
                "${fmt(100.0 - safeNet)} pts under 100% net waste limit"
        else ->
            "${fmt(safeNet - 100.0)}% over 100% net limit · ${fmt(safeGross - 100.0)}% over baseline" to null
    }

    // Never allow trackMaxPct below max(100.0, netPct) even if offsets are zero; round dynamically when over 100%.
    val peak = max(safeGross, safeNet)
    val computedMax = if (peak > 100.0) kotlin.math.round(peak) else 100.0
    val resolvedTrackMax = max(max(100.0, safeNet), max(trackMaxPct.safeNonNeg(), computedMax))

    val safePlantBar = plantBarWidthPct.safeNonNeg()
    val safeFilterBar = filterBarWidthPct.safeNonNeg()
    val netFraction = (safeNet / resolvedTrackMax).toFloat().coerceIn(0f, 1f)
    val remainingAfterNet = (1f - netFraction).coerceAtLeast(0f)
    val plantFraction = (safePlantBar / resolvedTrackMax).toFloat().coerceIn(0f, remainingAfterNet)
    val remainingAfterPlant = (remainingAfterNet - plantFraction).coerceAtLeast(0f)
    val filterFraction = (safeFilterBar / resolvedTrackMax).toFloat().coerceIn(0f, remainingAfterPlant)
    val capMarkerFraction = (100.0 / resolvedTrackMax).toFloat().coerceIn(0f, 1f)

    return BioloadVisualState(
        colorTier = colorTier,
        accentHex = colorTier.hex,
        accentArgb = colorTier.argb,
        statusLabel = statusLabel,
        isNetOverloaded = isNetOverloaded,
        isPhysicallyOverstocked = isPhysicallyOverstocked,
        isExperiencedAcknowledged = isExperiencedAcknowledged,
        remainingStockingHeadroomPct = remainingStockingHeadroomPct,
        headlineLabel = "Net Bioload",
        subtitleText = subtitleText,
        secondaryClarityText = secondaryClarityText,
        barSegments = BioloadBarSegments(
            trackMaxPct = resolvedTrackMax,
            netFraction = netFraction,
            plantFraction = plantFraction,
            filterFraction = filterFraction,
            capMarkerFraction = capMarkerFraction,
            isOverCap = resolvedTrackMax > 100.0
        )
    )
}

private fun Double.safeNonNeg(): Double = if (this.isFinite() && this > 0.0) this else 0.0
