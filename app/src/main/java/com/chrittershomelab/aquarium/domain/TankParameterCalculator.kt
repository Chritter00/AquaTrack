package com.chrittershomelab.aquarium.domain

import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.model.Co2Requirement
import com.chrittershomelab.aquarium.domain.model.DemandLevel
import com.chrittershomelab.aquarium.domain.model.LightDemand
import com.chrittershomelab.aquarium.domain.model.PlantFeedingType
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import kotlin.math.abs
import kotlin.math.roundToInt

enum class HardnessUnit(
    val displayLabel: String,
    val ghLabel: String,
    val khLabel: String
) {
    DEGREE_D(
        displayLabel = "°dGH / °dKH",
        ghLabel = "°dGH",
        khLabel = "°dKH"
    ),
    PPM(
        displayLabel = "ppm",
        ghLabel = "ppm",
        khLabel = "ppm"
    );

    fun toDisplayValue(dValue: Double): Double = when (this) {
        DEGREE_D -> dValue
        PPM -> dValue * PPM_PER_DEGREE
    }

    fun toDegrees(displayValue: Double): Double = when (this) {
        DEGREE_D -> displayValue
        PPM -> displayValue / PPM_PER_DEGREE
    }

    fun formatHardnessRangeText(raw: String, isGh: Boolean): String {
        val unitLabel = if (isGh) ghLabel else khLabel
        if (this == DEGREE_D) return "$raw $unitLabel"
        val nums = RAW_RANGE_NUMBER_REGEX.findAll(raw)
            .mapNotNull { it.value.toDoubleOrNull() }
            .toList()
        if (nums.isEmpty()) return "$raw °${if (isGh) "dGH" else "dKH"}"
        val minPpm = (nums.min() * PPM_PER_DEGREE).roundToInt()
        val maxPpm = (nums.max() * PPM_PER_DEGREE).roundToInt()
        return if (minPpm == maxPpm) "$minPpm ppm" else "$minPpm–$maxPpm ppm"
    }

    companion object {
        const val PPM_PER_DEGREE = 17.848
        private val RAW_RANGE_NUMBER_REGEX = Regex("""\d+(?:\.\d+)?""")

        fun fromKey(raw: String?): HardnessUnit {
            if (raw.isNullOrBlank()) return DEGREE_D
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: DEGREE_D
        }
    }
}

enum class WaterParameterKey(
    val label: String,
    val unit: String,
    val borderlineTolerance: Double,
    val decimals: Int
) {
    TEMP_F("Temp", "°F", borderlineTolerance = 2.0, decimals = 1),
    PH("pH", "", borderlineTolerance = 0.3, decimals = 1),
    GH("GH", "°dGH", borderlineTolerance = 2.0, decimals = 0),
    KH("KH", "°dKH", borderlineTolerance = 1.5, decimals = 0),
    TDS("TDS", "ppm", borderlineTolerance = 30.0, decimals = 0);

    private val isHardness: Boolean
        get() = this == GH || this == KH

    fun formatValue(value: Double, hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D): String {
        if (isHardness && hardnessUnit == HardnessUnit.PPM) {
            return "${hardnessUnit.toDisplayValue(value).roundToInt()} ppm"
        }
        val formatted = if (decimals == 0) {
            "%.0f".format(value)
        } else {
            val rounded = "%.${decimals}f".format(value)
            rounded.trimEnd('0').trimEnd('.')
        }
        return if (unit.isEmpty()) formatted else "$formatted$unit"
    }

    fun formatRange(min: Double, max: Double, hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D): String {
        if (isHardness && hardnessUnit == HardnessUnit.PPM) {
            val minPpm = hardnessUnit.toDisplayValue(min).roundToInt()
            val maxPpm = hardnessUnit.toDisplayValue(max).roundToInt()
            return if (minPpm == maxPpm) "$minPpm ppm" else "$minPpm–$maxPpm ppm"
        }
        val minStr = if (decimals == 0) "%.0f".format(min) else "%.${decimals}f".format(min).trimEnd('0').trimEnd('.')
        val maxStr = if (decimals == 0) "%.0f".format(max) else "%.${decimals}f".format(max).trimEnd('0').trimEnd('.')
        val base = if (abs(min - max) < 0.05) minStr else "$minStr–$maxStr"
        return if (unit.isEmpty()) base else "$base$unit"
    }
}

enum class ParameterReadingStatus(val label: String) {
    IN_RANGE("In Range"),
    BORDERLINE("Borderline"),
    OUT_OF_RANGE("Out of Range"),
    NO_DATA("Not Logged"),
    NO_TARGET("No Target")
}

data class SpeciesBoundDriver(
    val commonName: String,
    val min: Double,
    val max: Double
)

data class ParameterConflict(
    val parameter: WaterParameterKey,
    val highMinSpecies: SpeciesBoundDriver,
    val lowMaxSpecies: SpeciesBoundDriver
) {
    fun describe(hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D): String {
        val paramLabel = parameter.label
        val highRange = parameter.formatRange(highMinSpecies.min, highMinSpecies.max, hardnessUnit)
        val lowRange = parameter.formatRange(lowMaxSpecies.min, lowMaxSpecies.max, hardnessUnit)
        return "$paramLabel conflict: ${lowMaxSpecies.commonName} needs $lowRange, while ${highMinSpecies.commonName} needs $highRange."
    }
}

data class SweetSpotRange(
    val parameter: WaterParameterKey,
    val min: Double,
    val max: Double,
    val contributingSpeciesCount: Int,
    val highMinDriver: SpeciesBoundDriver,
    val lowMaxDriver: SpeciesBoundDriver,
    val conflict: ParameterConflict? = null
) {
    val hasConflict: Boolean
        get() = conflict != null

    fun formatTarget(hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D): String = if (hasConflict) {
        "Conflict"
    } else {
        parameter.formatRange(min, max, hardnessUnit)
    }
}

data class EvaluatedParameter(
    val parameter: WaterParameterKey,
    val range: SweetSpotRange?,
    val loggedValue: Double?,
    val status: ParameterReadingStatus
)

data class PlantNutrientSummary(
    val plantCount: Int,
    val hasRootFeeders: Boolean,
    val hasWaterColumnFeeders: Boolean,
    val hasFloaters: Boolean,
    val hasEpiphytes: Boolean,
    val peakNo3Demand: DemandLevel?,
    val peakPo4Demand: DemandLevel?,
    val peakKDemand: DemandLevel?,
    val peakFeDemand: DemandLevel?,
    val peakTraceDemand: DemandLevel?,
    val peakLightDemand: LightDemand?,
    val highestCo2Requirement: Co2Requirement?,
    val targetNo3Min: Double?,
    val targetNo3Max: Double?,
    val targetPo4Min: Double?,
    val targetPo4Max: Double?,
    val targetKMin: Double?,
    val targetKMax: Double?,
    val fertilizationFocus: String,
    val notes: List<String> = emptyList()
)

data class TankParameterRecommendations(
    val temperature: SweetSpotRange?,
    val ph: SweetSpotRange?,
    val gh: SweetSpotRange?,
    val kh: SweetSpotRange?,
    val tds: SweetSpotRange?,
    val maxNitratePpm: Double?,
    val maxNitrateDriverName: String?,
    val conflicts: List<ParameterConflict>,
    val plantNutrients: PlantNutrientSummary?,
    val speciesWithDataCount: Int,
    val totalActiveSpeciesCount: Int
) {
    val primaryRanges: List<SweetSpotRange>
        get() = listOfNotNull(temperature, ph, gh, kh)

    val hasAnyRanges: Boolean
        get() = temperature != null || ph != null || gh != null || kh != null || tds != null

    val hasConflicts: Boolean
        get() = conflicts.isNotEmpty()
}

enum class SpeciesCompatibilityStatus(val label: String) {
    MATCHES("Matches tank range"),
    BORDERLINE("Borderline fit"),
    OUTSIDE("Outside tank range"),
    NO_DATA("No tank overlap data")
}

data class SpeciesCompatibility(
    val status: SpeciesCompatibilityStatus,
    val mismatchedParameters: List<WaterParameterKey> = emptyList(),
    val detail: String? = null
)

object TankParameterCalculator {

    fun calculate(stockItems: List<TankStockWithSpecies>): TankParameterRecommendations {
        val activeSpecies = stockItems
            .filter { it.stock.quantity > 0 }
            .map { it.species }
            .distinctBy { it.id }

        val tempRange = computeRange(activeSpecies, WaterParameterKey.TEMP_F, { it.tempMinF }, { it.tempMaxF })
        val phRange = computeRange(activeSpecies, WaterParameterKey.PH, { it.phMin }, { it.phMax })
        val ghRange = computeRange(activeSpecies, WaterParameterKey.GH, { it.ghMin }, { it.ghMax })
        val khRange = computeRange(activeSpecies, WaterParameterKey.KH, { it.khMin }, { it.khMax })
        val tdsRange = computeRange(activeSpecies, WaterParameterKey.TDS, { it.tdsMin }, { it.tdsMax })

        val nitrateDrivers = activeSpecies
            .filter { it.maxNitratePpm != null }
            .minByOrNull { it.maxNitratePpm!! }

        val conflicts = listOfNotNull(
            tempRange?.conflict,
            phRange?.conflict,
            ghRange?.conflict,
            khRange?.conflict,
            tdsRange?.conflict
        )

        val speciesWithData = activeSpecies.count { sp ->
            (sp.tempMinF != null && sp.tempMaxF != null) ||
                (sp.phMin != null && sp.phMax != null) ||
                (sp.ghMin != null && sp.ghMax != null) ||
                (sp.khMin != null && sp.khMax != null)
        }

        val plants = activeSpecies.filter { it.category == SpeciesCategory.PLANT }
        val plantNutrients = if (plants.isNotEmpty()) aggregatePlantNutrients(plants) else null

        return TankParameterRecommendations(
            temperature = tempRange,
            ph = phRange,
            gh = ghRange,
            kh = khRange,
            tds = tdsRange,
            maxNitratePpm = nitrateDrivers?.maxNitratePpm,
            maxNitrateDriverName = nitrateDrivers?.commonName,
            conflicts = conflicts,
            plantNutrients = plantNutrients,
            speciesWithDataCount = speciesWithData,
            totalActiveSpeciesCount = activeSpecies.size
        )
    }

    fun evaluateLog(
        recommendations: TankParameterRecommendations?,
        log: WaterLogEntity?
    ): List<EvaluatedParameter> {
        if (recommendations == null) return emptyList()
        return listOf(
            EvaluatedParameter(
                parameter = WaterParameterKey.TEMP_F,
                range = recommendations.temperature,
                loggedValue = log?.tempF,
                status = evaluateReading(WaterParameterKey.TEMP_F, log?.tempF, recommendations.temperature)
            ),
            EvaluatedParameter(
                parameter = WaterParameterKey.PH,
                range = recommendations.ph,
                loggedValue = log?.ph,
                status = evaluateReading(WaterParameterKey.PH, log?.ph, recommendations.ph)
            ),
            EvaluatedParameter(
                parameter = WaterParameterKey.GH,
                range = recommendations.gh,
                loggedValue = log?.ghDgh,
                status = evaluateReading(WaterParameterKey.GH, log?.ghDgh, recommendations.gh)
            ),
            EvaluatedParameter(
                parameter = WaterParameterKey.KH,
                range = recommendations.kh,
                loggedValue = log?.khDkh,
                status = evaluateReading(WaterParameterKey.KH, log?.khDkh, recommendations.kh)
            )
        ).filter { it.range != null }
    }

    fun evaluateReading(
        parameter: WaterParameterKey,
        value: Double?,
        range: SweetSpotRange?
    ): ParameterReadingStatus {
        if (range == null) return ParameterReadingStatus.NO_TARGET
        if (range.hasConflict) return ParameterReadingStatus.OUT_OF_RANGE
        if (value == null) return ParameterReadingStatus.NO_DATA
        val tol = parameter.borderlineTolerance
        return when {
            value in range.min..range.max -> ParameterReadingStatus.IN_RANGE
            value in (range.min - tol)..(range.max + tol) -> ParameterReadingStatus.BORDERLINE
            else -> ParameterReadingStatus.OUT_OF_RANGE
        }
    }

    fun evaluateSpeciesCompatibility(
        species: SpeciesEntity,
        tankRecommendations: TankParameterRecommendations?
    ): SpeciesCompatibility {
        if (tankRecommendations == null || !tankRecommendations.hasAnyRanges) {
            return SpeciesCompatibility(SpeciesCompatibilityStatus.NO_DATA)
        }

        val checks = listOf(
            Triple(WaterParameterKey.TEMP_F, tankRecommendations.temperature, species.tempMinF to species.tempMaxF),
            Triple(WaterParameterKey.PH, tankRecommendations.ph, species.phMin to species.phMax),
            Triple(WaterParameterKey.GH, tankRecommendations.gh, species.ghMin to species.ghMax),
            Triple(WaterParameterKey.KH, tankRecommendations.kh, species.khMin to species.khMax)
        )

        var comparedCount = 0
        val outside = mutableListOf<WaterParameterKey>()
        val borderline = mutableListOf<WaterParameterKey>()

        for ((key, tankRange, speciesPair) in checks) {
            val spMin = speciesPair.first
            val spMax = speciesPair.second
            if (tankRange == null || tankRange.hasConflict || spMin == null || spMax == null) continue
            comparedCount++

            val overlapMin = maxOf(tankRange.min, spMin)
            val overlapMax = minOf(tankRange.max, spMax)
            if (overlapMin <= overlapMax) {
                continue
            }
            val gap = overlapMin - overlapMax
            if (gap <= key.borderlineTolerance) {
                borderline += key
            } else {
                outside += key
            }
        }

        if (comparedCount == 0) {
            return SpeciesCompatibility(SpeciesCompatibilityStatus.NO_DATA)
        }

        return when {
            outside.isNotEmpty() -> SpeciesCompatibility(
                status = SpeciesCompatibilityStatus.OUTSIDE,
                mismatchedParameters = outside,
                detail = "Outside tank ${outside.joinToString(", ") { it.label }}"
            )
            borderline.isNotEmpty() -> SpeciesCompatibility(
                status = SpeciesCompatibilityStatus.BORDERLINE,
                mismatchedParameters = borderline,
                detail = "Close on ${borderline.joinToString(", ") { it.label }}"
            )
            else -> SpeciesCompatibility(SpeciesCompatibilityStatus.MATCHES)
        }
    }

    private fun computeRange(
        species: List<SpeciesEntity>,
        key: WaterParameterKey,
        minSelector: (SpeciesEntity) -> Double?,
        maxSelector: (SpeciesEntity) -> Double?
    ): SweetSpotRange? {
        val entries = species.mapNotNull { sp ->
            val min = minSelector(sp)
            val max = maxSelector(sp)
            if (min != null && max != null && min <= max) {
                SpeciesBoundDriver(commonName = sp.commonName, min = min, max = max)
            } else {
                null
            }
        }
        if (entries.isEmpty()) return null

        val highMinDriver = entries.maxBy { it.min }
        val lowMaxDriver = entries.minBy { it.max }
        val recMin = highMinDriver.min
        val recMax = lowMaxDriver.max
        val conflict = if (recMin > recMax) {
            ParameterConflict(
                parameter = key,
                highMinSpecies = highMinDriver,
                lowMaxSpecies = lowMaxDriver
            )
        } else {
            null
        }

        return SweetSpotRange(
            parameter = key,
            min = recMin,
            max = recMax,
            contributingSpeciesCount = entries.size,
            highMinDriver = highMinDriver,
            lowMaxDriver = lowMaxDriver,
            conflict = conflict
        )
    }

    private fun aggregatePlantNutrients(plants: List<SpeciesEntity>): PlantNutrientSummary {
        val hasRoot = plants.any {
            it.feedingType == PlantFeedingType.ROOT_FEEDER || it.feedingType == PlantFeedingType.BOTH
        }
        val hasColumn = plants.any {
            it.feedingType == PlantFeedingType.WATER_COLUMN || it.feedingType == PlantFeedingType.BOTH
        }
        val hasFloaters = plants.any { it.isFloater }
        val hasEpiphytes = plants.any { it.isEpiphyte }

        val peakNo3 = plants.mapNotNull { it.no3Demand }.maxByOrNull { it.severity }
        val peakPo4 = plants.mapNotNull { it.po4Demand }.maxByOrNull { it.severity }
        val peakK = plants.mapNotNull { it.kDemand }.maxByOrNull { it.severity }
        val peakFe = plants.mapNotNull { it.feDemand }.maxByOrNull { it.severity }
        val peakTrace = plants.mapNotNull { it.traceDemand }.maxByOrNull { it.severity }
        val peakLight = plants.mapNotNull { it.lightDemand }.maxByOrNull { it.severity }
        val highestCo2 = plants.mapNotNull { it.co2Required }.maxByOrNull { it.severity }

        val focusParts = mutableListOf<String>()
        if (hasRoot) focusParts += "Root tabs"
        if (hasColumn) {
            val macroBits = mutableListOf<String>()
            if (peakNo3 != null && peakNo3.severity >= DemandLevel.MEDIUM.severity) macroBits += "N"
            if (peakPo4 != null && peakPo4.severity >= DemandLevel.MEDIUM.severity) macroBits += "P"
            if (peakK != null && peakK.severity >= DemandLevel.MEDIUM.severity) macroBits += "K"
            focusParts += if (macroBits.isNotEmpty()) {
                "Water-column macros (${macroBits.joinToString("/")})"
            } else {
                "Light water-column macros"
            }
        }
        val microBits = mutableListOf<String>()
        if (peakFe != null && peakFe.severity >= DemandLevel.MEDIUM.severity) microBits += "Fe"
        if (peakTrace != null && peakTrace.severity >= DemandLevel.MEDIUM.severity) microBits += "trace"
        if (microBits.isNotEmpty()) {
            focusParts += microBits.joinToString("/")
        }
        val fertilizationFocus = if (focusParts.isNotEmpty()) {
            focusParts.joinToString(" + ")
        } else {
            "Low-demand planted tank (minimal dosing)"
        }

        val notes = mutableListOf<String>()
        if (hasEpiphytes) {
            notes += "Contains epiphytes — attach rhizome to wood/rock, do not bury."
        }
        if (hasFloaters) {
            notes += "Contains floaters — shades lower plants and absorbs excess nitrate."
        }
        if (highestCo2 == Co2Requirement.RECOMMENDED) {
            notes += "CO₂ injection recommended for stocked carpet/stem plants."
        }

        val no3Range = safeTargetRange(plants.mapNotNull { pairIfValid(it.targetNo3Min, it.targetNo3Max) })
        val po4Range = safeTargetRange(plants.mapNotNull { pairIfValid(it.targetPo4Min, it.targetPo4Max) })
        val kRange = safeTargetRange(plants.mapNotNull { pairIfValid(it.targetKMin, it.targetKMax) })

        return PlantNutrientSummary(
            plantCount = plants.size,
            hasRootFeeders = hasRoot,
            hasWaterColumnFeeders = hasColumn,
            hasFloaters = hasFloaters,
            hasEpiphytes = hasEpiphytes,
            peakNo3Demand = peakNo3,
            peakPo4Demand = peakPo4,
            peakKDemand = peakK,
            peakFeDemand = peakFe,
            peakTraceDemand = peakTrace,
            peakLightDemand = peakLight,
            highestCo2Requirement = highestCo2,
            targetNo3Min = no3Range?.first,
            targetNo3Max = no3Range?.second,
            targetPo4Min = po4Range?.first,
            targetPo4Max = po4Range?.second,
            targetKMin = kRange?.first,
            targetKMax = kRange?.second,
            fertilizationFocus = fertilizationFocus,
            notes = notes
        )
    }

    private fun pairIfValid(min: Double?, max: Double?): Pair<Double, Double>? {
        if (min == null || max == null || min > max) return null
        return min to max
    }

    private fun safeTargetRange(ranges: List<Pair<Double, Double>>): Pair<Double, Double>? {
        if (ranges.isEmpty()) return null
        val overlapMin = ranges.maxOf { it.first }
        val overlapMax = ranges.minOf { it.second }
        return if (overlapMin <= overlapMax) {
            overlapMin to overlapMax
        } else {
            // Fall back to the average midpoint band if plant targets slightly diverge
            val avgMin = ranges.map { it.first }.average()
            val avgMax = ranges.map { it.second }.average()
            avgMin to avgMax
        }
    }
}
