package com.chrittershomelab.aquarium.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

enum class AdditiveDoseBasis {
    TANK_VOLUME,
    NEW_WATER_VOLUME,
    NONE
}

enum class WaterChangeMethod(
    val displayLabel: String,
    val shortLabel: String,
    val description: String
) {
    BUCKETS(
        displayLabel = "Buckets",
        shortLabel = "Buckets",
        description = "You treat new water in buckets before adding it (conditioner dosed for new water volume)."
    ),
    PYTHON_DIRECT_FILL(
        displayLabel = "Python / Direct Fill",
        shortLabel = "Python / Direct Fill",
        description = "You fill straight into the tank from the tap (conditioner dosed for full tank volume)."
    );

    companion object {
        fun fromKey(raw: String?): WaterChangeMethod =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: BUCKETS
    }
}

enum class AdditiveUnit(val symbol: String) {
    ML("mL"),
    G("g"),
    MG("mg")
}

enum class AdditiveCategory(
    val chipLabel: String,
    val sheetTitle: String
) {
    CONDITIONERS("Conditioners", "Conditioners & Clarifiers"),
    FERTILIZERS("Fertilizers", "Select Fertilizers"),
    MINERALS("Minerals", "Minerals & Remineralizers"),
    BACTERIA("Bacteria", "Biological & Bacteria")
}

data class FertilizerOption(
    val id: String,
    val brand: String,
    val name: String,
    val doseLabel: String,
    val amountPerBasis: Double,
    val gallonsPerBasis: Double,
    val unit: AdditiveUnit,
    val note: String? = null,
    val isSeachemLiquid: Boolean = false
) {
    fun calculateDose(tankGallons: Double): Double? {
        return AdditiveDosageCalculator.calculateFertilizerDose(this, tankGallons)
    }

    fun formatToken(tankGallons: Double): String {
        val dose = calculateDose(tankGallons) ?: return name
        return "$name (${AdditiveDosageCalculator.formatDose(dose, unit)})"
    }
}

data class TreatmentOption(
    val id: String,
    val category: AdditiveCategory,
    val group: String? = null,
    val chipLabel: String,
    val displayName: String,
    val modeLabel: String? = null,
    val description: String? = null,
    val doseLabel: String,
    val basis: AdditiveDoseBasis,
    val amountPerBasis: Double,
    val gallonsPerBasis: Double,
    val unit: AdditiveUnit,
    val isSeachemLiquid: Boolean = false,
    val basisTag: String? = null
) {
    fun calculateDose(
        tankGallons: Double,
        changedGallons: Double,
        useNewWaterOverride: Boolean = false,
        waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS
    ): Double? {
        return AdditiveDosageCalculator.calculateTreatmentDose(
            option = this,
            tankGallons = tankGallons,
            changedGallons = changedGallons,
            useNewWaterOverride = useNewWaterOverride,
            waterChangeMethod = waterChangeMethod
        )
    }

    fun formatToken(
        tankGallons: Double,
        changedGallons: Double,
        useNewWaterOverride: Boolean = false,
        waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS
    ): String {
        val dose = calculateDose(
            tankGallons = tankGallons,
            changedGallons = changedGallons,
            useNewWaterOverride = useNewWaterOverride,
            waterChangeMethod = waterChangeMethod
        ) ?: return displayName
        return "$displayName (${AdditiveDosageCalculator.formatDose(dose, unit)})"
    }
}

object AdditiveDosageCalculator {

    const val SEACHEM_CAP_NOTE = "1 cap = 5 mL, 1 inner thread ≈ 1 mL"
    const val BOTTLE_LABEL_REMINDER =
        "Always double-check the dose on the physical bottle against the manufacturer's label before adding any chemical."

    /**
     * Rounds a numeric dose to a single decimal place so summary cards, picker sheets,
     * cap/thread breakdowns, and saved water change logs agree exactly.
     */
    fun roundToOneDecimal(value: Double): Double =
        (value * 10.0).roundToInt() / 10.0

    /**
     * Single shared helper for determining the effective volume basis for a treatment.
     * - Conditioners & Clarifiers that normally dose for new water (e.g., Prime, Safe, Stress Coat)
     *   switch to full tank volume when [waterChangeMethod] is [WaterChangeMethod.PYTHON_DIRECT_FILL].
     * - Treatments explicitly marked [AdditiveDoseBasis.TANK_VOLUME] (e.g., Clarity) stay on full
     *   tank volume unless [useNewWaterOverride] is set (used for RO remineralization).
     */
    fun resolveEffectiveBasis(
        option: TreatmentOption,
        useNewWaterOverride: Boolean = false,
        waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS
    ): AdditiveDoseBasis {
        if (option.basis == AdditiveDoseBasis.NONE) return AdditiveDoseBasis.NONE
        if (useNewWaterOverride) return AdditiveDoseBasis.NEW_WATER_VOLUME
        if (option.category == AdditiveCategory.CONDITIONERS &&
            option.basis == AdditiveDoseBasis.NEW_WATER_VOLUME &&
            waterChangeMethod == WaterChangeMethod.PYTHON_DIRECT_FILL
        ) {
            return AdditiveDoseBasis.TANK_VOLUME
        }
        return option.basis
    }

    /**
     * Single shared calculation helper for treatment doses.
     */
    fun calculateTreatmentDose(
        option: TreatmentOption,
        tankGallons: Double,
        changedGallons: Double,
        useNewWaterOverride: Boolean = false,
        waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS
    ): Double? {
        val effectiveBasis = resolveEffectiveBasis(option, useNewWaterOverride, waterChangeMethod)
        val gallons = when (effectiveBasis) {
            AdditiveDoseBasis.TANK_VOLUME -> tankGallons
            AdditiveDoseBasis.NEW_WATER_VOLUME -> changedGallons
            AdditiveDoseBasis.NONE -> return null
        }
        if (gallons <= 0.0) return null
        return (gallons / option.gallonsPerBasis) * option.amountPerBasis
    }

    /**
     * Single shared calculation helper for fertilizer doses (always based on full tank volume).
     */
    fun calculateFertilizerDose(
        option: FertilizerOption,
        tankGallons: Double
    ): Double? {
        if (tankGallons <= 0.0) return null
        return (tankGallons / option.gallonsPerBasis) * option.amountPerBasis
    }

    fun formatMethodVolumeLabel(gallons: Double): String {
        return if (abs(gallons - gallons.roundToInt().toDouble()) < 0.05) {
            "${gallons.roundToInt()} gal"
        } else {
            "${String.format(Locale.US, "%.1f", roundToOneDecimal(gallons))} gal"
        }
    }

    fun formatConditionerMethodNote(
        method: WaterChangeMethod,
        tankGallons: Double,
        changedGallons: Double
    ): String {
        return when (method) {
            WaterChangeMethod.BUCKETS -> {
                if (changedGallons > 0.0) {
                    "Dosing calculated for Buckets (new water volume: ${formatMethodVolumeLabel(changedGallons)})"
                } else {
                    "Dosing calculated for Buckets (new water volume)"
                }
            }
            WaterChangeMethod.PYTHON_DIRECT_FILL -> {
                if (tankGallons > 0.0) {
                    "Dosing calculated for Python / Direct Fill (full tank volume: ${formatMethodVolumeLabel(tankGallons)})"
                } else {
                    "Dosing calculated for Python / Direct Fill (full tank volume)"
                }
            }
        }
    }

    val FERTILIZER_OPTIONS: List<FertilizerOption> = listOf(
        // Aquarium Co-Op
        FertilizerOption(
            id = "easy_green",
            brand = "Aquarium Co-Op",
            name = "Easy Green",
            doseLabel = "1 mL per 10 gal",
            amountPerBasis = 1.0,
            gallonsPerBasis = 10.0,
            unit = AdditiveUnit.ML
        ),
        FertilizerOption(
            id = "easy_potassium",
            brand = "Aquarium Co-Op",
            name = "Easy Potassium",
            doseLabel = "1 mL per 10 gal",
            amountPerBasis = 1.0,
            gallonsPerBasis = 10.0,
            unit = AdditiveUnit.ML
        ),
        // Seachem
        FertilizerOption(
            id = "seachem_flourish",
            brand = "Seachem",
            name = "Seachem Flourish",
            doseLabel = "5 mL per 60 gal",
            amountPerBasis = 5.0,
            gallonsPerBasis = 60.0,
            unit = AdditiveUnit.ML,
            note = "1–2x weekly",
            isSeachemLiquid = true
        ),
        FertilizerOption(
            id = "flourish_potassium",
            brand = "Seachem",
            name = "Flourish Potassium",
            doseLabel = "5 mL per 30 gal",
            amountPerBasis = 5.0,
            gallonsPerBasis = 30.0,
            unit = AdditiveUnit.ML,
            note = "2–3x weekly",
            isSeachemLiquid = true
        ),
        FertilizerOption(
            id = "flourish_nitrogen",
            brand = "Seachem",
            name = "Flourish Nitrogen",
            doseLabel = "2.5 mL per 40 gal",
            amountPerBasis = 2.5,
            gallonsPerBasis = 40.0,
            unit = AdditiveUnit.ML,
            note = "2x weekly",
            isSeachemLiquid = true
        ),
        FertilizerOption(
            id = "flourish_excel_initial",
            brand = "Seachem",
            name = "Flourish Excel (Initial / Large Dose)",
            doseLabel = "5 mL per 10 gal",
            amountPerBasis = 5.0,
            gallonsPerBasis = 10.0,
            unit = AdditiveUnit.ML,
            isSeachemLiquid = true
        ),
        FertilizerOption(
            id = "flourish_excel_maintenance",
            brand = "Seachem",
            name = "Flourish Excel (Maintenance Dose)",
            doseLabel = "5 mL per 50 gal",
            amountPerBasis = 5.0,
            gallonsPerBasis = 50.0,
            unit = AdditiveUnit.ML,
            note = "daily or every other day",
            isSeachemLiquid = true
        )
    )

    val FERTILIZERS_BY_BRAND: List<Pair<String, List<FertilizerOption>>> =
        FERTILIZER_OPTIONS.groupBy { it.brand }.toList()

    val PRIME = TreatmentOption(
        id = "prime",
        category = AdditiveCategory.CONDITIONERS,
        group = "Conditioners",
        chipLabel = "Prime",
        displayName = "Prime",
        description = "Chlorine, chloramine & ammonia detoxifier",
        doseLabel = "5 mL per 50 gal new water",
        basis = AdditiveDoseBasis.NEW_WATER_VOLUME,
        amountPerBasis = 5.0,
        gallonsPerBasis = 50.0,
        unit = AdditiveUnit.ML,
        isSeachemLiquid = true
    )

    val SAFE_CHLORINE = TreatmentOption(
        id = "safe_chlorine",
        category = AdditiveCategory.CONDITIONERS,
        group = "Seachem Safe",
        chipLabel = "Safe",
        displayName = "Seachem Safe (Chlorine/Chloramine)",
        modeLabel = "Chlorine / Chloramine",
        description = "Dry concentrated conditioner",
        doseLabel = "200 mg per 50 gal new water",
        basis = AdditiveDoseBasis.NEW_WATER_VOLUME,
        amountPerBasis = 200.0,
        gallonsPerBasis = 50.0,
        unit = AdditiveUnit.MG,
        isSeachemLiquid = false
    )

    val SAFE_AMMONIA = TreatmentOption(
        id = "safe_ammonia",
        category = AdditiveCategory.CONDITIONERS,
        group = "Seachem Safe",
        chipLabel = "Safe",
        displayName = "Seachem Safe (Ammonia)",
        modeLabel = "Ammonia Detox",
        description = "Dry concentrated conditioner",
        doseLabel = "200 mg per 13 gal new water",
        basis = AdditiveDoseBasis.NEW_WATER_VOLUME,
        amountPerBasis = 200.0,
        gallonsPerBasis = 13.0,
        unit = AdditiveUnit.MG,
        isSeachemLiquid = false
    )

    val CLARITY = TreatmentOption(
        id = "clarity",
        category = AdditiveCategory.CONDITIONERS,
        group = "Clarifiers",
        chipLabel = "Clarity",
        displayName = "Seachem Clarity",
        description = "Water clarifier / flocculant",
        doseLabel = "5 mL per 20 gal full tank",
        basis = AdditiveDoseBasis.TANK_VOLUME,
        amountPerBasis = 5.0,
        gallonsPerBasis = 20.0,
        unit = AdditiveUnit.ML,
        isSeachemLiquid = true,
        basisTag = "Uses full tank volume"
    )

    val STRESS_COAT = TreatmentOption(
        id = "stress_coat",
        category = AdditiveCategory.CONDITIONERS,
        group = "Conditioners",
        chipLabel = "Stress Coat",
        displayName = "Stress Coat",
        description = "Water conditioner & slime coat protector",
        doseLabel = "5 mL per 10 gal new water",
        basis = AdditiveDoseBasis.NEW_WATER_VOLUME,
        amountPerBasis = 5.0,
        gallonsPerBasis = 10.0,
        unit = AdditiveUnit.ML,
        isSeachemLiquid = false
    )

    val EQUILIBRIUM = TreatmentOption(
        id = "seachem_equilibrium",
        category = AdditiveCategory.MINERALS,
        group = "Seachem",
        chipLabel = "Equilibrium",
        displayName = "Seachem Equilibrium",
        description = "GH booster (+3 dH)",
        doseLabel = "16 g per 20 gal",
        basis = AdditiveDoseBasis.TANK_VOLUME,
        amountPerBasis = 16.0,
        gallonsPerBasis = 20.0,
        unit = AdditiveUnit.G,
        isSeachemLiquid = false
    )

    val STABILITY_INITIAL = TreatmentOption(
        id = "stability_initial",
        category = AdditiveCategory.BACTERIA,
        group = "Seachem Stability",
        chipLabel = "Stability",
        displayName = "Stability (Day 1 / Initial)",
        modeLabel = "Day 1 / Initial",
        description = "Beneficial bacteria",
        doseLabel = "5 mL per 10 gal",
        basis = AdditiveDoseBasis.TANK_VOLUME,
        amountPerBasis = 5.0,
        gallonsPerBasis = 10.0,
        unit = AdditiveUnit.ML,
        isSeachemLiquid = true
    )

    val STABILITY_MAINTENANCE = TreatmentOption(
        id = "stability_maintenance",
        category = AdditiveCategory.BACTERIA,
        group = "Seachem Stability",
        chipLabel = "Stability",
        displayName = "Stability (Maintenance)",
        modeLabel = "7-Day Maintenance",
        description = "Beneficial bacteria",
        doseLabel = "5 mL per 20 gal",
        basis = AdditiveDoseBasis.TANK_VOLUME,
        amountPerBasis = 5.0,
        gallonsPerBasis = 20.0,
        unit = AdditiveUnit.ML,
        isSeachemLiquid = true
    )

    val PRISTINE_INITIAL = TreatmentOption(
        id = "pristine_initial",
        category = AdditiveCategory.BACTERIA,
        group = "Seachem Pristine",
        chipLabel = "Pristine",
        displayName = "Pristine (Initial)",
        modeLabel = "Initial",
        description = "Sludge / organic waste bacteria",
        doseLabel = "5 mL per 10 gal",
        basis = AdditiveDoseBasis.TANK_VOLUME,
        amountPerBasis = 5.0,
        gallonsPerBasis = 10.0,
        unit = AdditiveUnit.ML,
        isSeachemLiquid = true
    )

    val PRISTINE_MAINTENANCE = TreatmentOption(
        id = "pristine_maintenance",
        category = AdditiveCategory.BACTERIA,
        group = "Seachem Pristine",
        chipLabel = "Pristine",
        displayName = "Pristine (Maintenance)",
        modeLabel = "Maintenance",
        description = "Sludge / organic waste bacteria",
        doseLabel = "5 mL per 20 gal",
        basis = AdditiveDoseBasis.TANK_VOLUME,
        amountPerBasis = 5.0,
        gallonsPerBasis = 20.0,
        unit = AdditiveUnit.ML,
        isSeachemLiquid = true
    )

    val ALL_TREATMENTS: List<TreatmentOption> = listOf(
        PRIME,
        SAFE_CHLORINE,
        SAFE_AMMONIA,
        CLARITY,
        STRESS_COAT,
        EQUILIBRIUM,
        STABILITY_INITIAL,
        STABILITY_MAINTENANCE,
        PRISTINE_INITIAL,
        PRISTINE_MAINTENANCE
    )

    val CONDITIONER_OPTIONS: List<TreatmentOption> = listOf(
        PRIME,
        STRESS_COAT,
        SAFE_CHLORINE,
        SAFE_AMMONIA,
        CLARITY
    )

    val MINERAL_OPTIONS: List<TreatmentOption> = listOf(
        EQUILIBRIUM
    )

    val BACTERIA_OPTIONS: List<TreatmentOption> = listOf(
        STABILITY_INITIAL,
        STABILITY_MAINTENANCE,
        PRISTINE_INITIAL,
        PRISTINE_MAINTENANCE
    )

    fun optionsForCategory(category: AdditiveCategory): List<TreatmentOption> = when (category) {
        AdditiveCategory.CONDITIONERS -> CONDITIONER_OPTIONS
        AdditiveCategory.FERTILIZERS -> emptyList()
        AdditiveCategory.MINERALS -> MINERAL_OPTIONS
        AdditiveCategory.BACTERIA -> BACTERIA_OPTIONS
    }

    val TREATMENT_MODES_BY_CHIP: Map<String, List<TreatmentOption>> = mapOf(
        "Stability" to listOf(STABILITY_INITIAL, STABILITY_MAINTENANCE),
        "Safe" to listOf(SAFE_CHLORINE, SAFE_AMMONIA),
        "Pristine" to listOf(PRISTINE_INITIAL, PRISTINE_MAINTENANCE)
    )

    fun formatDose(value: Double, unit: AdditiveUnit): String {
        val number = when (unit) {
            AdditiveUnit.MG -> {
                if (abs(value - value.roundToInt().toDouble()) < 0.05) {
                    value.roundToInt().toString()
                } else {
                    String.format(Locale.US, "%.1f", roundToOneDecimal(value))
                }
            }
            AdditiveUnit.ML, AdditiveUnit.G -> String.format(Locale.US, "%.1f", roundToOneDecimal(value))
        }
        return "$number ${unit.symbol}"
    }

    /**
     * Approximate cap/thread measurement helper for Seachem 50 mL–500 mL bottles.
     * 1 cap = 5 mL, 1 inner thread ≈ 1 mL.
     * Uses the same 1-decimal rounding as [formatDose].
     */
    fun formatSeachemCapHelper(ml: Double): String {
        if (ml <= 0.0) return SEACHEM_CAP_NOTE
        val roundedMl = roundToOneDecimal(ml)
        val approx = if (roundedMl >= 5.0) {
            val fullCaps = floor(roundedMl / 5.0).toInt()
            val remainder = roundToOneDecimal(roundedMl - (fullCaps * 5.0))
            when {
                remainder < 0.1 -> {
                    val capWord = if (fullCaps == 1) "cap" else "caps"
                    "≈ $fullCaps $capWord"
                }
                else -> {
                    val capWord = if (fullCaps == 1) "cap" else "caps"
                    val remStr = String.format(Locale.US, "%.1f", remainder).removeSuffix(".0")
                    val threadWord = if (abs(remainder - 1.0) < 0.05) "thread" else "threads"
                    "≈ $fullCaps $capWord + $remStr $threadWord"
                }
            }
        } else {
            val remStr = String.format(Locale.US, "%.1f", roundedMl).removeSuffix(".0")
            val threadWord = if (abs(roundedMl - 1.0) < 0.05) "thread" else "threads"
            "≈ $remStr $threadWord"
        }
        return "$approx ($SEACHEM_CAP_NOTE)"
    }

    fun tokenize(text: String): List<String> =
        text.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /**
     * Strips trailing dose parenthetical, e.g. "Seachem Flourish (6.3 mL)" -> "Seachem Flourish".
     */
    fun extractTokenName(token: String): String {
        val trimmed = token.trim()
        val match = DOSE_SUFFIX_REGEX.find(trimmed) ?: return trimmed
        return trimmed.substring(0, match.range.first).trim()
    }

    private val DOSE_SUFFIX_REGEX = Regex("""\s*\([^)]*(?:mL|mg|g)\)\s*$""", RegexOption.IGNORE_CASE)

    fun isFertilizerToken(token: String): FertilizerOption? {
        val baseName = extractTokenName(token)
        return FERTILIZER_OPTIONS.firstOrNull { it.name.equals(baseName, ignoreCase = true) }
    }

    fun extractSelectedFertilizerIds(text: String): Set<String> {
        return tokenize(text)
            .mapNotNull { isFertilizerToken(it)?.id }
            .toSet()
    }

    fun isTreatmentSelected(text: String, option: TreatmentOption): Boolean {
        val tokens = tokenize(text)
        return tokens.any { matchesTreatment(it, option) }
    }

    fun isChipSelected(text: String, chipLabel: String): Boolean {
        val modes = TREATMENT_MODES_BY_CHIP[chipLabel]
        if (modes != null) {
            return modes.any { isTreatmentSelected(text, it) }
        }
        val single = ALL_TREATMENTS.firstOrNull { it.chipLabel.equals(chipLabel, ignoreCase = true) }
            ?: return false
        return isTreatmentSelected(text, single)
    }

    private fun matchesTreatment(token: String, option: TreatmentOption): Boolean {
        val baseName = extractTokenName(token)
        if (baseName.equals(option.displayName, ignoreCase = true)) return true
        // Support legacy plain chip text like "Prime", "Stability", "Clarity", "Pristine", "Safe"
        if (option.id == "prime" && baseName.equals("Seachem Prime", ignoreCase = true)) return true
        if (option.id == "clarity" && baseName.equals("Clarity", ignoreCase = true)) return true
        if (option.id == "stability_initial" && baseName.equals("Stability", ignoreCase = true)) return true
        if (option.id == "pristine_initial" && baseName.equals("Pristine", ignoreCase = true)) return true
        if (option.id == "safe_chlorine" &&
            (baseName.equals("Safe", ignoreCase = true) || baseName.equals("Seachem Safe", ignoreCase = true))
        ) return true
        if (option.id == "seachem_equilibrium" && baseName.equals("Equilibrium", ignoreCase = true)) return true
        return false
    }

    fun extractSelectedTreatmentIds(text: String, category: AdditiveCategory): Set<String> {
        val options = optionsForCategory(category)
        if (options.isEmpty()) return emptySet()
        val tokens = tokenize(text)
        return options
            .filter { option -> tokens.any { matchesTreatment(it, option) } }
            .map { it.id }
            .toSet()
    }

    fun applySelectedTreatments(
        currentText: String,
        category: AdditiveCategory,
        selectedIds: Set<String>,
        tankGallons: Double,
        changedGallons: Double,
        useNewWaterOverride: Boolean = false,
        waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS
    ): String {
        val options = optionsForCategory(category)
        val tokens = tokenize(currentText).toMutableList()
        tokens.removeAll { token ->
            options.any { matchesTreatment(token, it) }
        }
        options
            .filter { it.id in selectedIds }
            .forEach { option ->
                tokens.add(
                    option.formatToken(
                        tankGallons = tankGallons,
                        changedGallons = changedGallons,
                        useNewWaterOverride = useNewWaterOverride,
                        waterChangeMethod = waterChangeMethod
                    )
                )
            }
        return tokens.joinToString(", ")
    }

    fun toggleSingleTreatment(
        currentText: String,
        option: TreatmentOption,
        tankGallons: Double,
        changedGallons: Double,
        waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS
    ): String {
        val tokens = tokenize(currentText).toMutableList()
        val existingIdx = tokens.indexOfFirst { matchesTreatment(it, option) }
        if (existingIdx >= 0) {
            tokens.removeAt(existingIdx)
        } else {
            tokens.add(
                option.formatToken(
                    tankGallons = tankGallons,
                    changedGallons = changedGallons,
                    waterChangeMethod = waterChangeMethod
                )
            )
        }
        return tokens.joinToString(", ")
    }

    fun applyTreatmentMode(
        currentText: String,
        chipLabel: String,
        selectedOption: TreatmentOption?,
        tankGallons: Double,
        changedGallons: Double,
        waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS
    ): String {
        val modes = TREATMENT_MODES_BY_CHIP[chipLabel].orEmpty()
        val tokens = tokenize(currentText).filterNot { token ->
            modes.any { matchesTreatment(token, it) }
        }.toMutableList()
        if (selectedOption != null) {
            tokens.add(
                selectedOption.formatToken(
                    tankGallons = tankGallons,
                    changedGallons = changedGallons,
                    waterChangeMethod = waterChangeMethod
                )
            )
        }
        return tokens.joinToString(", ")
    }

    fun applySelectedFertilizers(
        currentText: String,
        selectedIds: Set<String>,
        tankGallons: Double
    ): String {
        val tokens = tokenize(currentText).toMutableList()
        // Remove all existing fertilizer tokens (and legacy plain "Fertilizer" token)
        tokens.removeAll { token ->
            isFertilizerToken(token) != null ||
                extractTokenName(token).equals("Fertilizer", ignoreCase = true)
        }
        // Append newly selected fertilizers in canonical list order
        FERTILIZER_OPTIONS
            .filter { it.id in selectedIds }
            .forEach { fert -> tokens.add(fert.formatToken(tankGallons)) }
        return tokens.joinToString(", ")
    }

    /**
     * Recalculates displayed doses for any volume-dependent additives (conditioners such as
     * Prime, Safe, Stress Coat, and Equilibrium when [remineralizeUseNewWater] is true) already
     * in [currentText] when the user updates the water change volume or [waterChangeMethod].
     */
    fun recalculateNewWaterDoses(
        currentText: String,
        tankGallons: Double,
        changedGallons: Double,
        remineralizeUseNewWater: Boolean = false,
        waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS
    ): String {
        val tokens = tokenize(currentText)
        if (tokens.isEmpty()) return currentText
        var changed = false
        val updated = tokens.map { token ->
            val match = ALL_TREATMENTS.firstOrNull { option ->
                val dependsOnMethodOrVolume = option.basis == AdditiveDoseBasis.NEW_WATER_VOLUME ||
                    (remineralizeUseNewWater && option.category == AdditiveCategory.MINERALS)
                dependsOnMethodOrVolume && matchesTreatment(token, option)
            }
            if (match != null) {
                val useOverride = remineralizeUseNewWater && match.category == AdditiveCategory.MINERALS
                val formatted = match.formatToken(
                    tankGallons = tankGallons,
                    changedGallons = changedGallons,
                    useNewWaterOverride = useOverride,
                    waterChangeMethod = waterChangeMethod
                )
                if (formatted != token) changed = true
                formatted
            } else {
                token
            }
        }
        return if (changed) updated.joinToString(", ") else currentText
    }
}
