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

enum class VolumeUnit(val displayLabel: String, val shortLabel: String) {
    GALLONS(displayLabel = "Gallons (gal)", shortLabel = "gal"),
    LITERS(displayLabel = "Liters (L)", shortLabel = "L");

    fun toGallons(displayValue: Double): Double = when (this) {
        GALLONS -> displayValue
        LITERS -> displayValue / LITERS_PER_GALLON
    }

    fun fromGallons(gallons: Double): Double = when (this) {
        GALLONS -> gallons
        LITERS -> gallons * LITERS_PER_GALLON
    }

    companion object {
        const val LITERS_PER_GALLON = 3.785411784

        fun fromKey(raw: String?): VolumeUnit =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GALLONS
    }
}

enum class TemperatureUnit(val displayLabel: String, val shortLabel: String) {
    FAHRENHEIT(displayLabel = "Fahrenheit (°F)", shortLabel = "°F"),
    CELSIUS(displayLabel = "Celsius (°C)", shortLabel = "°C");

    fun toDisplayValue(tempF: Double): Double = when (this) {
        FAHRENHEIT -> tempF
        CELSIUS -> (tempF - 32.0) * 5.0 / 9.0
    }

    fun toFahrenheit(displayValue: Double): Double = when (this) {
        FAHRENHEIT -> displayValue
        CELSIUS -> (displayValue * 9.0 / 5.0) + 32.0
    }

    companion object {
        fun fromKey(raw: String?): TemperatureUnit =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FAHRENHEIT
    }
}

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

    fun formatValue(
        value: Double,
        hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D,
        temperatureUnit: TemperatureUnit = TemperatureUnit.FAHRENHEIT
    ): String {
        if (this == TEMP_F) {
            val displayVal = temperatureUnit.toDisplayValue(value)
            val rounded = "%.1f".format(displayVal).trimEnd('0').trimEnd('.')
            return "$rounded${temperatureUnit.shortLabel}"
        }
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

    fun formatRange(
        min: Double,
        max: Double,
        hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D,
        temperatureUnit: TemperatureUnit = TemperatureUnit.FAHRENHEIT
    ): String {
        if (this == TEMP_F) {
            val minD = temperatureUnit.toDisplayValue(min)
            val maxD = temperatureUnit.toDisplayValue(max)
            val minStr = "%.1f".format(minD).trimEnd('0').trimEnd('.')
            val maxStr = "%.1f".format(maxD).trimEnd('0').trimEnd('.')
            val base = if (abs(minD - maxD) < 0.05) minStr else "$minStr–$maxStr"
            return "$base${temperatureUnit.shortLabel}"
        }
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
    STABLE_MINOR_VARIANCE("Stable (Minor Variance)"),
    BORDERLINE("Borderline"),
    OUT_OF_RANGE("Out of Range"),
    NO_DATA("Not Logged"),
    NO_TARGET("No Target")
}

enum class CardSummarySeverity {
    NEUTRAL,
    OPTIMAL,
    MODERATE,
    CAUTION,
    DANGER
}

data class CardStatusSummary(
    val label: String,
    val severity: CardSummarySeverity
)

data class ParameterSwingWarning(
    val parameter: WaterParameterKey,
    val previousValue: Double,
    val latestValue: Double,
    val delta: Double,
    val previousTimestampMillis: Long,
    val latestTimestampMillis: Long
) {
    fun describe(
        hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D,
        temperatureUnit: TemperatureUnit = TemperatureUnit.FAHRENHEIT
    ): String {
        val prev = parameter.formatValue(previousValue, hardnessUnit, temperatureUnit)
        val curr = parameter.formatValue(latestValue, hardnessUnit, temperatureUnit)
        val direction = if (delta >= 0) "rose" else "dropped"
        val deltaStr = if (parameter == WaterParameterKey.TEMP_F && temperatureUnit == TemperatureUnit.CELSIUS) {
            val dC = abs(delta) * 5.0 / 9.0
            "%.1f°C".format(dC).trimEnd('0').trimEnd('.')
        } else {
            parameter.formatValue(abs(delta), hardnessUnit, temperatureUnit)
        }
        return "${parameter.label} $direction by $deltaStr ($prev → $curr)"
    }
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
    /**
     * Stable, unit-independent identifier for this exact conflict pair and ranges,
     * used to persist per-tank dismissal without hiding future conflicts.
     */
    val signature: String
        get() = "${parameter.name}|${lowMaxSpecies.commonName}:${lowMaxSpecies.min}-${lowMaxSpecies.max}|${highMinSpecies.commonName}:${highMinSpecies.min}-${highMinSpecies.max}"

    fun describe(
        hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D,
        temperatureUnit: TemperatureUnit = TemperatureUnit.FAHRENHEIT
    ): String {
        val paramLabel = parameter.label
        val highRange = parameter.formatRange(highMinSpecies.min, highMinSpecies.max, hardnessUnit, temperatureUnit)
        val lowRange = parameter.formatRange(lowMaxSpecies.min, lowMaxSpecies.max, hardnessUnit, temperatureUnit)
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

    fun formatTarget(
        hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D,
        temperatureUnit: TemperatureUnit = TemperatureUnit.FAHRENHEIT
    ): String {
        if (hasConflict) return "Conflict"
        val isSinglePoint = when (parameter) {
            WaterParameterKey.PH -> abs(max - min) < 0.05
            WaterParameterKey.GH, WaterParameterKey.KH -> {
                if (hardnessUnit == HardnessUnit.PPM) {
                    val minPpm = hardnessUnit.toDisplayValue(min).roundToInt()
                    val maxPpm = hardnessUnit.toDisplayValue(max).roundToInt()
                    minPpm == maxPpm
                } else {
                    abs(max - min) < 0.05
                }
            }
            else -> false
        }
        return if (isSinglePoint) {
            when (parameter) {
                WaterParameterKey.PH -> parameter.formatRange(
                    (min - 0.2).coerceAtLeast(0.0),
                    (max + 0.2).coerceAtMost(14.0),
                    hardnessUnit,
                    temperatureUnit
                )
                WaterParameterKey.GH, WaterParameterKey.KH -> parameter.formatRange(
                    (min - 1.0).coerceAtLeast(0.0),
                    max + 1.0,
                    hardnessUnit,
                    temperatureUnit
                )
                else -> parameter.formatRange(min, max, hardnessUnit, temperatureUnit)
            }
        } else {
            parameter.formatRange(min, max, hardnessUnit, temperatureUnit)
        }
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

    const val PH_STABILITY_BUFFER = 0.4
    const val PH_SWING_DELTA_THRESHOLD = 0.5
    const val HARDNESS_MIN_TOLERANCE_PPM = 20.0
    const val HARDNESS_TOLERANCE_PERCENT = 0.15
    private const val TOXIC_SAFE_THRESHOLD_PPM = 0.05
    private const val NITRATE_SAFE_THRESHOLD_PPM = 40.0
    private const val PH_CHEMISTRY_SAFE_MIN = 6.0
    private const val PH_CHEMISTRY_SAFE_MAX = 8.4

    private fun hardnessToleranceDegrees(targetBoundDegrees: Double): Double {
        val minDegrees = HARDNESS_MIN_TOLERANCE_PPM / HardnessUnit.PPM_PER_DEGREE
        return maxOf(minDegrees, targetBoundDegrees * HARDNESS_TOLERANCE_PERCENT)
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
                status = evaluateReading(
                    parameter = WaterParameterKey.TEMP_F,
                    value = log?.tempF,
                    range = recommendations.temperature,
                    ammoniaPpm = log?.ammoniaPpm,
                    nitritePpm = log?.nitritePpm
                )
            ),
            EvaluatedParameter(
                parameter = WaterParameterKey.PH,
                range = recommendations.ph,
                loggedValue = log?.ph,
                status = evaluateReading(
                    parameter = WaterParameterKey.PH,
                    value = log?.ph,
                    range = recommendations.ph,
                    ammoniaPpm = log?.ammoniaPpm,
                    nitritePpm = log?.nitritePpm
                )
            ),
            EvaluatedParameter(
                parameter = WaterParameterKey.GH,
                range = recommendations.gh,
                loggedValue = log?.ghDgh,
                status = evaluateReading(
                    parameter = WaterParameterKey.GH,
                    value = log?.ghDgh,
                    range = recommendations.gh,
                    ammoniaPpm = log?.ammoniaPpm,
                    nitritePpm = log?.nitritePpm
                )
            ),
            EvaluatedParameter(
                parameter = WaterParameterKey.KH,
                range = recommendations.kh,
                loggedValue = log?.khDkh,
                status = evaluateReading(
                    parameter = WaterParameterKey.KH,
                    value = log?.khDkh,
                    range = recommendations.kh,
                    ammoniaPpm = log?.ammoniaPpm,
                    nitritePpm = log?.nitritePpm
                )
            )
        ).filter { it.range != null }
    }

    fun evaluateReading(
        parameter: WaterParameterKey,
        value: Double?,
        range: SweetSpotRange?,
        ammoniaPpm: Double? = null,
        nitritePpm: Double? = null
    ): ParameterReadingStatus {
        if (range == null) return ParameterReadingStatus.NO_TARGET
        if (range.hasConflict) return ParameterReadingStatus.OUT_OF_RANGE
        if (value == null) return ParameterReadingStatus.NO_DATA
        if (value in range.min..range.max) return ParameterReadingStatus.IN_RANGE

        val tol = parameter.borderlineTolerance
        return when (parameter) {
            WaterParameterKey.PH -> {
                val toxicFree = ammoniaPpm != null && nitritePpm != null &&
                    ammoniaPpm == 0.0 && nitritePpm == 0.0
                if (toxicFree) {
                    when {
                        value in (range.min - PH_STABILITY_BUFFER)..(range.max + PH_STABILITY_BUFFER) ->
                            ParameterReadingStatus.STABLE_MINOR_VARIANCE
                        value in (range.min - PH_STABILITY_BUFFER - tol)..(range.max + PH_STABILITY_BUFFER + tol) ->
                            ParameterReadingStatus.BORDERLINE
                        else -> ParameterReadingStatus.OUT_OF_RANGE
                    }
                } else {
                    if (value in (range.min - tol)..(range.max + tol)) {
                        ParameterReadingStatus.BORDERLINE
                    } else {
                        ParameterReadingStatus.OUT_OF_RANGE
                    }
                }
            }
            WaterParameterKey.GH, WaterParameterKey.KH -> {
                val lowTol = hardnessToleranceDegrees(range.min)
                val highTol = hardnessToleranceDegrees(range.max)
                when {
                    value in (range.min - lowTol)..(range.max + highTol) ->
                        ParameterReadingStatus.IN_RANGE
                    value in (range.min - lowTol - tol)..(range.max + highTol + tol) ->
                        ParameterReadingStatus.BORDERLINE
                    else -> ParameterReadingStatus.OUT_OF_RANGE
                }
            }
            else -> {
                if (value in (range.min - tol)..(range.max + tol)) {
                    ParameterReadingStatus.BORDERLINE
                } else {
                    ParameterReadingStatus.OUT_OF_RANGE
                }
            }
        }
    }

    fun detectSwings(logs: List<WaterLogEntity>): List<ParameterSwingWarning> {
        if (logs.size < 2) return emptyList()
        val sorted = logs.sortedByDescending { it.timestampMillis }
        val latest = sorted[0]
        val previous = sorted[1]
        val warnings = mutableListOf<ParameterSwingWarning>()
        val phDelta = latest.ph - previous.ph
        if (abs(phDelta) >= PH_SWING_DELTA_THRESHOLD) {
            warnings += ParameterSwingWarning(
                parameter = WaterParameterKey.PH,
                previousValue = previous.ph,
                latestValue = latest.ph,
                delta = phDelta,
                previousTimestampMillis = previous.timestampMillis,
                latestTimestampMillis = latest.timestampMillis
            )
        }
        return warnings
    }

    fun summarizeCardStatus(
        recommendations: TankParameterRecommendations?,
        evaluated: List<EvaluatedParameter>,
        latestLog: WaterLogEntity?,
        swingWarnings: List<ParameterSwingWarning> = emptyList(),
        activeConflicts: List<ParameterConflict>? = null
    ): CardStatusSummary {
        if (recommendations == null || recommendations.totalActiveSpeciesCount == 0) {
            return CardStatusSummary("No Stock", CardSummarySeverity.NEUTRAL)
        }
        val effectiveConflicts = activeConflicts ?: recommendations.conflicts
        if (effectiveConflicts.isNotEmpty()) {
            val count = effectiveConflicts.size
            return CardStatusSummary(
                label = "$count Conflict${if (count == 1) "" else "s"}",
                severity = CardSummarySeverity.DANGER
            )
        }
        if (!recommendations.hasAnyRanges) {
            return CardStatusSummary("Add Range Data", CardSummarySeverity.NEUTRAL)
        }
        if (evaluated.any { it.status == ParameterReadingStatus.OUT_OF_RANGE }) {
            return CardStatusSummary("Out of Range", CardSummarySeverity.DANGER)
        }
        if (swingWarnings.isNotEmpty()) {
            return CardStatusSummary("Swing Detected", CardSummarySeverity.CAUTION)
        }

        val currentChemistrySafe = latestLog == null || (
            latestLog.ammoniaPpm <= TOXIC_SAFE_THRESHOLD_PPM &&
                latestLog.nitritePpm <= TOXIC_SAFE_THRESHOLD_PPM &&
                latestLog.nitratePpm <= NITRATE_SAFE_THRESHOLD_PPM &&
                latestLog.ph in PH_CHEMISTRY_SAFE_MIN..PH_CHEMISTRY_SAFE_MAX
            )
        val borderlineItems = evaluated.filter { it.status == ParameterReadingStatus.BORDERLINE }
        val hasSingleChemistryMinorBorderline = borderlineItems.size == 1 &&
            borderlineItems.first().parameter in setOf(
                WaterParameterKey.PH,
                WaterParameterKey.GH,
                WaterParameterKey.KH
            )
        if (borderlineItems.isNotEmpty() && !(currentChemistrySafe && hasSingleChemistryMinorBorderline)) {
            return CardStatusSummary("Out of Range", CardSummarySeverity.CAUTION)
        }

        val hasMinorVariance = evaluated.any { it.status == ParameterReadingStatus.STABLE_MINOR_VARIANCE }
        if (hasMinorVariance || (currentChemistrySafe && hasSingleChemistryMinorBorderline)) {
            return CardStatusSummary("Stable", CardSummarySeverity.OPTIMAL)
        }
        if (evaluated.any { it.status == ParameterReadingStatus.IN_RANGE }) {
            return CardStatusSummary("In Range", CardSummarySeverity.OPTIMAL)
        }
        return CardStatusSummary("Sweet Spot", CardSummarySeverity.MODERATE)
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
