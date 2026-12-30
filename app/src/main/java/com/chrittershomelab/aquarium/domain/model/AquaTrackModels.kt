package com.chrittershomelab.aquarium.domain.model

import com.chrittershomelab.aquarium.domain.WalstadBalanceStatus
import kotlin.math.abs
import kotlin.math.roundToInt

enum class WaterType(val displayName: String) {
    FRESHWATER("Freshwater"),
    BRACKISH("Brackish"),
    SALTWATER("Marine");

    companion object {
        const val LEGACY_PLANTED_FRESHWATER = "PLANTED_FRESHWATER"

        /** Options shown in the Water Type selector in display order: Freshwater, Marine, Brackish. */
        val selectableOptions: List<WaterType> = listOf(FRESHWATER, SALTWATER, BRACKISH)

        /**
         * Parses a persisted/backup [raw] water type string, mapping legacy `PLANTED_FRESHWATER`
         * cleanly to [FRESHWATER] with `isLegacyPlanted = true`.
         */
        fun parseWithLegacyPlantedFlag(raw: String?): Pair<WaterType, Boolean> {
            val normalized = raw?.trim()?.uppercase().orEmpty()
            if (normalized == LEGACY_PLANTED_FRESHWATER) {
                return FRESHWATER to true
            }
            val parsed = entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) }
                ?: FRESHWATER
            return parsed to false
        }
    }
}

enum class TankStage(val displayName: String) {
    PLANNING("Planning / Setting up"),
    CYCLING("Currently cycling"),
    ESTABLISHED("Established");

    companion object {
        private val LEGACY_STAGE_REGEX = Regex("""^stage\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)

        /**
         * Parses a legacy `"Stage: ..."` line from a tank's free-text Equipment / Notes field.
         * Returns the parsed [TankStage] (or `null` if no legacy stage line was present) paired
         * with the notes string with any matching stage line(s) stripped out.
         */
        fun parseLegacyStageFromNotes(notes: String): Pair<TankStage?, String> {
            if (notes.isBlank()) return null to notes
            var parsedStage: TankStage? = null
            val remainingLines = mutableListOf<String>()
            for (line in notes.lines()) {
                val match = LEGACY_STAGE_REGEX.matchEntire(line.trim())
                if (match != null) {
                    val value = match.groupValues[1].trim().lowercase()
                    if (parsedStage == null) {
                        parsedStage = when {
                            value.contains("planning") || value.contains("setting up") || value.contains("setup") -> PLANNING
                            value.contains("cycling") || value.contains("cycle") -> CYCLING
                            value.contains("established") || value.contains("cycled") -> ESTABLISHED
                            else -> null
                        }
                    }
                } else {
                    remainingLines.add(line)
                }
            }
            val cleanedNotes = if (parsedStage != null) {
                remainingLines.joinToString("\n").trim()
            } else {
                notes
            }
            return parsedStage to cleanedNotes
        }
    }
}

/**
 * Normalized water-type and freshwater-only planted tank flags.
 * Enforces the conditional invariant:
 * - Only [WaterType.FRESHWATER] tanks may have `isPlanted = true`.
 * - Non-planted tanks (or Marine / Brackish tanks) always reset `hasCo2 = false`,
 *   `isWalstadMethod = false`, and `lightHoursPerDay = 0f`.
 */
data class NormalizedTankPlantFlags(
    val waterType: WaterType,
    val isPlanted: Boolean,
    val hasCo2: Boolean,
    val isWalstadMethod: Boolean,
    val lightHoursPerDay: Float
)

fun normalizeTankPlantFlags(
    waterType: WaterType,
    isPlanted: Boolean,
    hasCo2: Boolean,
    isWalstadMethod: Boolean,
    lightHoursPerDay: Float
): NormalizedTankPlantFlags {
    val effectivePlanted = waterType == WaterType.FRESHWATER && isPlanted
    return if (effectivePlanted) {
        NormalizedTankPlantFlags(
            waterType = waterType,
            isPlanted = true,
            hasCo2 = hasCo2,
            isWalstadMethod = isWalstadMethod,
            lightHoursPerDay = lightHoursPerDay.coerceIn(0f, 24f)
        )
    } else {
        NormalizedTankPlantFlags(
            waterType = waterType,
            isPlanted = false,
            hasCo2 = false,
            isWalstadMethod = false,
            lightHoursPerDay = 0f
        )
    }
}

enum class SpeciesCategory(val displayName: String) {
    FISH("Fish"),
    PLANT("Plant"),
    INVERTEBRATE("Invertebrate")
}

enum class GrowthRate(val displayName: String, val offsetMultiplier: Double) {
    SLOW("Slow", 0.75),
    MEDIUM("Medium", 1.00),
    FAST("Fast", 1.35)
}

enum class SizeStage(val displayName: String, val bioloadFactor: Double) {
    JUVENILE("Juvenile", 0.55),
    SUB_ADULT("Sub-Adult", 0.80),
    ADULT("Adult", 1.00)
}

enum class ReminderType(val displayName: String) {
    WATER_CHANGE("Water Change"),
    FILTER_CLEAN("Filter Clean"),
    PLANT_TRIM("Plant Trim"),
    FERT_DOSE("Fertilizer Dose"),
    FEEDING("Feed Fish"),
    WATER_TEST("Water Test"),
    CUSTOM("Custom")
}

enum class BioloadStatus(val label: String) {
    UNSTOCKED("Unstocked"),
    OPTIMAL("Optimal"),
    MODERATE("Moderate"),
    ELEVATED("Elevated"),
    OVERSTOCKED("Overstocked")
}

enum class DemandLevel(val displayName: String, val severity: Int) {
    LOW("Low", 1),
    MEDIUM("Medium", 2),
    HIGH("High", 3)
}

enum class LightDemand(val displayName: String, val severity: Int) {
    LOW("Low", 1),
    MEDIUM("Medium", 2),
    HIGH("High", 3)
}

enum class Co2Requirement(val displayName: String, val severity: Int) {
    NONE("None", 0),
    OPTIONAL("Optional", 1),
    RECOMMENDED("Recommended", 2)
}

enum class PlantFeedingType(val displayName: String, val shortLabel: String) {
    ROOT_FEEDER("Root Feeder", "Root"),
    WATER_COLUMN("Water Column", "Column"),
    BOTH("Root & Water Column", "Root + Column")
}

enum class TankSizePreset(
    val shortLabel: String,
    val displayName: String,
    val lengthIn: Double?,
    val widthIn: Double?,
    val heightIn: Double?,
    val gallons: Double?,
    val isCustom: Boolean = false,
    val isVolumeOverride: Boolean = false
) {
    GALLON_5("5g", "5g (16×8×10 in)", 16.0, 8.0, 10.0, 5.0),
    GALLON_10("10g", "10g (20×10×12 in)", 20.0, 10.0, 12.0, 10.0),
    GALLON_20_LONG("20g Long", "20g Long (30×12×12 in)", 30.0, 12.0, 12.0, 20.0),
    GALLON_20_HIGH("20g High", "20g High (24×12×16 in)", 24.0, 12.0, 16.0, 20.0),
    GALLON_29("29g", "29g (30×12×18 in)", 30.0, 12.0, 18.0, 29.0),
    GALLON_40_BREEDER("40g Breeder", "40g Breeder (36×18×16 in)", 36.0, 18.0, 16.0, 40.0),
    GALLON_55("55g", "55g (48×13×21 in)", 48.0, 13.0, 21.0, 55.0),
    GALLON_75("75g", "75g", 48.0, 18.0, 21.0, 75.0),
    GALLON_90("90g", "90g (48×18×24 in)", 48.0, 18.0, 24.0, 90.0),
    GALLON_125("125g", "125g (72×18×22 in)", 72.0, 18.0, 22.0, 125.0),
    CUSTOM("Custom / Rimless", "Custom / Rimless (L × W × H)", null, null, null, null, isCustom = true),
    RIMLESS_OVERRIDE(
        "Custom / Rimless",
        "Custom / Rimless (L × W × H)",
        null,
        null,
        null,
        null,
        isCustom = true,
        isVolumeOverride = true
    );

    companion object {
        private const val CUBIC_INCHES_PER_GALLON = 231.0

        val standardPresets: List<TankSizePreset>
            get() = entries.filter { !it.isCustom }

        val selectablePresets: List<TankSizePreset>
            get() = entries.filter { it != RIMLESS_OVERRIDE }

        fun fromKey(key: String?): TankSizePreset? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.name.equals(key.trim(), ignoreCase = true) }
        }

        fun calculateGallons(lengthIn: Double, widthIn: Double, heightIn: Double): Double {
            if (lengthIn <= 0.0 || widthIn <= 0.0 || heightIn <= 0.0) return 0.0
            val raw = (lengthIn * widthIn * heightIn) / CUBIC_INCHES_PER_GALLON
            return (raw * 10.0).roundToInt() / 10.0
        }

        fun calculateFootprintAreaSqIn(lengthIn: Double, widthIn: Double): Double {
            if (lengthIn <= 0.0 || widthIn <= 0.0) return 0.0
            return ((lengthIn * widthIn) * 10.0).roundToInt() / 10.0
        }

        fun inferFromDimensions(
            lengthIn: Double,
            widthIn: Double,
            heightIn: Double,
            gallons: Double
        ): TankSizePreset {
            standardPresets.firstOrNull { preset ->
                abs((preset.lengthIn ?: 0.0) - lengthIn) <= 0.25 &&
                    abs((preset.widthIn ?: 0.0) - widthIn) <= 0.25 &&
                    abs((preset.heightIn ?: 0.0) - heightIn) <= 0.25 &&
                    abs((preset.gallons ?: 0.0) - gallons) <= 1.0
            }?.let { return it }

            val computed = calculateGallons(lengthIn, widthIn, heightIn)
            return if (computed > 0.0 && abs(computed - gallons) > 1.5) {
                RIMLESS_OVERRIDE
            } else {
                CUSTOM
            }
        }
    }
}

enum class TankProfile(val displayName: String) {
    WIDE_SHALLOW("Wide / Shallow"),
    STANDARD("Standard"),
    TALL("Tall"),
    COLUMN("Column")
}

private const val CM_PER_INCH = 2.54
const val DEEP_TANK_HEIGHT_THRESHOLD_IN = 24.0

/**
 * Classifies an aquarium's geometric shape profile using normalized footprint orientation
 * and both silhouette (`H / L`) and cross-section (`H / W`) ratios.
 * Scale-invariant: produces identical results for inches and centimeters.
 */
fun classifyTankProfile(
    rawLength: Double,
    rawWidth: Double,
    height: Double
): TankProfile {
    if (!rawLength.isFinite() || !rawWidth.isFinite() || !height.isFinite() ||
        rawLength <= 0.0 || rawWidth <= 0.0 || height <= 0.0
    ) {
        return TankProfile.STANDARD
    }

    val length = maxOf(rawLength, rawWidth)
    val width = minOf(rawLength, rawWidth)
    val hToL = height / length
    val hToW = height / width

    return when {
        hToL >= 0.90 || hToW >= 2.0 -> TankProfile.COLUMN
        hToL >= 0.65 || (hToW >= 1.50 && hToL >= 0.55) -> TankProfile.TALL
        hToL <= 0.45 && hToW <= 1.0 -> TankProfile.WIDE_SHALLOW
        else -> TankProfile.STANDARD
    }
}

/**
 * Dedicated depth check for lighting/PAR drop-off or substrate reach warnings,
 * decoupled from geometric [TankProfile] classification.
 */
fun isDeepTankDepth(height: Double, inCentimeters: Boolean = false): Boolean {
    if (!height.isFinite() || height <= 0.0) return false
    val heightInInches = if (inCentimeters) height / CM_PER_INCH else height
    return heightInInches >= DEEP_TANK_HEIGHT_THRESHOLD_IN
}

enum class FilterType(
    val shortLabel: String,
    val displayName: String,
    val baseOffsetShare: Double
) {
    SPONGE("Sponge", "Sponge Filter", 0.08),
    HOB("HOB", "Hang-on-Back (HOB)", 0.12),
    CANISTER("Canister", "Canister Filter", 0.16),
    SUMP("Sump", "Sump / Wet-Dry", 0.19),
    UNDERGRAVEL("Undergravel", "Undergravel Filter", 0.09),
    MULTI_STACKED("Multi / Stacked", "Multi-Filter / Stacked", 0.20)
}

enum class FilterMediaRating(
    val displayName: String,
    val multiplier: Double
) {
    LIGHT("Light", 0.70),
    STANDARD("Standard", 1.00),
    HEAVY("Heavy", 1.25),
    VERY_HEAVY("Very Heavy", 1.45)
}

enum class FiltrationStatus(val label: String) {
    NONE("No Filtration"),
    UNDER_FILTERED("Under-filtered"),
    ADEQUATE("Adequate"),
    OPTIMAL("Optimal"),
    HIGH_FLOW("High flow")
}

data class BioloadBreakdown(
    val fishLoadPercent: Float,
    val plantOffsetPercent: Float,
    val filtrationOffsetPercent: Float = 0f,
    val netBioloadPercent: Float,
    val statusLabel: String,
    val remainingBufferPercent: Float,
    val footprintAreaSqIn: Double = 0.0,
    val effectiveVolumeGallons: Double = 0.0,
    val externalFilterWaterGallons: Double = 0.0,
    val status: BioloadStatus = BioloadStatus.UNSTOCKED,
    val advisories: List<String> = emptyList(),
    val totalLoadedGph: Double = 0.0,
    val turnoverRate: Double = 0.0,
    val targetTurnoverRate: Double = 3.0,
    val combinedRatedMaxGal: Double = 0.0,
    val hasMechanicalCoverage: Boolean = false,
    val hasBiologicalCoverage: Boolean = false,
    val hasChemicalCoverage: Boolean = false,
    val filtrationStatus: FiltrationStatus = FiltrationStatus.NONE,
    val filtrationWarningSummary: String? = null,
    // v2 Bioload, Filtration & Plant Offset fields
    val grossStockingPct: Double = fishLoadPercent.toDouble(),
    val effectiveNitrogenLoadPct: Double = netBioloadPercent.toDouble(),
    val turnoverTank: Double = turnoverRate,
    val turnoverEffectiveVol: Double = turnoverRate,
    val isUnderFiltered: Boolean = false,
    val isFlowEstimated: Boolean = false,
    val turnoverCreditPct: Double = 0.0,
    val volumeCreditPct: Double = 0.0,
    val baseFilterOffsetPct: Double = filtrationOffsetPercent.toDouble(),
    val chemicalBonusPct: Double = 0.0,
    val hasOverdueChemicalMedia: Boolean = false,
    val rawReductionPct: Double = 0.0,
    val effectiveReductionPct: Double = 0.0,
    val combinedCapPct: Double = 50.0,
    val trackMaxPct: Double = 100.0,
    val filterBarWidthPct: Double = 0.0,
    val plantBarWidthPct: Double = 0.0,
    val walstadBalanceStatus: WalstadBalanceStatus? = null,
    val walstadBalanceMessage: String? = null
)

data class SpeciesPhotoCandidate(
    val id: String,
    val imageUrl: String,
    val previewUrl: String,
    val sourceName: String,
    val attribution: String,
    val license: String,
    val matchedTaxon: String,
    val score: Int = 0,
    val isBaseSpeciesFallback: Boolean = false
)
